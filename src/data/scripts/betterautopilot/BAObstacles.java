package data.scripts.betterautopilot;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainPlugin;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SectorEntityToken.VisibilityLevel;
import com.fs.starfarer.api.campaign.TerrainAIFlags;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.terrain.BaseRingTerrain;
import com.fs.starfarer.api.impl.campaign.terrain.BaseTerrain;
import com.fs.starfarer.api.impl.campaign.terrain.HyperspaceTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.PulsarBeamTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.StarCoronaTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.velfield.SlipstreamTerrainPlugin2;
import org.lwjgl.util.vector.Vector2f;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Hazard terrain, stars and hostile fleets as circles to steer around; asteroid belts and fields to slow down in. */
final class BAObstacles {
    private BAObstacles() { }

    /** Longest look-ahead for storms and asteroids, in units (sampled every 100), so a low acceleration stays cheap. */
    static final float MAX_LOOK = 6000f;

    /**
     * Terrain the NPC fleet AI avoids: CR_DRAIN (star coronas, pulsar beams) and AVOID_VERY_CAREFULLY (black hole event
     * horizons, 200 more units). Radius: the largest max effect radius around the terrain (an active flare counts).
     * Stars and black holes: their own radius. Each gets the hazard margin plus the fleet's radius. Left out: terrain or
     * stars that hold the goal (gx, gy, radius gr: the target, or the point the route heads for first) or belong to the target.
     */
    static void hazards(LocationAPI loc, CampaignFleetAPI fleet, SectorEntityToken step, float gx, float gy, float gr, List<BAGeom.Circle> out) {
        float margin = BASettings.hazardMargin + fleet.getRadius();
        Vector2f q = new Vector2f();
        for (CampaignTerrainAPI terrain : terrain(loc)) {
          try {
            CampaignTerrainPlugin p = terrain.getPlugin();
            // pulsar beams: two turning arcs, as wide as the whole beam length (well over 10000 units), never a disc
            if (p == null || p instanceof HyperspaceTerrainPlugin || p instanceof SlipstreamTerrainPlugin2
                    || p instanceof PulsarBeamTerrainPlugin) continue;
            boolean careful = p.hasAIFlag(TerrainAIFlags.AVOID_VERY_CAREFULLY);
            boolean drain = drains(p, fleet);
            if (!careful && !drain) continue;
            if (coronaKind(p, careful) && !BASettings.hazardCoronas) continue;
            if (p instanceof BaseTerrain && ((BaseTerrain) p).getRelatedEntity() == step) continue;
            Vector2f c = terrain.getLocation();
            float r = effectRadius(p, c, q);
            if (r <= 0f) continue;
            float rr = capped(r + margin + (careful ? 200f : 0f), r, BAGeom.dist(gx, gy, c.x, c.y), gr);
            if (rr <= 0f) continue;
            out.add(new BAGeom.Circle(c.x, c.y, rr, terrain, "hazard"));
          } catch (Throwable e) { bad(terrain, e); }
        }
        for (PlanetAPI pl : loc.getPlanets()) {
            if (!(pl.isStar() || pl.isBlackHole()) || pl == step) continue;
            if (!pl.isBlackHole() && !BASettings.hazardCoronas) continue;
            Vector2f c = pl.getLocation();
            float rr = capped(pl.getRadius() + margin, pl.getRadius(), BAGeom.dist(gx, gy, c.x, c.y), gr);
            if (rr <= 0f) continue;
            out.add(new BAGeom.Circle(c.x, c.y, rr, pl, "star"));
        }
    }

    /**
     * The target sits inside a corona or event horizon, or within the margin around one (a planet or jump point close to
     * its star): {x, y, straight, inside}. x, y: the point to enter at, ENTRY_OUT outside the hazard's circle on the side
     * of the target, so the stretch inside is as short as it can be. straight: 1 when the fleet heads straight for the
     * target from where it is (BAGeom.straightIn), 0 when it goes to the entry point first. committed: it was heading
     * straight in at the last plan; the limits are wider then, so the choice does not flip at the edge. inside: 1 when the
     * fleet is inside the circle. Null when the target is in no such terrain.
     */
    static float[] entry(LocationAPI loc, CampaignFleetAPI fleet, SectorEntityToken step, boolean committed) {
        BAGeom.Circle hold = holdingTerrain(loc, fleet, step);
        if (hold == null) return null;
        Vector2f p = fleet.getLocation(), t = step.getLocation();
        float dT = BAGeom.dist(t.x, t.y, hold.x, hold.y), dP = BAGeom.dist(p.x, p.y, hold.x, hold.y);
        float ux = 1f, uy = 0f;
        if (dT > 1f) { ux = (t.x - hold.x) / dT; uy = (t.y - hold.y) / dT; }
        else if (dP > 1f) { ux = (p.x - hold.x) / dP; uy = (p.y - hold.y) / dP; }
        float out = hold.r + ENTRY_OUT;
        float reach = fleet.getRadius() + ENTRY_REACH;
        boolean straight = BAGeom.straightIn(p.x, p.y, t.x, t.y, hold.x, hold.y, hold.r, ENTRY_OUT,
                committed ? 2f * reach : reach, 2f * reach + (committed ? 600f : 200f));
        return new float[] {hold.x + ux * out, hold.y + uy * out, straight ? 1f : 0f, dP <= hold.r ? 1f : 0f};
    }

    /** How far outside a hazard's circle the entry point lies. */
    static final float ENTRY_OUT = 150f;
    /** Within this far (plus the fleet's radius) of the line from the hazard's centre through the target, the fleet heads in. */
    static final float ENTRY_REACH = 250f;

    /**
     * Asteroid belts and fields (ring terrain with the go-slow flag) on the way to the goal that are quicker to go around at
     * full speed than to cross slowly: a circle around the ring's outer edge, plus the fleet's radius and 100 units, for the
     * route. A ring the fleet is inside counts too: the route then heads out of it. Left out: rings that hold the goal, and
     * rings the fleet is inside the hole of (a crossing is needed anyway). vf, slowV: travel speed and go-slow speed. The
     * way around has to be at least ROCKS_GAIN quicker to start. A ring the route already goes around (sticky) is kept until
     * the way around is that much slower or the straight way clears it, so the fleet does not cut the last corner through
     * the ring's edge.
     */
    static void rockDetours(LocationAPI loc, CampaignFleetAPI fleet, float px, float py, float gx, float gy, float vf, float slowV,
                            Object sticky, List<BAGeom.Circle> out) {
        float leg = BAGeom.dist(px, py, gx, gy);
        if (leg < 1f) return;
        boolean rocksOff = BAAbilities.noAsteroidImpacts(fleet);
        float m = fleet.getRadius() + 100f;
        for (CampaignTerrainAPI terrain : terrain(loc)) {
          try {
            CampaignTerrainPlugin p = terrain.getPlugin();
            if (!(p instanceof BaseRingTerrain) || !slowTerrain(p, fleet, rocksOff)) continue;
            BaseRingTerrain.RingParams rp = ((BaseRingTerrain) p).getRingParams();
            if (rp == null) continue;
            float outer = rp.middleRadius + rp.bandWidthInEngine / 2f, inner = Math.max(0f, rp.middleRadius - rp.bandWidthInEngine / 2f);
            if (outer <= 0f || outer > MAX_HAZARD_RADIUS || Float.isNaN(outer)) continue;
            Vector2f c = terrain.getLocation();
            float rr = outer + m;
            float dG = BAGeom.dist(gx, gy, c.x, c.y), dP = BAGeom.dist(px, py, c.x, c.y);
            if (dG <= rr || dP < inner - m || dP > rr + leg) continue;
            float slowLen = BAGeom.ringSegment(px, py, gx, gy, c.x, c.y, inner, outer);
            if (slowLen <= 0f) continue;
            float through = (leg - slowLen) / vf + slowLen / slowV;
            float around;
            if (dP > rr) {
                float[] w = BAGeom.detour(px, py, gx, gy, c.x, c.y, rr, 0, 300f);
                if (w == null) continue;
                around = w[2] / vf;
            } else {
                // inside the ring: straight out (slowly, to the edge), then around the outside to the goal
                float ux = dP > 1f ? (px - c.x) / dP : 1f, uy = dP > 1f ? (py - c.y) / dP : 0f;
                float wx = c.x + ux * rr, wy = c.y + uy * rr;
                float[] w = BAGeom.detour(wx, wy, gx, gy, c.x, c.y, rr, 0, 300f);
                float on = w != null ? w[2] : BAGeom.dist(wx, wy, gx, gy);
                around = Math.max(0f, outer - dP) / slowV + (m + on) / vf;
            }
            float gain = terrain == sticky ? -ROCKS_GAIN : ROCKS_GAIN;
            if (around < through * (1f - gain)) out.add(new BAGeom.Circle(c.x, c.y, rr, terrain, "rocks"));
          } catch (Throwable e) { bad(terrain, e); }
        }
    }

    /** The way around an asteroid belt or field has to save at least this share of the time through it. */
    static final float ROCKS_GAIN = 0.1f;

    /**
     * Moving dangers for the route (not for a stop point outside a hazard, which they would turn around the circle):
     * Industrial Evolution's mortar shell landing points and meteors.
     */
    /** Fleets further off than this are not looked at by strongerNear (a burn of 30 for 8 seconds is 4800 units). */
    static final float FAR_FLEET = 12000f;

    static void moving(LocationAPI loc, CampaignFleetAPI fleet, SectorEntityToken step, List<BAGeom.Circle> out) {
        if (loc == null || loc.isHyperspace()) return;   // Industrial Evolution's shells and meteors are in star systems only
        shells(loc, fleet, step, out);
        meteors(loc, fleet, step, out);
    }

    /** Industrial Evolution's meteors and rogue asteroids (entity tag), and the NPC dodge rule IndEvo gives its fleets. */
    static final String METEOR_TAG = "IndEvo_MeteorSwarm";
    static final float METEOR_LOOK = 4f, METEOR_CLEAR = 150f;

    /**
     * Industrial Evolution meteors that pass close to the fleet within METEOR_LOOK seconds (both moving on as now): a
     * circle at the meteor's spot at the closest approach, the meteor's radius plus the fleet's plus METEOR_CLEAR, as
     * IndEvo's own fleets dodge them. Left out when the target is inside.
     */
    static void meteors(LocationAPI loc, CampaignFleetAPI fleet, SectorEntityToken step, List<BAGeom.Circle> out) {
        if (indEvo == null) indEvo = Global.getSettings().getModManager().isModEnabled("IndEvo");
        if (!indEvo) return;
        Vector2f p = fleet.getLocation(), v = fleet.getVelocity(), t = step.getLocation();
        for (CustomCampaignEntityAPI e : loc.getCustomEntitiesWithTag(METEOR_TAG)) {
          try {
            if (e.hasTag("fading_out_and_expiring")) continue;
            Vector2f m = e.getLocation(), u = e.getVelocity();
            // IndEvo's rule: rocks with no velocity (moving on an orbit) are left out
            if (u.x * u.x + u.y * u.y < 1f) continue;
            float rx = m.x - p.x, ry = m.y - p.y, wx = u.x - v.x, wy = u.y - v.y;
            float w2 = wx * wx + wy * wy;
            if (w2 < 1f || rx * wx + ry * wy >= 0f) continue;   // moving apart: the closest approach is past
            float tc = Math.min(METEOR_LOOK, -(rx * wx + ry * wy) / w2);
            float dx = rx + wx * tc, dy = ry + wy * tc;
            float clear = e.getRadius() + fleet.getRadius() + METEOR_CLEAR;
            if (dx * dx + dy * dy > clear * clear) continue;
            float cx = m.x + u.x * tc, cy = m.y + u.y * tc;
            if (Float.isNaN(cx) || Float.isNaN(cy)) continue;
            if (BAGeom.dist(t.x, t.y, cx, cy) <= clear + step.getRadius()) continue;
            out.add(new BAGeom.Circle(cx, cy, clear, e, "meteor"));
          } catch (Throwable x) { /* a meteor without a location or velocity: left out */ }
        }
    }

    /** Industrial Evolution's mortar shells: entity type, and the plugin's public field target (where the shell lands). */
    static final String SHELL_TYPE = "IndEvo_artillery_projectile";
    /** Blast radius when IndEvo's setting can not be read (its default), and the room IndEvo's own fleets keep past it. */
    static final float SHELL_BLAST = 300f, SHELL_MARGIN = 100f;
    private static Boolean indEvo;
    private static MethodHandle shellTarget;
    private static Class<?> shellClass;
    private static boolean shellBad;

    /**
     * Industrial Evolution mortar shells on their way: a circle at the landing point, the blast radius plus SHELL_MARGIN
     * plus the fleet's radius, until the shell lands (as IndEvo's fleets avoid them). Left out when the target is inside.
     */
    static void shells(LocationAPI loc, CampaignFleetAPI fleet, SectorEntityToken step, List<BAGeom.Circle> out) {
        if (shellBad) return;
        if (indEvo == null) indEvo = Global.getSettings().getModManager().isModEnabled("IndEvo");
        if (!indEvo) return;
        Vector2f t = step.getLocation();
        float blast = -1f;
        for (CustomCampaignEntityAPI e : loc.getCustomEntities()) {
            if (!SHELL_TYPE.equals(e.getCustomEntityType())) continue;
            try {
                Object p = e.getCustomPlugin();
                if (p == null) continue;
                if (shellTarget == null || shellClass != p.getClass()) {
                    shellTarget = MethodHandles.publicLookup().findGetter(p.getClass(), "target", Vector2f.class);
                    shellClass = p.getClass();
                }
                Vector2f c = (Vector2f) shellTarget.invoke(p);
                if (c == null) continue;
                if (blast < 0f) blast = shellBlast();
                float rr = blast + SHELL_MARGIN + fleet.getRadius();
                if (BAGeom.dist(t.x, t.y, c.x, c.y) <= rr + step.getRadius()) continue;
                out.add(new BAGeom.Circle(c.x, c.y, rr, e, "shell"));
            } catch (Throwable x) {
                shellBad = true;
                BAScript.LOG.warn("Auto-er Pilot: Industrial Evolution shells could not be read; they are left out", x);
                return;
            }
        }
    }

    /** On load: IndEvo's shells are read again (after an error turned it off for the last save). */
    /**
     * The location's terrain list, copied from the game at most once per TERRAIN_NS and shared by the scans of a plan
     * (hazards, the target's hazard, asteroids, slipstreams, RAT storms). Read only. Dropped on game load (shellsReset).
     */
    static List<CampaignTerrainAPI> terrain(LocationAPI loc) {
        long now = System.nanoTime();
        if (terrainList == null || terrainOf == null || terrainOf.get() != loc || now - terrainAt > TERRAIN_NS) {
            terrainList = loc.getTerrainCopy();
            terrainOf = new java.lang.ref.WeakReference<LocationAPI>(loc);
            terrainAt = now;
        }
        return terrainList;
    }
    private static java.lang.ref.WeakReference<LocationAPI> terrainOf;
    private static List<CampaignTerrainAPI> terrainList;
    private static long terrainAt;
    static final long TERRAIN_NS = 250000000L;

    static void shellsReset() {
        terrainList = null;
        terrainOf = null;
        indEvo = null;
        shellBad = false;
        shellTarget = null;
        shellClass = null;
        blastRead = -1f;
    }

    /** The blast radius read once per load (an IndEvo version without the setting would log an error on every read). */
    private static float blastRead = -1f;

    /** IndEvo's mortar blast radius from its LunaLib setting, else SHELL_BLAST. */
    static float shellBlast() {
        if (blastRead > 0f) return blastRead;
        blastRead = SHELL_BLAST;
        try {
            if (Global.getSettings().getModManager().isModEnabled("lunalib")) {
                Double d = BALuna.dblOf("IndEvo", "IndEvo_Artillery_mortar_explosionSize");
                if (d != null && d > 0d && d < 5000d) blastRead = d.floatValue();
            }
        } catch (Throwable x) { /* no setting */ }
        return blastRead;
    }

    /**
     * A hazard circle's radius with the target dT from its centre: 0 (left out) when the target is inside the hazard
     * itself (radius r), else rr, made smaller where needed so the circle stops short of the target (a planet close to
     * a star's corona: the way still goes around the corona).
     */
    static float capped(float rr, float r, float dT, float targetRadius) {
        if (dT <= r) return 0f;
        return Math.max(0f, Math.min(rr, dT - targetRadius - 1f));
    }

    /**
     * The largest max effect radius of terrain p around centre c (24 directions, 100 units out; an active flare counts).
     * 0 when the terrain reports a value that is not a finite number, or one over MAX_HAZARD_RADIUS (a modded terrain
     * that would turn the whole system into one obstacle).
     */
    static float effectRadius(CampaignTerrainPlugin p, Vector2f c, Vector2f q) {
        float r = 0f;
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2.0 * i / 24.0;
            q.set(c.x + (float) Math.cos(a) * 100f, c.y + (float) Math.sin(a) * 100f);
            float e = p.getMaxEffectRadius(q);
            if (Float.isNaN(e) || Float.isInfinite(e)) return 0f;
            r = Math.max(r, e);
        }
        return r > MAX_HAZARD_RADIUS ? 0f : r;
    }

    static final float MAX_HAZARD_RADIUS = 20000f;

    /**
     * True when a hostile fleet stronger than the player's (times the strength margin) could reach the player fleet
     * within seconds at its travel speed. Counts fleets the player sees, whether or not they see the player; leaves out
     * stations, fleets in a battle and non-aggressive fleets.
     */
    static boolean strongerNear(LocationAPI loc, CampaignFleetAPI fleet, float seconds) {
        float mine = fleet.getEffectiveStrength();
        Vector2f p = fleet.getLocation();
        for (CampaignFleetAPI f : loc.getFleets()) {
            if (f == fleet || f.isPlayerFleet()) continue;
            Vector2f c = f.getLocation();
            float fd = BAGeom.dist(p.x, p.y, c.x, c.y);
            if (fd > FAR_FLEET) continue;   // no fleet covers this in the time looked at
            float reach = Math.max(1f, f.getTravelSpeed()) * seconds + f.getRadius() + fleet.getRadius();
            if (fd > reach) continue;
            if (f.getBattle() != null || f.isStationMode()) continue;
            if (!f.isHostileTo(fleet)) continue;
            if (f.getMemoryWithoutUpdate().getBoolean(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE)) continue;
            if (f.getVisibilityLevelToPlayerFleet() == VisibilityLevel.NONE) continue;
            if (f.getEffectiveStrength() <= mine * BASettings.fleetMargin) continue;
            return true;
        }
        return false;
    }

    /**
     * Hostile fleets within 10000 units that the player sees, that see the player, and whose effective strength is above
     * the player's times the strength margin. Left out: stations, fleets in a battle, non-aggressive fleets, the
     * target, and fleets whose circle holds the target. Radius: both fleets' radii plus the clearance setting.
     */
    static void fleets(LocationAPI loc, CampaignFleetAPI fleet, SectorEntityToken step, List<BAGeom.Circle> out) {
        float mine = fleet.getEffectiveStrength();
        Vector2f p = fleet.getLocation(), t = step.getLocation();
        for (CampaignFleetAPI f : loc.getFleets()) {
            if (f == fleet || f == step || f.isPlayerFleet()) continue;
            Vector2f c = f.getLocation();
            if (BAGeom.dist(p.x, p.y, c.x, c.y) > 10000f) continue;
            if (f.getBattle() != null || f.isStationMode()) continue;
            if (!f.isHostileTo(fleet)) continue;
            if (f.getMemoryWithoutUpdate().getBoolean(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE)) continue;
            if (f.getVisibilityLevelToPlayerFleet() == VisibilityLevel.NONE) continue;
            if (f.getVisibilityLevelOfPlayerFleet() == VisibilityLevel.NONE) continue;
            if (f.getEffectiveStrength() <= mine * BASettings.fleetMargin) continue;
            float rr = f.getRadius() + fleet.getRadius() + BASettings.fleetClearance;
            if (BAGeom.dist(t.x, t.y, c.x, c.y) <= rr + step.getRadius()) continue;
            out.add(new BAGeom.Circle(c.x, c.y, rr, f, "fleet"));
        }
    }

    /**
     * The largest hazard circle that holds the target: a star corona or black hole event horizon (as in hazards, pulsar
     * beams left out: they turn), or a star's own radius, each with the hazard margin and the fleet's radius. Null when
     * the target is in none.
     */
    static BAGeom.Circle holding(LocationAPI loc, CampaignFleetAPI fleet, SectorEntityToken step) {
        float margin = BASettings.hazardMargin + fleet.getRadius();
        Vector2f t = step.getLocation();
        BAGeom.Circle best = holdingTerrain(loc, fleet, step);
        for (PlanetAPI pl : loc.getPlanets()) {
            if (!pl.isStar() && !pl.isBlackHole()) continue;
            if (!pl.isBlackHole() && !BASettings.hazardCoronas) continue;
            Vector2f c = pl.getLocation();
            float rr = pl.getRadius() + margin;
            if (BAGeom.dist(t.x, t.y, c.x, c.y) > rr) continue;
            if (best == null || rr > best.r) best = new BAGeom.Circle(c.x, c.y, rr, pl, "star");
        }
        return best;
    }

    /** As holding(), terrain only (coronas and event horizons, not a star's own body). */
    static BAGeom.Circle holdingTerrain(LocationAPI loc, CampaignFleetAPI fleet, SectorEntityToken step) {
        float margin = BASettings.hazardMargin + fleet.getRadius();
        Vector2f t = step.getLocation();
        Vector2f q = new Vector2f();
        BAGeom.Circle best = null;
        for (CampaignTerrainAPI terrain : terrain(loc)) {
          try {
            CampaignTerrainPlugin p = terrain.getPlugin();
            if (p == null || p instanceof HyperspaceTerrainPlugin || p instanceof SlipstreamTerrainPlugin2
                    || p instanceof PulsarBeamTerrainPlugin) continue;
            boolean careful = p.hasAIFlag(TerrainAIFlags.AVOID_VERY_CAREFULLY);
            if (!careful && !drains(p, fleet)) continue;
            if (coronaKind(p, careful) && !BASettings.hazardCoronas) continue;
            Vector2f c = terrain.getLocation();
            float r = effectRadius(p, c, q);
            if (r <= 0f) continue;
            float rr = r + margin + (careful ? 200f : 0f);
            if (BAGeom.dist(t.x, t.y, c.x, c.y) > rr + step.getRadius()) continue;
            if (best == null || rr > best.r) best = new BAGeom.Circle(c.x, c.y, rr, terrain, "hazard");
          } catch (Throwable e) { bad(terrain, e); }
        }
        return best;
    }

    /**
     * A star corona (the "Steer around star coronas" switch): the game's corona terrain and its kinds, without a black
     * hole's event horizon (careful: AVOID_VERY_CAREFULLY). Other mods' CR-draining terrain stays with the main switch.
     */
    static boolean coronaKind(CampaignTerrainPlugin p, boolean careful) {
        return !careful && p instanceof StarCoronaTerrainPlugin;
    }

    /**
     * Terrain that drains CR like a star corona: the CR_DRAIN flag, also for this fleet only, or any corona kind (other
     * mods' corona-like terrain, such as Industrial Evolution's radioactive fields, may report no flag).
     */
    static boolean drains(CampaignTerrainPlugin p, CampaignFleetAPI fleet) {
        return p instanceof StarCoronaTerrainPlugin || p.hasAIFlag(TerrainAIFlags.CR_DRAIN) || p.hasAIFlag(TerrainAIFlags.CR_DRAIN, fleet);
    }

    /**
     * Terrain that hits fleets unless they move slowly (DANGEROUS_UNLESS_GO_SLOW): asteroid belts and fields, and terrain
     * that reports it for this fleet only, such as Industrial Evolution's minefields (not for their own faction's friends).
     * rocksOff: Enhanced Sustained Burn is on and stops asteroid impacts, so only the fleet-only kind counts.
     */
    static boolean slowTerrain(CampaignTerrainPlugin p, CampaignFleetAPI fleet, boolean rocksOff) {
        if (p == null || p instanceof HyperspaceTerrainPlugin || p instanceof SlipstreamTerrainPlugin2) return false;
        boolean all = p.hasAIFlag(TerrainAIFlags.DANGEROUS_UNLESS_GO_SLOW);
        if (all) return !rocksOff;
        // RAT's abyss fog reports it inside a storm cell; the storm check handles those
        return p.hasAIFlag(TerrainAIFlags.DANGEROUS_UNLESS_GO_SLOW, fleet) && !BAStorms.ratTerrain(p);
    }

    /**
     * True when the fleet is inside an asteroid belt or field, or the line from it in direction (dx, dy) enters one
     * within look units. Samples every 100 units with the fleet's radius.
     */
    static boolean asteroidsAhead(LocationAPI loc, CampaignFleetAPI fleet, float px, float py, float dx, float dy, float look) {
        Vector2f q = new Vector2f();
        float r = fleet.getRadius();
        look = Math.min(look, MAX_LOOK);
        boolean rocksOff = BAAbilities.noAsteroidImpacts(fleet);
        for (CampaignTerrainAPI terrain : terrain(loc)) {
          try {
            CampaignTerrainPlugin p = terrain.getPlugin();
            if (!slowTerrain(p, fleet, rocksOff)) continue;
            for (float d = 0f; d <= look; d += 100f) {
                q.set(px + dx * d, py + dy * d);
                if (p.containsPoint(q, r)) return true;
            }
          } catch (Throwable e) { bad(terrain, e); }
        }
        return false;
    }

    /** Terrain types already logged as throwing. Strings only: nothing of a save is kept. */
    private static final Set<String> badLogged = new HashSet<String>();

    /** A terrain (another mod's) that throws is skipped, logged once per type, so it does not stop all steering there. */
    static void bad(CampaignTerrainAPI terrain, Throwable e) {
        String k;
        try { k = terrain == null || terrain.getPlugin() == null ? "?" : terrain.getPlugin().getClass().getName(); }
        catch (Throwable t) { k = "?"; }
        if (badLogged.add(k)) BAScript.LOG.warn("Auto-er Pilot: terrain " + k + " skipped: it throws", e);
    }

    /** Name for the debug log. */
    static String name(BAGeom.Circle c) {
        Object k = c.key;
        String n = null;
        try {
            if (k instanceof CampaignTerrainAPI && ((CampaignTerrainAPI) k).getPlugin() != null) n = ((CampaignTerrainAPI) k).getPlugin().getTerrainName();
            else if (k instanceof SectorEntityToken) n = ((SectorEntityToken) k).getName();
        } catch (Throwable t) { n = null; }
        return c.kind + (n != null ? " " + n : "");
    }
}

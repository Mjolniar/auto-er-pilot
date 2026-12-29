package data.scripts.betterautopilot;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignClockAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainPlugin;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.impl.campaign.terrain.PulsarBeamTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.StarCoronaTerrainPlugin.CoronaParams;

/**
 * Pulsar beams ("Steer around pulsar beams"): two opposite arcs that turn around the star, as long as the whole system,
 * so there is no circle to go around. The beam's angle is read from its strength around the star (the game has no getter
 * for it) and its turn rate from two readings. The way to the goal is then flown ahead in time against the turning beam:
 * straight now, straight after a wait where the fleet is, or by way of a point around the star. The one with the least
 * travel time plus time in the beam (weighted by the beam's strength there) is taken.
 */
final class BABeams {
    private BABeams() { }

    /** Seconds between samples of a flight, and how far ahead a flight is looked at. */
    static final float STEP_T = 0.5f, HORIZON = 200f;
    static final int STEPS = Math.round(HORIZON / STEP_T);
    /** A second in the beam at full strength counts as this many seconds of travel. */
    static final float WEIGHT = 30f;
    /** Strength counted for every second of a flight past the look-ahead. */
    static final float UNSEEN = 0.05f;
    /** Strength counted for any spot in the beam, however weak it is there (of 1). */
    static final float FLOOR = 0.1f;
    /** Waits tried: every WAIT_STEP seconds up to MAX_WAIT (10 days, as BAJumpWait). */
    static final float WAIT_STEP = 3f, MAX_WAIT = 99f;
    /** The choice of the last plan counts at this share of its cost, so the fleet does not change its mind at a tie; a
     *  choice made less than KEEP_FOR seconds ago at the share KEEP_NEW. */
    static final float KEEP = 0.85f, KEEP_NEW = 0.6f, KEEP_FOR = 4f;
    /** Points around the star tried as a way around: ANGLES directions at these shares of the beam's length. */
    static final int ANGLES = 12;
    static final float[] RINGS = {0.12f, 0.26f, 0.44f, 0.66f, 0.88f, 1.05f};
    /** A point to go by is reached within this far (plus the fleet's radius). */
    static final float REACHED = 400f;
    /** At most this many beams of one star system are looked at. */
    static final int MAX_BEAMS = 2;

    static final int GO = 0, WAIT = 1, VIA = 2;

    /** One pulsar's pair of beams: centre, where it starts and ends, its direction now (degrees), turn rate (degrees a second), half its arc. */
    static final class Beam {
        final float cx, cy, inner, reach, angle, rate, half;
        Beam(float cx, float cy, float inner, float reach, float angle, float rate, float half) {
            this.cx = cx; this.cy = cy; this.inner = inner; this.reach = reach; this.angle = angle; this.rate = rate; this.half = half;
        }
    }

    /** What to do: GO (fly on), WAIT (stay at x, y for wait seconds) or VIA (go by x, y). cost: seconds, time in the beam weighted in. */
    static final class Plan {
        final int mode;
        final float x, y, cost, exposure, wait;
        Plan(int mode, float x, float y, float cost, float exposure, float wait) {
            this.mode = mode; this.x = x; this.y = y; this.cost = cost; this.exposure = exposure; this.wait = wait;
        }
    }

    /** The beams with their direction at every time step, padded by pad units to every side. */
    static final class Field {
        final Beam[] beams;
        final float pad;
        final float[][] cos, sin;
        final float[] cosH, sinH;
        Field(Beam[] beams, float pad) {
            this.beams = beams;
            this.pad = pad;
            cos = new float[beams.length][STEPS + 1];
            sin = new float[beams.length][STEPS + 1];
            cosH = new float[beams.length];
            sinH = new float[beams.length];
            for (int i = 0; i < beams.length; i++) {
                Beam b = beams[i];
                cosH[i] = (float) Math.cos(Math.toRadians(b.half));
                sinH[i] = (float) Math.sin(Math.toRadians(b.half));
                for (int k = 0; k <= STEPS; k++) {
                    double a = Math.toRadians(b.angle + b.rate * k * STEP_T);
                    cos[i][k] = (float) Math.cos(a);
                    sin[i][k] = (float) Math.sin(a);
                }
            }
        }

        /** The beams' strength at (x, y) at time step k: 0 outside them, FLOOR to 1 inside (the game's falloff with distance and toward the arc's edges). */
        float strength(int k, float x, float y) {
            float sum = 0f;
            for (int i = 0; i < beams.length; i++) {
                Beam b = beams[i];
                float dx = x - b.cx, dy = y - b.cy;
                float d2 = dx * dx + dy * dy;
                float far = b.reach + pad, near = Math.max(0f, b.inner - pad);
                if (d2 > far * far || d2 < near * near) continue;
                // both arcs at once: along the beam's axis either way, and off it
                float along = Math.abs(dx * cos[i][k] + dy * sin[i][k]);
                float off = Math.abs(dx * sin[i][k] - dy * cos[i][k]);
                // distance to the arc's edge line
                if (off * cosH[i] - along * sinH[i] > pad) continue;
                float d = (float) Math.sqrt(d2);
                float radial = b.reach > b.inner ? 1f - (d - b.inner) / (b.reach - b.inner) : 1f;
                if (radial < 0f) radial = 0f;
                if (radial > 1f) radial = 1f;
                float diff = (float) Math.toDegrees(Math.atan2(off, along));
                if (diff > b.half) diff = b.half;
                float edge = 1f;
                if (diff > b.half * 0.5f) edge = 0.25f + 0.75f * (1f - (diff - b.half * 0.5f) / (b.half * 0.5f));
                sum += FLOOR + (1f - FLOOR) * radial * edge;
            }
            return sum;
        }
    }

    /** Distance covered t seconds after setting off at speed v0, speeding up by accel to vf. */
    static float run(float t, float v0, float vf, float accel) {
        if (t <= 0f) return 0f;
        if (v0 >= vf) return vf * t;
        float ta = (vf - v0) / accel;
        if (t < ta) return v0 * t + 0.5f * accel * t * t;
        return v0 * ta + 0.5f * accel * ta * ta + vf * (t - ta);
    }

    /** Seconds to cover dist, setting off at speed v0 and speeding up by accel to vf. */
    static float timeFor(float dist, float v0, float vf, float accel) {
        if (dist <= 0f) return 0f;
        if (v0 >= vf) return dist / vf;
        float ta = (vf - v0) / accel;
        float da = v0 * ta + 0.5f * accel * ta * ta;
        if (dist <= da) return (float) ((-v0 + Math.sqrt(v0 * v0 + 2.0 * accel * dist)) / accel);
        return ta + (dist - da) / vf;
    }

    /**
     * Time in the beams (strength-weighted seconds) on one straight stretch from (ax, ay) to (bx, by), setting off at
     * time t0 at speed v0. Every stride-th time step is looked at. The count stops once it is over limit.
     */
    static float leg(Field f, float t0, float ax, float ay, float bx, float by, float v0, float vf, float accel, int stride, float limit) {
        float l = BAGeom.dist(ax, ay, bx, by);
        float end = t0 + timeFor(l, v0, vf, accel);
        float exposure = 0f;
        int k = (int) Math.ceil(t0 / STEP_T);
        k += (stride - k % stride) % stride;
        for (; k <= STEPS; k += stride) {
            float t = k * STEP_T;
            if (t >= end) break;
            float s = l > 1f ? Math.min(1f, run(t - t0, v0, vf, accel) / l) : 1f;
            exposure += f.strength(k, ax + (bx - ax) * s, ay + (by - ay) * s) * Math.min(STEP_T * stride, end - t);
            if (exposure > limit) break;
        }
        // past the look-ahead nothing is known: counted as a weak beam all the way
        if (end > HORIZON) exposure += (end - Math.max(t0, HORIZON)) * UNSEEN;
        return exposure;
    }

    /**
     * The way from (px, py), moving at (vx, vy), to (gx, gy) with the least travel time plus weighted time in the beams:
     * to a point, a wait there while no beam comes over it, then straight to the goal. The point is the goal itself (GO),
     * where the fleet is (WAIT), or one of the points around the star (VIA). vf, accel: travel speed and acceleration.
     * pad: distance kept from a beam's edge. keepOut: no way by a point passes this close to a beam's centre (the star
     * and its corona). canWait: staying where the fleet is is allowed. prev: the last plan, or null; its choice counts at the share keep
     * of its cost (KEEP, or KEEP_NEW just after a change). A straight flight that stays out of the beams is always GO.
     */
    static Plan plan(Beam[] beams, float px, float py, float vx, float vy, float gx, float gy, float vf, float accel,
                     float pad, float keepOut, boolean canWait, Plan prev, float keep) {
        float dist = BAGeom.dist(px, py, gx, gy);
        boolean near = false;
        for (Beam b : beams) {
            if (BAGeom.segDist(px, py, gx, gy, b.cx, b.cy) <= b.reach + pad) { near = true; break; }
        }
        if (!near || dist < 1f) return new Plan(GO, gx, gy, dist / vf, 0f, 0f);
        int pm = prev == null ? GO : prev.mode;
        float v0 = toward(vx, vy, gx - px, gy - py);
        float t0 = timeFor(dist, v0, vf, accel);
        // a fleet flying on keeps half the distance only, so a flight that was clear stays clear while it drifts a little
        if (pm == GO && leg(new Field(beams, pad * 0.5f), 0f, px, py, gx, gy, v0, vf, accel, 1, 0f) <= 0f) {
            return new Plan(GO, gx, gy, t0, 0f, 0f);
        }
        Field f = new Field(beams, pad);
        float e0 = leg(f, 0f, px, py, gx, gy, v0, vf, accel, 1, Float.MAX_VALUE);
        if (e0 <= 0f) return new Plan(GO, gx, gy, t0, 0f, 0f);
        Plan best = new Plan(GO, gx, gy, (t0 + WEIGHT * e0) * (pm == GO ? keep : 1f), e0, 0f);

        // a wait where the fleet is
        if (canWait) best = stop(f, WAIT, px, py, 0f, 0f, gx, gy, vf, accel, pm == WAIT ? keep : 1f, best);
        // by way of a point around the star; the point of the last plan first
        if (pm == VIA && BAGeom.dist(px, py, prev.x, prev.y) > REACHED) {
            best = via(f, beams, px, py, vx, vy, prev.x, prev.y, gx, gy, vf, accel, keepOut, keep, best);
        }
        for (int i = 0; i < beams.length; i++) {
            Beam b = beams[i];
            for (float share : RINGS) {
                float r = b.reach * share + (share > 1f ? pad : 0f);
                if (r < keepOut + 200f) continue;
                for (int j = 0; j < ANGLES; j++) {
                    double a = Math.PI * 2.0 * j / ANGLES;
                    best = via(f, beams, px, py, vx, vy, b.cx + (float) Math.cos(a) * r, b.cy + (float) Math.sin(a) * r,
                            gx, gy, vf, accel, keepOut, 1f, best);
                }
            }
        }
        return best;
    }

    /** The way by (wx, wy) when it costs less than best, or best. keep: the share its cost counts at. */
    private static Plan via(Field f, Beam[] beams, float px, float py, float vx, float vy, float wx, float wy, float gx, float gy,
                            float vf, float accel, float keepOut, float keep, Plan best) {
        float l1 = BAGeom.dist(px, py, wx, wy), l2 = BAGeom.dist(wx, wy, gx, gy);
        if (l1 < REACHED || l2 < REACHED || (l1 + l2) / vf * keep >= best.cost) return best;
        for (Beam b : beams) {
            if (BAGeom.segDist(px, py, wx, wy, b.cx, b.cy) < keepOut) return best;
            if (BAGeom.dist(gx, gy, b.cx, b.cy) > keepOut && BAGeom.segDist(wx, wy, gx, gy, b.cx, b.cy) < keepOut) return best;
        }
        float v0 = toward(vx, vy, wx - px, wy - py);
        float t1 = timeFor(l1, v0, vf, accel);
        float room = (best.cost / keep - t1 - l2 / vf) / WEIGHT;
        float e1 = leg(f, 0f, px, py, wx, wy, v0, vf, accel, 1, room);
        if (e1 > room) return best;
        // straight on at the point, at the speed the turn there leaves
        float on = vf * Math.max(0f, ((wx - px) * (gx - wx) + (wy - py) * (gy - wy)) / (l1 * l2));
        float t2 = timeFor(l2, on, vf, accel);
        float e2 = leg(f, t1, wx, wy, gx, gy, on, vf, accel, 1, (best.cost / keep - t1 - t2) / WEIGHT - e1);
        float c = (t1 + t2 + WEIGHT * (e1 + e2)) * keep;
        if (c < best.cost) best = new Plan(VIA, wx, wy, c, e1 + e2, 0f);
        return stop(f, VIA, wx, wy, t1, e1, gx, gy, vf, accel, keep, best);
    }

    /**
     * A wait at (wx, wy) from time t1 (e1: time in the beams until then), then straight to the goal from rest, when that
     * costs less than best. Waits every WAIT_STEP seconds, as long as no beam comes over the spot; the first one with a
     * clear flight after it is taken.
     */
    private static Plan stop(Field f, int mode, float wx, float wy, float t1, float e1, float gx, float gy,
                             float vf, float accel, float keep, Plan best) {
        float t2 = timeFor(BAGeom.dist(wx, wy, gx, gy), 0f, vf, accel);
        int checked = (int) Math.ceil(t1 / STEP_T);
        for (float w = WAIT_STEP; w <= MAX_WAIT; w += WAIT_STEP) {
            if ((t1 + w + t2 + WEIGHT * e1) * keep >= best.cost) break;
            boolean swept = false;
            for (int last = Math.min(STEPS, (int) ((t1 + w) / STEP_T)); checked <= last; checked++) {
                if (f.strength(checked, wx, wy) > 0f) { swept = true; break; }
            }
            if (swept) break;
            float e2 = leg(f, t1 + w, wx, wy, gx, gy, 0f, vf, accel, 1, (best.cost / keep - t1 - w - t2) / WEIGHT - e1);
            float c = (t1 + w + t2 + WEIGHT * (e1 + e2)) * keep;
            if (c < best.cost) best = new Plan(mode, wx, wy, c, e1 + e2, mode == WAIT ? w : 0f);
            if (e2 <= 0f) break;
        }
        return best;
    }

    /** The speed of (vx, vy) in the direction (dx, dy), 0 when it goes the other way. */
    static float toward(float vx, float vy, float dx, float dy) {
        float l = BAGeom.len(dx, dy);
        return l < 1f ? 0f : Math.max(0f, (vx * dx + vy * dy) / l);
    }

    /** A beam's strength at one distance from the star, by direction in degrees. */
    interface Strength { float at(float deg); }

    /**
     * The direction of a beam (0 to 180 degrees; the other arc is opposite) from its strength around the star: full
     * within a quarter of the arc from its middle, falling to a quarter at the arc's edge. The middle between the two
     * points where the strength is 0.625 of full. NaN when the strength does not have that shape.
     */
    static float angleFrom(Strength s, float half) {
        if (!(half > 1f) || half > 45f) return Float.NaN;
        float top = 0f, at = 0f;
        for (int i = 0; i < 18; i++) {
            float g = s.at(i * 10f);
            if (g > top) { top = g; at = i * 10f; }
        }
        if (!(top > 0f)) return Float.NaN;
        float want = top * 0.625f, span = half * 1.5f + 2f;
        float lo = edge(s, at - span, at, want), hi = edge(s, at + span, at, want);
        if (Float.isNaN(lo) || Float.isNaN(hi) || Math.abs((hi - lo) - half * 1.5f) > 3f) return Float.NaN;
        float mid = ((lo + hi) * 0.5f) % 180f;
        return mid < 0f ? mid + 180f : mid;
    }

    /** The direction between out (weaker than want) and in (stronger) where the strength is want, or NaN. */
    private static float edge(Strength s, float out, float in, float want) {
        if (s.at(out) >= want || s.at(in) < want) return Float.NaN;
        for (int i = 0; i < 12; i++) {
            float m = (out + in) * 0.5f;
            if (s.at(m) >= want) in = m; else out = m;
        }
        return (out + in) * 0.5f;
    }

    /** The turn between two readings of a beam's direction (0 to 180 each): -90 to 90 degrees. */
    static float turn(float from, float to) {
        float d = (to - from) % 180f;
        if (d < -90f) d += 180f;
        if (d >= 90f) d -= 180f;
        return d;
    }

    // ---- the game side ----

    private static final class Track {
        PulsarBeamTerrainPlugin plugin;
        float baseAngle, rate;
        long baseStamp;
        boolean based, rated, bad;
    }

    /** Shortest and longest time between the two readings a turn rate comes from, in days. */
    static final float RATE_MIN_DAYS = 0.05f, RATE_MAX_DAYS = 1f;
    /**
     * Readings further apart than this, in days, give no turn rate: two readings tell a turn of under 90 degrees only,
     * and a beam turns up to 20 degrees a day. The first reading gets that old when the beams were not looked at for a
     * while (the fleet stayed in the system without a trip).
     */
    static final float RATE_STALE_DAYS = 1.5f;

    /** Pure: the turn rate in degrees a day from two readings days apart, or NaN (too close, too far apart, or faster than a beam turns). */
    static float rateFrom(float from, float to, float days) {
        if (!(days >= RATE_MIN_DAYS) || days > RATE_STALE_DAYS) return Float.NaN;
        float perDay = turn(from, to) / days;
        return Math.abs(perDay) <= 85f ? perDay : Float.NaN;
    }

    /** Reads the beams of the star system the fleet is in: direction now, and the turn rate once two readings are apart enough. */
    static final class Tracker {
        private LocationAPI loc;
        private final List<Track> tracks = new ArrayList<Track>();

        Beam[] read(LocationAPI where) {
            if (where != loc) { loc = where; tracks.clear(); }
            List<Beam> found = new ArrayList<Beam>();
            CampaignClockAPI clock = Global.getSector().getClock();
            for (CampaignTerrainAPI t : BAObstacles.terrain(where)) {
              try {
                CampaignTerrainPlugin tp = t.getPlugin();
                if (!(tp instanceof PulsarBeamTerrainPlugin)) continue;
                final PulsarBeamTerrainPlugin p = (PulsarBeamTerrainPlugin) tp;
                Track tr = null;
                for (Track x : tracks) if (x.plugin == p) { tr = x; break; }
                if (tr == null) { tr = new Track(); tr.plugin = p; tracks.add(tr); }
                if (tr.bad) continue;
                CoronaParams cp = p.getParams();
                if (cp == null || cp.relatedEntity == null) { tr.bad = true; continue; }
                final Vector2f c = cp.relatedEntity.getLocation();
                float inner = cp.relatedEntity.getRadius();
                float reach = Math.min(cp.bandWidthInEngine, cp.middleRadius + cp.bandWidthInEngine * 0.5f);
                float half = PulsarBeamTerrainPlugin.PULSAR_ARC * 0.5f;
                if (Float.isNaN(reach) || Float.isInfinite(reach) || reach < inner + 200f) { tr.bad = true; continue; }
                final float at = inner + (cp.bandWidthInEngine - inner) * 0.5f;
                final Vector2f q = new Vector2f();
                float angle = angleFrom(new Strength() {
                    public float at(float deg) {
                        double a = Math.toRadians(deg);
                        q.set(c.x + (float) Math.cos(a) * at, c.y + (float) Math.sin(a) * at);
                        return p.getIntensityAtPoint(q);
                    }
                }, half);
                if (Float.isNaN(angle)) {
                    tr.bad = true;
                    BAScript.LOG.info("Auto-er Pilot: the pulsar beam in " + where.getName() + " can't be read; not steered around");
                    continue;
                }
                if (!tr.based) { tr.based = true; tr.baseAngle = angle; tr.baseStamp = clock.getTimestamp(); continue; }
                float days = clock.getElapsedDaysSince(tr.baseStamp);
                // a first reading too old to tell the turn from (the beams were not looked at for days): a new first reading
                if (days < 0f || days > RATE_STALE_DAYS) { tr.baseAngle = angle; tr.baseStamp = clock.getTimestamp(); }
                else if (days >= RATE_MIN_DAYS) {
                    float perDay = rateFrom(tr.baseAngle, angle, days);
                    if (!Float.isNaN(perDay)) { tr.rate = perDay; tr.rated = true; }
                    if (days >= RATE_MAX_DAYS) { tr.baseAngle = angle; tr.baseStamp = clock.getTimestamp(); }
                }
                if (!tr.rated) continue;
                if (found.size() < MAX_BEAMS) found.add(new Beam(c.x, c.y, inner, reach, angle, tr.rate * clock.convertToDays(1f), half));
              } catch (Throwable e) { BAObstacles.bad(t, e); }
            }
            return found.toArray(new Beam[found.size()]);
        }
    }

    /** Seconds between plans (the choice is kept in between), and between log lines about a change. */
    static final float EVERY = 0.6f, SAY_EVERY = 5f;
    /** A choice not looked at for this long (in days; 1 second) is dropped. */
    static final float STALE_DAYS = 0.1f;

    /** One fleet's steering around beams. */
    static final class Steer {
        private final Tracker tracker = new Tracker();
        private SectorEntityToken forStep;
        private Plan last;
        private float planIn, holdX, holdY, goalX, goalY, since, saidAgo;
        private int said;
        private long calledAt;

        /** The step changed or the steering stopped: the next call plans anew. */
        void reset() { forStep = null; last = null; planIn = 0f; since = KEEP_FOR; said = GO; saidAgo = SAY_EVERY; }

        /** GO, WAIT or VIA: what the last plan chose. */
        int mode() { return last == null ? GO : last.mode; }

        /**
         * Where to steer in place of the goal (gx, gy): {x, y, mode} for a wait (the spot to stay at) or a way by a
         * point, or null to fly on. elapsed: seconds since the last call. canWait: staying where the fleet is is allowed.
         */
        float[] aim(CampaignFleetAPI fleet, LocationAPI loc, SectorEntityToken step, String name, float gx, float gy,
                    boolean canWait, float elapsed) {
            Vector2f p = fleet.getLocation(), v = fleet.getVelocity();
            // another target, or the steering was off for a while (the player flew): the choice from before is dropped
            CampaignClockAPI clock = Global.getSector().getClock();
            if (step != forStep || clock.getElapsedDaysSince(calledAt) > STALE_DAYS) { reset(); forStep = step; }
            calledAt = clock.getTimestamp();
            planIn -= elapsed;
            since += elapsed;
            saidAgo += elapsed;
            boolean reached = last != null && last.mode == VIA
                    && BAGeom.dist(p.x, p.y, last.x, last.y) <= REACHED + fleet.getRadius();
            if (planIn <= 0f || reached || BAGeom.dist(gx, gy, goalX, goalY) > 500f) {
                planIn = EVERY;
                goalX = gx;
                goalY = gy;
                Beam[] beams = tracker.read(loc);
                Plan next = null;
                if (beams.length > 0) {
                    float pad = BASettings.hazardMargin + fleet.getRadius();
                    float keepOut = 0f;
                    for (Beam b : beams) keepOut = Math.max(keepOut, b.inner + pad + 400f);
                    canWait = canWait && BAEscape.windHolding(fleet) == null;
                    next = plan(beams, p.x, p.y, v.x, v.y, gx, gy, Math.max(10f, fleet.getTravelSpeed()),
                            Math.max(1f, fleet.getAcceleration()), pad, keepOut, canWait, reached ? null : last,
                            since < KEEP_FOR ? KEEP_NEW : KEEP);
                }
                int was = mode(), now = next == null ? GO : next.mode;
                if (now == WAIT && was != WAIT) { holdX = p.x; holdY = p.y; }
                if (now != was || (now == VIA && (next.x != last.x || next.y != last.y))) since = 0f;
                last = next;
                // one log line for a change, at most every SAY_EVERY seconds
                if (now != said && saidAgo >= SAY_EVERY) {
                    said = now;
                    saidAgo = 0f;
                    if (now == WAIT) BAScript.LOG.info("Auto-er Pilot: waiting for the pulsar beam to pass on the way to " + name);
                    else if (now == VIA) BAScript.LOG.info("Auto-er Pilot: going around the pulsar beam on the way to " + name);
                    else BAScript.LOG.info("Auto-er Pilot: flying on to " + name + (next != null && next.exposure > 0f
                            ? " through the pulsar beam" : "; the pulsar beam is out of the way"));
                }
            }
            if (last == null || last.mode == GO) return null;
            if (last.mode == WAIT) return new float[] {holdX, holdY, WAIT};
            return new float[] {last.x, last.y, VIA};
        }
    }
}

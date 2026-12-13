package data.scripts.betterautopilot;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainAPI;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI.JumpDestination;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.impl.items.WormholeScannerPlugin;
import com.fs.starfarer.api.campaign.listeners.ListenerUtil;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.impl.campaign.GateEntityPlugin;
import com.fs.starfarer.api.impl.campaign.JumpPointInteractionDialogPluginImpl;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.rulecmd.missions.GateCMD;
import com.fs.starfarer.api.impl.campaign.terrain.PulsarBeamTerrainPlugin;
import com.fs.starfarer.api.util.Misc;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

import java.lang.invoke.MethodHandle;
import java.lang.ref.WeakReference;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Routes laid-in courses through gates when the way through two gates of one network is shorter: course to the entry
 * gate, the transit (the network's own, same costs), then the course to the target again. Networks: the game's gates
 * (once the game offers "Travel through the Gate": $gatesActive and $playerCanUseGates) and AoTD's Bifrost gates (with
 * a Bifrost Control Center), and wormhole termini (with the Wormhole Scanner; each terminus leads to the others of its
 * kind, the transit costs the game's wormhole fuel). The game's network also exits at gate beacons (non-gate places in its list of gate
 * destinations, such as a Random Assortment of Things settlement with a Gate Beacon). Each new course target is planned
 * once. A course laid in again for the same target while its route is under way flies direct. A route under way is kept
 * in the player fleet's memory, so it continues after a save load.
 */
public final class BAGates {
    private BAGates() { }

    static final Logger LOG = Global.getLogger(BAGates.class);
    /** Autopilot With Gates' toggle: while it is on, that mod routes through gates and this one does not. */
    static final String AWG_ABILITY = "AutoPilotWithGates";
    /** Distance counted for each jump through a jump point and for the gate transit (each takes a few seconds). */
    static final float JUMP_COST = 1000f, GATE_COST = 1000f;
    /** A gate route must be at least this many units shorter (one light year). */
    static final float MIN_GAIN = 2000f;
    /** Seconds to wait for the transit before the course to the target is laid in again. */
    static final float TRANSIT_WAIT = 30f;
    /** Seconds at the entry gate, on the course and not flying by hand, without its dialog before it is opened here. */
    static final float ARRIVAL_WAIT = 5f;
    /** The fleet counts as through the gate within this distance of the exit gate. */
    static final float ARRIVAL_RANGE = 3000f;

    /** AoTD Vaults of Knowledge: Bifrost gates (custom entity type, tag), the control center industry, gate memory keys. */
    static final String BIFROST_MOD = "aotd_vok", BIFROST_TYPE = "bifrost_gate", BIFROST_TAG = "bifrost",
            BIFROST_CENTER = "aotd_bfc_ind", BF_USED = "$used", BF_COOLDOWN = "$cooldown", BF_SUPPLIED = "$supplied";
    /** Days both Bifrost gates cool down after a transit (BiFrostCMD). */
    static final float BIFROST_COOLDOWN = 30f;

    /** The route under way, in the player fleet's memory. */
    static final String K_GOAL = "$ba_gateGoal", K_ENTRY = "$ba_gateEntry", K_EXIT = "$ba_gateExit", K_BIFROST = "$ba_gateBifrost",
            K_WORMHOLE = "$ba_gateWormhole";

    static final int NONE = 0, TO_ENTRY = 1, TRANSIT = 2;
    static int stage = NONE;
    /**
     * The last course target planned for (planned once per new target), and the target, entry and exit of the route
     * under way. Held weakly: a static strong reference would keep an old save's sector in memory after quitting to the
     * menu or while another save loads. The route's places are also in the player fleet's memory, which holds them.
     */
    private static WeakReference<SectorEntityToken> plannedRef = none(), goalRef = none(), entryRef = none(), exitRef = none();
    private static WeakReference<SectorEntityToken> none() { return new WeakReference<SectorEntityToken>(null); }
    static SectorEntityToken planned() { return plannedRef.get(); }
    static SectorEntityToken goal() { return goalRef.get(); }
    static SectorEntityToken entry() { return entryRef.get(); }
    static SectorEntityToken exit() { return exitRef.get(); }
    static void setPlanned(SectorEntityToken e) { plannedRef = new WeakReference<SectorEntityToken>(e); }
    static void setGoal(SectorEntityToken e) { goalRef = new WeakReference<SectorEntityToken>(e); }
    static void setEntry(SectorEntityToken e) { entryRef = new WeakReference<SectorEntityToken>(e); }
    static void setExit(SectorEntityToken e) { exitRef = new WeakReference<SectorEntityToken>(e); }
    /** The route uses Bifrost gates, or wormhole termini (never both). */
    static boolean bifrost, wormhole;
    static float waited;
    /** Game clock when the wait for a wormhole exit in a pulsar beam began (0: none). Capped at BAJumpWait.MAX_DAYS. */
    static long beamSince;
    /** The wormhole exit beam check, looked up at most once per BEAM_NS while the fleet waits at the terminus. */
    private static long beamCheckedNs;
    private static boolean beamLast;
    static final long BEAM_NS = 250000000L;

    private static boolean exitInBeam(CampaignFleetAPI fleet) {
        long now = System.nanoTime();
        if (now - beamCheckedNs > BEAM_NS) {
            beamCheckedNs = now;
            beamLast = BAJumpWait.inBeam(exit(), fleet.getRadius());
        }
        return beamLast;
    }
    /** Seconds before a new course is planned, after one was laid in during a transit (the jump has a delay). */
    static float holdPlan;
    static final float PLAN_HOLD = 5f;
    /** Lay in the course to goal once no dialog is open (the gate dialog was shown instead of the transit). */
    static boolean restoreGoal;
    /** Seconds to the next blocked() check on the way to the entry gate. */
    private static float approachCheck;
    /** The route was taken up from the save this frame (load); its first advance lays in a missing course. */
    static boolean fromSave;
    private static boolean awgNoted;

    static void reset() {
        stage = NONE;
        setPlanned(null); setGoal(null); setEntry(null); setExit(null);
        bifrost = false;
        wormhole = false;
        waited = 0f;
        beamSince = 0L;
        holdPlan = 0f;
        restoreGoal = false;
        fromSave = false;
        awgNoted = false;
    }

    /** On game load: clears the state, then takes up a route saved under way. */
    static void load() {
        reset();
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return;
        MemoryAPI m = fleet.getMemoryWithoutUpdate();
        Object g = m.get(K_GOAL), a = m.get(K_ENTRY), b = m.get(K_EXIT);
        if (g instanceof SectorEntityToken && a instanceof SectorEntityToken && b instanceof SectorEntityToken) {
            setGoal((SectorEntityToken) g);
            setEntry((SectorEntityToken) a);
            setExit((SectorEntityToken) b);
            bifrost = Boolean.TRUE.equals(m.get(K_BIFROST));
            wormhole = Boolean.TRUE.equals(m.get(K_WORMHOLE));
            stage = TO_ENTRY;
            fromSave = true;
            setPlanned(entry());
            LOG.info("Auto-er Pilot: gate route to " + BAScript.name(goal()) + " taken up from the save: " + where(entry()) + " to " + where(exit()));
        } else {
            unsetMemory(m);
        }
    }

    /** Every unpaused frame, also with the mod or gate routing off (a route under way still gets its course back). */
    static void advance(CampaignFleetAPI fleet, CampaignUIAPI ui, float amount) {
        if (holdPlan > 0f) holdPlan -= amount;
        boolean saved = fromSave;
        fromSave = false;
        if (stage != NONE && (gone(goal()) || gone(entry()) || gone(exit()))) {
            boolean goalLeft = !gone(goal());
            LOG.info("Auto-er Pilot: gate route dropped: " + (goalLeft ? "a gate is gone; course laid in for " + BAScript.name(goal()) : "its target is gone"));
            // the course still leads to the entry gate: cleared; with the target still there, its course is laid in
            if (entry() != null && ui.getUltimateCourseTarget() == entry()) ui.clearLaidInCourse();
            restoreGoal = false;
            if (goalLeft) { finish(); return; }
            clear();
        }
        if (restoreGoal) {
            if (ui.isShowingDialog()) return;
            restoreGoal = false;
            SectorEntityToken g = goal();
            clear();
            layIn(g);
        }
        SectorEntityToken course = ui.getUltimateCourseTarget();
        if (stage == TRANSIT) {
            waited += amount;
            if (throughGate(fleet)) {
                LOG.info("Auto-er Pilot: through the gate to " + where(exit()) + "; course laid in for " + BAScript.name(goal()));
                finish();
            } else if (course != null) {
                LOG.info("Auto-er Pilot: gate route to " + BAScript.name(goal()) + " ended: new course");
                setPlanned(course == goal() ? goal() : null);   // the same target again: direct
                holdPlan = PLAN_HOLD;                      // planned from where the fleet comes out
                clear();
            } else if (waited > TRANSIT_WAIT) {
                LOG.info("Auto-er Pilot: gate transit did not happen; course laid in for " + BAScript.name(goal()));
                finish();
            }
            return;
        }
        boolean on = BASettings.enabled && BASettings.gates;
        if (stage == TO_ENTRY) {
            if ((course == null && saved) || ((course == null || course == entry()) && throughGate(fleet))) {
                // saved during the transit (the fleet is at the exit gate), saved with no course while the route waited
                // for its course back, or through the gate by the game's own dialog (GateCMD keeps the course to the
                // entry gate): the course to the target is laid in
                LOG.info("Auto-er Pilot: " + (saved ? "route taken up from the save without a course" : "at " + where(exit()))
                        + "; course laid in for " + BAScript.name(goal()));
                finish();
                return;
            }
            if (!on) {
                LOG.info("Auto-er Pilot: gate route to " + BAScript.name(goal()) + " ended: gate routing off; course laid in for it");
                finish();
                return;
            }
            if (course == entry()) {
                if (wormhole ? wormholeLink(entry(), exit()) == null || !wormholeUsable(entry())
                        : !usable(entry(), bifrost) || !exitUsable(exit(), bifrost)) {
                    LOG.info("Auto-er Pilot: gate route to " + BAScript.name(goal()) + " ended: a gate can not be used now; course laid in for it");
                    finish();
                    return;
                }
                // on the way, once a second: a transit that can not happen (fuel, network, settings) ends the route now
                approachCheck -= amount;
                if (approachCheck <= 0f) {
                    approachCheck = 1f;
                    String no = mission(entry()) ? "the gate is part of a mission" : blocked(false);
                    if (no != null) {
                        LOG.info("Auto-er Pilot: gate route to " + BAScript.name(goal()) + " ended on the way: " + no + "; course laid in for it");
                        finish();
                        return;
                    }
                }
                // the gate's dialog opens on arrival (pickDialog). At the gate on the course, not flying by hand, and still
                // no dialog after ARRIVAL_WAIT: open it here. At the gate with no interaction target after ARRIVAL_WAIT: a
                // dialog at the gate closed without the transit (another dialog, or the player left it), so the route ends
                // and the course to the target is laid in.
                if (!near(fleet, entry()) || ui.isFollowingDirectCommand()) { waited = 0f; beamSince = 0L; return; }
                SectorEntityToken it = fleet.getInteractionTarget();
                if (it != entry() && it != null) { waited = 0f; return; }
                // a wormhole exit in a pulsar beam: wait like at a jump point (BAJumpWait); the arrival dialog still works
                if (wormhole && BASettings.jumpPulsarWait && exit() != null && exitInBeam(fleet)) {
                    if (beamSince == 0L) beamSince = Global.getSector().getClock().getTimestamp();
                    if (Global.getSector().getClock().getElapsedDaysSince(beamSince) <= BAJumpWait.MAX_DAYS) {
                        waited = 0f;
                        return;
                    }
                } else beamSince = 0L;   // the beam has passed: a later wait starts its own 10 days
                waited += amount;
                if (waited < ARRIVAL_WAIT || ui.isShowingDialog()) return;
                waited = 0f;
                if (it == null) {
                    LOG.info("Auto-er Pilot: no transit at " + where(entry()) + ": the gate's dialog closed; course laid in for " + BAScript.name(goal()));
                    finish();
                    return;
                }
                String why = blocked();
                if (why != null) {
                    LOG.info("Auto-er Pilot: no transit at " + where(entry()) + ": " + why + "; course laid in for " + BAScript.name(goal()));
                    finish();
                    return;
                }
                ui.showInteractionDialog(new BAGateDialog(), entry());
                return;
            }
            // the player laid in another course or cleared it
            LOG.info("Auto-er Pilot: gate route to " + BAScript.name(goal()) + " ended: course changed");
            setPlanned(course == goal() ? goal() : null);   // the same target again: direct this time
            clear();
        }
        if (course == null) { setPlanned(null); return; }
        if (course == planned()) return;
        if (!on) { setPlanned(course); return; }
        if (holdPlan > 0f) return;
        if (fleet.isInHyperspaceTransition()) return;   // plan once the jump is over, from where the fleet comes out
        setPlanned(course);
        plan(fleet, ui, course);
    }

    /** After an error: the route is dropped, the course to its target laid in again, the current target not planned again. */
    static void error(CampaignUIAPI ui) {
        SectorEntityToken g = goal();
        stage = NONE;
        restoreGoal = false;
        try { clear(); } catch (Throwable t) { setGoal(null); setEntry(null); setExit(null); }
        setPlanned(ui.getUltimateCourseTarget());
        if (g != null) {
            try { layIn(g); } catch (Throwable t) { }
        }
    }

    /** A candidate route: entry and exit gate, their spots, the distance through them, the network. */
    static final class Route {
        SectorEntityToken in, out;
        Place pin, pout;
        float via;
        boolean bf, wh;
    }

    /** Plans the gate route for a new course target and lays in the course to the entry gate when it is shorter. */
    static void plan(CampaignFleetAPI fleet, CampaignUIAPI ui, SectorEntityToken target) {
        if (target.getContainingLocation() == null || fleet.getContainingLocation() == null) return;
        AbilityPlugin awg = fleet.getAbility(AWG_ABILITY);
        if (awg != null && awg.isActive()) {
            if (!awgNoted) { awgNoted = true; LOG.info("Auto-er Pilot: Autopilot With Gates is on; gate routing left to it"); }
            return;
        }
        Place f = Place.of(fleet), t = Place.of(target);
        // the shortest route of each network, shortest first; the first one worth it with enough fuel is taken
        List<Route> cands = new ArrayList<Route>();
        Route rg = best(f, t, gameGates(), false), rb = best(f, t, bifrostGates(), true), rw = bestWormhole(f, t);
        if (rg != null) cands.add(rg);
        if (rb != null) cands.add(rb);
        if (rw != null) cands.add(rw);
        if (cands.isEmpty()) return;
        Collections.sort(cands, new Comparator<Route>() {
            @Override public int compare(Route a, Route b) { return Float.compare(a.via, b.via); }
        });
        float direct = leg(f, t);
        Route r = null;
        float shortNeed = -1f;
        for (Route c : cands) {
            if (!BAGeom.gateWorth(direct, c.via, BASettings.gateSaving / 100f, MIN_GAIN)) continue;
            float need = fuelNeed(fleet, f, t, c);
            if (need > fleet.getCargo().getFuel()) { if (shortNeed < 0f) shortNeed = need; continue; }
            r = c;
            break;
        }
        if (r == null) {
            if (shortNeed >= 0f) LOG.info("Auto-er Pilot: no gate route to " + BAScript.name(target) + ": needs about " + Math.round(shortNeed) + " fuel");
            else if (BASettings.debug) LOG.info("Auto-er Pilot: no gate route to " + BAScript.name(target) + ": " + Math.round(cands.get(0).via)
                    + " units through " + where(cands.get(0).in) + " and " + where(cands.get(0).out) + ", " + Math.round(direct) + " direct");
            return;
        }
        setGoal(target);
        setEntry(r.in);
        setExit(r.out);
        bifrost = r.bf;
        wormhole = r.wh;
        stage = TO_ENTRY;
        waited = 0f;
        setPlanned(entry());
        Global.getSector().layInCourseFor(entry());
        SectorEntityToken next = null;
        try { next = ui.getNextStepForCourse(entry()); } catch (Throwable e) { next = entry(); }
        if (next == null) {
            LOG.info("Auto-er Pilot: no gate route to " + BAScript.name(target) + ": the game finds no course to " + where(entry()));
            SectorEntityToken g = goal();
            clear();
            layIn(g);
            return;
        }
        MemoryAPI m = fleet.getMemoryWithoutUpdate();
        m.set(K_GOAL, goal());
        m.set(K_ENTRY, entry());
        m.set(K_EXIT, exit());
        m.set(K_BIFROST, bifrost);
        m.set(K_WORMHOLE, wormhole);
        LOG.info("Auto-er Pilot: " + net() + " route to " + BAScript.name(target) + ": " + where(entry())
                + " to " + where(exit()) + (beacon(exit()) ? " (gate beacon)" : "") + ", " + Math.round(r.via) + " units, direct "
                + (direct == Float.MAX_VALUE ? "no way" : Math.round(direct) + " units"));
    }

    /**
     * Fuel for route r: hyperspace on the legs to the entry and from the exit, a jump out of a system on each of those
     * legs that leaves one (BAJump.fuelCost), and the transit (gate: GateCMD's cost; wormhole: the game's; Bifrost: none).
     */
    static float fuelNeed(CampaignFleetAPI fleet, Place f, Place t, Route r) {
        float perLY = fleet.getLogistics().getFuelCostPerLightYear();
        float need = perLY * (hyperLY(f, r.pin) + hyperLY(r.pout, t));
        if (f.loc != null && f.loc != r.pin.loc && !f.loc.isHyperspace()) need += BAJump.fuelCost();
        if (r.pout.loc != null && r.pout.loc != t.loc && !r.pout.loc.isHyperspace()) need += BAJump.fuelCost();
        if (r.wh) need += wormholeFuel();
        else if (!r.bf) need += (float) Math.ceil(Misc.getDistanceLY(r.in, r.out) * perLY * Misc.GATE_FUEL_COST_MULT);
        return need;
    }

    /** A mission marks e as important ($missionImportant): its own dialog has the mission's options, so no transit from it. */
    static boolean mission(SectorEntityToken e) {
        return e != null && e.getMemoryWithoutUpdate().getBoolean(MemFlags.ENTITY_MISSION_IMPORTANT);
    }

    /** A route entity that no longer exists: null, expired or in no location. */
    static boolean gone(SectorEntityToken e) {
        return e == null || e.isExpired() || e.getContainingLocation() == null;
    }

    /**
     * The shortest way from f to t through two gates of one network, or null. A gate beacon is an exit only, and so is a
     * Bifrost gate that can not start a transit now (cooling down or not supplied).
     */
    static Route best(Place f, Place t, List<SectorEntityToken> gates, boolean bf) {
        int n = gates.size();
        if (n < 2) return null;
        float[] to = new float[n], from = new float[n];
        Place[] g = new Place[n];
        for (int i = 0; i < n; i++) {
            g[i] = Place.of(gates.get(i));
            // a gate with its own dialog from a mod (Gladiator Society's pit gates) is an exit only: the game's gate list
            // offers it, but its own dialog has to run when the fleet leaves through it
            boolean exitOnly = (bf ? !usable(gates.get(i), true) : beacon(gates.get(i)) || gates.get(i).hasTag(Tags.HAS_INTERACTION_DIALOG))
                    || mission(gates.get(i));
            to[i] = exitOnly ? Float.MAX_VALUE : leg(f, g[i]);
            from[i] = leg(g[i], t);
        }
        int[] p = BAGeom.bestPair(to, from);
        if (p == null) return null;
        Route r = new Route();
        r.in = gates.get(p[0]);
        r.out = gates.get(p[1]);
        r.pin = g[p[0]];
        r.pout = g[p[1]];
        r.via = to[p[0]] + GATE_COST + from[p[1]];
        r.bf = bf;
        return r;
    }

    /** The dialog for the entry gate on arrival: the transit, or null (the gate's own dialog) when it can not go now. */
    static InteractionDialogPlugin pickDialog(SectorEntityToken target) {
        if (stage != TO_ENTRY || target == null || target != entry()) return null;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null || !near(fleet, entry())) return null;
        // a gate a mission marks (the Magec gate in At the Gates): the game's dialog, for the mission's options
        if (mission(entry())) return null;
        String why = blocked();
        if (why != null) {
            // no transit now: no gate dialog either, the fleet flies to the target the normal way
            LOG.info("Auto-er Pilot: no transit at " + where(entry()) + ": " + why + "; course laid in for " + BAScript.name(goal()));
            stage = NONE;
            restoreGoal = true;
            return new BAGateDialog(true);
        }
        return new BAGateDialog();
    }

    /** Why the transit can not go now, or null. */
    static String blocked() { return blocked(true); }

    /** As blocked(), with the hostile fleet check at the exit only when danger is true (on the way it may still change). */
    static String blocked(boolean danger) {
        if (!BASettings.enabled || !BASettings.gates) return "gate routing off";
        if (wormhole) {
            if (!wormholesOpen()) return "wormholes not usable (no Wormhole Scanner, or the setting is off)";
            if (!wormholeUsable(entry())) return "the entry terminus is unstable";
            if (wormholeLink(entry(), exit()) == null) return "the termini are no longer linked";
            float fuel = wormholeFuel();
            if (fuel > Global.getSector().getPlayerFleet().getCargo().getFuel()) return "not enough fuel (" + Math.round(fuel) + ")";
            if (BAJump.transponderQuestion(exit())) return "the transponder is off";
        } else if (bifrost) {
            if (!bifrostOpen()) return "Bifrost network not usable (no Bifrost Control Center, or the setting is off)";
            if (!usable(entry(), true)) return "the entry Bifrost gate is cooling down or not supplied";
            if (!bifrostExit(exit())) return "the exit Bifrost gate was used";
            Set<SectorEntityToken> act = bifrostActive();
            if (act != null && (!act.contains(entry()) || !act.contains(exit()))) return "a Bifrost gate's section is not active";
        } else {
            if (!gameGatesOpen()) return "gates not usable";
            if (!usable(entry(), false) || !exitUsable(exit(), false)) return "a gate is not active";
            int cost = GateCMD.computeFuelCost(exit());
            if (cost > Global.getSector().getPlayerFleet().getCargo().getFuel()) return "not enough fuel (" + cost + ")";
        }
        if (skipPulsar(entry()) || skipPulsar(exit())) return "a gate is in a pulsar system";
        if (danger && BAJump.danger(exit())) return "hostile fleets near " + where(exit());
        return null;
    }

    /** The network's transit: GateCMD's or BiFrostCMD's pickedEntity, in the same order. */
    static void transit(InteractionDialogAPI dialog) {
        String why = blocked();
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (why != null) {
            LOG.info("Auto-er Pilot: no transit at " + where(entry()) + ": " + why + "; course for " + BAScript.name(goal()) + " laid in");
            dialog.dismiss();
            Global.getSector().setPaused(false);
            stage = NONE;
            restoreGoal = true;
            return;
        }
        SectorEntityToken from = entry(), to = exit();
        if (wormhole) {
            // the game's jump dialog order for a wormhole destination (JumpPointInteractionDialogPluginImpl)
            JumpDestination dest = wormholeLink(from, to);
            float fuel = wormholeFuel();
            CampaignUIAPI wui = Global.getSector().getCampaignUI();
            if (wui.getUltimateCourseTarget() == from) wui.clearLaidInCourse();
            dialog.dismiss();
            Global.getSector().setPaused(false);
            // 0.98.5a-RC9 and later: the dialog's jump order also applies jump pay (only out of a populated system into hyperspace)
            jumpPay(fleet.getContainingLocation(), dest.getDestination() == null ? null : dest.getDestination().getContainingLocation());
            Global.getSector().doHyperspaceTransition(fleet, from, dest);
            fleet.getCargo().removeFuel(fuel);
            stage = TRANSIT;
            waited = 0f;
            LOG.info("Auto-er Pilot: wormhole transit " + where(from) + " to " + where(to) + ", " + Math.round(fuel) + " fuel");
            return;
        }
        String cost;
        if (bifrost) {
            dialog.dismiss();
            from.getMemoryWithoutUpdate().set(BF_USED, true);
            to.getMemoryWithoutUpdate().set(BF_USED, true);
            from.getMemoryWithoutUpdate().set(BF_COOLDOWN, BIFROST_COOLDOWN);
            to.getMemoryWithoutUpdate().set(BF_COOLDOWN, BIFROST_COOLDOWN);
            cost = "no fuel";
        } else {
            int fuel = GateCMD.computeFuelCost(to);
            fleet.getCargo().removeFuel(fuel);
            dialog.dismiss();
            cost = fuel + " fuel";
        }
        Global.getSector().setPaused(false);
        CampaignUIAPI ui = Global.getSector().getCampaignUI();
        if (ui.getUltimateCourseTarget() == from) ui.clearLaidInCourse();
        Global.getSector().doHyperspaceTransition(fleet, from, new JumpDestination(to, null), 2f);
        float distLY = Misc.getDistanceLY(to, from);
        showBeingUsed(to, distLY);
        showBeingUsed(from, distLY);
        ListenerUtil.reportFleetTransitingGate(fleet, from, to);
        stage = TRANSIT;
        waited = 0f;
        LOG.info("Auto-er Pilot: " + net() + " transit " + where(from) + " to " + where(to) + ", " + cost);
    }

    private static MethodHandle jumpPayHandle;
    private static boolean jumpPayRead;

    /**
     * The game's jump pay method (JumpPointInteractionDialogPluginImpl.computeAndApplyJumpPay), found by name: game
     * versions before 0.98.5a-RC9 do not have it. Null there.
     */
    static MethodHandle jumpPayHandle() {
        if (!jumpPayRead) {
            jumpPayRead = true;
            try {
                jumpPayHandle = MethodHandles.publicLookup().findStatic(JumpPointInteractionDialogPluginImpl.class,
                        "computeAndApplyJumpPay", MethodType.methodType(void.class, LocationAPI.class, LocationAPI.class));
            } catch (Throwable t) { jumpPayHandle = null; }
        }
        return jumpPayHandle;
    }

    /** Applies the game's jump pay for a jump from one location to another. Skipped on game versions without it. */
    static void jumpPay(LocationAPI from, LocationAPI to) {
        MethodHandle h = jumpPayHandle();
        if (h == null) return;
        try { h.invoke(from, to); }
        catch (Throwable t) { LOG.warn("Auto-er Pilot: jump pay failed", t); }
    }

    /** The gate's "in use" effect: GateEntityPlugin directly, Bifrost's plugin through a method handle (visual only). */
    static void showBeingUsed(SectorEntityToken gate, float distLY) {
        Object p = gate.getCustomPlugin();
        if (p instanceof GateEntityPlugin) { ((GateEntityPlugin) p).showBeingUsed(distLY); return; }
        if (p == null || beacon(gate)) return;
        try {
            MethodHandle h = MethodHandles.publicLookup().findVirtual(p.getClass(), "showBeingUsed",
                    MethodType.methodType(void.class, float.class));
            h.invoke(p, distLY);
        } catch (Throwable t) { }
    }

    /** The transit failed with an error: the course to the target is laid in again. */
    static void failed() {
        if (goal() == null) return;
        stage = NONE;
        restoreGoal = true;
    }

    /** The fleet came out of the transit next to the exit gate. */
    private static boolean throughGate(CampaignFleetAPI fleet) {
        return exit() != null && fleet.getContainingLocation() == exit().getContainingLocation() && !fleet.isInHyperspaceTransition()
                && Misc.getDistance(fleet, exit()) < ARRIVAL_RANGE;
    }

    /** Ends the route and lays in the course to its target. */
    private static void finish() {
        SectorEntityToken g = goal();
        clear();
        layIn(g);
    }

    private static void layIn(SectorEntityToken target) {
        if (target == null || target.isExpired()) return;
        setPlanned(target);
        Global.getSector().layInCourseFor(target);
    }

    private static void clear() {
        stage = NONE;
        setGoal(null); setEntry(null); setExit(null);
        bifrost = false;
        wormhole = false;
        waited = 0f;
        beamSince = 0L;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet != null) unsetMemory(fleet.getMemoryWithoutUpdate());
    }

    private static void unsetMemory(MemoryAPI m) {
        m.unset(K_GOAL);
        m.unset(K_ENTRY);
        m.unset(K_EXIT);
        m.unset(K_BIFROST);
        m.unset(K_WORMHOLE);
    }

    /** The route's network for the log. */
    static String net() { return wormhole ? "wormhole" : bifrost ? "Bifrost" : "gate"; }

    /** The setting allows wormholes and the player can use them (Wormhole Scanner, or the game's flag). */
    static boolean wormholesOpen() {
        return BASettings.wormholes && WormholeScannerPlugin.canPlayerUseWormholes();
    }

    /** A wormhole terminus that can take a transit now: a wormhole jump point in a location, not unstable. */
    static boolean wormholeUsable(SectorEntityToken e) {
        if (!(e instanceof JumpPointAPI) || e.isExpired() || e.getContainingLocation() == null) return false;
        JumpPointAPI jp = (JumpPointAPI) e;
        return jp.isWormhole() && !jp.getMemoryWithoutUpdate().getBoolean(JumpPointInteractionDialogPluginImpl.UNSTABLE_KEY);
    }

    /** The entry terminus's destination that leads to the exit terminus, or null. */
    static JumpDestination wormholeLink(SectorEntityToken entry, SectorEntityToken exit) {
        if (!(entry instanceof JumpPointAPI) || exit == null) return null;
        for (JumpDestination d : ((JumpPointAPI) entry).getDestinations()) {
            if (d != null && d.getDestination() == exit) return d;
        }
        return null;
    }

    /** The game's wormhole fuel: the jump cost (fuel per light year, rounded, at least 1) times WORMHOLE_FUEL_USE_MULT. */
    static float wormholeFuel() {
        return BAJump.fuelCost() * JumpPointInteractionDialogPluginImpl.WORMHOLE_FUEL_USE_MULT;
    }

    /**
     * The shortest way from f to t through two linked wormhole termini, or null. Entries: usable termini; exits: their
     * destinations. Termini in pulsar systems are skipped with that setting on.
     */
    static Route bestWormhole(Place f, Place t) {
        if (!wormholesOpen()) return null;
        Route best = null;
        for (LocationAPI loc : Global.getSector().getAllLocations()) {
            if (loc == null || loc.isHyperspace()) continue;
            for (SectorEntityToken e : loc.getJumpPoints()) {
                if (!wormholeUsable(e) || skipPulsar(e)) continue;
                Place pin = Place.of(e);
                float to = leg(f, pin);
                if (to == Float.MAX_VALUE) continue;
                for (JumpDestination d : ((JumpPointAPI) e).getDestinations()) {
                    SectorEntityToken x = d == null ? null : d.getDestination();
                    if (x == null || x == e || x.isExpired() || x.getContainingLocation() == null || skipPulsar(x)) continue;
                    // the game's dialog would ask about the transponder there: no route (blocked() would end it on the way)
                    if (BAJump.transponderQuestion(x)) continue;
                    Place pout = Place.of(x);
                    float from = leg(pout, t);
                    if (from == Float.MAX_VALUE) continue;
                    float via = to + GATE_COST + from;
                    if (best != null && via >= best.via) continue;
                    best = new Route();
                    best.in = e; best.out = x; best.pin = pin; best.pout = pout; best.via = via; best.wh = true;
                }
            }
        }
        return best;
    }

    /**
     * The game offers "Travel through the Gate": the Janus Device works ($gatesActive) and the player may use gates (the
     * game's own test: the flag, or the Janus Device in cargo).
     */
    static boolean gameGatesOpen() {
        MemoryAPI g = Global.getSector().getMemoryWithoutUpdate();
        return g.getBoolean(GateEntityPlugin.GATES_ACTIVE) && Global.getSector().getPlayerFleet() != null
                && GateEntityPlugin.canUseGates();
    }

    /** AoTD Vaults of Knowledge is on, the setting allows it and a player colony has a Bifrost Control Center. */
    static boolean bifrostOpen() {
        if (!BASettings.bifrost || !Global.getSettings().getModManager().isModEnabled(BIFROST_MOD)) return false;
        for (MarketAPI m : Misc.getPlayerMarkets(true)) {
            if (m.hasIndustry(BIFROST_CENTER)) return true;
        }
        return false;
    }

    /** Scanned, active gates of the game and gate beacons, once the game lets the player use gates. */
    /**
     * With the setting on, gates (game gates, gate beacons, Bifrost gates) in a star system with a pulsar beam are not used
     * for gate routes: the fleet can come out in the middle of the beam.
     */
    static boolean skipPulsar(SectorEntityToken g) {
        if (!BASettings.gatesNoPulsar || g == null) return false;
        LocationAPI loc = g.getContainingLocation();
        if (loc == null || loc.isHyperspace()) return false;
        for (CampaignTerrainAPI t : loc.getTerrainCopy()) {
            if (t.getPlugin() instanceof PulsarBeamTerrainPlugin) return true;
        }
        return false;
    }

    static List<SectorEntityToken> gameGates() {
        if (!gameGatesOpen()) return Collections.emptyList();
        List<SectorEntityToken> out = new ArrayList<SectorEntityToken>();
        for (SectorEntityToken g : GateEntityPlugin.getGateData().scanned) {
            if ((usable(g, false) || beacon(g)) && !skipPulsar(g)) out.add(g);
        }
        return out;
    }

    /**
     * A gate beacon: a place in the game's list of gate destinations that is not a gate. Random Assortment of Things adds
     * a Frontiers settlement with a Gate Beacon to the list. The game's gate dialog offers it as a destination, so it is
     * an exit of the game's network, never an entry.
     */
    static boolean beacon(SectorEntityToken e) {
        if (e == null || e.isExpired() || e.getContainingLocation() == null) return false;
        if (e.getCustomPlugin() instanceof GateEntityPlugin) return false;
        return GateEntityPlugin.getGateData().scanned.contains(e);
    }

    /** An exit that can take a transit now: a usable gate of the network, or a gate beacon on the game's network. */
    static boolean exitUsable(SectorEntityToken g, boolean bf) {
        if (bf) return bifrostExit(g);
        return usable(g, false) || beacon(g);
    }

    /** A Bifrost gate that can be a transit's exit: not used ($used). AoTD's destination picker checks only that and the section. */
    static boolean bifrostExit(SectorEntityToken g) {
        if (g == null || g.isExpired() || g.getContainingLocation() == null) return false;
        return BIFROST_TYPE.equals(g.getCustomEntityType()) && !Boolean.TRUE.equals(g.getMemoryWithoutUpdate().get(BF_USED));
    }

    /** Bifrost gates that can be used now, with a Bifrost Control Center: gates of active sections only, as AoTD offers. */
    static List<SectorEntityToken> bifrostGates() {
        if (!bifrostOpen()) return Collections.emptyList();
        Set<SectorEntityToken> act = bifrostActive();
        List<SectorEntityToken> out = new ArrayList<SectorEntityToken>();
        for (SectorEntityToken g : Global.getSector().getCustomEntitiesWithTag(BIFROST_TAG)) {
            // exits need only bifrostExit; best() takes a gate as an entry only when it is usable
            if (bifrostExit(g) && (act == null || act.contains(g)) && !skipPulsar(g)) out.add(g);
        }
        return out;
    }

    /** AoTD's Bifrost megastructure classes: BiFrostCMD's destination picker offers the gates of the active sections. */
    static final String BF_MANAGER = "data.kaysaar.aotd.vok.campaign.econ.megastructures.impl.scripts.BifrostMegastructureManager",
            BF_MEGA = "data.kaysaar.aotd.vok.campaign.econ.megastructures.impl.scripts.BifrostMegastructure",
            BF_SECTION = "data.kaysaar.aotd.vok.campaign.econ.megastructures.impl.sections.bifrost.BifrostSection";
    private static MethodHandle bfInstance, bfMega, bfActive, bfGate;
    private static boolean bfResolved, bfNoted;

    /**
     * The gates of AoTD's active Bifrost sections (not restoring, not disabled), read through method handles. Null when
     * AoTD's classes can not be read; the gate memory flags alone decide then.
     */
    static Set<SectorEntityToken> bifrostActive() {
        try {
            if (!bfResolved) {
                bfResolved = true;
                ClassLoader cl = Global.getSettings().getScriptClassLoader();
                if (cl == null) cl = BAGates.class.getClassLoader();
                Class<?> mgr = Class.forName(BF_MANAGER, false, cl), mega = Class.forName(BF_MEGA, false, cl),
                        sec = Class.forName(BF_SECTION, false, cl);
                MethodHandles.Lookup lk = MethodHandles.publicLookup();
                bfInstance = lk.findStatic(mgr, "getInstance", MethodType.methodType(mgr));
                bfMega = lk.findVirtual(mgr, "getMegastructure", MethodType.methodType(mega));
                bfActive = lk.findVirtual(mega, "getActiveSections", MethodType.methodType(ArrayList.class));
                bfGate = lk.findVirtual(sec, "getGateTiedTo", MethodType.methodType(SectorEntityToken.class));
            }
            if (bfGate == null) return null;
            Object m = bfInstance.invoke();
            Object mega = m == null ? null : bfMega.invoke(m);
            Set<SectorEntityToken> out = new HashSet<SectorEntityToken>();
            if (mega == null) return out;
            Object list = bfActive.invoke(mega);
            if (!(list instanceof List)) return out;
            for (Object s : (List<?>) list) {
                Object g = s == null ? null : bfGate.invoke(s);
                if (g instanceof SectorEntityToken) out.add((SectorEntityToken) g);
            }
            return out;
        } catch (Throwable t) {
            bfGate = null;
            if (!bfNoted) { bfNoted = true; LOG.warn("Auto-er Pilot: AoTD's Bifrost sections can not be read; the gates' own flags decide", t); }
            return null;
        }
    }

    /**
     * A gate that can take a transit now. Game gate: scanned and active. Bifrost gate: not used ($used), not cooling down
     * ($cooldown) and supplied ($supplied), the conditions of AoTD's "Use the Bifrost Network" option.
     */
    static boolean usable(SectorEntityToken g, boolean bf) {
        if (g == null || g.isExpired() || g.getContainingLocation() == null) return false;
        if (!bf) return GateEntityPlugin.isActive(g);
        if (!BIFROST_TYPE.equals(g.getCustomEntityType())) return false;
        MemoryAPI m = g.getMemoryWithoutUpdate();
        if (Boolean.TRUE.equals(m.get(BF_USED))) return false;
        Object cd = m.get(BF_COOLDOWN);
        if (cd instanceof Number && ((Number) cd).floatValue() > 0f) return false;
        return Boolean.TRUE.equals(m.get(BF_SUPPLIED));
    }

    static boolean near(CampaignFleetAPI fleet, SectorEntityToken e) {
        if (e == null || fleet.getContainingLocation() != e.getContainingLocation()) return false;
        return Misc.getDistance(fleet, e) < fleet.getRadius() + e.getRadius() + 500f;
    }

    static String where(SectorEntityToken e) {
        if (e == null) return "?";
        LocationAPI loc = e.getContainingLocation();
        return e.getName() + (loc == null ? "" : " (" + loc.getName() + ")");
    }

    /** A spot: its location, its position there and its position in hyperspace. */
    static final class Place {
        final LocationAPI loc;
        final float x, y, hx, hy;

        Place(LocationAPI loc, float x, float y, float hx, float hy) {
            this.loc = loc; this.x = x; this.y = y; this.hx = hx; this.hy = hy;
        }

        static Place of(SectorEntityToken e) {
            Vector2f p = e.getLocation(), h = e.getLocationInHyperspace();
            return new Place(e.getContainingLocation(), p.x, p.y, h.x, h.y);
        }
    }

    /**
     * Travel distance from p to q: straight within one location, otherwise to the nearest jump point, through hyperspace
     * and from the nearest jump point there, plus JUMP_COST per jump. Float.MAX_VALUE when a system has no way out.
     */
    static float leg(Place p, Place q) {
        if (p.loc == null || q.loc == null) return Float.MAX_VALUE;
        if (p.loc == q.loc) return BAGeom.dist(p.x, p.y, q.x, q.y);
        float c = BAGeom.dist(p.hx, p.hy, q.hx, q.hy);
        if (!p.loc.isHyperspace()) {
            float e = toJumpPoint(p.loc, p.x, p.y);
            if (e == Float.MAX_VALUE) return Float.MAX_VALUE;
            c += e + JUMP_COST;
        }
        if (!q.loc.isHyperspace()) {
            float e = toJumpPoint(q.loc, q.x, q.y);
            if (e == Float.MAX_VALUE) return Float.MAX_VALUE;
            c += e + JUMP_COST;
        }
        return c;
    }

    /** Light years of hyperspace travel from p to q. */
    static float hyperLY(Place p, Place q) {
        float units;
        if (p.loc == q.loc) units = p.loc != null && p.loc.isHyperspace() ? BAGeom.dist(p.x, p.y, q.x, q.y) : 0f;
        else units = BAGeom.dist(p.hx, p.hy, q.hx, q.hy);
        return units / Misc.getUnitsPerLightYear();
    }

    /** Distance from (x, y) to the nearest usable jump point to hyperspace in loc. */
    static float toJumpPoint(LocationAPI loc, float x, float y) {
        float best = Float.MAX_VALUE;
        for (SectorEntityToken e : loc.getJumpPoints()) {
            if (!(e instanceof JumpPointAPI)) continue;
            JumpPointAPI jp = (JumpPointAPI) e;
            if (jp.isWormhole() || jp.getMemoryWithoutUpdate().getBoolean(JumpPointInteractionDialogPluginImpl.UNSTABLE_KEY)) continue;
            boolean toHyper = false;
            for (JumpDestination d : jp.getDestinations()) {
                SectorEntityToken t = d.getDestination();
                if (t != null && t.getContainingLocation() != null && t.getContainingLocation().isHyperspace()) { toHyper = true; break; }
            }
            if (!toHyper) continue;
            Vector2f p = jp.getLocation();
            best = Math.min(best, BAGeom.dist(x, y, p.x, p.y));
        }
        return best;
    }
}

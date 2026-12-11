package data.scripts.betterautopilot;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.listeners.CampaignInputListener;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.util.Misc;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;

/**
 * The capital key (0.1.50): with Auto Colonies enabled, a key on the campaign map lays in a course for the capital Auto
 * Colonies names (its CACapital.capital(): the player's pick or its own, or the stand-in colony while the capital is
 * captured; null with its capital setting Off or with no colony). The course is the game's own, so the trip is flown and
 * steered like any other course. Without Auto Colonies the listener is not added and the key does nothing.
 */
public class BACapital implements CampaignInputListener {
    static final String AC_MOD = "auto_colonies";
    static final String AC_CAPITAL = "data.scripts.jonahtweaks.autopilot.CACapital";
    /** Within this far of the capital (past both radii) the fleet counts as there: no course. */
    static final float THERE = 100f;

    private static boolean resolved;
    private static MethodHandle capital;

    static boolean acOn() {
        try { return Global.getSettings().getModManager().isModEnabled(AC_MOD); } catch (Throwable t) { return false; }
    }

    /** Adds the key listener for this game (transient), when Auto Colonies is enabled. */
    static void register() {
        resolved = false;
        capital = null;
        if (!acOn()) return;
        SectorAPI sector = Global.getSector();
        if (sector.getListenerManager().hasListenerOfClass(BACapital.class)) return;
        sector.getListenerManager().addListener(new BACapital(), true);
    }

    /** Auto Colonies' capital, or null: none, or its method could not be read (logged once). */
    static MarketAPI capital() {
        if (!resolved) {
            resolved = true;
            try {
                Class<?> c = Class.forName(AC_CAPITAL, false, Global.getSettings().getScriptClassLoader());
                capital = MethodHandles.publicLookup().findStatic(c, "capital", MethodType.methodType(MarketAPI.class));
            } catch (Throwable t) {
                capital = null;
                BAScript.LOG.warn("Auto-er Pilot: Auto Colonies' capital could not be read; the capital key does nothing", t);
            }
        }
        if (capital == null) return null;
        try { return (MarketAPI) capital.invoke(); }
        catch (Throwable t) {
            capital = null;
            BAScript.LOG.warn("Auto-er Pilot: Auto Colonies' capital could not be read; the capital key does nothing", t);
            return null;
        }
    }

    /** Pure: the key press is the capital key. `key` 0 or less: no key set. */
    static boolean isKey(int key, int value, boolean keyDown, boolean repeat, boolean ctrl, boolean alt) {
        return key > 0 && keyDown && !repeat && value == key && !ctrl && !alt;
    }

    /** Pure: the fleet is at the capital already. */
    static boolean there(boolean sameLocation, float dist, float targetRadius, float fleetRadius) {
        return sameLocation && dist <= targetRadius + fleetRadius + THERE;
    }

    @Override
    public int getListenerInputPriority() { return 0; }

    @Override
    public void processCampaignInputPreCore(List<InputEventAPI> events) {
        try {
            int key = BASettings.capitalKey;
            if (key <= 0 || events == null) return;
            for (InputEventAPI e : events) {
                if (e == null || e.isConsumed() || !e.isKeyboardEvent()) continue;
                if (!isKey(key, e.getEventValue(), e.isKeyDownEvent(), e.isRepeat(), e.isCtrlDown(), e.isAltDown())) continue;
                if (press()) e.consume();
                return;
            }
        } catch (Throwable t) {
            BAScript.LOG.warn("Auto-er Pilot: capital key skipped", t);
        }
    }

    @Override
    public void processCampaignInputPreFleetControl(List<InputEventAPI> events) { }

    @Override
    public void processCampaignInputPostCore(List<InputEventAPI> events) { }

    /** True when the press was taken (a course laid in, or the line shown). False with a dialog, a menu or a screen open. */
    private static boolean press() {
        SectorAPI sector = Global.getSector();
        if (sector == null) return false;
        CampaignUIAPI ui = sector.getCampaignUI();
        CampaignFleetAPI fleet = sector.getPlayerFleet();
        if (ui == null || fleet == null) return false;
        if (ui.isShowingDialog() || ui.isShowingMenu() || ui.getCurrentCoreTab() != null) return false;
        if (ui.getCurrentInteractionDialog() != null) return false;
        if (fleet.getBattle() != null || fleet.isInHyperspaceTransition()) return false;
        MarketAPI m = capital();
        SectorEntityToken to = m == null ? null : m.getPrimaryEntity();
        if (to == null || to.isExpired() || to.getContainingLocation() == null) {
            ui.addMessage("Auto Colonies doesn't have a capital right now.", Misc.getNegativeHighlightColor());
            return true;
        }
        boolean same = to.getContainingLocation() == fleet.getContainingLocation();
        if (there(same, same ? Misc.getDistance(fleet.getLocation(), to.getLocation()) : 0f, to.getRadius(), fleet.getRadius())) return true;
        sector.layInCourseFor(to);
        ui.setFollowingDirectCommand(false);
        if (BASettings.debug) BAScript.LOG.info("Auto-er Pilot: capital key: course laid in for " + BAScript.name(to));
        return true;
    }
}

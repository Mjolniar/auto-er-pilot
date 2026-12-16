package data.scripts.betterautopilot;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.Global;

/**
 * Reads the settings at startup and again on every save load (LunaLib has loaded its settings by then), and adds the
 * steering script and the dialog plugin (jumps and gates) on every load. Both are transient. The save holds only plain
 * player fleet memory: a gate route under way (BAGates) and the Reverse Polarity flag (BAAbilities).
 */
public class BAModPlugin extends BaseModPlugin {
    @Override
    public void onApplicationLoad() {
        try { if (BASettings.luna()) BALuna.register(); }
        catch (Throwable t) { Global.getLogger(BAModPlugin.class).warn("Auto-er Pilot: LunaLib link failed; using " + BASettings.FILE, t); }
        BASettings.load();
    }

    @Override
    public void beforeGameSave() {
        // a go-slow request waiting for the next update is not saved
        try { BASlowKeeper.clear(Global.getSector().getPlayerFleet()); }
        catch (Throwable t) { Global.getLogger(BAModPlugin.class).warn("Auto-er Pilot: go-slow request not removed before saving", t); }
    }

    @Override
    public void onGameLoad(boolean newGame) {
        if (!BASettings.load()) {
            Global.getLogger(BAModPlugin.class).warn("Auto-er Pilot: LunaLib settings not loaded; using " + BASettings.FILE);
            BASettings.load(false);
        }
        BASlip.chosen = null;
        BAStorms.ratForget();
        BAObstacles.shellsReset();
        BAGates.load();
        try { BACapital.register(); }
        catch (Throwable t) { Global.getLogger(BAModPlugin.class).warn("Auto-er Pilot: capital key not added", t); }
        try {
            Global.getSector().unregisterPlugin(BACampaignPlugin.ID);
            Global.getSector().registerPlugin(new BACampaignPlugin());
        } catch (Throwable t) {
            Global.getLogger(BAModPlugin.class).warn("Auto-er Pilot: dialog plugin not registered; jump and gate dialogs stay as they are", t);
        }
        if (Global.getSector().hasTransientScript(BAScript.class)) return;
        Global.getSector().addTransientScript(new BAScript());
        Global.getLogger(BAModPlugin.class).info("Auto-er Pilot: steering script added");
    }
}

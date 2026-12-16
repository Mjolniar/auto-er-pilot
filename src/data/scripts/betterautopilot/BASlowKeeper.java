package data.scripts.betterautopilot;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;

/**
 * Go-slow with RAT's Abyssal Burn on. The ability drops a go-slow request each frame unless the go-slow key is held down.
 * The game runs a fleet's abilities and scripts in the order they were added, then applies the go-slow, so this script,
 * added to the player fleet last, asks for it after the ability did its check: the same as holding the key. It runs once
 * and removes itself; BAScript adds a new one for each update it slows the fleet. Never saved (BAModPlugin.beforeGameSave).
 */
public final class BASlowKeeper implements EveryFrameScript {
    private final CampaignFleetAPI fleet;
    private boolean done;

    BASlowKeeper(CampaignFleetAPI fleet) { this.fleet = fleet; }

    @Override
    public boolean isDone() { return done; }

    @Override
    public boolean runWhilePaused() { return false; }

    @Override
    public void advance(float amount) {
        if (amount <= 0f) return;
        done = true;
        fleet.goSlowOneFrame(false);
    }

    static void request(CampaignFleetAPI fleet) {
        if (!fleet.hasScriptOfClass(BASlowKeeper.class)) fleet.addScript(new BASlowKeeper(fleet));
    }

    static void clear(CampaignFleetAPI fleet) {
        if (fleet != null) fleet.removeScriptsOfClass(BASlowKeeper.class);
    }
}

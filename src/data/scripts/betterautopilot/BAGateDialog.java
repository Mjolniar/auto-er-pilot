package data.scripts.betterautopilot;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;

import java.util.Map;

/** A hidden dialog for the entry gate of a gate route. One frame after it opens it orders the transit (BAGates.transit). */
public class BAGateDialog implements InteractionDialogPlugin {
    static final String LEAVE = "ba_leave";
    private InteractionDialogAPI dlg;
    private boolean pending;
    /** No transit: the dialog only closes the game's gate dialog (BAGates lays in the course to the target after). */
    private final boolean skip;

    public BAGateDialog() { this(false); }

    BAGateDialog(boolean skip) { this.skip = skip; }

    @Override
    public void init(InteractionDialogAPI dialog) {
        dlg = dialog;
        pending = !skip;
        try {
            dialog.setOpacity(0f);
            dialog.setBackgroundDimAmount(0f);
            dialog.hideVisualPanel();
            dialog.setOptionOnEscape("Leave", LEAVE);
        } catch (Throwable t) {
            BAGates.LOG.warn("Auto-er Pilot: gate transit dialog not set up; it closes on the next frame", t);
        }
    }

    @Override
    public void advance(float amount) {
        if (skip) { close(); return; }
        if (!pending) return;
        pending = false;
        try {
            BAGates.transit(dlg);
        } catch (Throwable t) {
            BAGates.LOG.warn("Auto-er Pilot: gate transit failed; course to the target laid in again", t);
            BAGates.failed();
            close();
        }
    }

    private void close() {
        try { dlg.dismiss(); } catch (Throwable t) { }
        try { Global.getSector().setPaused(false); } catch (Throwable t) { }
    }

    /** Escape before the transit ran: the route ends and the course to its target is laid in again. */
    @Override
    public void optionSelected(String optionText, Object optionData) {
        try {
            if (pending) {
                pending = false;
                BAGates.LOG.info("Auto-er Pilot: gate transit dialog closed before the transit; course to the target laid in again");
                BAGates.failed();
            }
        } catch (Throwable t) {
            BAGates.LOG.warn("Auto-er Pilot: gate transit dialog not closed cleanly", t);
        }
        close();
    }

    @Override
    public void optionMousedOver(String optionText, Object optionData) { }

    @Override
    public void backFromEngagement(EngagementResultAPI battleResult) { }

    @Override
    public Object getContext() { return null; }

    @Override
    public Map<String, MemoryAPI> getMemoryMap() { return null; }
}

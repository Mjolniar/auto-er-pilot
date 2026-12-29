package data.scripts.betterautopilot;

import lunalib.lunaSettings.LunaSettings;
import lunalib.lunaSettings.LunaSettingsListener;

/** LunaLib link. Only touched when LunaLib is enabled, so the mod runs without it. */
public class BALuna implements LunaSettingsListener {
    static void register() {
        if (!LunaSettings.hasSettingsListenerOfClass(BALuna.class)) LunaSettings.addSettingsListener(new BALuna());
    }

    static Boolean bool(String id) { return LunaSettings.getBoolean(BASettings.MOD, id); }
    static Integer integer(String id) { return LunaSettings.getInt(BASettings.MOD, id); }
    static Double dbl(String id) { return LunaSettings.getDouble(BASettings.MOD, id); }
    /** Another mod's LunaLib number setting, or null. */
    static Double dblOf(String mod, String id) { return LunaSettings.getDouble(mod, id); }

    /** Saving in LunaLib's menu applies the new values at once. */
    @Override
    public void settingsChanged(String modId) {
        try { if (BASettings.MOD.equals(modId)) BASettings.load(); }
        catch (Throwable t) { BASettings.LOG.warn("Auto-er Pilot: new settings not applied; the last values stay", t); }
    }
}

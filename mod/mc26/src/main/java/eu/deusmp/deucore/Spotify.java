package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;

/**
 * Das eingebaute Spotify (SpotifyControl, liegt als Mod im DeuCore-JAR). Der DeuClient ruft es ueber den Namen auf,
 * damit es beim Bauen nicht gebraucht wird.
 */
public final class Spotify {
    private Spotify() {}

    public static boolean installed() {
        return FabricLoader.getInstance().isModLoaded("spotifycontrol");
    }

    /** im Mod-Menue eingeschaltet? */
    public static boolean enabled() {
        return DeuConfig.get().spotifyOn;
    }

    /** die Tasten samt der in Spotify eingestellten Umschalttaste (Strg, Shift, Alt oder keine) */
    public static int[] withModifiers(int... keys) {
        int[] modifiers = {};
        try {
            Object config = Class.forName("de.emilo.spotifycontrol.config.ConfigManager").getMethod("client").invoke(null);
            if (config.getClass().getField("requireModifierKey").getBoolean(config)) {
                String name = String.valueOf(config.getClass().getField("modifierKey").get(config));
                modifiers = switch (name.toUpperCase(java.util.Locale.ROOT)) {
                    case "SHIFT" -> new int[] {InputConstants.KEY_LSHIFT, InputConstants.KEY_RSHIFT};
                    case "ALT" -> new int[] {InputConstants.KEY_LALT, InputConstants.KEY_RALT};
                    case "NONE" -> new int[] {};
                    default -> new int[] {InputConstants.KEY_LCONTROL, InputConstants.KEY_RCONTROL};
                };
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            DeuCore.LOGGER.debug("Spotify-Einstellungen nicht lesbar", e);
        }
        int[] out = java.util.Arrays.copyOf(keys, keys.length + modifiers.length);
        System.arraycopy(modifiers, 0, out, keys.length, modifiers.length);
        return out;
    }

    /** die Spotify-Oberflaeche bei den Einstellungen; "Zurueck" fuehrt zu parent */
    public static Screen screen(Screen parent) {
        try {
            return (Screen) Class.forName("de.emilo.spotifycontrol.platform.Platform")
                    .getMethod("settingsScreen", Screen.class).invoke(null, parent);
        } catch (ReflectiveOperationException | LinkageError e) {
            DeuCore.LOGGER.warn("Spotify laesst sich nicht oeffnen", e);
            return parent;
        }
    }

    /** die Farbe, die Spotify annehmen soll (Akzent des DeuClients), oder 0: dann bleibt seine eigene */
    public static int accent() {
        return DeuConfig.get().spotifyTheme ? Theme.c(0xFF2EFF7A) : 0;
    }
}

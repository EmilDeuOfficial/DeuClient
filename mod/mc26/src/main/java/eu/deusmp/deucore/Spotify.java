package eu.deusmp.deucore;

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

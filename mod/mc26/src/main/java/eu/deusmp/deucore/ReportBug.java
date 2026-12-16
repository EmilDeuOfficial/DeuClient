package eu.deusmp.deucore;

import eu.deusmp.deucore.net.OnlineCosmetics;
import net.fabricmc.loader.api.FabricLoader;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Fehler melden: oeffnet im Browser das Meldeformular des Online-Dienstes (server/cosmetics, Seite /report) mit
 * Mod- und Minecraft-Version. Ohne eingerichteten Dienst geht das GitHub-Formular auf. Der Betreiber sieht die
 * Meldungen unter <Dienst>/admin. Benutzt nur Fabric Loader und Java, damit es in jeder Minecraft-Version gleich ist.
 */
public final class ReportBug {
    private ReportBug() {}

    private static final String GITHUB = "https://github.com/EmilDeuOfficial/DeuClient/issues/new";

    private static String version(String id) {
        return FabricLoader.getInstance().getModContainer(id).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    private static String enc(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    /** Adresse des Formulars */
    static String url() {
        String mod = version(DeuCore.MOD_ID);
        String mc = version("minecraft");
        if (OnlineCosmetics.available()) {
            return OnlineCosmetics.serviceUrl() + "/report?kind=game&v=" + enc(mod) + "&mc=" + enc(mc) + "&lang=" + (Tr.german() ? "de" : "en");
        }
        return GITHUB + "?title=&body=" + enc("DeuCore " + mod + " | Minecraft " + mc + "\n\n");
    }

    /** Formular im Standardbrowser oeffnen */
    public static void open() {
        String url = url();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            if (os.contains("win")) new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            else if (os.contains("mac")) new ProcessBuilder("open", url).start();
            else new ProcessBuilder("xdg-open", url).start();
        } catch (Exception e) {
            DeuCore.LOGGER.warn("Fehlerformular konnte nicht geoeffnet werden: {}", e.toString());
        }
    }
}

package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.compat.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resourcepacks von Servern gelten nur dort, wo sie wirklich etwas aendern. Viele enthalten auch unveraenderte
 * Dateien des Spiels: die werden uebergangen (FilePackResourcesMixin), damit darunter die Grafiken des DeuClients und
 * der eigenen Packs bleiben. Was der Server geaendert hat, zeigt der DeuClient genau so, ohne Umfaerben, Dark Mode,
 * Erz-Umrandung oder besseres Gras darueber.
 */
public final class ServerPacks {
    private ServerPacks() {}

    public static boolean isServer(PackResources pack) {
        return pack.location().source() == PackSource.SERVER;
    }

    /** @return true, wenn die Datei, die das Spiel fuer diesen Pfad nimmt, von einem Server-Resourcepack stammt */
    public static boolean provides(String namespace, String path) {
        var found = Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath(namespace, path));
        return found.isPresent() && isServer(found.get().source());
    }

    private static final Map<String, Boolean> PAINTS = new ConcurrentHashMap<>();
    private static long paintsAt;

    /** @return true, wenn ein Server-Pack diese Grafik der Oberflaeche neu gemalt hat; dann zeigt der DeuClient sie */
    public static boolean paints(String sprite) {
        long now = System.currentTimeMillis();
        if (now - paintsAt > 1000) { // nach einem Neuladen der Packs gilt etwas anderes
            paintsAt = now;
            PAINTS.clear();
        }
        return PAINTS.computeIfAbsent(sprite, s -> provides("minecraft", "textures/gui/sprites/" + s + ".png"));
    }

    /**
     * @return true, wenn der Server das Spielmenue selbst gestaltet: ohne Ueberschrift oder mit eigenen Bildzeichen in
     * den Knoepfen. Dann gehoert dort kein DeuClient-Schriftzug dazwischen.
     */
    public static boolean ownMenu() {
        Language language = Language.getInstance();
        if (language.getOrDefault("menu.game").isBlank()) return true;
        for (String key : new String[]{"menu.returnToGame", "menu.disconnect"}) {
            // Zeichen aus dem privaten Bereich benutzt keine Sprache, nur Schriften mit Bildern
            if (language.getOrDefault(key).codePoints().anyMatch(c -> c >= 0xE000 && c <= 0xF8FF)) return true;
        }
        return false;
    }

    /** @return true, wenn die Datei des Server-Packs dieselbe ist wie die des Spiels selbst */
    public static boolean unchanged(Identifier id, IoSupplier<InputStream> server) {
        try {
            var vanilla = Platform.vanillaPack().getResource(PackType.CLIENT_RESOURCES, id);
            if (vanilla == null) return false;
            byte[] own = read(server), original = read(vanilla);
            if (Arrays.equals(own, original)) return true;
            // dasselbe Bild, nur anders gespeichert
            return id.getPath().endsWith(".png") && samePixels(own, original);
        } catch (IOException | RuntimeException e) {
            DeuCore.LOGGER.debug("Server-Datei {} nicht verglichen: {}", id, e.toString());
            return false;
        }
    }

    private static byte[] read(IoSupplier<InputStream> source) throws IOException {
        try (InputStream in = source.get()) {
            return in.readAllBytes();
        }
    }

    private static boolean samePixels(byte[] a, byte[] b) throws IOException {
        try (NativeImage one = NativeImage.read(new ByteArrayInputStream(a)); NativeImage two = NativeImage.read(new ByteArrayInputStream(b))) {
            int w = one.getWidth(), h = one.getHeight();
            if (w != two.getWidth() || h != two.getHeight()) return false;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int p = one.getPixel(x, y), q = two.getPixel(x, y);
                    // ganz durchsichtige Punkte sehen gleich aus, egal welche Farbe darunter steht
                    if (p != q && (p >>> 24 != 0 || q >>> 24 != 0)) return false;
                }
            }
            return true;
        }
    }
}

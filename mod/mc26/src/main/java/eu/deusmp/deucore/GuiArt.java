package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.NativeImage;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fremde Menues im DeuClient-Stil, in jeder Version gleich: beim Laden bestimmter Grafiken (Mod Menu, Minecrafts
 * Knopf und Start-Pfeile, die auch andere Mods zeichnen) kommen die eigenen an ihre Stelle, und die Platzhalter fuer
 * Packs und Server ohne Bild bekommen runde Ecken. Die eigenen Grafiken liegen unter textures/override.
 */
public final class GuiArt {
    private GuiArt() {}

    private static final Map<String, Boolean> OWN = new ConcurrentHashMap<>();

    private static boolean placeholder(String namespace, String path) {
        return namespace.equals("minecraft") && (path.equals("textures/misc/unknown_pack.png") || path.equals("textures/misc/unknown_server.png"));
    }

    private static String resource(String namespace, String path) {
        return "/assets/deucore/textures/override/" + namespace + "/" + path.substring("textures/".length());
    }

    public static boolean applies(String namespace, String path) {
        if (!DeuConfig.get().customButtons || !path.startsWith("textures/")) return false;
        return placeholder(namespace, path)
                || OWN.computeIfAbsent(namespace + ":" + path, key -> GuiArt.class.getResource(resource(namespace, path)) != null);
    }

    /** @return die eigene Grafik in der Themefarbe bzw. die abgerundete urspruengliche */
    public static NativeImage load(NativeImage original, String namespace, String path) {
        if (placeholder(namespace, path)) return DeuRender.roundSharp(original);
        try (InputStream in = GuiArt.class.getResourceAsStream(resource(namespace, path))) {
            if (in == null) return original;
            NativeImage own = NativeImage.read(in);
            Theme.recolor(own);
            return own;
        } catch (IOException e) {
            DeuCore.LOGGER.warn("Grafik {} nicht lesbar: {}", path, e.toString());
            return original;
        }
    }
}

package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.util.Map;

/**
 * Eingebaute Texturen der Welt, beim Laden aus den Texturen des Spiels (oder deines Resourcepacks) erzeugt:
 * "Besseres Gras" (wie die Packs "Fast Better Grass": die Seiten von Gras, Pfad, Podsol, Myzel und Nylium sehen aus
 * wie oben) und die Erz-Umrandung (farbiger Rand um jedes Erz und kraeftigere Erzfarben).
 */
public final class WorldTextures {
    private WorldTextures() {}

    /** Seite wird durch diese Textur ersetzt */
    private static final Map<String, String> SIDES = Map.of(
            // die Seiten-Auflage des Grases faerbt das Spiel mit: mit der Oberseite darin ist die ganze Seite Gras
            "grass_block_side_overlay", "grass_block_top",
            "grass_block_snow", "snow",
            "dirt_path_side", "dirt_path_top",
            "podzol_side", "podzol_top",
            "mycelium_side", "mycelium_top",
            "crimson_nylium_side", "crimson_nylium",
            "warped_nylium_side", "warped_nylium");

    /** @param second zweite Farbe fuer die untere rechte Haelfte des Rands, sonst dieselbe */
    private record Ore(int color, int second, String ground) {}

    private static final Map<String, Ore> ORES = Map.ofEntries(
            ore("coal_ore", 0x17181B, "stone"), ore("deepslate_coal_ore", 0x0E0F11, "deepslate"),
            ore("iron_ore", 0xF0C4A4, "stone"), ore("deepslate_iron_ore", 0xF0C4A4, "deepslate"),
            ore("copper_ore", 0xF08A4E, 0x2FD9AC, "stone"), ore("deepslate_copper_ore", 0xF08A4E, 0x2FD9AC, "deepslate"),
            ore("gold_ore", 0xFFD83A, "stone"), ore("deepslate_gold_ore", 0xFFD83A, "deepslate"),
            ore("redstone_ore", 0xFF3026, "stone"), ore("deepslate_redstone_ore", 0xFF3026, "deepslate"),
            ore("emerald_ore", 0x2BF06E, "stone"), ore("deepslate_emerald_ore", 0x2BF06E, "deepslate"),
            ore("lapis_ore", 0x3A6BFF, "stone"), ore("deepslate_lapis_ore", 0x3A6BFF, "deepslate"),
            ore("diamond_ore", 0x4FF4F0, "stone"), ore("deepslate_diamond_ore", 0x4FF4F0, "deepslate"),
            ore("nether_gold_ore", 0xFFD83A, "netherrack"), ore("nether_quartz_ore", 0xF4EFE8, "netherrack"),
            ore("ancient_debris_side", 0xD08A62, ""), ore("ancient_debris_top", 0xD08A62, ""));

    private static Map.Entry<String, Ore> ore(String name, int color, String ground) {
        return ore(name, color, color, ground);
    }

    private static Map.Entry<String, Ore> ore(String name, int color, int second, String ground) {
        return Map.entry(name, new Ore(color, second, ground));
    }

    /** Umschalten im Mod-Menue: die Grafiken werden neu geladen */
    public static void setBetterGrass(boolean on) {
        if (DeuConfig.get().betterGrass == on) return;
        DeuConfig.get().betterGrass = on;
        apply();
    }

    public static void setOreOutlines(boolean on) {
        if (DeuConfig.get().oreOutlines == on) return;
        DeuConfig.get().oreOutlines = on;
        apply();
    }

    private static void apply() {
        DeuConfig.save();
        Minecraft.getInstance().reloadResourcePacks();
    }

    /** @return das ersetzte Bild, sonst image selbst */
    public static NativeImage loaded(String namespace, String sprite, NativeImage image) {
        if (!namespace.equals("minecraft") || !sprite.startsWith("block/")) return image;
        String name = sprite.substring(6);
        DeuConfig cfg = DeuConfig.get();
        // was ein Server geaendert hat, bleibt so, wie er es gemalt hat
        if (ServerPacks.provides(namespace, "textures/" + sprite + ".png")) return image;
        String other = cfg.betterGrass ? SIDES.get(name) : null;
        // die Auflage wuerde eine vom Server neu gemalte Grasseite zudecken
        if (name.equals("grass_block_side_overlay") && ServerPacks.provides(namespace, "textures/block/grass_block_side.png")) other = null;
        if (other != null) {
            NativeImage replacement = read(other);
            return replacement == null ? image : replacement;
        }
        Ore ore = cfg.oreOutlines ? ORES.get(name) : null;
        return ore == null ? image : outline(image, ore, name);
    }

    private static NativeImage read(String name) {
        try {
            var resource = Minecraft.getInstance().getResourceManager()
                    .getResource(Identifier.withDefaultNamespace("textures/block/" + name + ".png"));
            if (resource.isEmpty()) return null;
            try (InputStream in = resource.get().open()) {
                return NativeImage.read(in);
            }
        } catch (Exception e) {
            DeuCore.LOGGER.warn("Textur {} nicht gelesen: {}", name, e.toString());
            return null;
        }
    }

    /**
     * Rand wie beim Pack New Glowing Ores von GridExpert (CC BY-NC-SA 4.0, nachgemalt, keine Bilder uebernommen): ein
     * Bildpunkt breit, in den Ecken dunkel und satt, zur Mitte jeder Kante hin hell bis fast weiss. Die Farbe kommt aus den
     * Brocken des Erzes selbst; das Innere der Textur bleibt, wie es ist.
     */
    private static NativeImage outline(NativeImage image, Ore ore, String name) {
        int w = image.getWidth(), h = image.getHeight();
        int thick = Math.max(1, w / 16);
        NativeImage ground = ore.ground().isEmpty() || ServerPacks.provides("minecraft", "textures/block/" + ore.ground() + ".png") ? null : read(ore.ground());
        // Brocken: Punkte, die sich vom Stein darunter unterscheiden; ihr Durchschnitt ist die Farbe des Erzes
        long r = 0, g = 0, b = 0, n = 0;
        boolean[] chunk = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = image.getPixel(x, y), row = y % w;
                boolean edge = x < thick || x >= w - thick || row < thick || row >= w - thick;
                // ohne Stein (Ancient Debris) ist alles Erz
                boolean piece = ground != null ? distance(argb, ground.getPixel(x * ground.getWidth() / w, row * ground.getWidth() / w)) > 45
                        : ore.ground().isEmpty() && !edge;
                chunk[y * w + x] = piece;
                if (piece && !edge && argb >>> 24 > 0) {
                    r += (argb >> 16) & 255;
                    g += (argb >> 8) & 255;
                    b += argb & 255;
                    n++;
                }
            }
        }
        int mean = n == 0 ? ore.color() : (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
        boolean two = ore.second() != ore.color();
        float[] first = accent(two ? ore.color() : mean), second = two ? accent(ore.second()) : first;
        // dunkle Kohle im Tiefenschiefer: die Brocken etwas heller, damit sie sich vom Stein abheben
        boolean lift = name.equals("deepslate_coal_ore");
        NativeImage out = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = image.getPixel(x, y);
                // bei bewegten Texturen liegen die Bilder untereinander, jedes ist w mal w
                int row = y % w;
                boolean top = row < thick, bottom = row >= w - thick, left = x < thick, right = x >= w - thick;
                if (top || bottom || left || right) {
                    argb = 0xFF000000 | rimColor(first, second, x, row, w, top, bottom, left, right);
                } else if (lift && chunk[y * w + x]) {
                    argb = shade(argb, 1.18f);
                }
                out.setPixel(x, y, argb);
            }
        }
        if (ground != null) ground.close();
        return out;
    }

    /** Grundfarbe des Randes {Farbton, Saettigung, Helligkeit}: die Erzfarbe kraeftiger und heller */
    private static float[] accent(int color) {
        float[] hsb = new float[3];
        java.awt.Color.RGBtoHSB((color >> 16) & 255, (color >> 8) & 255, color & 255, hsb);
        hsb[1] = Math.min(1f, hsb[1] * 1.6f);
        hsb[2] = Math.min(1f, Math.max(0.3f, hsb[2] * 1.5f));
        return hsb;
    }

    /** Sieben Stufen von der dunklen Ecke bis zum fast weissen Glanz: Saettigung und Helligkeit als Anteil der Grundfarbe */
    private static final float[] RIM_SATURATION = {1.35f, 1.1f, 1.05f, 1f, 0.55f, 0.2f, 0.05f};
    private static final float[] RIM_BRIGHTNESS = {0.5f, 0.63f, 0.75f, 1f, 1f, 1.05f, 1.05f};

    private static int rimColor(float[] first, float[] second, int x, int row, int w, boolean top, boolean bottom, boolean left, boolean right) {
        // Lage auf der Kante von 0 bis 1 und Stelle des Glanzes auf ihr: je Kante anders, wie von Hand gemalt
        boolean horizontal = top || bottom;
        float t = (horizontal ? x : row) / (float) (w - 1);
        float peak = top ? 0.62f : left ? 0.35f : right ? 0.75f : 0.35f;
        float warped = t < peak ? 0.5f * t / peak : 0.5f + 0.5f * (t - peak) / (1f - peak);
        float level = 6f * (float) Math.pow(Math.sin(Math.PI * warped), 1.25);
        int seed = (x * 73856093) ^ (row * 19349663) ^ (horizontal ? 83492791 : 0);
        level = Math.max(0f, Math.min(6f, level + ((seed >>> 7 & 7) - 3.5f) * 0.12f));
        // zwei Farben (Kupfer): oben und links von der ersten zur zweiten, unten und rechts umgekehrt
        float mix = (top || left) ? t : 1f - t;
        mix = Math.max(0f, Math.min(1f, (mix - 0.3f) / 0.4f));
        float[] a = first, c = second;
        float hue = a[0] + (c[0] - a[0]) * mix, sat = a[1] + (c[1] - a[1]) * mix, bri = a[2] + (c[2] - a[2]) * mix;
        if (Math.abs(c[0] - a[0]) > 0.5f) hue = mix < 0.5f ? a[0] : c[0]; // nicht ueber den Farbkreis blenden
        int low = (int) Math.floor(level), high = Math.min(6, low + 1);
        float f = level - low;
        float s = Math.min(1f, sat * (RIM_SATURATION[low] + (RIM_SATURATION[high] - RIM_SATURATION[low]) * f));
        float v = Math.min(1f, bri * (RIM_BRIGHTNESS[low] + (RIM_BRIGHTNESS[high] - RIM_BRIGHTNESS[low]) * f));
        float[] rgb = Sky.hsb(hue, s, v);
        return Math.round(rgb[0] * 255) << 16 | Math.round(rgb[1] * 255) << 8 | Math.round(rgb[2] * 255);
    }

    private static int shade(int argb, float factor) {
        int r = Math.min(255, (int) (((argb >> 16) & 255) * factor)), g = Math.min(255, (int) (((argb >> 8) & 255) * factor)), b = Math.min(255, (int) ((argb & 255) * factor));
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int distance(int a, int b) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
    }

}

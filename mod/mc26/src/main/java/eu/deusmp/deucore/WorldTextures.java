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
        return ore == null ? image : outline(image, ore);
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

    /** Rand in der Farbe des Erzes um die Flaeche; die Brocken selbst (anders als der Stein darunter) leuchten kraeftiger */
    private static NativeImage outline(NativeImage image, Ore ore) {
        int w = image.getWidth(), h = image.getHeight();
        int thick = Math.max(1, w / 16);
        // mit einem anderen Stein vom Server laesst sich nicht sagen, welche Punkte die Brocken sind
        NativeImage ground = ore.ground().isEmpty() || ServerPacks.provides("minecraft", "textures/block/" + ore.ground() + ".png") ? null : read(ore.ground());
        NativeImage out = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = image.getPixel(x, y);
                // bei bewegten Texturen liegen die Bilder untereinander, jedes ist w mal w
                int row = y % w;
                if (x < thick || x >= w - thick || row < thick || row >= w - thick) {
                    // Kupfer: oben und links orange, unten und rechts tuerkis wie seine Brocken
                    argb = 0xFF000000 | (x + row < w ? ore.color() : ore.second());
                } else if (ground != null) {
                    int under = ground.getPixel(x * ground.getWidth() / w, row * ground.getWidth() / w);
                    if (distance(argb, under) > 45) argb = brighten(argb);
                }
                out.setPixel(x, y, argb);
            }
        }
        if (ground != null) ground.close();
        return out;
    }

    private static int distance(int a, int b) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
    }

    private static int brighten(int argb) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        int middle = (r + g + b) / 3;
        // kraeftiger: weiter weg vom Grau und etwas heller
        r = Math.max(0, Math.min(255, middle + (r - middle) * 5 / 4 + 22));
        g = Math.max(0, Math.min(255, middle + (g - middle) * 5 / 4 + 22));
        b = Math.max(0, Math.min(255, middle + (b - middle) * 5 / 4 + 22));
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }
}

package eu.deusmp.deucore.map;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Blockfarben wie in der Welt (wie die Einstellung "Accurate" bei Xaero): der Durchschnitt der Blocktextur, bei Gras,
 * Laub und Wasser mit der Farbe des Bioms. Ohne passende Textur gilt die Farbe der Vanilla-Karte.
 */
final class Palette {
    private Palette() {}

    private static final int NONE = 0;
    private static final Map<Block, Integer> COLORS = new HashMap<>();

    /** Blöcke, deren Textur nicht so heisst wie sie */
    private static final Map<String, String> TEXTURE = Map.ofEntries(
            Map.entry("water", "water_still"), Map.entry("bubble_column", "water_still"), Map.entry("lava", "lava_still"),
            Map.entry("snow_block", "snow"), Map.entry("powder_snow", "powder_snow"), Map.entry("magma_block", "magma"),
            Map.entry("wheat", "wheat_stage7"), Map.entry("carrots", "carrots_stage3"), Map.entry("potatoes", "potatoes_stage3"),
            Map.entry("beetroots", "beetroots_stage3"), Map.entry("fire", "fire_0"), Map.entry("bamboo", "bamboo_stalk"),
            Map.entry("sunflower", "sunflower_front"), Map.entry("chest", "oak_planks"), Map.entry("trapped_chest", "oak_planks"),
            Map.entry("kelp_plant", "kelp_plant"), Map.entry("tall_seagrass", "seagrass"));
    private static final String[] SHAPES = {"_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_button", "_pressure_plate", "_carpet"};
    private static final Set<String> GRASS = Set.of("grass_block", "short_grass", "grass", "tall_grass", "fern", "large_fern", "sugar_cane", "potted_fern");
    private static final Set<String> FOLIAGE = Set.of("oak_leaves", "jungle_leaves", "acacia_leaves", "dark_oak_leaves", "mangrove_leaves", "vine");
    /** ohne feste Form, aber auf der Karte zu sehen: Schnee und Felder */
    private static final Set<String> FLAT = Set.of("snow", "wheat", "carrots", "potatoes", "beetroots");

    static String name(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    /** niedriges Gras, Blumen, Fackeln und Aehnliches zeigt die Karte nicht, darunter liegt der Boden */
    static boolean thin(ClientLevel level, BlockState state, BlockPos pos) {
        if (eu.deusmp.deucore.DeuConfig.get().mapFlowers && state.is(net.minecraft.tags.BlockTags.FLOWERS)) return false;
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty() && !FLAT.contains(name(state.getBlock()));
    }

    static void clear() {
        COLORS.clear();
    }

    /** @return Farbe ohne Licht als 0xRRGGBB */
    static int color(ClientLevel level, BlockState state, BlockPos pos) {
        Block block = state.getBlock();
        Integer cached = COLORS.get(block);
        if (cached == null) {
            cached = average(block);
            COLORS.put(block, cached);
        }
        int rgb = cached;
        if (rgb == NONE) return state.getMapColor(level, pos).col;
        String name = name(block);
        if (name.equals("spruce_leaves")) return multiply(rgb, 0x619961);
        if (name.equals("birch_leaves")) return multiply(rgb, 0x80A755);
        if (name.equals("lily_pad")) return multiply(rgb, 0x208030);
        boolean grass = GRASS.contains(name), foliage = FOLIAGE.contains(name), water = name.equals("water") || name.equals("bubble_column");
        if (!grass && !foliage && !water) return rgb;
        // mit den Uebergaengen zwischen Biomen wie in der Welt
        int tint = water ? BiomeColors.getAverageWaterColor(level, pos)
                : foliage ? BiomeColors.getAverageFoliageColor(level, pos) : BiomeColors.getAverageGrassColor(level, pos);
        return multiply(rgb, tint);
    }

    private static int multiply(int rgb, int tint) {
        return (((rgb >> 16) & 255) * ((tint >> 16) & 255) / 255) << 16
                | (((rgb >> 8) & 255) * ((tint >> 8) & 255) / 255) << 8
                | (rgb & 255) * (tint & 255) / 255;
    }

    private static List<String> candidates(String name) {
        List<String> names = new ArrayList<>();
        String known = TEXTURE.get(name);
        if (known != null) names.add(known);
        String plain = name.startsWith("waxed_") ? name.substring(6) : name.startsWith("infested_") ? name.substring(9) : name;
        names.add(plain + "_top");
        names.add(plain);
        names.add(plain + "_front");
        names.add(plain + "_side");
        for (String shape : SHAPES) {
            if (!plain.endsWith(shape)) continue;
            String base = plain.substring(0, plain.length() - shape.length());
            names.add(base + "_planks");
            names.add(base + "_top");
            names.add(base);
            names.add(base + "s");
            names.add(base + "_wool");
            names.add(base + "_block_top");
            names.add(base + "_block");
            break;
        }
        if (plain.endsWith("_wood")) names.add(plain.substring(0, plain.length() - 5) + "_log");
        if (plain.endsWith("_hyphae")) names.add(plain.substring(0, plain.length() - 7) + "_stem");
        return names;
    }

    /** Durchschnitt der sichtbaren Bildpunkte der ersten passenden Textur, NONE ohne Textur */
    private static int average(Block block) {
        var key = BuiltInRegistries.BLOCK.getKey(block);
        var resources = Minecraft.getInstance().getResourceManager();
        for (String name : candidates(key.getPath())) {
            var found = resources.getResource(Identifier.fromNamespaceAndPath(key.getNamespace(), "textures/block/" + name + ".png"));
            if (found.isEmpty()) continue;
            try (InputStream in = found.get().open(); NativeImage image = NativeImage.read(in)) {
                int side = Math.min(image.getWidth(), image.getHeight());
                long r = 0, g = 0, b = 0, n = 0;
                for (int y = 0; y < side; y++) {
                    for (int x = 0; x < side; x++) {
                        int argb = image.getPixel(x, y);
                        if (argb >>> 24 < 32) continue;
                        r += (argb >> 16) & 255;
                        g += (argb >> 8) & 255;
                        b += argb & 255;
                        n++;
                    }
                }
                if (n == 0) continue;
                int rgb = (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
                return rgb == NONE ? 1 : rgb;
            } catch (Exception e) {
                DeuCore.LOGGER.warn("Blockfarbe {} nicht gelesen: {}", name, e.toString());
            }
        }
        return NONE;
    }

    static boolean visible(ClientLevel level, BlockState state, BlockPos pos) {
        return !state.isAir() && state.getMapColor(level, pos) != MapColor.NONE;
    }
}

package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.compat.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Light Overlay: markiert jede Bodenflaeche in der Naehe mit einem Kreuz.
 * Rot = hier koennen jederzeit Monster spawnen, Gelb = nur nachts, Gruen = hier nie.
 * Es zaehlen dieselben Regeln wie beim Spawnen (Untergrund, Platz, Licht).
 */
public final class LightOverlay {
    private LightOverlay() {}

    public static final int ALWAYS = 0xFFFF4D4D;
    public static final int NIGHT = 0xFFFFC53D;
    public static final int SAFE = 0xFF3DDC74;

    /** Waehlbare Tasten; 0 = keine */
    public static final int[] KEYS = {InputConstants.KEY_F7, InputConstants.KEY_F9, InputConstants.KEY_H, InputConstants.KEY_J,
            InputConstants.KEY_K, InputConstants.KEY_N, InputConstants.KEY_B, InputConstants.KEY_R, 0};
    public static final String[] KEY_NAMES = {"F7", "F9", "H", "J", "K", "N", "B", "R", "Keine"};

    private static final int[] RADII = {8, 16, 24, 32};
    public static final String[] RADIUS_NAMES = {"8 Blöcke", "16 Blöcke", "24 Blöcke", "32 Blöcke"};

    private static final int HEIGHT = 10;
    private static final int LIMIT = 6000;
    private static final int EVERY_TICKS = 8;

    /** Eine markierte Flaeche: Ecke des Blocks und Hoehe der Oberseite */
    public record Mark(int x, double y, int z, int color) {}

    private static List<Mark> marks = List.of();
    private static boolean keyWasDown;
    private static int wait;

    public static List<Mark> marks() {
        Minecraft mc = Minecraft.getInstance();
        return DeuConfig.get().lightOverlay && mc.level != null ? marks : List.of();
    }

    public static void tick(Minecraft mc) {
        DeuConfig cfg = DeuConfig.get();
        boolean down = cfg.lightKey != 0 && mc.player != null && mc.gui.screen() == null
                && Platform.keyDown(cfg.lightKey) && !Platform.keyDown(InputConstants.KEY_F3);
        if (down && !keyWasDown) {
            cfg.lightOverlay = !cfg.lightOverlay;
            DeuConfig.save();
            wait = 0;
        }
        keyWasDown = down;
        if (!cfg.lightOverlay || mc.level == null || mc.player == null) {
            marks = List.of();
            wait = 0;
            return;
        }
        if (--wait > 0) return;
        wait = EVERY_TICKS;
        marks = scan(mc.level, mc.player.blockPosition(), RADII[Math.floorMod(cfg.lightRadius, RADII.length)], cfg.lightSafe);
    }

    private static List<Mark> scan(ClientLevel level, BlockPos center, int radius, boolean withSafe) {
        // so dunkel muss es durch Bloecke sein; im Nether genuegt maessiges Licht nicht
        int blockLimit = level.dimensionType().monsterSpawnBlockLightLimit();
        if (blockLimit >= 15) blockLimit = 7;
        boolean sky = level.dimensionType().hasSkyLight();
        List<Mark> found = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - radius; x <= center.getX() + radius; x++) {
            for (int z = center.getZ() - radius; z <= center.getZ() + radius; z++) {
                for (int y = center.getY() - HEIGHT; y <= center.getY() + HEIGHT; y++) {
                    below.set(x, y - 1, z);
                    BlockState ground = level.getBlockState(below);
                    if (ground.isAir()) continue;
                    VoxelShape shape = ground.getCollisionShape(level, below);
                    if (shape.isEmpty()) continue;
                    double top = shape.max(Direction.Axis.Y);
                    if (top > 1) continue; // Zaeune und Mauern: darauf steht niemand
                    pos.set(x, y, z);
                    BlockState here = level.getBlockState(pos);
                    if (!here.getFluidState().isEmpty() || !here.getCollisionShape(level, pos).isEmpty()) continue;
                    boolean spawns = SpawnPlacementTypes.ON_GROUND.isSpawnPositionOk(level, pos, EntityTypes.ZOMBIE)
                            && level.getBrightness(LightLayer.BLOCK, pos) <= blockLimit
                            && level.noCollision(EntityTypes.ZOMBIE.getSpawnAABB(x + 0.5, y, z + 0.5))
                            && !level.getBiome(pos).is(Biomes.MUSHROOM_FIELDS);
                    if (spawns) {
                        // mit viel Himmelslicht erst, wenn es dunkel wird
                        found.add(new Mark(x, y - 1 + top, z, sky && level.getBrightness(LightLayer.SKY, pos) > 7 ? NIGHT : ALWAYS));
                    } else if (withSafe) {
                        found.add(new Mark(x, y - 1 + top, z, SAFE));
                    }
                }
            }
        }
        if (found.size() > LIMIT) {
            found.sort(Comparator.comparingDouble(m -> center.distToCenterSqr(m.x() + 0.5, m.y(), m.z() + 0.5)));
            return new ArrayList<>(found.subList(0, LIMIT));
        }
        return found;
    }
}

package eu.deusmp.deucore.compat;

import net.minecraft.world.item.DyeColor;

/** Die Farben der Farbstoffe (ab 26.4 hat DyeColor selbst keine mehr) */
public final class DyeColors {
    private DyeColors() {}

    private static final int[] COLORS = {0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
            0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21};

    public static int of(DyeColor color) {
        return 0xFF000000 | COLORS[Math.floorMod(color.getId(), COLORS.length)];
    }
}

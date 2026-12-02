package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.compat.Platform;
import net.minecraft.client.Minecraft;

/**
 * Fullbright: alles ist hell. Nur die Lichtberechnung wird veraendert (siehe FullbrightMixin), der Spieler
 * bekommt keine Wirkung. Mit der eigenen Taste (Standard: G) schaltet man im Spiel um.
 */
public final class Fullbright {
    private Fullbright() {}

    /** Waehlbare Tasten; 0 = keine */
    public static final int[] KEYS = {InputConstants.KEY_G, InputConstants.KEY_H, InputConstants.KEY_J, InputConstants.KEY_K,
            InputConstants.KEY_N, InputConstants.KEY_B, InputConstants.KEY_V, InputConstants.KEY_R, 0};
    public static final String[] KEY_NAMES = {"G", "H", "J", "K", "N", "B", "V", "R", "Keine"};

    private static boolean keyWasDown;

    /** jeden Client-Tick: Taste ausserhalb von Menues schaltet um */
    public static void tick(Minecraft mc) {
        DeuConfig cfg = DeuConfig.get();
        // mit gehaltenem F3 gehoert die Taste zu Minecrafts Test-Kuerzeln (F3+G zeigt Chunk-Grenzen)
        boolean down = cfg.fullbrightKey != 0 && mc.player != null && mc.gui.screen() == null
                && Platform.keyDown(cfg.fullbrightKey) && !Platform.keyDown(InputConstants.KEY_F3);
        if (down && !keyWasDown) {
            cfg.fullbright = !cfg.fullbright;
            DeuConfig.save();
        }
        keyWasDown = down;
    }
}

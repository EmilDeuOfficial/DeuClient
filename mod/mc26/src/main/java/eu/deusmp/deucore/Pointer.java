package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Der Mauszeiger wird zur Hand, wenn er ueber etwas Anklickbarem steht. */
public final class Pointer {
    private Pointer() {}

    public static void hand(GuiGraphicsExtractor g) {
        g.requestCursor(CursorTypes.POINTING_HAND);
    }
}

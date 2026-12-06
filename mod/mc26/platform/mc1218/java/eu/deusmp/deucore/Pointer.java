package eu.deusmp.deucore;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Vor Minecraft 1.21.9 gibt es den Zeiger als Hand nicht. */
public final class Pointer {
    private Pointer() {}

    public static void hand(GuiGraphicsExtractor g) {}
}

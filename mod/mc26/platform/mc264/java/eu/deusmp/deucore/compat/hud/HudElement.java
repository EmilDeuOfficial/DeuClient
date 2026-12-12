package eu.deusmp.deucore.compat.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Ein HUD-Teil wie bisher: mit Zeichenflaeche und Zeit */
@FunctionalInterface
public interface HudElement {
    void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta);
}

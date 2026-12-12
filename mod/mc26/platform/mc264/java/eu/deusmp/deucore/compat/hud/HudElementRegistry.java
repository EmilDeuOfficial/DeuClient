package eu.deusmp.deucore.compat.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.function.UnaryOperator;

/** Reicht an Fabrics HUD-Registry weiter, die ab 26.4 die Zeit nicht mehr mitgibt. */
public final class HudElementRegistry {
    private HudElementRegistry() {}

    private static net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement wrap(HudElement element) {
        return (GuiGraphicsExtractor g) -> element.extractRenderState(g, g.deltaTracker());
    }

    public static void attachElementBefore(Identifier vanilla, Identifier id, HudElement element) {
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementBefore(vanilla, id, wrap(element));
    }

    public static void attachElementAfter(Identifier vanilla, Identifier id, HudElement element) {
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementAfter(vanilla, id, wrap(element));
    }

    public static void replaceElement(Identifier vanilla, UnaryOperator<HudElement> replacement) {
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(vanilla,
                original -> wrap(replacement.apply((g, delta) -> original.extractRenderState(g))));
    }
}

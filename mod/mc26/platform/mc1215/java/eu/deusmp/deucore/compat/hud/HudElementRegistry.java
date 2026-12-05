package eu.deusmp.deucore.compat.hud;

import net.fabricmc.fabric.api.client.rendering.v1.HudLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.IdentifiedLayer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.function.UnaryOperator;

/** Bis 1.21.5 heissen die HUD-Ebenen der Fabric-API anders: gleiche Aufrufe wie in neueren Versionen. */
public final class HudElementRegistry {
    private HudElementRegistry() {}

    @FunctionalInterface
    public interface Element {
        void render(GuiGraphics g, DeltaTracker delta);
    }

    public static void attachElementBefore(ResourceLocation vanilla, ResourceLocation id, Element element) {
        if (vanilla.equals(VanillaHudElements.FOOD_BAR)) {
            BEFORE_FOOD.add(element);
            return;
        }
        HudLayerRegistrationCallback.EVENT.register(layers ->
                layers.attachLayerBefore(vanilla, IdentifiedLayer.of(id, element::render)));
    }

    private static final java.util.List<Element> BEFORE_FOOD = new java.util.ArrayList<>(), AFTER_FOOD = new java.util.ArrayList<>(),
            AFTER_HEALTH = new java.util.ArrayList<>();

    /** nur an den Leisten fuer Hunger und Leben: FoodHudMixin ruft sie direkt dort auf */
    public static void attachElementAfter(ResourceLocation vanilla, ResourceLocation id, Element element) {
        if (vanilla.equals(VanillaHudElements.FOOD_BAR)) AFTER_FOOD.add(element);
        else if (vanilla.equals(VanillaHudElements.HEALTH_BAR)) AFTER_HEALTH.add(element);
        else throw new IllegalArgumentException("nicht unterstuetzt: " + vanilla);
    }

    public static void beforeFood(GuiGraphics g) {
        BEFORE_FOOD.forEach(e -> e.render(g, null));
    }

    public static void afterFood(GuiGraphics g) {
        AFTER_FOOD.forEach(e -> e.render(g, null));
    }

    public static void afterHealth(GuiGraphics g) {
        AFTER_HEALTH.forEach(e -> e.render(g, null));
    }

    public static void replaceElement(ResourceLocation vanilla, UnaryOperator<Element> replacement) {
        HudLayerRegistrationCallback.EVENT.register(layers -> layers.replaceLayer(vanilla, original -> {
            Element element = replacement.apply(original::render);
            return IdentifiedLayer.of(original.id(), element::render);
        }));
    }
}

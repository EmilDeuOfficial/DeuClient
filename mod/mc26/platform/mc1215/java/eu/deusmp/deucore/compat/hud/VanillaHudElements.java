package eu.deusmp.deucore.compat.hud;

import net.fabricmc.fabric.api.client.rendering.v1.IdentifiedLayer;
import net.minecraft.resources.ResourceLocation;

public final class VanillaHudElements {
    private VanillaHudElements() {}

    public static final ResourceLocation CROSSHAIR = IdentifiedLayer.CROSSHAIR;
    public static final ResourceLocation BOSS_BAR = IdentifiedLayer.BOSS_BAR;
    public static final ResourceLocation STATUS_EFFECTS = IdentifiedLayer.STATUS_EFFECTS;
    public static final ResourceLocation FOOD_BAR = ResourceLocation.withDefaultNamespace("food_bar");
    public static final ResourceLocation HEALTH_BAR = ResourceLocation.withDefaultNamespace("health_bar");
}

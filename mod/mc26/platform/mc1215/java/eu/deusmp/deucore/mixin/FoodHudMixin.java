package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.compat.hud.HudElementRegistry;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bis 1.21.5 kennt die Fabric-API die Leisten fuer Hunger und Leben nicht einzeln: Zusaetze haengen direkt daran. */
@Mixin(Gui.class)
public class FoodHudMixin {
    @Inject(method = "renderFood", at = @At("HEAD"))
    private void deucore$underFood(GuiGraphics g, Player player, int y, int right, CallbackInfo ci) {
        HudElementRegistry.beforeFood(g);
    }

    @Inject(method = "renderFood", at = @At("TAIL"))
    private void deucore$overFood(GuiGraphics g, Player player, int y, int right, CallbackInfo ci) {
        HudElementRegistry.afterFood(g);
    }

    @Inject(method = "renderHearts", at = @At("TAIL"))
    private void deucore$overHearts(GuiGraphics g, Player player, int x, int y, int rowHeight, int regenerating, float max, int last,
                                    int health, int absorption, boolean blinking, CallbackInfo ci) {
        HudElementRegistry.afterHealth(g);
    }
}

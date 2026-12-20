package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ClientFont;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Namensschilder in der Minecraft-Schrift: in der Welt werden sie stark vergroessert, dort ist die DeuClient-Schrift
 * zu niedrig aufgeloest und wirkt ausgefranst. Das Deu-Logo davor behaelt seine eigene Schrift.
 */
@Mixin(EntityRenderer.class)
public abstract class NameTagFontMixin {
    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
    private void deucore$nameTagFont(Entity entity, CallbackInfoReturnable<Component> cir) {
        cir.setReturnValue(ClientFont.motd(cir.getReturnValue()));
    }
}

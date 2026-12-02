package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.cosmetics.Cosmetics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Bis 1.21.1: ein DeuClient-Cape wird auch gezeigt, wenn "Umhang" in den Skin-Einstellungen aus ist (wie in neueren Versionen). */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {
    @Redirect(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;isModelPartShown(Lnet/minecraft/world/entity/player/PlayerModelPart;)Z"))
    private boolean deucore$showCape(AbstractClientPlayer player, PlayerModelPart part) {
        return player.isModelPartShown(part) || !Cosmetics.loadoutFor(player.getUUID()).cape().isEmpty();
    }
}

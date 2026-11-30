package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.ItemPhysics;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Physics fuer 1.21 und 1.21.1: der Renderer bekommt hier noch die Entity selbst (siehe ItemPhysics). */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
    /** Direkt vor dem Zeichnen: Schweben und Drehen von Minecraft durch die Lage der Item Physics ersetzen */
    @Inject(method = "render",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemEntityRenderer;renderMultipleFromCount(Lnet/minecraft/client/renderer/entity/ItemRenderer;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/resources/model/BakedModel;ZLnet/minecraft/util/RandomSource;)V"))
    private void deucore$physics(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) ItemEntity entity,
                                 @Local(argsOnly = true, ordinal = 1) float partial, @Local BakedModel model) {
        if (!DeuConfig.get().itemPhysics) return;
        int mode = entity.onGround() ? ItemPhysics.GROUND : entity.isInWater() ? ItemPhysics.WATER : ItemPhysics.AIR;
        ItemPhysics.apply(pose, ItemPhysics.mark(entity.bobOffs, mode), entity.tickCount + partial, model.isGui3d());
    }
}

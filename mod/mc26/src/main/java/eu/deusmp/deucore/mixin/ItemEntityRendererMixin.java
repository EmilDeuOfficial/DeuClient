package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.ItemPhysics;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Physics: Gegenstaende am Boden liegen, statt zu schweben (siehe ItemPhysics). */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
    /** Zustand des Items (Boden, Wasser, Luft) beim Auslesen merken - beim Zeichnen gibt es die Entity nicht mehr */
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"))
    private void deucore$markState(ItemEntity entity, ItemEntityRenderState state, float partial, CallbackInfo ci) {
        if (!DeuConfig.get().itemPhysics) return;
        int mode = entity.onGround() ? ItemPhysics.GROUND : entity.isInWater() ? ItemPhysics.WATER : ItemPhysics.AIR;
        state.bobOffset = ItemPhysics.mark(state.bobOffset, mode);
    }

    /** Direkt vor dem Zeichnen: Schweben und Drehen von Minecraft durch die Lage der Item Physics ersetzen */
    @Inject(method = "submit",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemEntityRenderer;submitMultipleFromCount(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/ItemClusterRenderState;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/phys/AABB;)V"))
    private void deucore$physics(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) ItemEntityRenderState state) {
        if (!DeuConfig.get().itemPhysics) return;
        ItemPhysics.apply(pose, state.bobOffset, state.ageInTicks, state.item.usesBlockLight());
    }
}

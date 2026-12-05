package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import eu.deusmp.deucore.LowView;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Shield: den Schild in der Hand weiter unten zeichnen, auch beim Blocken. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class LowShieldMixin {
    private static final String HAND = "submitArmWithItem";

    @Inject(method = HAND, at = @At("HEAD"), cancellable = true)
    private void deucore$lower(CallbackInfo ci, @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) PoseStack pose) {
        if (!stack.is(Items.SHIELD)) return;
        if (LowView.shieldHidden()) {
            ci.cancel();
            return;
        }
        pose.pushPose();
        pose.translate(0f, -LowView.shield(), 0f);
    }

    @Inject(method = HAND, at = @At("RETURN"))
    private void deucore$restore(CallbackInfo ci, @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) PoseStack pose) {
        if (stack.is(Items.SHIELD)) pose.popPose();
    }
}

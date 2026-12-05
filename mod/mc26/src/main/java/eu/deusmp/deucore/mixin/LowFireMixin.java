package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import eu.deusmp.deucore.LowView;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Fire: das Feuer vor den Augen weiter unten zeichnen. */
@Mixin(ScreenEffectRenderer.class)
public abstract class LowFireMixin {
    private static final String FIRE = "submitFire";

    @Inject(method = FIRE, at = @At("HEAD"), cancellable = true)
    private static void deucore$lower(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        if (LowView.fireHidden()) {
            ci.cancel();
            return;
        }
        pose.pushPose();
        pose.translate(0f, -LowView.fire(), 0f);
    }

    @Inject(method = FIRE, at = @At("RETURN"))
    private static void deucore$restore(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose) {
        pose.popPose();
    }
}

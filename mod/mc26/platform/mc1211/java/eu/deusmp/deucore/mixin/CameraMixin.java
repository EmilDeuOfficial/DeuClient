package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Zoom;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom bis 1.21.1: das Sichtfeld ist hier noch eine Zahl mit doppelter Genauigkeit. */
@Mixin(GameRenderer.class)
public abstract class CameraMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void deucore$zoom(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Double> cir) {
        if (!useFovSetting) return; // die Hand behaelt ihr Sichtfeld
        float factor = Zoom.currentFactor(partialTick);
        if (factor > 1.001f) cir.setReturnValue(cir.getReturnValue() / factor);
        Zoom.seenFov = cir.getReturnValue().floatValue();
    }
}

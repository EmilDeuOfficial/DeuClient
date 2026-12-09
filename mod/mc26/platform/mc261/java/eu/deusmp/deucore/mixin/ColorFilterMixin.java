package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ColorFilter;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bildfilter: wirkt auf das fertige Bild, nachdem Welt und Oberflaeche gezeichnet sind. */
@Mixin(GameRenderer.class)
public abstract class ColorFilterMixin {
    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", shift = At.Shift.AFTER))
    private void deucore$colorFilter(DeltaTracker delta, boolean advance, CallbackInfo ci) {
        ColorFilter.apply();
    }
}

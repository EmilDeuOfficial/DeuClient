package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Sky;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Eigenes Abendrot in 1.21.1: Farbe und Staerke sind ein Feld aus vier Zahlen, oder null am Tag. */
@Mixin(DimensionSpecialEffects.class)
public abstract class SunsetMixin {
    @Inject(method = "getSunriseColor", at = @At("RETURN"), cancellable = true)
    private void deucore$sunset(float timeOfDay, float partial, CallbackInfoReturnable<float[]> cir) {
        cir.setReturnValue(Sky.sunsetArray(cir.getReturnValue()));
    }
}

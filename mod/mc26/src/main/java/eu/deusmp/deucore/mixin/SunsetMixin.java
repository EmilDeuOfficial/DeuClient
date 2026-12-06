package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Sky;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Eigenes Abendrot bis 1.21.10: Farbe und Staerke kommen aus der Himmelsart der Dimension. */
@Mixin(DimensionSpecialEffects.class)
public abstract class SunsetMixin {
    @Inject(method = "getSunriseOrSunsetColor", at = @At("RETURN"), cancellable = true)
    private void deucore$sunset(float timeOfDay, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(Sky.sunset(cir.getReturnValue()));
    }
}

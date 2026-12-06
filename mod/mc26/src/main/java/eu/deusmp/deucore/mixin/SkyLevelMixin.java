package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Sky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Eigener Himmel bis 1.21.10: Himmels-, Wolkenfarbe und Sterne fragt das Spiel bei der Welt ab. */
@Mixin(ClientLevel.class)
public abstract class SkyLevelMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void deucore$sky(Vec3 pos, float partial, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(Sky.sky(cir.getReturnValue()));
    }

    @Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
    private void deucore$clouds(float partial, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(Sky.clouds(cir.getReturnValue()));
    }

    @Inject(method = "getStarBrightness", at = @At("RETURN"), cancellable = true)
    private void deucore$stars(float partial, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(Sky.stars(cir.getReturnValue()));
    }
}

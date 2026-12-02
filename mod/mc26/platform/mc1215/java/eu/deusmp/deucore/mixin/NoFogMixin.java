package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.NoFog;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NoFog 1.21.2 bis 1.21.5: den Nebel der Landschaft weit nach hinten schieben. */
@Mixin(FogRenderer.class)
public abstract class NoFogMixin {
    @Inject(method = "setupFog", at = @At("RETURN"), cancellable = true)
    private static void deucore$clear(Camera camera, FogRenderer.FogMode mode, Vector4f color, float distance, boolean thick, float partial,
                                      CallbackInfoReturnable<FogParameters> cir) {
        if (mode != FogRenderer.FogMode.FOG_TERRAIN || !NoFog.removes(camera.getFluidInCamera())) return;
        FogParameters old = cir.getReturnValue();
        cir.setReturnValue(new FogParameters(NoFog.FAR, NoFog.FAR * 2f, old.shape(), old.red(), old.green(), old.blue(), old.alpha()));
    }
}

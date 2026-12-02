package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import eu.deusmp.deucore.NoFog;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NoFog 1.21 und 1.21.1: den Nebel der Landschaft weit nach hinten schieben. */
@Mixin(FogRenderer.class)
public abstract class NoFogMixin {
    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void deucore$clear(Camera camera, FogRenderer.FogMode mode, float distance, boolean thick, float partial, CallbackInfo ci) {
        if (mode != FogRenderer.FogMode.FOG_TERRAIN || !NoFog.removes(camera.getFluidInCamera())) return;
        RenderSystem.setShaderFogStart(NoFog.FAR);
        RenderSystem.setShaderFogEnd(NoFog.FAR * 2f);
    }
}

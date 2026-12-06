package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Sky;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eigener Himmel ab 26.3: der Himmel wird vor dem Zeichnen in einem Zustand gesammelt, den wir hier abaendern. */
@Mixin(SkyRenderer.class)
public abstract class SkyStateMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void deucore$sky(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
        state.skyColor = Sky.sky(state.skyColor);
        state.sunriseAndSunsetColor = Sky.sunset(state.sunriseAndSunsetColor);
        state.starBrightness = Sky.stars(state.starBrightness);
    }
}

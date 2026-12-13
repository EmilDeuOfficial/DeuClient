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

/** Eigener Himmel in 1.21.11 bis 26.2: wie ab 26.3, nur sind die Farben noch Zahlen. */
@Mixin(SkyRenderer.class)
public abstract class SkyStateMixin {
    // geteilt geschrieben: die Umbenennung fuer 1.21.11 ("extractRenderState" wird "render") darf hier nicht greifen
    @Inject(method = "extract" + "RenderState", at = @At("TAIL"))
    private void deucore$sky(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
        state.skyColor = Sky.sky(state.skyColor);
        state.sunriseAndSunsetColor = Sky.sunset(state.sunriseAndSunsetColor);
        state.starBrightness = Sky.stars(state.starBrightness);
    }
}

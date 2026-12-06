package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.SkyPackDraw;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Himmel aus Resourcepacks: die Ebenen kommen hinter Sonne, Mond und Sterne, wie bei OptiFine. */
@Mixin(SkyRenderer.class)
public abstract class SkyPackMixin {
    /** Die Grafiken muessen vor dem Zeichnen geladen sein: waehrend des Zeichnens darf nichts hochgeladen werden */
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void deucore$packPrepare(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
        DeuConfig cfg = DeuConfig.get();
        if (cfg.skyOn && cfg.skyPacks) SkyPackDraw.prepare(level);
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"))
    private void deucore$packSky(RenderPass pass, PoseStack pose, float sunAngle, float moonAngle, float starAngle,
                                 MoonPhase phase, float rainBrightness, float starBrightness, CallbackInfo ci) {
        DeuConfig cfg = DeuConfig.get();
        if (cfg.skyOn && cfg.skyPacks) SkyPackDraw.draw(pass, pose, sunAngle, rainBrightness);
    }
}

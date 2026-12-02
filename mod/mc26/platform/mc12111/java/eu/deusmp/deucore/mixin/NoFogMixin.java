package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import eu.deusmp.deucore.NoFog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NoFog 1.21.6 bis 1.21.11: die Nebel-Werte aendern, kurz bevor sie an die Grafikkarte gehen. */
@Mixin(FogRenderer.class)
public abstract class NoFogMixin {
    @Unique
    private static boolean deucore$noFog() {
        return NoFog.removes(Minecraft.getInstance().gameRenderer.mainCamera().getFluidInCamera());
    }

    @Inject(method = "setupFog", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getDevice()Lcom/mojang/blaze3d/systems/GpuDevice;"))
    private void deucore$clear(CallbackInfoReturnable<Vector4f> cir, @Local FogData fog) {
        if (!deucore$noFog()) return;
        fog.environmentalStart = NoFog.FAR;
        fog.environmentalEnd = NoFog.FAR * 2f;
        fog.renderDistanceStart = NoFog.FAR;
        fog.renderDistanceEnd = NoFog.FAR * 2f;
    }
}

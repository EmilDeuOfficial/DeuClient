package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.NoFog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NoFog ab 26.1: die fertigen Nebel-Werte weit nach hinten schieben. */
@Mixin(FogRenderer.class)
public abstract class NoFogMixin {
    @Unique
    private static boolean deucore$noFog() {
        return NoFog.removes(Minecraft.getInstance().gameRenderer.mainCamera().getFluidInCamera());
    }

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void deucore$clear(CallbackInfoReturnable<FogData> cir) {
        if (!deucore$noFog()) return;
        FogData fog = cir.getReturnValue();
        fog.environmentalStart = NoFog.FAR;
        fog.environmentalEnd = NoFog.FAR * 2f;
        fog.renderDistanceStart = NoFog.FAR;
        fog.renderDistanceEnd = NoFog.FAR * 2f;
    }
}

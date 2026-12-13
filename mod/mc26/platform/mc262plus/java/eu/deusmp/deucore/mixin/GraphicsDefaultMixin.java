package eu.deusmp.deucore.mixin;

import net.minecraft.client.Options;
import net.minecraft.client.PreferredGraphicsApi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ab 26.2: Vulkan bevorzugen, wenn nichts anderes gewaehlt ist. Minecraft setzt die Einstellung beim Wechsel auf eine
 * neuere Version selbst wieder auf "Standard" zurueck; wer OpenGL waehlt, behaelt OpenGL.
 */
@Mixin(Options.class)
public abstract class GraphicsDefaultMixin {
    @Shadow private PreferredGraphicsApi preferredGraphicsBackendFromStartup;

    @Inject(method = "load", at = @At("TAIL"))
    private void deucore$vulkan(CallbackInfo ci) {
        Options self = (Options) (Object) this;
        if (self.preferredGraphicsBackend().get() != PreferredGraphicsApi.DEFAULT) return;
        self.preferredGraphicsBackend().set(PreferredGraphicsApi.VULKAN);
        this.preferredGraphicsBackendFromStartup = PreferredGraphicsApi.VULKAN;
    }
}

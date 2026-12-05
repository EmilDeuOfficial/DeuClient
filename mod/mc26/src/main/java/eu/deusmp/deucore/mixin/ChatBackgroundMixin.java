package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.compat.ChatDrawing;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Merken, dass gerade der Chat zeichnet (siehe ChatFillMixin). */
@Mixin(ChatComponent.class)
public abstract class ChatBackgroundMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void deucore$begin(CallbackInfo ci) {
        ChatDrawing.active = true;
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void deucore$end(CallbackInfo ci) {
        ChatDrawing.active = false;
    }
}

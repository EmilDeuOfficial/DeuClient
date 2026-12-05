package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ChatSeeThrough;
import eu.deusmp.deucore.compat.ChatDrawing;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flaechen, die der Chat zeichnet, ueber HUD-Elementen durchsichtiger. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class ChatFillMixin {
    @Inject(method = "fill(IIIII)V", at = @At("HEAD"), cancellable = true)
    private void deucore$seeThrough(int x0, int y0, int x1, int y1, int color, CallbackInfo ci) {
        if (!ChatDrawing.active) return;
        ChatDrawing.active = false; // die eigenen Flaechen gehen den normalen Weg
        try {
            if (ChatSeeThrough.fill((GuiGraphicsExtractor) (Object) this, x0, y0, x1, y1, color)) ci.cancel();
        } finally {
            ChatDrawing.active = true;
        }
    }
}

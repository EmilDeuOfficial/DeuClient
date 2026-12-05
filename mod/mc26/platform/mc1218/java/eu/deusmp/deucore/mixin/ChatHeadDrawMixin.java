package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ChatHeadStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.21.6 bis 1.21.8: Koepfe an Chatzeilen zeichnen. */
@Mixin(GuiGraphics.class)
public abstract class ChatHeadDrawMixin {
    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"))
    private void deucore$head(Font font, FormattedCharSequence line, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        ChatHeadStyle.draw((GuiGraphics) (Object) this, line, x, y, color);
    }
}

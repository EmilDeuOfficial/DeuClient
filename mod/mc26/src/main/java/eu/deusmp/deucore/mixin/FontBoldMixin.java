package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ClientFont;
import eu.deusmp.deucore.screen.Ui;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Fett: die fette DeuClient-Schrift statt Minecrafts doppelt versetztem Zeichnen, das bei glatten Zeichen verschwimmt. */
@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
public abstract class FontBoldMixin {
    @ModifyVariable(method = "accept(ILnet/minecraft/network/chat/Style;I)Z", at = @At("HEAD"), argsOnly = true)
    private Style deucore$bold(Style style) {
        if (!ClientFont.active || ClientFont.suspended || !style.isBold() || !FontDescription.DEFAULT.equals(style.getFont())) return style;
        return style.withBold(false).withFont(Ui.uiBoldFont());
    }
}

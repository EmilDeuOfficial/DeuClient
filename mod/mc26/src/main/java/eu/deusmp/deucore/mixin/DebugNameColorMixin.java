package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Theme;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Logo und Name in der F3-Zeile in der Themefarbe. F3 kennt nur reinen Text mit den 16 Farbcodes, und jede Version
 * zeichnet ihn anders: darum wird erst beim Zerlegen der Zeile gefaerbt, das ist ueberall gleich. Erkannt wird die
 * Zeile am Logo-Zeichen; gefaerbt wird alles vor dem Trennstrich.
 */
@Mixin(StringDecomposer.class)
public abstract class DebugNameColorMixin {
    @ModifyVariable(method = "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            at = @At("HEAD"), argsOnly = true)
    private static FormattedCharSink deucore$themed(FormattedCharSink sink, String text) {
        if (text.indexOf('\uf8de') < 0) return sink;
        int bar = text.indexOf('|');
        int color = Theme.c(0xFF2EFF7A) & 0xFFFFFF;
        return (index, style, codePoint) -> sink.accept(index, index < bar ? style.withColor(color) : style, codePoint);
    }
}

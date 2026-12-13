package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ClientFont;
import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Standardschrift gegen die DeuClient-Schrift tauschen (siehe {@link ClientFont}). */
@Mixin(Font.class)
public abstract class FontSwapMixin {
    @ModifyVariable(method = "getGlyphSource", at = @At("HEAD"), argsOnly = true)
    private FontDescription deucore$client(FontDescription font) {
        return ClientFont.active && !ClientFont.suspended && FontDescription.DEFAULT.equals(font) ? Ui.uiFont() : font;
    }
}

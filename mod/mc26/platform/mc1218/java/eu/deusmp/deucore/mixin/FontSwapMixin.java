package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ClientFont;
import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Standardschrift gegen die DeuClient-Schrift tauschen (bis 1.21.8 sind Schriften einfache Namen). */
@Mixin(Font.class)
public abstract class FontSwapMixin {
    @ModifyVariable(method = "getFontSet", at = @At("HEAD"), argsOnly = true)
    private ResourceLocation deucore$client(ResourceLocation font) {
        return ClientFont.active && !ClientFont.suspended && Style.DEFAULT_FONT.equals(font) ? Ui.uiFont() : font;
    }
}

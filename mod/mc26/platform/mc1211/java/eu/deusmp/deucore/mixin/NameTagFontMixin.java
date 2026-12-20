package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ClientFont;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Namensschilder in der Minecraft-Schrift (1.21 / 1.21.1 zeichnen sie noch direkt mit dem Namen als Argument). */
@Mixin(EntityRenderer.class)
public abstract class NameTagFontMixin {
    @ModifyVariable(method = "renderNameTag", at = @At("HEAD"), argsOnly = true)
    private Component deucore$nameTagFont(Component name) {
        return ClientFont.motd(name);
    }
}

package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuRender;
import net.minecraft.client.gui.screens.FaviconTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Welt- und Server-Icons mit abgerundeten Ecken (Alpha-Maske mit 4x4-Supersampling, glatte Kanten). */
@Mixin(FaviconTexture.class)
public abstract class FaviconTextureMixin {
    @ModifyVariable(method = "upload", at = @At("HEAD"), argsOnly = true)
    private NativeImage deucore$round(NativeImage image) {
        return DeuRender.roundCorners(image);
    }
}

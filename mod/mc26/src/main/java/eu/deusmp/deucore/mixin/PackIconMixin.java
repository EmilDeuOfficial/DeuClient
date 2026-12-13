package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuRender;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Bilder der Resourcepacks mit runden Ecken, wie die der Server und Welten. */
@Mixin(PackSelectionScreen.class)
public abstract class PackIconMixin {
    @ModifyExpressionValue(method = "loadPackIcon", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/NativeImage;read(Ljava/io/InputStream;)Lcom/mojang/blaze3d/platform/NativeImage;"))
    private NativeImage deucore$round(NativeImage image) {
        return DeuRender.roundCorners(image);
    }
}

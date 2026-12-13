package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Mod Menu: die Bilder der Mods mit runden Ecken, wie die der Welten, Server und Packs. */
@Pseudo
@Mixin(targets = "com.terraformersmc.modmenu.util.mod.fabric.FabricIconHandler", remap = false)
public abstract class ModMenuIconMixin {
    @ModifyExpressionValue(method = "createIcon", require = 0, at = @At(value = "INVOKE", remap = true,
            target = "Lcom/mojang/blaze3d/platform/NativeImage;read(Ljava/io/InputStream;)Lcom/mojang/blaze3d/platform/NativeImage;"))
    private NativeImage deucore$round(NativeImage image) {
        return DeuRender.roundSharp(image);
    }
}

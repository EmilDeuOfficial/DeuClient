package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.Theme;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Themefarbe fuer ersetzte Oberflaechen-Sprites (Reiter, Scrollbalken, Rahmen) und Dark Mode fuer Behaelter und Schnellleiste. */
@Mixin(SpriteContents.class)
public abstract class ThemeSpriteMixin {
    @Shadow @Final @Mutable NativeImage originalImage;
    @Shadow @Final @Mutable int width;
    @Shadow @Final @Mutable int height;
    @Shadow NativeImage[] byMipLevel;

    @Inject(method = "<init>(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/resources/metadata/animation/FrameSize;"
            + "Lcom/mojang/blaze3d/platform/NativeImage;Ljava/util/Optional;Ljava/util/List;Ljava/util/Optional;)V", at = @At("RETURN"))
    private void deucore$theme(Identifier name, net.minecraft.client.resources.metadata.animation.FrameSize size, NativeImage image,
                               java.util.Optional<?> animation, java.util.List<?> metadata, java.util.Optional<?> texture, CallbackInfo ci) {
        NativeImage next = name.getPath().startsWith("block/") ? eu.deusmp.deucore.WorldTextures.loaded(name.getNamespace(), name.getPath(), image)
                : Theme.loaded(name.getNamespace(), "textures/gui/sprites/" + name.getPath() + ".png", image);
        if (next == image) return;
        // feiner aufgeloest (runde Ecken): das Sprite uebernimmt das neue Bild samt Groesse
        originalImage = next;
        byMipLevel[0] = next;
        width = next.getWidth();
        height = next.getHeight();
        image.close();
    }
}

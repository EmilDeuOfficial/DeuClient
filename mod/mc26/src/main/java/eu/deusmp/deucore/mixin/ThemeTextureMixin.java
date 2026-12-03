package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.Theme;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Themefarbe fuer ersetzte Einzeltexturen (Trennlinien, Fortschritte-Fenster) und Dark Mode fuer Behaelter. */
@Mixin(TextureContents.class)
public abstract class ThemeTextureMixin {
    @Inject(method = "load", at = @At("RETURN"), cancellable = true)
    private static void deucore$theme(ResourceManager manager, Identifier id, CallbackInfoReturnable<TextureContents> cir) {
        if (!Theme.wants(id.getNamespace(), id.getPath())) return;
        TextureContents contents = cir.getReturnValue();
        NativeImage next = Theme.loaded(id.getNamespace(), id.getPath(), contents.image());
        if (next == contents.image()) return;
        cir.setReturnValue(new TextureContents(next, contents.metadata()));
        contents.image().close();
    }
}

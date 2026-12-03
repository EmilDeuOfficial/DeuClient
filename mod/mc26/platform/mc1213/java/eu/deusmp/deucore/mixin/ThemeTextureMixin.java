package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.Theme;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.Closeable;
import java.lang.reflect.Field;

/** Bis 1.21.3: Themefarbe fuer ersetzte Oberflaechen-Texturen (die Bild-Klasse ist nicht oeffentlich). */
@Mixin(targets = "net.minecraft.client.renderer.texture.SimpleTexture$TextureImage")
public abstract class ThemeTextureMixin {
    @Inject(method = "load", at = @At("RETURN"))
    private static void deucore$theme(ResourceManager manager, ResourceLocation id, CallbackInfoReturnable<Closeable> cir) {
        if (!Theme.wants(id.getNamespace(), id.getPath())) return;
        Object loaded = cir.getReturnValue();
        try {
            // der Feldname ist im fertigen Spiel verschleiert: nach dem Typ suchen
            for (Field field : loaded.getClass().getDeclaredFields()) {
                if (field.getType() != NativeImage.class) continue;
                field.setAccessible(true);
                NativeImage image = (NativeImage) field.get(loaded);
                if (image == null) return;
                NativeImage next = Theme.loaded(id.getNamespace(), id.getPath(), image);
                if (next != image) {
                    field.set(loaded, next);
                    image.close();
                }
                return;
            }
        } catch (ReflectiveOperationException e) {
            // Bild liess sich nicht lesen: unveraendert lassen
        }
    }
}

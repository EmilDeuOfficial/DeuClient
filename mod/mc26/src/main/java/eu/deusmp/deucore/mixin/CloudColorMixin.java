package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import eu.deusmp.deucore.Sky;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Eigene Wolkenfarbe ab 26.1: der Zustand der Welt traegt die Farbe, die der Wolkenzeichner liest. */
@Mixin(LevelRenderer.class)
public abstract class CloudColorMixin {
    @ModifyExpressionValue(method = {"renderLevel", "render", "addMainPass", "prepareTranslucents"}, at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/state/level/LevelRenderState;cloudColor:I"))
    private int deucore$clouds(int color) {
        return Sky.clouds(color);
    }
}

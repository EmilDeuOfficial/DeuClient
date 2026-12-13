package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.DeuConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Der graue, eckige Schleier ueber einem Listenbild unter der Maus (Mod Menu und andere Listen) faellt weg:
 * das Zeichen darauf ist selbst abgerundet und dunkel genug.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class IconVeilMixin {
    @Inject(method = "fill(IIIII)V", at = @At("HEAD"), cancellable = true)
    private void deucore$veil(int x1, int y1, int x2, int y2, int color, CallbackInfo ci) {
        // nur genau dieser Schleier in Bildgroesse (32, in der kompakten Liste 19)
        if (color == 0xA0909090 && x2 - x1 == y2 - y1 && (x2 - x1 == 32 || x2 - x1 == 19) && DeuConfig.get().customButtons) ci.cancel();
    }
}

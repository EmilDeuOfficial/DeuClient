package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.DeuRender;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bis 1.21.1 malt das Spiel das Fach unter der Maus als weisse Flaeche: im Dark Mode rund und schwach wie ab 1.21.2. */
@Mixin(AbstractContainerScreen.class)
public abstract class SlotHighlightMixin {
    @Inject(method = "renderSlotHighlight(Lnet/minecraft/client/gui/GuiGraphics;III)V", at = @At("HEAD"), cancellable = true)
    private static void deucore$round(GuiGraphics g, int x, int y, int depth, CallbackInfo ci) {
        if (!DeuConfig.get().darkMode) return;
        g.pose().pushMatrix();
        g.pose().translateDepth(200f + depth); // ueber dem Item, unter den Hinweisen
        DeuRender.roundRect(g, x, y, 16, 16, 4, 0x2AFFFFFF);
        g.pose().popMatrix();
        ci.cancel();
    }
}

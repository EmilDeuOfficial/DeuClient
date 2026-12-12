package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Auswahl in Listen (bis 1.21.8 bekommt die Methode Oberkante, Breite und Hoehe der Zeile). */
@Mixin(AbstractSelectionList.class)
public abstract class SelectionListMixin {
    @Inject(method = "renderSelection", at = @At("HEAD"), cancellable = true)
    private void deucore$selection(GuiGraphics g, int top, int width, int height, int outer, int inner, CallbackInfo ci) {
        AbstractWidget list = (AbstractWidget) (Object) this;
        int x = list.getX() + (list.getWidth() - width) / 2;
        if (Ui.selection(g, this, x, top - 2, width, height + 4, outer == -1)) ci.cancel();
    }
}

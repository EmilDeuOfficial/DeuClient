package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Auswahl in Listen (Welten, Server, Packs ...): abgerundeter Rahmen in der Themefarbe statt des weissen Kastens. */
@Mixin(AbstractSelectionList.class)
public abstract class SelectionListMixin {
    @Inject(method = "extractSelection", at = @At("HEAD"), cancellable = true)
    private void deucore$selection(GuiGraphicsExtractor g, @Coerce Object entry, int color, CallbackInfo ci) {
        LayoutElement box = (LayoutElement) entry;
        if (Ui.selection(g, this, box.getX(), box.getY(), box.getWidth(), box.getHeight(), color == -1)) ci.cancel();
    }
}

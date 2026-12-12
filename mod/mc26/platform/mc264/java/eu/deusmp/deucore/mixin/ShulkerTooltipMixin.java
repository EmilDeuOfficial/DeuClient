package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ShulkerPreview;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ab 26.4 sind die Faecher eigene Widgets: die Vorschau wird nach dem ganzen Bildschirm gezeichnet, damit sie oben liegt
 * (Bildschirme mit Rezeptbuch gehen nicht ueber das Zeichnen von AbstractContainerScreen).
 */
@Mixin(Screen.class)
public abstract class ShulkerTooltipMixin {
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements()V"))
    private void deucore$contents(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!((Object) this instanceof AbstractContainerScreen<?> screen)) return;
        SlotWidget hovered = ((ContainerTweakAccessor) screen).deucore$hoveredSlot();
        if (hovered != null) ShulkerPreview.draw(g, hovered.slot().getItem(), g.mouseX(), g.mouseY());
    }
}

package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ShulkerPreview;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Behaelter-Vorschau anstelle des Tooltips. */
@Mixin(AbstractContainerScreen.class)
public abstract class ShulkerTooltipMixin {
    @Shadow protected Slot hoveredSlot;

    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void deucore$contents(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
        if (hoveredSlot != null && ShulkerPreview.draw(g, hoveredSlot.getItem(), mouseX, mouseY)) ci.cancel();
    }
}

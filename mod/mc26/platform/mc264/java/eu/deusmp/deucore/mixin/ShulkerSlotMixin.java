package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ShulkerPreview;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.inventory.Slot;

/** Kein normaler Tooltip, wo die Vorschau erscheint. */
@Mixin(SlotWidget.class)
public abstract class ShulkerSlotMixin {
    @Shadow
    public abstract Slot slot();

    @Inject(method = "extractTooltipForNextRenderPass", at = @At("HEAD"), cancellable = true)
    private void deucore$noTooltip(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (ShulkerPreview.applies(slot().getItem())) ci.cancel();
    }
}

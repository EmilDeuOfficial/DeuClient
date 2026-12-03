package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.InventoryTweaks;
import eu.deusmp.deucore.MouseTweaks;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Klicken und Ziehen im Inventar: Mouse Tweaks und Sortieren mit der mittleren Taste. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void deucore$pressed(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        if (event.button() == InputConstants.MOUSE_BUTTON_MIDDLE && InventoryTweaks.middleClick(self, event.x(), event.y())) {
            cir.setReturnValue(true);
            return;
        }
        MouseTweaks.pressed(self, event.x(), event.y(), event.button());
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void deucore$dragged(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (MouseTweaks.dragged((AbstractContainerScreen<?>) (Object) this, event.x(), event.y(), event.button())) cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"))
    private void deucore$released(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        MouseTweaks.released((AbstractContainerScreen<?>) (Object) this, event.button());
    }
}

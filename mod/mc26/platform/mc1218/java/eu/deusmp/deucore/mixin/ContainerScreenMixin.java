package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.InventoryTweaks;
import eu.deusmp.deucore.MouseTweaks;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Klicken und Ziehen im Inventar: Mouse Tweaks und Sortieren mit der mittleren Taste (bis 1.21.8 mit Zahlen). */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void deucore$pressed(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        if (button == InputConstants.MOUSE_BUTTON_MIDDLE && InventoryTweaks.middleClick(self, x, y)) {
            cir.setReturnValue(true);
            return;
        }
        MouseTweaks.pressed(self, x, y, button);
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void deucore$dragged(double x, double y, int button, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        if (MouseTweaks.dragged((AbstractContainerScreen<?>) (Object) this, x, y, button)) cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"))
    private void deucore$released(double x, double y, int button, CallbackInfoReturnable<Boolean> cir) {
        MouseTweaks.released((AbstractContainerScreen<?>) (Object) this, button);
    }
}

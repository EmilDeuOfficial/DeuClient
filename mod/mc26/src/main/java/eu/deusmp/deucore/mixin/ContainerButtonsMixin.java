package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.screen.SortButton;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Haengt die Sortier-Knoepfe an Inventare und Behaelter. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerButtonsMixin extends net.minecraft.client.gui.screens.Screen { // voll ausgeschrieben: nicht umbenennen
    private ContainerButtonsMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void deucore$sortButtons(CallbackInfo ci) {
        for (SortButton button : SortButton.create((AbstractContainerScreen<?>) (Object) this)) addRenderableWidget(button);
    }
}

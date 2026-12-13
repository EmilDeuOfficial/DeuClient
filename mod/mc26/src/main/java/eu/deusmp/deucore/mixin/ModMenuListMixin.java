package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mod Menu: der Auswahlrahmen wie in den Listen von Minecraft, abgerundet und in der Themefarbe. */
@Pseudo
@Mixin(targets = "com.terraformersmc.modmenu.gui.widget.ModListWidget", remap = false)
public abstract class ModMenuListMixin {
    @Inject(method = "drawSelectionHighlight", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void deucore$selection(GuiGraphicsExtractor g, int x, int y, int width, int height, int outer, int inner, CallbackInfo ci) {
        if (Ui.selection(g, this, x, y - 2, width, height + 4, outer == -1)) ci.cancel();
    }
}

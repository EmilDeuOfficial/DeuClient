package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.compat.ModMenuSelection;
import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Der abgerundete Auswahlrahmen hinter dem gewaehlten Eintrag (method_25343 = Eintrag zeichnen). */
@Pseudo
@Mixin(targets = "com.terraformersmc.modmenu.gui.widget.entries.ModListEntry", remap = false)
public abstract class ModMenuOldEntryMixin {
    @Inject(method = "method_25343", at = @At("HEAD"), require = 0)
    private void deucore$selection(GuiGraphicsExtractor g, int index, int y, int x, int width, int height, int mouseX, int mouseY,
                                   boolean hovered, float delta, CallbackInfo ci) {
        if (ModMenuSelection.list != null && (Object) ModMenuSelection.list.getSelected() == this) {
            Ui.selection(g, ModMenuSelection.list, x - 2, y - 2, width + 2, height + 4, true);
        }
    }
}

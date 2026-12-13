package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.compat.ModMenuSelection;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Aelteres Mod Menu zeichnet den grauen Auswahlkasten selbst. Er faellt weg, den Rahmen zeichnet dann der Eintrag.
 * Die Namen sind die des fertigen Spiels (method_25311 = Liste zeichnen, method_25332 = ist ausgewaehlt).
 */
@Pseudo
@Mixin(targets = "com.terraformersmc.modmenu.gui.widget.ModListWidget", remap = false)
public abstract class ModMenuOldListMixin {
    @ModifyExpressionValue(method = "method_25311", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/terraformersmc/modmenu/gui/widget/ModListWidget;method_25332(I)Z"))
    private boolean deucore$noBox(boolean selected) {
        if (!DeuConfig.get().customButtons) return selected;
        // neuere Fassungen haben dafuer eine eigene Methode, die ModMenuListMixin ersetzt
        for (java.lang.reflect.Method method : getClass().getDeclaredMethods()) {
            if (method.getName().equals("drawSelectionHighlight")) return selected;
        }
        ModMenuSelection.list = (AbstractSelectionList<?>) (Object) this;
        return false;
    }
}

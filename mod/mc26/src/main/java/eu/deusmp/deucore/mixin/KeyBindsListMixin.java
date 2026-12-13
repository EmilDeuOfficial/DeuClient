package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.DeuConfig;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Tastenbelegung: etwas Luft zwischen den Zeilen, damit die Buttons nicht aneinanderkleben. */
@Mixin(KeyBindsList.class)
public abstract class KeyBindsListMixin {
    @ModifyConstant(method = "<init>", constant = @Constant(intValue = 20))
    private static int deucore$rows(int height) {
        return DeuConfig.get().customButtons ? 24 : height;
    }
}

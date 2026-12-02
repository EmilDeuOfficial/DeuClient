package eu.deusmp.deucore.mixin;

import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Bis 1.21.5: die Level-Zahl im DeuClient-Gruen, das der Themefarbe folgt. */
@Mixin(Gui.class)
public abstract class XpLevelMixin {
    @ModifyConstant(method = "renderExperienceLevel", constant = @Constant(intValue = 8453920))
    private int deucore$themeColor(int vanilla) {
        return 0x2EFF7A;
    }
}

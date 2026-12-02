package eu.deusmp.deucore.mixin;

import net.minecraft.client.gui.contextualbar.ContextualBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Die Level-Zahl ueber der Erfahrungsleiste im DeuClient-Gruen, das der Themefarbe folgt. */
@Mixin(ContextualBar.class)
public interface XpLevelMixin {
    @ModifyConstant(method = "extractExperienceLevel", constant = @Constant(intValue = -8323296))
    private static int deucore$themeColor(int vanilla) {
        return 0xFF2EFF7A;
    }
}

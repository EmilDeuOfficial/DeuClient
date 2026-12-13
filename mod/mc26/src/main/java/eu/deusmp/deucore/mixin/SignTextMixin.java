package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ClientFont;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.entity.SignText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

/** Schilder in der Welt bleiben in der Minecraft-Schrift, auch beim Umbrechen. */
@Mixin(SignText.class)
public abstract class SignTextMixin {
    @Inject(method = "getRenderMessages", at = @At("HEAD"))
    private void deucore$vanillaWidths(boolean filtered, Function<Component, FormattedCharSequence> splitter,
                                       CallbackInfoReturnable<FormattedCharSequence[]> cir) {
        ClientFont.suspended = true;
    }

    @Inject(method = "getRenderMessages", at = @At("RETURN"), cancellable = true)
    private void deucore$vanillaLines(boolean filtered, Function<Component, FormattedCharSequence> splitter,
                                      CallbackInfoReturnable<FormattedCharSequence[]> cir) {
        ClientFont.suspended = false;
        cir.setReturnValue(ClientFont.vanilla(cir.getReturnValue()));
    }
}

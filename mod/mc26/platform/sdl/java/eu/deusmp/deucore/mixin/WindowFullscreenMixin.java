package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.platform.Window;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Vollbild ist immer "Borderless" (randloses Fenster) statt exklusivem Vollbild. */
@Mixin(Window.class)
public abstract class WindowFullscreenMixin {
    @Shadow private boolean exclusiveFullscreen;

    /* Schon beim Setzen im Konstruktor, sonst schaltet das erste setMode noch exklusiv um (Bildschirm kurz schwarz) */
    // "<init>*": 26.3 hat zwei Konstruktoren, ohne Stern wird nur der erste (weiterleitende) durchsucht
    @Redirect(method = "<init>*", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lcom/mojang/blaze3d/platform/Window;exclusiveFullscreen:Z"))
    private void deucore$borderless(Window window, boolean exclusive) {
        this.exclusiveFullscreen = false;
    }

    @ModifyVariable(method = "setExclusiveFullscreen", at = @At("HEAD"), argsOnly = true)
    private boolean deucore$noExclusive(boolean exclusive) {
        return false;
    }
}

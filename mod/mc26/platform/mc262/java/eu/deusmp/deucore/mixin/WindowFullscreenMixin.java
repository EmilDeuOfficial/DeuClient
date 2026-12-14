package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.platform.Window;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Vollbild ist immer "Borderless" (randloses Fenster) statt exklusivem Vollbild. */
@Mixin(Window.class)
public abstract class WindowFullscreenMixin {
    @Shadow @Final @Mutable private boolean exclusiveFullscreen;

    /* Schon beim Setzen im Konstruktor, sonst schaltet das erste setMode noch exklusiv um (Bildschirm kurz schwarz) */
    @Redirect(method = "<init>", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lcom/mojang/blaze3d/platform/Window;exclusiveFullscreen:Z"))
    private void deucore$borderless(Window window, boolean exclusive) {
        this.exclusiveFullscreen = false;
    }

    /* Mit Monitor erzeugt GLFW das Fenster sofort exklusiv im Vollbild: deshalb erst als normales Fenster */
    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Monitor;monitor()J"))
    private long deucore$createWindowed(Monitor monitor) {
        return 0L;
    }
}

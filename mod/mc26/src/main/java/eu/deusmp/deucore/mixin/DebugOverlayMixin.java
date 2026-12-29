package eu.deusmp.deucore.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * F3 liegt nicht ueber Menues (Pause, Inventar, ...): solange eines offen ist, wird nicht gezeichnet. Der Schalter
 * bleibt, wie er ist, darum ist F3 danach wieder da. Der Chat zaehlt nicht als Menue.
 */
@Mixin(DebugScreenOverlay.class)
public abstract class DebugOverlayMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void deucore$underMenu(GuiGraphicsExtractor g, CallbackInfo ci) {
        Screen screen = Minecraft.getInstance().gui.screen();
        if (screen != null && !(screen instanceof ChatScreen)) ci.cancel();
    }
}

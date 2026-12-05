package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.map.WaypointShare;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Klick auf einen geteilten Wegpunkt im Chat: auf die Karte statt in die Zwischenablage. */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Inject(method = "setClipboard", at = @At("HEAD"), cancellable = true)
    private void deucore$waypoint(String text, CallbackInfo ci) {
        if (WaypointShare.clicked(text)) ci.cancel();
    }
}

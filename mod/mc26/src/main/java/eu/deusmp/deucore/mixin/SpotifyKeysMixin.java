package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Keys;
import eu.deusmp.deucore.Spotify;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Die Tasten von Spotify gelten nur in genau der eingestellten Kombination. */
@Pseudo
@Mixin(targets = "de.emilo.spotifycontrol.client.KeyBindings", remap = false)
public abstract class SpotifyKeysMixin {
    @Inject(method = "consume", at = @At("RETURN"), cancellable = true, remap = false)
    private static void deucore$exact(KeyMapping mapping, boolean modifierHeld, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !Keys.only(false, Spotify.withModifiers(Keys.code(mapping)))) cir.setReturnValue(false);
    }
}

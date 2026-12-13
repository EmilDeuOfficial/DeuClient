package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Spotify;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spotify abgeschaltet: keine Tasten, kein Abfragen, keine neuen Songtexte. */
@Pseudo
@Mixin(targets = "de.emilo.spotifycontrol.SpotifyControlClient", remap = false)
public abstract class SpotifyTickMixin {
    @Inject(method = "onClientTick", at = @At("HEAD"), cancellable = true, remap = false)
    private void deucore$off(CallbackInfo ci) {
        if (!Spotify.enabled()) ci.cancel();
    }
}

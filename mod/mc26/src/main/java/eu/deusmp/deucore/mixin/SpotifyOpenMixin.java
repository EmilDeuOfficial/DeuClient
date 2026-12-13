package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Spotify;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spotify abgeschaltet: die Oberflaeche oeffnet sich nicht. */
@Pseudo
@Mixin(targets = "de.emilo.spotifycontrol.platform.Platform", remap = false)
public abstract class SpotifyOpenMixin {
    @Inject(method = "openOverlay", at = @At("HEAD"), cancellable = true, remap = false)
    private static void deucore$off(CallbackInfo ci) {
        // neben der eingestellten Umschalttaste darf nur die eine Oeffnen-Taste gedrueckt sein
        if (!Spotify.enabled() || eu.deusmp.deucore.Keys.others(false, Spotify.withModifiers()) > 1) ci.cancel();
    }
}

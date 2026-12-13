package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Spotify;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spotify abgeschaltet: keine Songtexte in der Welt. */
@Pseudo
@Mixin(targets = "de.emilo.spotifycontrol.lyrics.WorldLyrics", remap = false)
public abstract class SpotifyLyricsMixin {
    @Inject(method = "renderOverlay", at = @At("HEAD"), cancellable = true, remap = false)
    private static void deucore$off(CallbackInfo ci) {
        if (!Spotify.enabled()) ci.cancel();
    }
}

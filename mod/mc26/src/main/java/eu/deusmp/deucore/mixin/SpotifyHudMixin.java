package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Spotify;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spotify abgeschaltet: keine Anzeige des laufenden Liedes. */
@Pseudo
@Mixin(targets = "de.emilo.spotifycontrol.gui.NowPlayingHud", remap = false)
public abstract class SpotifyHudMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, remap = false)
    private static void deucore$off(CallbackInfo ci) {
        if (!Spotify.enabled()) ci.cancel();
    }
}

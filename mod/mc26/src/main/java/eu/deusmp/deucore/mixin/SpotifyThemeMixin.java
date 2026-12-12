package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.Spotify;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Das eingebaute Spotify nimmt die Farbe des DeuClients an (abschaltbar unter Spotify im Mod-Menue). */
@Pseudo
@Mixin(targets = "de.emilo.spotifycontrol.gui.Theme", remap = false)
public abstract class SpotifyThemeMixin {
    @Shadow public static int GREEN;
    @Shadow public static int GREEN_BRIGHT;
    @Shadow public static int GREEN_DARK;

    @Inject(method = "syncFromConfig", at = @At("TAIL"), remap = false)
    private static void deucore$colors(CallbackInfo ci) {
        int accent = Spotify.accent();
        if (accent == 0) return;
        GREEN = accent;
        // heller beim Ueberfahren, dunkler beim Druecken - wie die eigenen Farben von Spotify
        GREEN_BRIGHT = deucore$shade(accent, 0.18f, 255);
        GREEN_DARK = deucore$shade(accent, 0.3f, 0);
    }

    @Inject(method = "accent", at = @At("HEAD"), cancellable = true, remap = false)
    private static void deucore$accent(CallbackInfoReturnable<Integer> cir) {
        int accent = Spotify.accent();
        if (accent != 0) cir.setReturnValue(accent);
    }

    private static int deucore$shade(int color, float amount, int towards) {
        int out = color & 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int channel = (color >> shift) & 0xFF;
            out |= Math.round(channel + (towards - channel) * amount) << shift;
        }
        return out;
    }
}

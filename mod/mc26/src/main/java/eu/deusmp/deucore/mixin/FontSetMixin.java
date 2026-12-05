package eu.deusmp.deucore.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntConsumer;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-Resourcepacks mit tausenden Schrift-Bildern (z. B. HugoSMP) liessen das Spiel beim Laden so lange stehen, dass
 * der Server die Verbindung trennte: das Spiel fragt fuer jedes Zeichen alle Schriftquellen der Reihe nach. Hier wird
 * vorher in einem Durchgang gemerkt, welche Quellen ein Zeichen ueberhaupt haben; die Auswahl selbst bleibt dieselbe.
 */
@Mixin(FontSet.class)
public abstract class FontSetMixin {
    @SuppressWarnings("unchecked")
    @Redirect(method = "selectProviders", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/ints/IntSet;forEach(Lit/unimi/dsi/fastutil/ints/IntConsumer;)V"))
    private void deucore$firstProvider(IntSet glyphs, IntConsumer choose, @Local(ordinal = 1) List<GlyphProvider> providers) {
        // wenige Quellen: so schnell wie gehabt
        if (providers.size() < 32) {
            glyphs.forEach(choose);
            return;
        }
        List<GlyphProvider> all = new ArrayList<>(providers);
        // je Zeichen die Quellen, die es ueberhaupt haben, in ihrer Reihenfolge: eine allein oder eine Liste
        Int2ObjectMap<Object> has = new Int2ObjectOpenHashMap<>(glyphs.size());
        for (GlyphProvider provider : all) {
            for (IntIterator it = provider.getSupportedGlyphs().iterator(); it.hasNext(); ) {
                int glyph = it.nextInt();
                Object known = has.putIfAbsent(glyph, provider);
                if (known == null) continue;
                if (known instanceof ArrayList<?>) {
                    ((ArrayList<GlyphProvider>) known).add(provider);
                } else {
                    ArrayList<GlyphProvider> more = new ArrayList<>(2);
                    more.add((GlyphProvider) known);
                    more.add(provider);
                    has.put(glyph, more);
                }
            }
        }
        // die Auswahl des Spiels liest diese Liste: je Zeichen stehen darin nur die passenden Quellen
        try {
            glyphs.forEach((IntConsumer) glyph -> {
                Object found = has.get(glyph);
                providers.clear();
                if (found instanceof ArrayList<?>) providers.addAll((ArrayList<GlyphProvider>) found);
                else if (found != null) providers.add((GlyphProvider) found);
                choose.accept(glyph);
            });
        } finally {
            providers.clear();
            providers.addAll(all);
        }
    }
}

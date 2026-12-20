package eu.deusmp.deucore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * Die DeuClient-Schrift in den Menues statt der Minecraft-Schrift: getauscht wird dort, wo das Spiel die Zeichen nachschlaegt,
 * so passen Breiten und Darstellung zusammen. Ingame (sobald eine Welt geladen ist) bleibt alles in der Minecraft-Schrift,
 * ebenso Schilder und alles, wenn ein Server-Pack die Standardschrift selbst gestaltet (darin liegen oft eigene Oberflaechen).
 */
public final class ClientFont {
    private ClientFont() {}

    /** gerade tauschen? wird je Tick bestimmt, das Nachschlagen laeuft fuer jedes Zeichen */
    public static boolean active;
    /** fuer die Dauer des Umbrechens von Schildtext */
    public static boolean suspended;

    private static final FontDescription VANILLA = new FontDescription.Resource(Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "vanilla"));
    private static boolean ready, serverFont;
    private static int wait;

    public static void tick(Minecraft mc) {
        // erst wenn das Spiel fertig geladen hat: vorher gibt es die Schrift noch nicht
        if (!ready) ready = mc.gui.overlay() == null && (mc.gui.screen() != null || mc.level != null);
        if (--wait <= 0) {
            wait = 20;
            serverFont = ServerPacks.provides("minecraft", "font/default.json");
        }
        // in einer Welt (Chat, Titel, Namensschilder, HUD, Inventar) immer die Minecraft-Schrift, die DeuClient-Schrift nur in den Menues davor
        active = ready && mc.level == null && !serverFont && DeuConfig.get().clientFont && !(mc.gui.screen() instanceof AbstractSignEditScreen);
    }

    /**
     * Soll ein Menue-Text die DeuClient-Schrift bekommen? Nein, sobald eine Welt geladen ist (Pause, Fortschritte, Inventar ...),
     * ausser in den eigenen Oberflaechen des Mods.
     */
    public static boolean menuFont() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return true;
        net.minecraft.client.gui.screens.Screen s = mc.gui.screen();
        if (s == null) return false;
        String n = s.getClass().getName();
        return n.startsWith("eu.deusmp.deucore.") || n.startsWith("de.erik.discordglass.");
    }

    /**
     * MOTD eines Servers in der Minecraft-Schrift: Server zentrieren ihre MOTD mit Leerzeichen, die auf die Breiten der
     * Minecraft-Schrift abgestimmt sind. In der DeuClient-Schrift (andere Zeichenbreiten) rutschen die Zeilen sonst gegeneinander.
     */
    public static Component motd(Component motd) {
        if (motd == null || !active) return motd;
        return Component.empty().withStyle(Style.EMPTY.withFont(VANILLA)).append(motd);
    }

    /** Zeilen eines Schilds: ausdruecklich in der Minecraft-Schrift */
    public static FormattedCharSequence[] vanilla(FormattedCharSequence[] lines) {
        FormattedCharSequence[] out = new FormattedCharSequence[lines.length];
        for (int i = 0; i < lines.length; i++) {
            FormattedCharSequence line = lines[i];
            out[i] = sink -> line.accept((index, style, codePoint) ->
                    sink.accept(index, FontDescription.DEFAULT.equals(style.getFont()) ? style.withFont(VANILLA) : style, codePoint));
        }
        return out;
    }
}

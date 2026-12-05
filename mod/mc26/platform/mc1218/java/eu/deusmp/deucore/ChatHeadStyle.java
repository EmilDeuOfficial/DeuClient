package eu.deusmp.deucore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.UUID;

/**
 * Bis 1.21.8 gibt es keine Koepfe im Text: ein unsichtbares Zeichen haelt Platz frei und merkt sich den Spieler,
 * beim Zeichnen der Zeile kommt der Kopf an seine Stelle.
 */
public final class ChatHeadStyle {
    private ChatHeadStyle() {}

    private static final int MARKER = 0xE110;
    private static final String TAG = "deuhead:";
    private static final Style SPACE = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "head")));

    static Component head(PlayerInfo player) {
        return Component.literal(String.valueOf((char) MARKER)).withStyle(SPACE.withInsertion(TAG + player.getProfile().getId()));
    }

    /** zeichnet den Kopf, wenn die Zeile mit dem Platzhalter beginnt */
    public static void draw(GuiGraphics g, FormattedCharSequence line, int x, int y, int color) {
        if ((color >>> 24) < 128) return;
        String[] owner = {null};
        line.accept((index, style, code) -> {
            if (code == MARKER && style.getInsertion() != null && style.getInsertion().startsWith(TAG)) owner[0] = style.getInsertion().substring(TAG.length());
            return false; // nur das erste Zeichen zaehlt
        });
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (owner[0] == null || connection == null) return;
        PlayerInfo player = connection.getPlayerInfo(UUID.fromString(owner[0]));
        if (player != null) PlayerFaceExtractor.extractRenderState(g, player.getSkin(), x, y, 8);
    }
}

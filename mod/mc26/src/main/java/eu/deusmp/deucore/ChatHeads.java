package eu.deusmp.deucore;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

/**
 * Kopf im Chat (wie die Mod Chat Heads): steht am Anfang einer Nachricht der Name eines Spielers aus der Tab-Liste,
 * kommt sein Kopf davor.
 */
public final class ChatHeads {
    private ChatHeads() {}

    public static final boolean REPLACED = FabricLoader.getInstance().isModLoaded("chat_heads");
    /** spaeter im Text gilt ein Name nicht mehr als Absender */
    private static final int AUTHOR_WITHIN = 48;

    public static Component decorate(Component message) {
        if (REPLACED || !DeuConfig.get().chatHeads || message == null) return message;
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return message;
        String text = message.getString().replaceAll("§.", "");
        PlayerInfo author = null;
        int best = AUTHOR_WITHIN;
        for (PlayerInfo info : connection.getOnlinePlayers()) {
            String name = info.getProfile().name();
            if (name == null || name.length() < 3) continue;
            for (int at = text.indexOf(name); at >= 0 && at < best; at = text.indexOf(name, at + 1)) {
                if (!word(text, at - 1) && !word(text, at + name.length()) && speaks(text, at + name.length())) {
                    best = at;
                    author = info;
                }
            }
        }
        return author == null ? message : Component.empty().append(ChatHeadStyle.head(author)).append(message);
    }

    /** nach dem Namen eines Absenders kommt ein Trenner: "<Name>", "Name:", "Name »" */
    private static boolean speaks(String text, int at) {
        while (at < text.length() && (text.charAt(at) == ' ' || text.charAt(at) == ']')) at++;
        return at < text.length() && ">:»|".indexOf(text.charAt(at)) >= 0;
    }

    private static boolean word(String text, int at) {
        if (at < 0 || at >= text.length()) return false;
        char c = text.charAt(at);
        return c == '_' || Character.isLetterOrDigit(c);
    }
}

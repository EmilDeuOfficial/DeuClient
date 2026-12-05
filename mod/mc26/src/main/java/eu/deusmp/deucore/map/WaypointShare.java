package eu.deusmp.deucore.map;

import eu.deusmp.deucore.Theme;
import eu.deusmp.deucore.Tr;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wegpunkte im Chat teilen: die Nachricht ist fuer alle lesbar, im DeuClient wird sie anklickbar und landet mit einem
 * Klick auf der eigenen Karte. Der Klick laeuft ueber "in die Zwischenablage kopieren": das fuehrt das Spiel selbst
 * aus, ohne etwas an den Server zu schicken (KeyboardHandlerMixin faengt es ab).
 */
public final class WaypointShare {
    private WaypointShare() {}

    private static final String TAG = "[DeuMap]";
    private static final String CLICK = "deucore-waypoint:";
    private static final int NAME_LIMIT = 40;
    private static final Pattern SHARED = Pattern.compile(
            "\\[DeuMap] (.{0,48}?): (-?\\d{1,8}) (-?\\d{1,5}) (-?\\d{1,8}) \\(([^()]{1,64})\\)");

    /** die Zeile, die in den Chat geschrieben wird */
    public static String text(MapData.Waypoint w) {
        String name = w.name.replaceAll("[\\p{Cntrl}§]", "");
        if (name.length() > NAME_LIMIT) name = name.substring(0, NAME_LIMIT);
        // eigene Dimensionen mit ihrem Namen, damit der Empfaenger sie wiederfindet
        String dimension = w.dimension.startsWith("minecraft_") ? MapData.dimensionName(w.dimension) : w.dimension;
        return TAG + " " + name + ": " + w.x + " " + w.y + " " + w.z + " (" + dimension + ")";
    }

    /** @return die Nachricht, mit einem geteilten Wegpunkt anklickbar */
    public static Component decorate(Component message) {
        if (message == null) return null;
        Matcher found = SHARED.matcher(message.getString());
        if (!found.find()) return message;
        Style click = Style.EMPTY
                .withClickEvent(new ClickEvent.CopyToClipboard(CLICK + found.group()))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(Tr.t("Klicken: auf deine Karte"))));
        MutableComponent button = Component.literal(" [" + Tr.t("Auf die Karte") + "]")
                .withStyle(click.withColor(Theme.c(0xFF2EFF7A) & 0xFFFFFF));
        return Component.empty().append(Component.empty().withStyle(click).append(message)).append(button);
    }

    /** @return true, wenn der Text von so einem Klick kommt; dann bleibt die Zwischenablage, wie sie ist */
    public static boolean clicked(String text) {
        if (text == null || !text.startsWith(CLICK)) return false;
        Matcher found = SHARED.matcher(text);
        if (!found.find()) return true;
        String name = found.group(1).isBlank() ? Tr.t("Wegpunkt") : found.group(1);
        String dimension = switch (found.group(5)) {
            case "Overworld" -> "minecraft_overworld";
            case "The Nether" -> "minecraft_the_nether";
            case "The End" -> "minecraft_the_end";
            default -> found.group(5).startsWith("minecraft_") ? found.group(5)
                    : found.group(5).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        };
        add(name, dimension, Integer.parseInt(found.group(2)), Integer.parseInt(found.group(3)), Integer.parseInt(found.group(4)));
        return true;
    }

    private static void add(String name, String dimension, int x, int y, int z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        MapData.Waypoint waypoint = MapData.waypoints(dimension).stream()
                .filter(w -> w.x == x && w.y == y && w.z == z && w.name.equals(name)).findFirst().orElse(null);
        String said;
        if (waypoint != null && !waypoint.hidden) {
            said = "Schon auf deiner Karte:";
        } else {
            if (waypoint == null) {
                waypoint = MapData.draft(dimension, x, y, z);
                waypoint.name = name;
            }
            waypoint.hidden = false;
            MapData.put(waypoint);
            said = "Auf deiner Karte:";
        }
        mc.gui.hud.getChat().addClientSystemMessage(Component.literal(Tr.t(said) + " " + name + " (" + x + " " + y + " " + z + ")")
                .withStyle(Style.EMPTY.withColor(Theme.c(0xFF2EFF7A) & 0xFFFFFF)));
    }
}

package eu.deusmp.deucore;

import de.erik.glasshud.hud.HudRenderer;
import eu.deusmp.deucore.map.Minimap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * HUD-Elemente bleiben hinter dem Chat gut sichtbar: wo eines liegt, wird der dunkle Hintergrund des Chats deutlich
 * durchsichtiger. Der Chattext bleibt vorne.
 */
public final class ChatSeeThrough {
    private ChatSeeThrough() {}

    /** so viel der Deckkraft des Chat-Hintergrunds bleibt ueber einem HUD-Element */
    private static final float LEFT = 0.15f;

    /**
     * Zeichnet eine Flaeche des Chats, wenn HUD-Elemente darunter liegen: dort blasser.
     *
     * @return false, wenn nichts darunter liegt; dann zeichnet der Chat selbst
     */
    public static boolean fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        if (color >>> 24 == 0) return false;
        int left = Math.min(x0, x1), right = Math.max(x0, x1), top = Math.min(y0, y1), bottom = Math.max(y0, y1);
        List<int[]> under = under(g, left, top, right, bottom);
        if (under.isEmpty()) return false;
        int faded = (int) ((color >>> 24) * LEFT) << 24 | color & 0xFFFFFF;
        // in waagerechte Streifen teilen, an den Ober- und Unterkanten der Elemente
        TreeSet<Integer> cuts = new TreeSet<>(List.of(top, bottom));
        for (int[] r : under) {
            cuts.add(r[1]);
            cuts.add(r[3]);
        }
        Integer from = cuts.first();
        for (Integer to = cuts.higher(from); to != null; from = to, to = cuts.higher(to)) {
            int a = from, b = to;
            List<int[]> row = new ArrayList<>(under.stream().filter(r -> r[1] < b && r[3] > a).toList());
            row.sort(java.util.Comparator.comparingInt(r -> r[0]));
            int x = left;
            for (int[] r : row) {
                if (r[2] <= x) continue;
                if (r[0] > x) g.fill(x, a, r[0], b, color);
                int begin = Math.max(x, r[0]);
                if (faded >>> 24 != 0) g.fill(begin, a, r[2], b, faded);
                x = r[2];
            }
            if (x < right) g.fill(x, a, right, b, color);
        }
        return true;
    }

    /** HUD-Flaechen unter diesem Rechteck, in seinen Koordinaten als {links, oben, rechts, unten} */
    private static List<int[]> under(GuiGraphicsExtractor g, int left, int top, int right, int bottom) {
        List<int[]> found = new ArrayList<>();
        var screen = Minecraft.getInstance().gui.screen();
        if (screen != null && !(screen instanceof ChatScreen)) return found; // dort ist das HUD nicht zu sehen
        var pose = g.pose();
        float sx = pose.m00(), sy = pose.m11(), tx = pose.m20(), ty = pose.m21();
        if (sx <= 0.01f || sy <= 0.01f) return found;
        List<HudRenderer.Rect> areas = new ArrayList<>(Minimap.drawn());
        for (HudRenderer.Rect r : HudRenderer.allBounds()) {
            // die Karten haben runde Ecken: die Ecken selbst bleiben dunkel
            areas.add(new HudRenderer.Rect(r.x() + 5, r.y(), r.w() - 10, r.h()));
            areas.add(new HudRenderer.Rect(r.x(), r.y() + 5, r.w(), r.h() - 10));
            areas.add(new HudRenderer.Rect(r.x() + 2, r.y() + 2, r.w() - 4, r.h() - 4));
        }
        for (HudRenderer.Rect r : areas) {
            int[] local = {
                    Math.max(left, (int) Math.floor((r.x() - tx) / sx)), Math.max(top, (int) Math.floor((r.y() - ty) / sy)),
                    Math.min(right, (int) Math.ceil((r.x() + r.w() - tx) / sx)), Math.min(bottom, (int) Math.ceil((r.y() + r.h() - ty) / sy))};
            if (local[0] < local[2] && local[1] < local[3]) found.add(local);
        }
        return found;
    }
}

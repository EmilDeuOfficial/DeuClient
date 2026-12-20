package eu.deusmp.deucore;

import eu.deusmp.deucore.screen.DeuTitleScreen;
import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Buttons in Haupt- und Pausemenue frei verschieben. Gespeichert wird je Menue und Button die Mitte als Anteil
 * der Fenstergroesse, damit die Anordnung bei jeder Aufloesung passt.
 */
public final class MenuLayout {
    private MenuLayout() {}

    /** "title", "pause" oder null, wenn dieses Menue nicht angeordnet werden kann */
    public static String screenKey(Screen screen) {
        if (screen instanceof TitleScreen || screen instanceof DeuTitleScreen) return "title";
        if (screen instanceof PauseScreen) return "pause";
        return null;
    }

    /** Alle Buttons des Menues unter einem gleichbleibenden Namen */
    public static Map<String, AbstractWidget> widgets(Screen screen) {
        Map<String, AbstractWidget> out = new LinkedHashMap<>();
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof AbstractWidget w) || w.getWidth() <= 0) continue;
            // unsichtbare Flaechen ueber gezeichneten Karten bleiben, wo die Karte ist
            if (w instanceof Ui.IconButton b && b.ghost()) continue;
            String name = w.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : w.getMessage().getString();
            // Buttons ohne Beschriftung nach ihrer Art unterscheiden, damit neu hinzukommende die Zuordnung nicht verschieben
            if (name.isEmpty()) name = "icon:" + w.getClass().getName();
            String key = name;
            for (int n = 2; out.containsKey(key); n++) key = name + "#" + n;
            out.put(key, w);
        }
        return out;
    }

    /** Gespeicherte Positionen anwenden (nach dem Aufbau eines Menues) */
    public static void apply(Screen screen) {
        DeuConfig cfg = DeuConfig.get();
        String menu = screenKey(screen);
        if (menu == null || !cfg.menuLayoutOn || screen.width <= 0) return;
        Map<String, float[]> saved = cfg.menuLayout.get(menu);
        if (saved == null || saved.isEmpty()) return;
        widgets(screen).forEach((key, w) -> {
            float[] p = saved.get(key);
            if (p == null || p.length != 2) return;
            w.setX(clamp(Math.round(p[0] * screen.width - w.getWidth() / 2f), screen.width - w.getWidth()));
            w.setY(clamp(Math.round(p[1] * screen.height - w.getHeight() / 2f), screen.height - w.getHeight()));
        });
    }

    public static void save(String menu, String key, float centerX, float centerY) {
        DeuConfig.get().menuLayout.computeIfAbsent(menu, k -> new HashMap<>()).put(key, new float[]{centerX, centerY});
        DeuConfig.save();
    }

    public static void reset(String menu) {
        DeuConfig.get().menuLayout.remove(menu);
        DeuConfig.save();
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(Math.max(0, max), value));
    }
}

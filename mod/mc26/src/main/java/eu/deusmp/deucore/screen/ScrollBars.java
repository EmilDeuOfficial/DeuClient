package eu.deusmp.deucore.screen;

import eu.deusmp.deucore.DeuRender;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Die schmalen Rollbalken der eigenen Menues: zeichnen und mit der Maus ziehen. Der Griff laesst sich an jeder Stelle
 * packen; ein Klick daneben auf die Bahn springt dorthin und kann gleich weitergezogen werden.
 * Je Bild neu anmelden: erst {@link #clear}, dann je Balken {@link #add}.
 */
public final class ScrollBars {
    /** so weit neben dem 2 Punkte breiten Balken greift die Maus noch */
    private static final int LEFT = 4, RIGHT = 7;

    private record Bar(int x, int top, int h, int thumb, int max, int offset, IntConsumer set) {
        boolean over(double mx, double my) {
            return mx >= x - LEFT && mx < x + RIGHT && my >= top && my < top + h;
        }

        int thumbY() {
            return top + (h - thumb) * Mth.clamp(offset, 0, max) / max;
        }

        int offsetAt(double my, double grab) {
            if (h <= thumb) return 0;
            return Mth.clamp((int) Math.round((my - grab - top) * max / (h - thumb)), 0, max);
        }
    }

    private final List<Bar> bars = new ArrayList<>();
    private boolean dragging;
    private int dragX, dragTop;
    private double grab;

    public void clear() {
        bars.clear();
    }

    /**
     * @param h      Hoehe der Bahn
     * @param thumb  Hoehe des Griffs
     * @param max    groesster Scroll-Stand (groesser als 0)
     * @param set    setzt den Scroll-Stand
     */
    public void add(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int top, int h, int thumb, int max, int offset, IntConsumer set) {
        Bar bar = new Bar(x, top, h, Math.min(thumb, h), max, offset, set);
        bars.add(bar);
        boolean active = dragging ? x == dragX && top == dragTop : bar.over(mouseX, mouseY);
        if (active) DeuRender.roundRect(g, x - 1, bar.thumbY(), 4, bar.thumb(), 2, 0xB0FFFFFF);
        else DeuRender.roundRect(g, x, bar.thumbY(), 2, bar.thumb(), 1, 0x55FFFFFF);
    }

    /** @return true, wenn ein Balken gepackt wurde */
    public boolean press(double mx, double my) {
        for (Bar bar : bars) {
            if (!bar.over(mx, my)) continue;
            dragging = true;
            dragX = bar.x();
            dragTop = bar.top();
            boolean onThumb = my >= bar.thumbY() && my < bar.thumbY() + bar.thumb();
            grab = onThumb ? my - bar.thumbY() : bar.thumb() / 2.0;
            if (!onThumb) bar.set().accept(bar.offsetAt(my, grab));
            return true;
        }
        return false;
    }

    /** @return true, solange ein Balken gezogen wird */
    public boolean drag(double my) {
        if (!dragging) return false;
        for (Bar bar : bars) {
            if (bar.x() != dragX || bar.top() != dragTop) continue;
            bar.set().accept(bar.offsetAt(my, grab));
            break;
        }
        return true;
    }

    public void release() {
        dragging = false;
    }
}

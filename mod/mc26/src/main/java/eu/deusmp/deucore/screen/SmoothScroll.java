package eu.deusmp.deucore.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;

import java.util.ArrayList;
import java.util.List;

/**
 * Weiches Rollen der eigenen Menues: der Stand gleitet in GUI-Punkten zum Ziel. Die Knoepfe der rollenden Flaeche
 * liegen mit ihrer Lage ohne Rollen vor; sie werden hier verschoben, beschnitten gezeichnet und ausserhalb der Flaeche
 * nicht angeklickt. Der Bildschirm meldet sie mit addWidget an (nicht addRenderableWidget).
 */
final class SmoothScroll {
    /**
     * Steife der Feder, mit der der Stand dem Ziel folgt. Anders als ein "Rest halbieren" faehrt sie weich an und
     * behaelt ihren Schwung: mehrere Rasten am Mausrad ergeben eine durchgehende Bewegung statt einzelner Rucke.
     */
    private static final double SPRING = 17;

    private record Held(AbstractWidget widget, int y) {}

    private final List<Held> held = new ArrayList<>();
    private double now, target, speed;
    private long last;
    private int max, top, bottom;

    /** zurueck an den Anfang */
    void reset() {
        now = target = speed = 0;
    }

    /** die Knoepfe vergessen, weil der Bildschirm sie neu aufbaut */
    void clear() {
        held.clear();
    }

    void hold(AbstractWidget widget) {
        held.add(new Held(widget, widget.getY()));
    }

    List<AbstractWidget> widgets() {
        return held.stream().map(Held::widget).toList();
    }

    /** die rollende Flaeche und wie weit sie sich schieben laesst */
    void area(int top, int bottom, int max) {
        this.top = top;
        this.bottom = bottom;
        this.max = Math.max(0, max);
        target = Math.max(0, Math.min(this.max, target));
        now = Math.max(0, Math.min(this.max, now));
        place();
    }

    void by(double points) {
        target = Math.max(0, Math.min(max, target + points));
    }

    /** sofort dorthin, fuer den gezogenen Rollbalken */
    void jump(int to) {
        now = target = Math.max(0, Math.min(max, to));
        speed = 0;
        place();
    }

    int max() {
        return max;
    }

    int goal() {
        return (int) Math.round(target);
    }

    /** der Stand, mit dem gerade gezeichnet wird */
    int offset() {
        return (int) Math.round(now);
    }

    /** Rest zwischen dem Stand und dem ganzen Punkt, mit dem gezeichnet wird (auf Bildschirm-Pixel gerundet) */
    float fraction() {
        return Ui.snap((float) now) - offset();
    }

    /** einmal je Bild vor dem Zeichnen */
    void step() {
        long time = System.nanoTime();
        double passed = last == 0 ? 1.0 / 60 : Math.min(1.0 / 30, (time - last) / 1e9);
        last = time;
        // kritisch gedaempfte Feder, in kleinen Schritten gerechnet (gleich bei jeder Bildrate)
        for (double left = passed; left > 0; left -= 1.0 / 240) {
            double dt = Math.min(left, 1.0 / 240);
            speed += (SPRING * SPRING * (target - now) - 2 * SPRING * speed) * dt;
            now += speed * dt;
        }
        if (Math.abs(target - now) < 0.25 && Math.abs(speed) < 4) {
            now = target;
            speed = 0;
        }
        now = Math.max(0, Math.min(max, now));
        place();
    }

    private void place() {
        for (Held h : held) h.widget().setY(h.y() - offset());
    }

    boolean inside(double y) {
        return y >= top && y < bottom;
    }

    /** die rollenden Knoepfe zeichnen; der Aufrufer hat die Flaeche schon beschnitten */
    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int y = inside(mouseY) ? mouseY : -1000;
        for (Held h : held) {
            AbstractWidget w = h.widget();
            if (w.getY() + w.getHeight() > top && w.getY() < bottom) w.extractRenderState(g, mouseX, y, delta);
        }
    }

    /** fuehrt einen Klick so aus, dass verdeckte Knoepfe ausserhalb der Flaeche nichts abbekommen */
    boolean clicked(double y, java.util.function.BooleanSupplier click) {
        if (inside(y)) return click.getAsBoolean();
        List<AbstractWidget> off = new ArrayList<>();
        for (Held h : held) {
            if (!h.widget().active) continue;
            h.widget().active = false;
            off.add(h.widget());
        }
        boolean used = click.getAsBoolean();
        for (AbstractWidget w : off) w.active = true;
        return used;
    }
}

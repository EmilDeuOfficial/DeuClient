package eu.deusmp.deucore.screen;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.Theme;
import eu.deusmp.deucore.Tr;
import eu.deusmp.deucore.map.MapData;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Wegpunkt anlegen oder aendern: Name, Koordinaten und Farbe, aus den Vorschlaegen oder selbst gemischt. */
public class WaypointEditScreen extends Screen {
    private static final int W = 240, H = 232, SWATCH = 18;
    private static final int BARS_Y = 126, BAR_H = 8, BAR_GAP = 14, LABEL_W = 56;
    private static final String[] BARS = {"Farbton", "Sättigung", "Helligkeit"};

    final Screen parent;
    private final MapData.Waypoint waypoint;
    private String name, x, y, z;
    private int color;
    /** Farbton, Saettigung, Helligkeit von 0 bis 1 */
    private final float[] hsb = new float[3];
    private EditBox hex;
    private int dragged = -1;
    /** true, waehrend das Feld selbst nachgefuehrt wird */
    private boolean syncing;

    public WaypointEditScreen(Screen parent, MapData.Waypoint waypoint) {
        super(Component.literal("Wegpunkt"));
        this.parent = parent;
        this.waypoint = waypoint;
        name = waypoint.name;
        x = String.valueOf(waypoint.x);
        y = String.valueOf(waypoint.y);
        z = String.valueOf(waypoint.z);
        pick(waypoint.color);
    }

    private int left() { return (this.width - W) / 2; }
    private int top() { return (this.height - H) / 2; }
    private int swatchX(int i) { return left() + 14 + i * (SWATCH + 9); }
    private int barX() { return left() + 14 + LABEL_W; }
    private int barW() { return W - 28 - LABEL_W; }
    private int barY(int i) { return top() + BARS_Y + i * BAR_GAP; }
    private int hexY() { return top() + BARS_Y + 3 * BAR_GAP + 4; }

    private void pick(int argb) {
        color = argb;
        java.awt.Color.RGBtoHSB((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, hsb);
    }

    private static int rgb(float h, float s, float b) {
        return 0xFF000000 | java.awt.Color.HSBtoRGB(h, s, b) & 0xFFFFFF;
    }

    private static String code(int argb) {
        return String.format("#%06X", argb & 0xFFFFFF);
    }

    private void showCode() {
        if (hex == null) return;
        syncing = true;
        hex.setValue(code(color));
        syncing = false;
    }

    private EditBox box(int bx, int by, int bw, String value, int length, java.util.function.Consumer<String> changed) {
        EditBox box = new EditBox(this.font, bx, by, bw, 18, Component.literal(""));
        box.setMaxLength(length);
        box.setValue(value);
        box.setResponder(changed);
        return addRenderableWidget(box);
    }

    @Override
    protected void init() {
        int px = left(), py = top();
        EditBox first = box(px + 14, py + 38, W - 28, name, 40, v -> name = v);
        int third = (W - 28 - 12) / 3;
        box(px + 14, py + 72, third, x, 9, v -> x = v);
        box(px + 14 + third + 6, py + 72, third, y, 6, v -> y = v);
        box(px + 14 + (third + 6) * 2, py + 72, third, z, 9, v -> z = v);
        hex = box(barX(), hexY(), 72, code(color), 7, v -> {
            String digits = v.startsWith("#") ? v.substring(1) : v;
            if (!syncing && digits.matches("[0-9a-fA-F]{6}")) pick(0xFF000000 | Integer.parseInt(digits, 16));
        });
        addRenderableWidget(new Ui.IconButton(px + 14, py + H - 28, 100, 20, null, Component.literal("Speichern"), Ui.IconButton.Style.ACCENT, 0, b -> save()));
        addRenderableWidget(new Ui.IconButton(px + W - 114, py + H - 28, 100, 20, null, Component.literal("Zurück"), b -> onClose()));
        setInitialFocus(first);
    }

    private static int number(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void save() {
        waypoint.name = name.isBlank() ? Tr.t("Wegpunkt") : name.trim();
        waypoint.x = number(x, waypoint.x);
        waypoint.y = number(y, waypoint.y);
        waypoint.z = number(z, waypoint.z);
        waypoint.color = color;
        MapData.put(waypoint);
        onClose();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        WorldMapScreen map = WorldMapScreen.behind(parent);
        if (map != null) map.backdrop(g, this.width, this.height);
        g.fill(0, 0, this.width, this.height, map == null ? 0x90000000 : 0x50000000); // die Karte bleibt gut zu sehen
        Ui.themedPanel(g, left(), top(), W, H);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        int px = left(), py = top();
        Ui.headingText(g, Tr.t("Wegpunkt"), px + 14, py + 12, Ui.TEXT);
        String where = MapData.dimensionName(waypoint.dimension);
        Ui.text(g, where, px + W - 14 - Ui.width(where), py + 13, Ui.TEXT_DIM);
        Ui.text(g, "Name", px + 14, py + 28, Ui.TEXT_DIM);
        int third = (W - 28 - 12) / 3;
        Ui.text(g, "X", px + 14, py + 61, Ui.TEXT_DIM);
        Ui.text(g, "Y", px + 14 + third + 6, py + 61, Ui.TEXT_DIM);
        Ui.text(g, "Z", px + 14 + (third + 6) * 2, py + 61, Ui.TEXT_DIM);
        Theme.paused = true; // Farben zeigen, wie sie sind: Gruen nicht in die Themefarbe drehen
        for (int i = 0; i < MapData.COLORS.length; i++) {
            int sx = swatchX(i), sy = py + 98;
            if (MapData.COLORS[i] == color) DeuRender.roundRect(g, sx - 2, sy - 2, SWATCH + 4, SWATCH + 4, 7, 0xFFFFFFFF);
            DeuRender.roundRect(g, sx, sy, SWATCH, SWATCH, 5, MapData.COLORS[i]);
        }
        for (int i = 0; i < BARS.length; i++) {
            int by = barY(i);
            Ui.text(g, BARS[i], px + 14, by, Ui.TEXT_DIM);
            for (int column = 0; column < barW(); column++) {
                float at = column / (float) (barW() - 1);
                int shade = i == 0 ? rgb(at, 1f, 1f) : i == 1 ? rgb(hsb[0], at, hsb[2]) : rgb(hsb[0], hsb[1], at);
                g.fill(barX() + column, by, barX() + column + 1, by + BAR_H, shade);
            }
            int knob = barX() + Math.round(hsb[i] * (barW() - 1));
            g.fill(knob - 2, by - 2, knob + 3, by + BAR_H + 2, 0xFF101216);
            g.fill(knob - 1, by - 1, knob + 2, by + BAR_H + 1, 0xFFFFFFFF);
        }
        DeuRender.roundRect(g, barX() + 80, hexY(), barW() - 80, 18, 5, color);
        Theme.paused = false;
        Ui.text(g, "Hex", px + 14, hexY() + 5, Ui.TEXT_DIM);
    }

    private void slide(double mx) {
        hsb[dragged] = (float) Math.max(0, Math.min(1, (mx - barX()) / (barW() - 1)));
        color = rgb(hsb[0], hsb[1], hsb[2]);
        showCode();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        int sy = top() + 98;
        for (int i = 0; i < MapData.COLORS.length; i++) {
            if (e.x() >= swatchX(i) && e.x() < swatchX(i) + SWATCH && e.y() >= sy && e.y() < sy + SWATCH) {
                pick(MapData.COLORS[i]);
                showCode();
                return true;
            }
        }
        for (int i = 0; i < BARS.length; i++) {
            if (e.x() >= barX() - 3 && e.x() < barX() + barW() + 3 && e.y() >= barY(i) - 3 && e.y() < barY(i) + BAR_H + 3) {
                dragged = i;
                slide(e.x());
                return true;
            }
        }
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragged < 0) return super.mouseDragged(e, dx, dy);
        slide(e.x());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        dragged = -1;
        return super.mouseReleased(e);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) {
            save();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(parent);
    }
}

package eu.deusmp.deucore.screen;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.Theme;
import eu.deusmp.deucore.Tr;
import eu.deusmp.deucore.map.MapData;
import eu.deusmp.deucore.map.MapView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Wegpunkt anlegen oder aendern: Name, Koordinaten und Farbe (aus den Vorschlaegen oder selbst gemischt) links, rechts
 * das Symbol im Schildchen (oder der Anfangsbuchstabe) und seine Form.
 */
public class WaypointEditScreen extends Screen {
    private static final int W = 392, H = 250, LW = 190, SWATCH = 18;
    private static final int BARS_Y = 126, BAR_H = 8, BAR_GAP = 14, LABEL_W = 56;
    private static final int CELL = 26, CELL_GAP = 4, COLUMNS = 5, GRID_Y = 40, RIGHT = 218;
    private static final String[] BARS = {"Farbton", "Sättigung", "Helligkeit"};
    /** Symbole fuer das Schildchen: leer ist der Anfangsbuchstabe des Namens */
    public static final String[] ICONS = {"", "mod_wp-pin", "mod_wp-home", "mod_wp-star", "mod_wp-flag", "mod_wp-skull", "mod_wp-sword", "mod_wp-pickaxe", "mod_wp-gem",
            "mod_wp-chest", "mod_wp-portal", "mod_wp-tree", "mod_wp-wheat", "mod_wp-fish", "mod_wp-boat", "mod_wp-bed", "mod_wp-flame", "mod_wp-heart", "mod_wp-tower",
            "mod_wp-mountain"};
    private static final String[] SHAPES = {"Abgerundet", "Kreis", "Raute", "Ohne"};

    final Screen parent;
    private final MapData.Waypoint waypoint;
    /** so wie die Eingaben jetzt sind: fuer die Vorschau des Schildchens */
    private final MapData.Waypoint preview = new MapData.Waypoint();
    private String name, x, y, z;
    private int color;
    private String icon;
    private int shape;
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
        icon = waypoint.icon == null ? "" : waypoint.icon;
        shape = Math.floorMod(waypoint.shape, SHAPES.length);
        pick(waypoint.color);
    }

    private int left() { return (this.width - W) / 2; }
    private int top() { return (this.height - H) / 2; }
    private int swatchX(int i) { return left() + 14 + i * (SWATCH + 5); }
    private int barX() { return left() + 14 + LABEL_W; }
    private int barW() { return LW - LABEL_W; }
    private int barY(int i) { return top() + BARS_Y + i * BAR_GAP; }
    private int hexY() { return top() + BARS_Y + 3 * BAR_GAP + 4; }
    private int rightX() { return left() + RIGHT; }
    private int cellX(int i) { return rightX() + i % COLUMNS * (CELL + CELL_GAP); }
    private int cellY(int i) { return top() + GRID_Y + i / COLUMNS * (CELL + CELL_GAP); }
    private int shapeY() { return top() + GRID_Y + 4 * (CELL + CELL_GAP) + 22; }
    private int shapeX(int i) { return rightX() + i * (CELL + CELL_GAP); }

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
        EditBox first = box(px + 14, py + 38, LW, name, 40, v -> name = v);
        int third = (LW - 12) / 3;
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
        waypoint.icon = icon;
        waypoint.shape = shape;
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
        Ui.text(g, where, px + RIGHT - 14 - Ui.width(where), py + 13, Ui.TEXT_DIM);
        Ui.text(g, "Name", px + 14, py + 28, Ui.TEXT_DIM);
        int third = (LW - 12) / 3;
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
        drawLook(g, mouseX, mouseY);
    }

    /** rechts: Symbol und Form des Schildchens, dazu die Vorschau */
    private void drawLook(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int px = left(), py = top();
        Ui.text(g, "Symbol", rightX(), py + 28, Ui.TEXT_DIM);
        String letter = name.isBlank() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
        for (int i = 0; i < ICONS.length; i++) {
            int cx = cellX(i), cy = cellY(i);
            boolean chosen = ICONS[i].equals(icon), hover = mouseX >= cx && mouseX < cx + CELL && mouseY >= cy && mouseY < cy + CELL;
            if (chosen) DeuRender.roundRect(g, cx - 1, cy - 1, CELL + 2, CELL + 2, 6, Ui.ACCENT);
            DeuRender.roundRect(g, cx, cy, CELL, CELL, 5, hover ? Ui.CARD_HOVER : Ui.FIELD);
            if (ICONS[i].isEmpty()) Ui.centered(g, letter, cx + CELL / 2, cy + (CELL - 8) / 2, Ui.TEXT);
            else Ui.iconCentered(g, ICONS[i], cx + CELL / 2, cy + CELL / 2, 14, Ui.TEXT);
        }
        Ui.text(g, "Form", rightX(), shapeY() - 12, Ui.TEXT_DIM);
        for (int i = 0; i < SHAPES.length; i++) {
            int sx = shapeX(i), sy = shapeY();
            boolean chosen = i == shape, hover = mouseX >= sx && mouseX < sx + CELL && mouseY >= sy && mouseY < sy + CELL;
            if (chosen) DeuRender.roundRect(g, sx - 1, sy - 1, CELL + 2, CELL + 2, 6, Ui.ACCENT);
            DeuRender.roundRect(g, sx, sy, CELL, CELL, 5, hover ? Ui.CARD_HOVER : Ui.FIELD);
            // die Form als Umriss in der Mitte
            Theme.paused = true;
            int mid = CELL / 2;
            switch (i) {
                case 1 -> DeuRender.roundRect(g, sx + mid - 6, sy + mid - 6, 12, 12, 6, 0xFFE8ECEF);
                case 2 -> {
                    g.pose().pushMatrix();
                    g.pose().translate(sx + mid, sy + mid);
                    g.pose().rotate((float) (Math.PI / 4));
                    g.fill(-5, -5, 5, 5, 0xFFE8ECEF);
                    g.pose().popMatrix();
                }
                case 3 -> Ui.iconCentered(g, icon.isEmpty() ? "mod_wp-pin" : icon, sx + mid, sy + mid, 13, 0xFFE8ECEF);
                default -> DeuRender.roundRect(g, sx + mid - 6, sy + mid - 6, 12, 12, 3, 0xFFE8ECEF);
            }
            Theme.paused = false;
        }
        // Vorschau, wie das Schildchen auf der Karte aussieht
        preview.name = name.isBlank() ? "?" : name;
        preview.color = color;
        preview.icon = icon;
        preview.shape = shape;
        MapView.point(g, rightX() + 4 * (CELL + CELL_GAP) + 16, shapeY() + CELL / 2.0, preview);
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
        for (int i = 0; i < ICONS.length; i++) {
            if (e.x() >= cellX(i) && e.x() < cellX(i) + CELL && e.y() >= cellY(i) && e.y() < cellY(i) + CELL) {
                icon = ICONS[i];
                return true;
            }
        }
        for (int i = 0; i < SHAPES.length; i++) {
            if (e.x() >= shapeX(i) && e.x() < shapeX(i) + CELL && e.y() >= shapeY() && e.y() < shapeY() + CELL) {
                shape = i;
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

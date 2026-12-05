package eu.deusmp.deucore.screen;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.Theme;
import eu.deusmp.deucore.map.MapData;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;

import java.util.List;

/** Alle Wegpunkte einer Dimension: ein- und ausblenden, hinteleportieren, aendern, loeschen. */
public class WaypointListScreen extends Screen {
    private static final int ROW = 26;
    final Screen parent;
    private String dimension;
    private int scroll;

    public WaypointListScreen(Screen parent) {
        super(Component.literal("Wegpunkte"));
        this.parent = parent;
        this.dimension = MapData.dimension();
    }

    private int pw() { return Math.min(420, this.width - 20); }
    private int ph() { return Math.min(300, this.height - 20); }
    private int px() { return (this.width - pw()) / 2; }
    private int py() { return (this.height - ph()) / 2; }
    private int rows() { return Math.max(1, (ph() - 76) / ROW); }

    private List<MapData.Waypoint> all() {
        return MapData.waypoints(dimension);
    }

    @Override
    protected void init() {
        int px = px(), py = py(), pw = pw();
        addRenderableWidget(new Ui.IconButton(px + pw - 30, py + 10, 20, 20, Ui.I_CLOSE, Component.empty(), Ui.IconButton.Style.DANGER, 0, b -> onClose()));
        List<String> dimensions = MapData.dimensions();
        if (dimensions.size() > 1) {
            addRenderableWidget(new Ui.IconButton(px + pw - 162, py + 11, 124, 18, null, Component.literal(MapData.dimensionName(dimension)), b -> {
                dimension = dimensions.get((dimensions.indexOf(dimension) + 1) % dimensions.size());
                scroll = 0;
                rebuildWidgets();
            }));
        }
        List<MapData.Waypoint> list = all();
        scroll = Math.max(0, Math.min(scroll, list.size() - rows()));
        int y = py + 40;
        for (int i = scroll; i < Math.min(list.size(), scroll + rows()); i++, y += ROW) {
            MapData.Waypoint w = list.get(i);
            int bx = px + pw - 10 - 22;
            addRenderableWidget(new Ui.IconButton(bx, y + 3, 20, 18, Ui.I_CLOSE, Component.empty(), Ui.IconButton.Style.DANGER, 0, b -> {
                MapData.remove(w);
                rebuildWidgets();
            }));
            addRenderableWidget(new Ui.IconButton(bx - 22, y + 3, 20, 18, Ui.I_PAINT, Component.empty(), b -> this.minecraft.gui.setScreen(new WaypointEditScreen(this, w))));
            addRenderableWidget(new Ui.IconButton(bx - 44, y + 3, 20, 18, w.hidden ? Ui.I_MINUS : Ui.I_EYE, Component.empty(), b -> {
                w.hidden = !w.hidden;
                MapData.put(w);
                rebuildWidgets();
            }));
            addRenderableWidget(new Ui.IconButton(bx - 74, y + 3, 28, 18, null, Component.literal("TP"), b -> {
                this.minecraft.gui.setScreen(null);
                MapData.teleport(w.dimension, w.x, w.y, w.z);
            }));
        }
        addRenderableWidget(new Ui.IconButton(px + 10, py + ph() - 28, 120, 20, Ui.I_PLUS, Component.literal("Neuer Punkt"), Ui.IconButton.Style.ACCENT, 0, b -> {
            if (this.minecraft.player == null) return;
            BlockPos at = this.minecraft.player.blockPosition();
            this.minecraft.gui.setScreen(new WaypointEditScreen(this, MapData.draft(MapData.dimension(), at.getX(), at.getY(), at.getZ())));
        }));
        addRenderableWidget(new Ui.IconButton(px + pw - 82, py + ph() - 28, 72, 20, null, Component.literal("Zurück"), b -> onClose()));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        WorldMapScreen map = WorldMapScreen.behind(parent);
        if (map != null) map.backdrop(g, this.width, this.height);
        g.fill(0, 0, this.width, this.height, map == null ? 0x90000000 : 0x50000000); // die Karte bleibt gut zu sehen
        Ui.themedPanel(g, px(), py(), pw(), ph());
        int px = px(), py = py(), pw = pw();
        List<MapData.Waypoint> list = all();
        int y = py + 40;
        for (int i = scroll; i < Math.min(list.size(), scroll + rows()); i++, y += ROW) {
            MapData.Waypoint w = list.get(i);
            DeuRender.roundRect(g, px + 10, y + 1, pw - 20, ROW - 3, 5, Ui.CARD);
            Theme.paused = true; // die Farbe des Wegpunkts, nicht die Themefarbe
            DeuRender.roundRect(g, px + 17, y + 7, 10, 10, 5, w.hidden ? (w.color & 0xFFFFFF) | 0x60000000 : w.color);
            Theme.paused = false;
            int room = pw - 20 - 78 - 28;
            Ui.text(g, Ui.ellipsize(w.name, room), px + 34, y + 3, w.hidden ? Ui.TEXT_DIM : Ui.TEXT);
            String where = w.x + ", " + w.y + ", " + w.z;
            if (this.minecraft.player != null && w.dimension.equals(MapData.dimension())) {
                double dx = w.x - this.minecraft.player.getX(), dz = w.z - this.minecraft.player.getZ();
                where += "   " + Math.round(Math.sqrt(dx * dx + dz * dz)) + " m";
            }
            Ui.text(g, where, px + 34, y + 13, Ui.TEXT_DIM);
        }
        if (list.isEmpty()) Ui.centered(g, "Noch keine Wegpunkte. Mit B setzt du einen.", this.width / 2, py + ph() / 2 - 4, Ui.TEXT_DIM);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        Ui.headingText(g, eu.deusmp.deucore.Tr.t("Wegpunkte"), px() + 14, py() + 15, Ui.TEXT);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0) return false;
        int next = Math.max(0, Math.min(all().size() - rows(), scroll + (scrollY > 0 ? -1 : 1)));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_U) {
            onClose();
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

package eu.deusmp.deucore.screen;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.Features;
import eu.deusmp.deucore.Theme;
import eu.deusmp.deucore.Tr;
import eu.deusmp.deucore.map.MapArrow;
import eu.deusmp.deucore.map.MapData;
import eu.deusmp.deucore.map.MapView;
import eu.deusmp.deucore.map.WaypointShare;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Weltkarte (wie Xaero's World Map, im Stil des DeuClients): alle erkundeten Bloecke, mit der Maus verschieben und mit
 * dem Rad weich zoomen. Rechtsklick oeffnet ein Menue; unten Knoepfe fuer Zoom, Einstellungen, Wegpunktfenster, Hoehle,
 * Dimension, Spur, Chunk-Gitter, Schleim-Chunks und den Export als Bild.
 */
public class WorldMapScreen extends Screen {
    private static final float MIN_ZOOM = 0.015625f, MAX_ZOOM = 128f;
    /** je Raste des Rads (fein, normal, schnell) bzw. je Klick auf Plus und Minus */
    private static final double[] WHEEL = {1.08, 1.15, 1.32};
    private static final double CLICK = 1.35;
    private static final float[] START = {0f, 0.5f, 1f, 2f, 4f, 8f, 16f};
    private static final int[] BACKGROUND = {0xFF0C0D10, 0xFF000000, 0xFF2A2D33};
    private static final int MENU_W = 130, MENU_ROW = 15, PANEL_W = 148, ROW = 16;
    private static float zoom = 1f;
    private static boolean panel;

    private record Entry(String label, Runnable run) {}

    private record Hint(Ui.IconButton button, String text) {}

    private double centerX, centerZ;
    /** Mitte, mit der gezeichnet wird: auf Bildschirm-Pixel gerastert, damit Karte und Marker gleich ruecken */
    private double drawX, drawZ;
    private float shown = zoom;
    private boolean placed, caveView, zooming, dragging;
    private int age;
    /** beim weichen Zoomen bleibt dieser Punkt der Welt an seiner Stelle auf dem Bildschirm */
    private double anchorX, anchorZ, anchorMx, anchorMy;
    private String dimension = MapData.dimension();
    private List<Entry> menu = List.of();
    private int menuX, menuY, listScroll;
    private String menuTitle = "", filter = "";
    private final List<Hint> hints = new ArrayList<>();

    public WorldMapScreen() {
        super(Component.literal("Weltkarte"));
        DeuConfig cfg = DeuConfig.get();
        float start = START[Math.floorMod(cfg.worldZoomStart, START.length)];
        if (start > 0) zoom = shown = start;
        if (cfg.worldPanelOpen) panel = true;
    }

    private boolean here() {
        return dimension.equals(MapData.dimension());
    }

    private int panelX() {
        return this.width - PANEL_W - 6;
    }

    @Override
    public void tick() {
        super.tick();
        // direkt nach dem Betreten einer Welt haelt das Spiel den Zeiger manchmal noch in der Mitte fest
        age++;
        // haelt das Spiel den Zeiger doch (wieder) fest, etwa weil andere Mods ihn greifen, geben wir ihn sofort frei
        if (this.minecraft.mouseHandler.isMouseGrabbed()) this.minecraft.mouseHandler.releaseMouse();
        if (age <= 40 || age % 10 == 0) eu.deusmp.deucore.compat.Platform.freeCursor();
    }

    @Override
    protected void init() {
        if (!placed) {
            home();
            caveView = MapData.underground();
        }
        placed = true;
        hints.clear();
        DeuConfig cfg = DeuConfig.get();
        // links unten: Zoom und Einstellungen
        int y = this.height - 26;
        tool(6, y, Ui.I_GEAR, "Weltkarten-Einstellungen", false, () -> settings("worldmap"));
        // die Minimap gibt es nicht, wenn Xaero's Minimap sie ersetzt
        if (Features.all(parent -> parent).stream().anyMatch(f -> f.id().equals("minimap"))) {
            tool(6, y -= 22, "mod_minimap", "Minimap-Einstellungen", false, () -> settings("minimap"));
        }
        tool(6, y -= 22, Ui.I_MINUS, "Verkleinern", false, () -> step(1 / CLICK, this.width / 2.0, this.height / 2.0));
        tool(6, y -= 22, Ui.I_PLUS, "Vergrößern", false, () -> step(CLICK, this.width / 2.0, this.height / 2.0));
        tool(6, y - 22, Ui.I_INFO, "Ziehen: verschieben. Rad: Zoom. Leertaste: zu dir. Rechtsklick: Menü. Tab: Köpfe.", false, () -> {});
        // rechts unten, neben dem Wegpunktfenster
        int x = (panel ? panelX() : this.width) - 26;
        y = this.height - 26;
        tool(x, y, Ui.I_STAR, "Wegpunkte", panel, () -> {
            panel = !panel;
            rebuildWidgets();
        });
        tool(x, y -= 22, Ui.I_HOME, "Zu mir", false, this::home);
        tool(x, y -= 22, Ui.I_MOON, "Höhle", caveView, () -> {
            caveView = !caveView;
            if (caveView) {
                dimension = MapData.dimension();
                home();
            }
            rebuildWidgets();
        });
        List<String> dimensions = MapData.dimensions();
        if (dimensions.size() > 1) {
            tool(x, y -= 22, Ui.I_GLOBE, "Nächste Dimension", false, () -> {
                dimension = dimensions.get((dimensions.indexOf(dimension) + 1) % dimensions.size());
                caveView = false;
                home();
                rebuildWidgets();
            });
        }
        tool(x, y -= 22, "mod_footsteps", "Spur", cfg.mapTrail, () -> flip(() -> cfg.mapTrail = !cfg.mapTrail));
        tool(x, y -= 22, Ui.I_GRID, "Chunk-Gitter", cfg.mapGrid, () -> flip(() -> cfg.mapGrid = !cfg.mapGrid));
        tool(x, y -= 22, "mod_biome", "Biomgrenzen", cfg.mapBiomes, () -> flip(() -> cfg.mapBiomes = !cfg.mapBiomes));
        if (MapData.slime(dimension) != null) {
            tool(x, y -= 22, "mod_slime", "Schleim-Chunks", cfg.mapSlime, () -> flip(() -> cfg.mapSlime = !cfg.mapSlime));
        }
        if (panel) {
            EditBox search = new EditBox(this.font, panelX() + 6, 24, PANEL_W - 12, 16, Component.literal(""));
            search.setMaxLength(40);
            search.setHint(Component.literal(Tr.t("Suchen")));
            search.setValue(filter);
            search.setResponder(v -> {
                filter = v;
                listScroll = 0;
            });
            addRenderableWidget(search);
        }
    }

    /** die Einstellungen einer Funktion; dahinter bleibt die Weltkarte stehen */
    private void settings(String id) {
        Features.all(parent -> parent).stream().filter(f -> f.id().equals(id)).findFirst()
                .ifPresent(f -> this.minecraft.gui.setScreen(new FeatureSettingsScreen(this, f)));
    }

    private void tool(int x, int y, String icon, String hint, boolean on, Runnable run) {
        Ui.IconButton button = new Ui.IconButton(x, y, 20, 20, icon, Component.empty(), b -> run.run()).selected(on);
        hints.add(new Hint(addRenderableWidget(button), hint));
    }

    private void flip(Runnable change) {
        change.run();
        DeuConfig.save();
        rebuildWidgets();
    }

    private void home() {
        if (this.minecraft.player == null) return;
        // andere Dimension: Nether und Oberwelt rechnen im Verhaeltnis 1 zu 8
        double factor = 1;
        String own = MapData.dimension();
        if (!here() && own.endsWith("the_nether") && dimension.endsWith("overworld")) factor = 8;
        if (!here() && own.endsWith("overworld") && dimension.endsWith("the_nether")) factor = 0.125;
        centerOn(this.minecraft.player.getX() * factor, this.minecraft.player.getZ() * factor);
    }

    private void centerOn(double x, double z) {
        zooming = false;
        shown = zoom;
        centerX = x;
        centerZ = z;
    }

    private double worldX(double mx) {
        return centerX + (mx - this.width / 2.0) / shown;
    }

    private double worldZ(double my) {
        return centerZ + (my - this.height / 2.0) / shown;
    }

    private double screenX(double x) {
        return this.width / 2.0 + (x - drawX) * shown;
    }

    private double screenY(double z) {
        return this.height / 2.0 + (z - drawZ) * shown;
    }

    private MapData.Waypoint waypointAt(double mx, double my) {
        if (!DeuConfig.get().worldWaypoints) return null;
        for (MapData.Waypoint w : MapData.shown(dimension)) {
            if (Math.abs(screenX(w.x + 0.5) - mx) <= 6 && Math.abs(screenY(w.z + 0.5) - my) <= 6) return w;
        }
        return null;
    }

    private void step(double factor, double mx, double my) {
        double x = worldX(mx), z = worldZ(my);
        zoom = (float) Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * factor));
        anchorX = x;
        anchorZ = z;
        anchorMx = mx;
        anchorMy = my;
        zooming = true;
    }

    private void animate() {
        if (!zooming) return;
        float target = zoom;
        shown *= (float) Math.pow(target / shown, 0.3);
        if (Math.abs(shown - target) < target * 0.01f) {
            shown = target;
            zooming = false;
        }
        centerX = anchorX - (anchorMx - this.width / 2.0) / shown;
        centerZ = anchorZ - (anchorMy - this.height / 2.0) / shown;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        animate();
        MapData.Waypoint listed = listedAt(mouseX, mouseY);
        // mit offenem Menue bleibt der Chunk markiert, auf den geklickt wurde
        if (!menu.isEmpty()) drawMap(g, listed, menuX, menuY);
        else if (inPanel(mouseX, mouseY) || hints.stream().anyMatch(h -> h.button().isMouseOver(mouseX, mouseY))) drawMap(g, listed, -1, -1);
        else drawMap(g, listed, mouseX, mouseY);
        if (DeuConfig.get().worldStatus) bar(g, 6, status(mouseX, mouseY));
        if (panel) drawPanel(g, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, delta);
        drawMenu(g, mouseX, mouseY);
        // ueber einem Wegpunkt (auf der Karte oder in der Liste) oder einem Menuepunkt: Zeiger als Hand
        if (menu.isEmpty() ? waypointAt(mouseX, mouseY) != null || listedAt(mouseX, mouseY) != null : entryAt(mouseX, mouseY) >= 0) eu.deusmp.deucore.Pointer.hand(g);
        if (menu.isEmpty()) {
            for (Hint hint : hints) {
                if (hint.button().isMouseOver(mouseX, mouseY)) {
                    g.nextStratum();
                    Ui.tooltip(g, mouseX, mouseY - 30, hint.text(), 180, this.width, this.height);
                }
            }
        }
    }

    /** die Karte selbst mit Spur, Wesen, Wegpunkten und Spieler */
    private void drawMap(GuiGraphicsExtractor g, MapData.Waypoint listed, double hoverX, double hoverY) {
        DeuConfig cfg = DeuConfig.get();
        g.fill(0, 0, this.width, this.height, BACKGROUND[Math.floorMod(cfg.worldBackground, BACKGROUND.length)]);
        double pixel = shown * DeuRender.totalScale(g); // Bildschirm-Pixel je Block
        drawX = Math.round(centerX * pixel) / pixel;
        drawZ = Math.round(centerZ * pixel) / pixel;
        if (caveView && here()) MapData.wantCave();
        MapData.Layer layer = caveView ? MapData.cave() : MapData.surface(dimension);
        g.pose().pushMatrix();
        g.pose().translate(this.width / 2f, this.height / 2f);
        g.pose().scale(shown, shown);
        MapView.tiles(g, layer, drawX, drawZ, this.width / 2.0 / shown + 8, this.height / 2.0 / shown + 8, cfg.mapBiomes && !caveView && shown < 2 && shown >= 0.25f);
        g.pose().popMatrix();
        chunks(g, cfg);
        if (hoverX >= 0 && cfg.worldHover) hover(g, hoverX, hoverY);
        if (cfg.mapBiomes && !caveView && shown >= 2) MapView.borders(g, layer, this::screenX, this::screenY, worldX(0), worldZ(0), worldX(this.width), worldZ(this.height));
        if (cfg.mapTrail && here()) {
            MapView.trail(g, (x, z) -> screenX(x), (x, z) -> screenY(z),
                    e -> Math.max(e[0], e[2]) > -8 && Math.max(e[1], e[3]) > -8 && Math.min(e[0], e[2]) < this.width + 8 && Math.min(e[1], e[3]) < this.height + 8);
        }
        if (here() && cfg.mapEntities) MapView.entities(g, this::screenX, this::screenY, Math.max(this.width, this.height) / 2.0 / shown, centerX, centerZ, caveView);
        for (MapData.Waypoint w : MapData.shown(dimension)) {
            if (!cfg.worldWaypoints && w != listed) continue;
            double x = screenX(w.x + 0.5), y = screenY(w.z + 0.5);
            if (w == listed) {
                MapView.place(g, x, y);
                DeuRender.roundRect(g, -9, -9, 18, 18, 6, 0xC0FFFFFF);
                g.pose().popMatrix();
            }
            MapView.point(g, x, y, w);
            if (cfg.mapNames || w == listed) {
                MapView.place(g, x, y);
                Ui.centered(g, w.name, 0, 8, 0xFFFFFFFF);
                g.pose().popMatrix();
            }
        }
        if (here() && this.minecraft.player != null) {
            var at = this.minecraft.player.getPosition(MapView.partial());
            MapArrow.WORLD.draw(g, (float) screenX(at.x), (float) screenY(at.z), (float) Math.toRadians(this.minecraft.player.getYRot() - 180));
        }
    }

    /** Hintergrund fuer die Wegpunktfenster, die von der Weltkarte aus geoeffnet werden */
    void backdrop(GuiGraphicsExtractor g, int screenWidth, int screenHeight) {
        this.width = screenWidth;
        this.height = screenHeight;
        drawMap(g, null, -1, -1);
        g.nextStratum();
    }

    /** die Weltkarte, von der aus dieses Fenster geoeffnet wurde (auch ueber die Wegpunktliste), sonst null */
    public static WorldMapScreen behind(Screen screen) {
        while (screen != null) {
            if (screen instanceof WorldMapScreen map) return map;
            if (screen instanceof WaypointEditScreen edit) screen = edit.parent;
            else if (screen instanceof WaypointListScreen list) screen = list.parent;
            else if (screen instanceof FeatureSettingsScreen settings) screen = settings.parent();
            else break;
        }
        return null;
    }

    /** der Chunk unter der Maus, leicht weiss mit feinem Rand */
    private void hover(GuiGraphicsExtractor g, double mx, double my) {
        int cx = (int) Math.floor(worldX(mx)) >> 4, cz = (int) Math.floor(worldZ(my)) >> 4;
        MapView.place(g, screenX(cx * 16.0), screenY(cz * 16.0));
        g.pose().pushMatrix();
        g.pose().scale(shown, shown);
        g.fill(0, 0, 16, 16, 0x30FFFFFF);
        g.pose().popMatrix();
        int size = Math.round(16 * shown);
        if (size >= 6) DeuRender.roundOutline(g, 0, 0, size, size, 0, 0x70FFFFFF);
        g.pose().popMatrix();
    }

    /** Chunk-Gitter und Schleim-Chunks, erst wenn ein Chunk gross genug ist */
    private void chunks(GuiGraphicsExtractor g, DeuConfig cfg) {
        if (shown < 0.5f) return;
        MapData.Slime slime = cfg.mapSlime ? MapData.slime(dimension) : null;
        if (!cfg.mapGrid && slime == null) return;
        int x0 = (int) Math.floor(worldX(0)) >> 4, x1 = (int) Math.floor(worldX(this.width)) >> 4;
        int z0 = (int) Math.floor(worldZ(0)) >> 4, z1 = (int) Math.floor(worldZ(this.height)) >> 4;
        if (slime != null) {
            for (int cz = z0; cz <= z1; cz++) {
                for (int cx = x0; cx <= x1; cx++) {
                    if (!slime.at(cx, cz)) continue;
                    MapView.place(g, screenX(cx * 16.0), screenY(cz * 16.0));
                    g.pose().scale(shown, shown);
                    g.fill(0, 0, 16, 16, 0x604CE04C);
                    g.pose().popMatrix();
                }
            }
        }
        if (cfg.mapGrid) {
            for (int cx = x0; cx <= x1 + 1; cx++) {
                MapView.place(g, screenX(cx * 16.0), 0);
                g.fill(0, 0, 1, this.height, 0x38000000);
                g.pose().popMatrix();
            }
            for (int cz = z0; cz <= z1 + 1; cz++) {
                MapView.place(g, 0, screenY(cz * 16.0));
                g.fill(0, 0, this.width, 1, 0x38000000);
                g.pose().popMatrix();
            }
        }
    }

    /** Koordinaten, Hoehe und Biom unter der Maus */
    private String status(int mouseX, int mouseY) {
        int bx = (int) Math.floor(worldX(mouseX)), bz = (int) Math.floor(worldZ(mouseY));
        StringBuilder text = new StringBuilder().append("X: ").append(bx).append("   Z: ").append(bz);
        int height = here() ? MapData.height(bx, bz) : MapData.UNKNOWN_HEIGHT;
        if (height != MapData.UNKNOWN_HEIGHT && this.minecraft.level != null) {
            text.append("   Y: ").append(height - 1);
            String id = this.minecraft.level.getBiome(new BlockPos(bx, height, bz)).getRegisteredName();
            text.append("   ").append(Component.translatable("biome." + id.replace(':', '.')).getString());
        } else if (!caveView) { // nicht geladen: das gemerkte Biom
            String id = MapData.biomeAt(MapData.surface(dimension), bx, bz);
            if (id != null) text.append("   ").append(Component.translatable("biome." + id.replace(':', '.')).getString());
        }
        if (!here() || MapData.dimensions().size() > 1) text.append("   ").append(MapData.dimensionName(dimension));
        if (DeuConfig.get().worldChunk) text.append("   Chunk ").append(bx >> 4).append(", ").append(bz >> 4);
        text.append("   x").append(new java.text.DecimalFormat("0.##", java.text.DecimalFormatSymbols.getInstance(Locale.ROOT)).format(zoom));
        return text.toString();
    }

    private void bar(GuiGraphicsExtractor g, int y, String text) {
        int w = Ui.width(text) + 16;
        // neben dem offenen Wegpunktfenster zentrieren
        int x = Math.max(4, ((panel ? panelX() : this.width) - w) / 2);
        DeuRender.roundRect(g, x, y, w, 14, 4, 0xD0101216);
        Ui.text(g, text, x + 8, y + 3, 0xFFE8ECEF);
    }

    /* ---------------- Wegpunktfenster ---------------- */

    private List<MapData.Waypoint> listed() {
        String wanted = filter.trim().toLowerCase(Locale.ROOT);
        return MapData.waypoints(dimension).stream().filter(w -> w.name.toLowerCase(Locale.ROOT).contains(wanted)).toList();
    }

    private int listRows() {
        return Math.max(1, (this.height - 62) / ROW);
    }

    private boolean inPanel(double mx, double my) {
        return panel && mx >= panelX() && my >= 6 && my < this.height - 6;
    }

    private MapData.Waypoint listedAt(double mx, double my) {
        if (!inPanel(mx, my) || my < 46) return null;
        List<MapData.Waypoint> all = listed();
        int i = listScroll + (int) ((my - 46) / ROW);
        return i < all.size() && i < listScroll + listRows() ? all.get(i) : null;
    }

    private void drawPanel(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = panelX();
        Ui.themedPanel(g, x, 6, PANEL_W, this.height - 12);
        Ui.text(g, "Wegpunkte", x + 8, 12, Ui.TEXT);
        List<MapData.Waypoint> all = listed();
        listScroll = Math.max(0, Math.min(listScroll, all.size() - listRows()));
        MapData.Waypoint hover = listedAt(mouseX, mouseY);
        for (int i = listScroll; i < Math.min(all.size(), listScroll + listRows()); i++) {
            MapData.Waypoint w = all.get(i);
            int y = 46 + (i - listScroll) * ROW;
            if (w == hover) DeuRender.roundRect(g, x + 3, y, PANEL_W - 6, ROW, 4, Ui.GREEN);
            MapView.point(g, x + 12, y + 8, w);
            Ui.text(g, Ui.ellipsize(w.name, PANEL_W - 30), x + 23, y + 4, w.hidden ? Ui.TEXT_DIM : Ui.TEXT);
        }
        if (all.isEmpty()) Ui.text(g, "Keine", x + 8, 50, Ui.TEXT_DIM);
    }

    /* ---------------- Rechtsklick-Menue ---------------- */

    private void openMenu(double mx, double my) {
        List<Entry> entries = new ArrayList<>();
        MapData.Waypoint hit = inPanel(mx, my) ? listedAt(mx, my) : waypointAt(mx, my);
        if (hit != null) {
            menuTitle = hit.name;
            entries.add(new Entry("Teleportieren", () -> {
                onClose();
                MapData.teleport(hit.dimension, hit.x, hit.y, hit.z);
            }));
            entries.add(new Entry("Bearbeiten", () -> this.minecraft.gui.setScreen(new WaypointEditScreen(this, hit))));
            entries.add(new Entry("Im Chat teilen", () -> share(hit)));
            entries.add(new Entry(hit.hidden ? "Einblenden" : "Ausblenden", () -> {
                hit.hidden = !hit.hidden;
                MapData.put(hit);
            }));
            entries.add(new Entry("Löschen", () -> MapData.remove(hit)));
        } else if (!inPanel(mx, my)) {
            int bx = (int) Math.floor(worldX(mx)), bz = (int) Math.floor(worldZ(my));
            menuTitle = bx + ", " + bz;
            int found = here() ? MapData.height(bx, bz) : MapData.UNKNOWN_HEIGHT;
            int y = found != MapData.UNKNOWN_HEIGHT ? found : this.minecraft.player == null ? 64 : this.minecraft.player.blockPosition().getY();
            entries.add(new Entry("Wegpunkt hier", () -> this.minecraft.gui.setScreen(new WaypointEditScreen(this, MapData.draft(dimension, bx, y, bz)))));
            entries.add(new Entry("Teleportieren", () -> {
                onClose();
                MapData.teleport(dimension, bx, found, bz);
            }));
            entries.add(new Entry("Koordinaten kopieren", () -> this.minecraft.keyboardHandler.setClipboard(bx + " " + y + " " + bz)));
        }
        menu = entries;
        menuX = (int) Math.min(mx, this.width - MENU_W - 4);
        menuY = (int) Math.min(my, this.height - (entries.size() + 1) * MENU_ROW - 8);
    }

    private void share(MapData.Waypoint w) {
        if (this.minecraft.player == null) return;
        this.minecraft.player.connection.sendChat(WaypointShare.text(w));
        onClose();
    }

    private int entryAt(double mx, double my) {
        if (mx < menuX || mx >= menuX + MENU_W) return -1;
        int i = (int) Math.floor((my - menuY - MENU_ROW - 2) / MENU_ROW);
        return i >= 0 && i < menu.size() ? i : -1;
    }

    private void drawMenu(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (menu.isEmpty()) return;
        g.nextStratum();
        Ui.themedPanel(g, menuX, menuY, MENU_W, (menu.size() + 1) * MENU_ROW + 5);
        Ui.centered(g, Ui.ellipsize(menuTitle, MENU_W - 16), menuX + MENU_W / 2, menuY + 5, Ui.TEXT_DIM);
        int hover = entryAt(mouseX, mouseY);
        for (int i = 0; i < menu.size(); i++) {
            int y = menuY + MENU_ROW + 2 + i * MENU_ROW;
            if (i == hover) DeuRender.roundRect(g, menuX + 3, y, MENU_W - 6, MENU_ROW, 3, Ui.GREEN);
            Ui.centered(g, menu.get(i).label(), menuX + MENU_W / 2, y + 4, Ui.TEXT);
        }
    }

    /* ---------------- Eingaben ---------------- */

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // die Karte fuellt den ganzen Bildschirm
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (!menu.isEmpty()) {
            int i = entryAt(e.x(), e.y());
            List<Entry> open = menu;
            menu = List.of();
            if (i >= 0) {
                open.get(i).run().run();
                return true;
            }
            if (e.button() != InputConstants.MOUSE_BUTTON_RIGHT) return true;
        }
        if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            openMenu(e.x(), e.y());
            return true;
        }
        if (super.mouseClicked(e, doubleClick)) return true;
        if (inPanel(e.x(), e.y())) {
            MapData.Waypoint listed = listedAt(e.x(), e.y());
            if (listed != null) centerOn(listed.x + 0.5, listed.z + 0.5);
            return true;
        }
        MapData.Waypoint hit = waypointAt(e.x(), e.y());
        if (hit != null) this.minecraft.gui.setScreen(new WaypointEditScreen(this, hit));
        else dragging = e.button() == InputConstants.MOUSE_BUTTON_LEFT;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        dragging = false;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        // nur ziehen, wenn die Karte wirklich angeklickt wurde: so wandert sie nie von allein
        if (!dragging || e.button() != InputConstants.MOUSE_BUTTON_LEFT || inPanel(e.x(), e.y())) return false;
        zooming = false;
        shown = zoom;
        centerX -= dx / shown;
        centerZ -= dy / shown;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0) return false;
        menu = List.of();
        if (inPanel(mouseX, mouseY)) listScroll += scrollY > 0 ? -1 : 1;
        else step(Math.pow(WHEEL[Math.floorMod(DeuConfig.get().worldZoomSpeed, WHEEL.length)], scrollY), mouseX, mouseY);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (getFocused() instanceof EditBox && !e.isEscape()) return super.keyPressed(e);
        // Tab zeigt die Koepfe, soll also nicht zwischen den Knoepfen springen
        if (e.key() == InputConstants.KEY_TAB) return true;
        if (e.key() == InputConstants.KEY_SPACE) {
            home();
            return true;
        }
        if (e.key() == InputConstants.KEY_M && eu.deusmp.deucore.Keys.only(false, e.key())) {
            onClose();
            return true;
        }
        if (e.key() == InputConstants.KEY_U && eu.deusmp.deucore.Keys.only(false, e.key())) {
            this.minecraft.gui.setScreen(new WaypointListScreen(this));
            return true;
        }
        return super.keyPressed(e);
    }
}

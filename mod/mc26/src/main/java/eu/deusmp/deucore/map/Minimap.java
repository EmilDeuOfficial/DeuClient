package eu.deusmp.deucore.map;

import com.mojang.blaze3d.platform.InputConstants;
import de.erik.glasshud.gui.Glass;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.Keys;
import eu.deusmp.deucore.DeuCore;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.Theme;
import eu.deusmp.deucore.Tr;
import eu.deusmp.deucore.compat.Platform;
import eu.deusmp.deucore.screen.Ui;
import eu.deusmp.deucore.screen.WaypointEditScreen;
import eu.deusmp.deucore.screen.WaypointListScreen;
import eu.deusmp.deucore.screen.WorldMapScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Minimap samt Tasten (wie Xaero's Minimap, im Stil des DeuClients): M Weltkarte, B neuer Wegpunkt, U Wegpunktliste,
 * I und O Zoom, Z vergroessert. Eckig oder rund, mit Himmelsrichtungen auf dem Rahmen, Radar mit Koepfen, Wegpunkten,
 * Hoehlenansicht, Chunk-Gitter, Schleim-Chunks und Angaben darunter.
 */
public final class Minimap {
    private Minimap() {}

    public static final boolean MINIMAP_REPLACED = FabricLoader.getInstance().isModLoaded("xaerominimap");
    public static final boolean WORLDMAP_REPLACED = FabricLoader.getInstance().isModLoaded("xaeroworldmap");

    private static final int[] SIZES = {76, 104, 136};
    public static final float[] ZOOMS = {0.5f, 1f, 2f, 4f, 8f};
    /** Ecke "Frei": die Lage steht in minimapX und minimapY */
    public static final int FREE = 4;
    private static final int FRAME = 4, GAP = 3, DARK = 0xFF101216;
    private static final MapImage IMAGE = new MapImage("minimap");
    private static final Set<Integer> DOWN = new HashSet<>();
    private static boolean enlarged, wasDead;
    private static List<de.erik.glasshud.hud.HudRenderer.Rect> drawn = List.of();

    /** Flaechen der zuletzt gezeichneten Minimap samt Rahmen, passend zu ihrer Form; leer, wenn keine zu sehen ist */
    public static List<de.erik.glasshud.hud.HudRenderer.Rect> drawn() {
        return drawn;
    }

    private static List<de.erik.glasshud.hud.HudRenderer.Rect> shape(int x, int y, int size, boolean round) {
        int left = x - FRAME, top = y - FRAME, full = size + FRAME * 2;
        List<de.erik.glasshud.hud.HudRenderer.Rect> parts = new ArrayList<>();
        if (!round) {
            parts.add(new de.erik.glasshud.hud.HudRenderer.Rect(left + 3, top, full - 6, full));
            parts.add(new de.erik.glasshud.hud.HudRenderer.Rect(left, top + 3, full, full - 6));
            return parts;
        }
        double radius = full / 2.0;
        for (int row = 0; row < full; row += 4) {
            double off = row + 2 - radius, half = Math.sqrt(Math.max(0, radius * radius - off * off));
            parts.add(new de.erik.glasshud.hud.HudRenderer.Rect((int) Math.round(left + radius - half), top + row, (int) Math.round(half * 2), Math.min(4, full - row)));
        }
        return parts;
    }

    public static void register() {
        // vor dem Fadenkreuz: das Kreuz liegt dann ueber dem Schildchen
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "waypoints"), WorldMarkers::render);
        HudElementRegistry.attachElementBefore(VanillaHudElements.BOSS_BAR, Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "minimap"), Minimap::render);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> MapData.save());
    }

    public static boolean minimap() {
        return !MINIMAP_REPLACED && DeuConfig.get().minimap;
    }

    static boolean worldmap() {
        return !WORLDMAP_REPLACED && DeuConfig.get().worldMap;
    }

    /** true nur in dem Tick, in dem die Taste gedrueckt wird */
    private static boolean pressed(int key) {
        if (!Platform.keyDown(key)) {
            DOWN.remove(key);
            return false;
        }
        return DOWN.add(key);
    }

    /** gerade gedrueckt, und ohne weitere Taste dazu */
    private static boolean shortcut(int key) {
        return pressed(key) && Keys.only(false, key);
    }

    /** die Taste gehoert nicht schon dem Zoom */
    private static boolean free(int key) {
        DeuConfig cfg = DeuConfig.get();
        return !cfg.zoom || cfg.zoomKey != key;
    }

    public static void tick(Minecraft mc) {
        if (!minimap() && !worldmap()) {
            enlarged = false;
            return;
        }
        MapData.tick(mc);
        boolean map = shortcut(InputConstants.KEY_M), add = shortcut(InputConstants.KEY_B), list = shortcut(InputConstants.KEY_U);
        boolean in = shortcut(InputConstants.KEY_I), out = shortcut(InputConstants.KEY_O);
        boolean playing = mc.level != null && mc.player != null && mc.gui.screen() == null;
        // beginnt nur, wenn Z allein gedrueckt wird, und haelt, solange Z unten bleibt
        enlarged = playing && minimap() && free(InputConstants.KEY_Z) && Platform.keyDown(InputConstants.KEY_Z)
                && (enlarged || Keys.only(true, InputConstants.KEY_Z));
        if (playing) {
            if (map && worldmap()) {
                mc.gui.setScreen(new WorldMapScreen());
            } else if (add && free(InputConstants.KEY_B)) {
                BlockPos at = mc.player.blockPosition();
                mc.gui.setScreen(new WaypointEditScreen(null, MapData.draft(MapData.dimension(), at.getX(), at.getY(), at.getZ())));
            } else if (list) {
                mc.gui.setScreen(new WaypointListScreen(null));
            } else if (minimap() && (in || out)) {
                DeuConfig cfg = DeuConfig.get();
                cfg.minimapZoom = Math.max(0, Math.min(ZOOMS.length - 1, cfg.minimapZoom + (in ? 1 : -1)));
                DeuConfig.save();
            }
        }
        boolean dead = mc.player != null && mc.player.isDeadOrDying();
        if (dead && !wasDead && DeuConfig.get().waypointDeath) {
            BlockPos at = mc.player.blockPosition();
            MapData.death(at.getX(), at.getY(), at.getZ());
        }
        wasDead = dead;
    }

    /** Hoehe der Karte mit den Angaben, samt Abstand zum Rahmen */
    public static int infoHeight(int lines) {
        return lines == 0 ? 0 : lines * 11 + 10 + GAP;
    }

    /** so viele Zeilen stehen mit den jetzigen Einstellungen unter der Karte */
    public static int infoLines() {
        DeuConfig cfg = DeuConfig.get();
        if (!cfg.minimapInfo) return 0;
        return (cfg.minimapCoords ? 1 : 0) + (cfg.minimapBiome ? 1 : 0) + (cfg.minimapTime || cfg.minimapLight || cfg.minimapClock || cfg.minimapFacing ? 1 : 0);
    }

    /** Zeilen unter der Karte */
    private static List<String> info(Minecraft mc, LocalPlayer player, DeuConfig cfg) {
        List<String> lines = new ArrayList<>();
        if (!cfg.minimapInfo) return lines;
        BlockPos at = player.blockPosition();
        if (cfg.minimapCoords) lines.add(at.getX() + ", " + at.getY() + ", " + at.getZ());
        if (cfg.minimapBiome) {
            String id = mc.level.getBiome(at).getRegisteredName();
            lines.add(Component.translatable("biome." + id.replace(':', '.')).getString());
        }
        StringBuilder last = new StringBuilder();
        if (cfg.minimapTime) {
            long time = Math.floorMod(mc.level.getOverworldClockTime(), 24000L);
            last.append(String.format("%02d:%02d", (time / 1000 + 6) % 24, time % 1000 * 60 / 1000));
        }
        if (cfg.minimapLight) {
            if (!last.isEmpty()) last.append("   ");
            last.append(Tr.t("Licht")).append(' ').append(mc.level.getBrightness(LightLayer.BLOCK, at));
        }
        if (cfg.minimapClock) {
            if (!last.isEmpty()) last.append("   ");
            java.time.LocalTime now = java.time.LocalTime.now();
            last.append(String.format("%02d:%02d", now.getHour(), now.getMinute())).append(' ').append(Tr.t("echt"));
        }
        if (cfg.minimapFacing) {
            if (!last.isEmpty()) last.append("   ");
            String east = Tr.t("Ost").substring(0, 1);
            String[] ways = {"S", "SW", "W", "NW", "N", "N" + east, east, "S" + east};
            last.append(ways[Math.floorMod(Math.round(player.getYRot() / 45f), 8)]);
        }
        if (!last.isEmpty()) lines.add(last.toString());
        return lines;
    }

    /** Lage der Karte (ohne Rahmen) als {x, y, Kantenlaenge} bei diesem Bildschirm */
    public static int[] bounds(int width, int height, int infoLines) {
        DeuConfig cfg = DeuConfig.get();
        int size = Math.round(SIZES[Math.floorMod(cfg.minimapSize, SIZES.length)] * Math.max(50, Math.min(180, cfg.minimapScale)) / 100f);
        int infoH = infoHeight(infoLines);
        int corner = Math.floorMod(cfg.minimapCorner, 5);
        int edge = FRAME + 5;
        if (corner == FREE) {
            return new int[]{edge + Math.round(cfg.minimapX * Math.max(0, width - size - edge * 2)),
                    edge + Math.round(cfg.minimapY * Math.max(0, height - size - infoH - edge * 2)), size};
        }
        return new int[]{corner == 0 || corner == 2 ? width - size - edge : edge, corner >= 2 ? height - size - infoH - edge : edge, size};
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        // der HUD-Editor zeichnet sie selbst, dort laesst sie sich ziehen
        if (Minecraft.getInstance().gui.screen() instanceof eu.deusmp.deucore.screen.HudMoveScreen) return;
        draw(g, delta.getGameTimeDeltaPartialTick(false));
    }

    /** Flaeche samt Rahmen und Angaben, so wie sie im HUD-Editor gegriffen wird */
    public static de.erik.glasshud.hud.HudRenderer.Rect area(int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        DeuConfig cfg = DeuConfig.get();
        int lines = mc.player != null && mc.level != null ? info(mc, mc.player, cfg).size() : infoLines();
        int[] place = bounds(width, height, lines);
        int y = place[1];
        if (cfg.minimapCorner == 0 && mc.player != null && !mc.player.getActiveEffects().isEmpty()) y = 58;
        return new de.erik.glasshud.hud.HudRenderer.Rect(place[0] - FRAME, y - FRAME, place[2] + FRAME * 2, place[2] + FRAME * 2 + infoHeight(lines));
    }

    /** Die Minimap im HUD-Editor: in der Welt wie im Spiel, ohne Welt als leerer Rahmen */
    public static void preview(GuiGraphicsExtractor g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            draw(g, partial);
            return;
        }
        int[] place = bounds(g.guiWidth(), g.guiHeight(), infoLines());
        boolean round = DeuConfig.get().minimapShape == 1;
        frame(g, place[0], place[1], place[2], round);
        Ui.centered(g, Tr.t("Minimap"), place[0] + place[2] / 2, place[1] + place[2] / 2 - 4, 0xFFFFFFFF);
    }

    private static void draw(GuiGraphicsExtractor g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        DeuConfig cfg = DeuConfig.get();
        drawn = List.of();
        if (!minimap() || player == null || mc.level == null || WorldMapScreen.behind(mc.gui.screen()) != null) return;
        boolean big = enlarged;
        boolean round = cfg.minimapShape == 1;
        List<String> info = info(mc, player, cfg);
        int[] place = bounds(g.guiWidth(), g.guiHeight(), info.size());
        int x = place[0], y = place[1], size = place[2];
        // oben rechts stehen auch die Wirkungen
        if (cfg.minimapCorner == 0 && !player.getActiveEffects().isEmpty()) y = 58;
        if (big) {
            size = Math.min(g.guiWidth(), g.guiHeight()) - 64;
            x = (g.guiWidth() - size) / 2;
            y = Math.max(10, (g.guiHeight() - size - infoHeight(info.size())) / 2);
        }
        float zoom = ZOOMS[Math.max(0, Math.min(ZOOMS.length - 1, cfg.minimapZoom))];
        Vec3 at = player.getPosition(partial);
        float yaw = player.getViewYRot(partial);
        float turn = cfg.minimapNorthUp ? 0f : (float) Math.toRadians(180 - yaw);
        double cos = Math.cos(turn), sin = Math.sin(turn);

        double scale = DeuRender.totalScale(g);
        int pixels = Math.max(16, (int) Math.round(size * scale));
        int radius = round ? pixels / 2 : (int) Math.round(3 * scale);
        Identifier image = IMAGE.update(MapData.current(), at.x, at.z, 1 / (zoom * scale), turn, pixels, radius,
                cfg.mapGrid, cfg.mapBiomes, cfg.mapSlime ? MapData.slime(MapData.dimension()) : null);
        int alpha = big ? 255 : Math.max(30, Math.min(100, cfg.minimapAlpha)) * 255 / 100;
        frame(g, x, y, size, round, cfg.minimapFrame, alpha < 255);
        drawn = shape(x, y, size, round);
        DeuRender.drawScaled(g, image, x, y, (float) (size / (double) pixels), pixels, pixels, alpha);

        float middleX = x + size / 2f, middleY = y + size / 2f;
        double edge = size / 2.0 - 4;
        if (cfg.mapTrail) {
            double limit = size / 2.0 - 0.75;
            MapView.trail(g, (wx, wz) -> middleX + ((wx - at.x) * cos - (wz - at.z) * sin) * zoom,
                    (wx, wz) -> middleY + ((wx - at.x) * sin + (wz - at.z) * cos) * zoom,
                    ends -> clip(ends, middleX, middleY, limit, round));
        }
        boolean heads = MapView.heads();
        int levels = MapData.current() == MapData.cave() ? Radar.CAVE_HEIGHT : Radar.levels();
        for (Radar.Blip blip : Radar.around(size / zoom, levels, partial)) {
            double dx = (blip.x() - at.x) * zoom, dz = (blip.z() - at.z) * zoom;
            double rx = dx * cos - dz * sin, ry = dx * sin + dz * cos;
            if (reach(rx, ry, round) > edge) continue;
            MapView.blip(g, middleX + rx, middleY + ry, blip, Math.abs(blip.y() - at.y) > 6, heads);
        }
        for (MapData.Waypoint w : cfg.minimapWaypoints ? MapData.shown(MapData.dimension()) : List.<MapData.Waypoint>of()) {
            double dx = (w.x + 0.5 - at.x) * zoom, dz = (w.z + 0.5 - at.z) * zoom;
            double rx = dx * cos - dz * sin, ry = dx * sin + dz * cos;
            double over = reach(rx, ry, round) / edge;
            if (over > 1 && !cfg.minimapEdge) continue;
            if (over > 1) { // weiter weg: am Rand in der Richtung
                rx /= over;
                ry /= over;
            }
            MapView.point(g, middleX + rx, middleY + ry, w);
        }
        // dreht sich die Karte, zeigt der Pfeil immer nach oben
        MapArrow.MINIMAP.draw(g, middleX, middleY, cfg.minimapNorthUp ? (float) Math.toRadians(yaw - 180) : 0f);
        if (cfg.minimapCompass) compass(g, middleX, middleY, size, round, cos, sin);

        if (!info.isEmpty()) infoCard(g, info, x, y, size);
    }

    /** Die Angaben auf einer Karte wie bei den HUD-Anzeigen: mittig unter der Minimap, ohne Platz dort darueber */
    private static void infoCard(GuiGraphicsExtractor g, List<String> lines, int x, int y, int size) {
        int w = size + FRAME * 2;
        for (String text : lines) w = Math.max(w, Ui.width(text) + 14);
        int h = lines.size() * 11 + 10;
        int top = y + size + FRAME + GAP;
        if (top + h > g.guiHeight()) top = y - FRAME - GAP - h;
        int left = Math.max(2, Math.min(g.guiWidth() - w - 2, x + (size - w) / 2));
        Glass.card(g, left, top, w, h, 7, Glass.opacity());
        for (int i = 0; i < lines.size(); i++) {
            String text = lines.get(i);
            Ui.textAt(g, text, left + (w - Ui.widthF(text)) / 2f, top + 6 + i * 11, i == 0 ? Glass.TEXT : Glass.TEXT_DIM);
        }
        List<de.erik.glasshud.hud.HudRenderer.Rect> parts = new ArrayList<>(drawn);
        parts.add(new de.erik.glasshud.hud.HudRenderer.Rect(left + 3, top, w - 6, h));
        parts.add(new de.erik.glasshud.hud.HudRenderer.Rect(left, top + 3, w, h - 6));
        drawn = parts;
    }

    /** Rahmen im Stil des DeuClients: dunkel mit einer feinen Linie in der Themefarbe */
    public static void frame(GuiGraphicsExtractor g, int x, int y, int size, boolean round) {
        frame(g, x, y, size, round, DeuConfig.get().minimapFrame, false);
    }

    /** @param clear die Karte ist durchsichtig: dann nur Linien, keine Flaeche dahinter */
    private static void frame(GuiGraphicsExtractor g, int x, int y, int size, boolean round, int style, boolean clear) {
        if (style == 3) return;
        int line = style == 1 ? 0xFFDDE2E8 : style == 2 ? 0xFF3A3F47 : Theme.c(0xFF2A9E55);
        if (clear) {
            outline(g, x, y, size, FRAME - 1, round, DARK);
            outline(g, x, y, size, FRAME - 2, round, line);
            outline(g, x, y, size, 1, round, DARK);
            return;
        }
        ring(g, x, y, size, FRAME, round, DARK);
        ring(g, x, y, size, FRAME - 1, round, line);
        ring(g, x, y, size, FRAME - 2, round, DARK);
        ring(g, x, y, size, 0, round, 0xFF0C0D10);
    }

    private static void outline(GuiGraphicsExtractor g, int x, int y, int size, int out, boolean round, int color) {
        DeuRender.roundOutline(g, x - out, y - out, size + out * 2, size + out * 2, round ? (size + out * 2) / 2 : 3 + out, color);
    }

    /** schneidet ein Linienstueck {ax, ay, bx, by} genau an der Form der Karte ab */
    private static boolean clip(double[] e, double middleX, double middleY, double half, boolean round) {
        double x = e[0] - middleX, y = e[1] - middleY, dx = e[2] - e[0], dy = e[3] - e[1];
        double from = 0, to = 1;
        if (round) {
            double a = dx * dx + dy * dy, b = x * dx + y * dy, c = x * x + y * y - half * half;
            if (a < 1e-12) return c <= 0;
            double square = b * b - a * c;
            if (square <= 0) return false;
            from = Math.max(from, (-b - Math.sqrt(square)) / a);
            to = Math.min(to, (-b + Math.sqrt(square)) / a);
        } else {
            double[][] sides = {{-dx, half + x}, {dx, half - x}, {-dy, half + y}, {dy, half - y}};
            for (double[] side : sides) {
                if (Math.abs(side[0]) < 1e-12) {
                    if (side[1] < 0) return false;
                    continue;
                }
                double hit = side[1] / side[0];
                if (side[0] < 0) from = Math.max(from, hit);
                else to = Math.min(to, hit);
            }
        }
        if (from >= to) return false;
        e[0] = middleX + x + dx * from;
        e[1] = middleY + y + dy * from;
        e[2] = middleX + x + dx * to;
        e[3] = middleY + y + dy * to;
        return true;
    }

    private static void ring(GuiGraphicsExtractor g, int x, int y, int size, int out, boolean round, int color) {
        DeuRender.roundRect(g, x - out, y - out, size + out * 2, size + out * 2, round ? (size + out * 2) / 2 : 3 + out, color);
    }

    /** N, O, S und W sitzen auf dem Rahmen */
    private static void compass(GuiGraphicsExtractor g, float middleX, float middleY, int size, boolean round, double cos, double sin) {
        // Richtungen in der Welt: Norden, Osten, Sueden, Westen; Osten heisst auf Deutsch O, sonst E
        double[][] ways = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        String[] names = {"N", Tr.t("Ost").substring(0, 1), "S", "W"};
        for (int i = 0; i < 4; i++) {
            double rx = ways[i][0] * cos - ways[i][1] * sin, ry = ways[i][0] * sin + ways[i][1] * cos;
            double far = (size / 2.0 + FRAME / 2.0) / reach(rx, ry, round);
            MapView.way(g, middleX + rx * far, middleY + ry * far, names[i], i == 0 ? Theme.c(0xFF2EFF7A) : 0xFFFFFFFF);
        }
    }

    /** Abstand von der Mitte, gemessen an der Form der Karte */
    private static double reach(double x, double y, boolean round) {
        return round ? Math.hypot(x, y) : Math.max(Math.abs(x), Math.abs(y));
    }
}

package eu.deusmp.deucore.map;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.Theme;
import eu.deusmp.deucore.compat.Platform;
import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.List;
import java.util.function.DoubleBinaryOperator;

/** Zeichnet Kartenkacheln, Radar, Wegpunkte und die Spur; gemeinsam fuer Minimap und Weltkarte. */
public final class MapView {
    private MapView() {}

    private static final int DARK = 0xFF101216;

    /**
     * Die Kacheln rund um (x, z). Der Aufrufer hat den Ursprung dorthin gelegt, ein Block ist eine Einheit.
     *
     * @param reachX  so viele Bloecke nach links und rechts
     * @param reachZ  so viele Bloecke nach oben und unten
     * @param borders Biomgrenzen darueberlegen
     */
    public static void tiles(GuiGraphicsExtractor g, MapData.Layer layer, double x, double z, double reachX, double reachZ, boolean borders) {
        int x0 = Math.floorDiv((int) Math.floor(x - reachX), MapData.SIZE), x1 = Math.floorDiv((int) Math.ceil(x + reachX), MapData.SIZE);
        int z0 = Math.floorDiv((int) Math.floor(z - reachZ), MapData.SIZE), z1 = Math.floorDiv((int) Math.ceil(z + reachZ), MapData.SIZE);
        // neue Kacheln von der Platte nur ein paar Millisekunden lang je Bild: beim ersten Oeffnen bleibt das Spiel fluessig
        java.util.List<int[]> wanted = new java.util.ArrayList<>();
        for (int rz = z0; rz <= z1; rz++) {
            for (int rx = x0; rx <= x1; rx++) wanted.add(new int[]{rx, rz});
        }
        double midX = x / MapData.SIZE - 0.5, midZ = z / MapData.SIZE - 0.5;
        wanted.sort(java.util.Comparator.comparingDouble((int[] r) -> Math.hypot(r[0] - midX, r[1] - midZ)));
        long end = System.nanoTime() + 6_000_000;
        for (int[] at : wanted) {
            int rx = at[0], rz = at[1];
            if (!MapData.known(layer, rx, rz) && System.nanoTime() > end) continue;
            MapData.Region region = MapData.region(layer, rx, rz, false);
            if (region == null) continue;
            region.upload();
            g.pose().pushMatrix();
            g.pose().translate((float) (rx * (double) MapData.SIZE - x), (float) (rz * (double) MapData.SIZE - z));
            DeuRender.drawScaled(g, region.texture, 0, 0, 1f, MapData.SIZE, MapData.SIZE, 255);
            if (borders) DeuRender.drawScaled(g, MapData.borders(layer, region), 0, 0, 1f, MapData.SIZE, MapData.SIZE, 255);
            g.pose().popMatrix();
        }
    }

    /** Farben fuer Pfeil und Spur; die erste ist die Themefarbe */
    public static final String[] COLOR_NAMES = {"Themefarbe", "Weiß", "Rot", "Gelb", "Blau"};

    static int color(int choice) {
        return switch (Math.floorMod(choice, COLOR_NAMES.length)) {
            case 1 -> 0xF4F6F8;
            case 2 -> 0xFF4D4D;
            case 3 -> 0xFFD83A;
            case 4 -> 0x4DC8FF;
            default -> Theme.c(0xFF2EFF7A) & 0xFFFFFF;
        };
    }

    /**
     * Legt den Ursprung auf (x, y), gerastert auf Bildschirm-Pixel: fuer Schrift und Linien, die scharf bleiben sollen.
     * Danach popMatrix.
     */
    public static void place(GuiGraphicsExtractor g, double x, double y) {
        double k = DeuRender.totalScale(g);
        g.pose().pushMatrix();
        g.pose().translate((float) (Math.round(x * k) / k), (float) (Math.round(y * k) / k));
    }

    /** Anteil des laufenden Ticks, fuer weiche Bewegungen */
    public static float partial() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** Koepfe statt Punkte: je nach Einstellung nur mit gedrueckter Tab-Taste, immer oder nie */
    public static boolean heads() {
        int mode = DeuConfig.get().radarHeads;
        return mode == 1 || mode == 0 && Platform.keyDown(InputConstants.KEY_TAB);
    }

    /** Wegpunkt: farbiges Schildchen mit Anfangsbuchstaben, der Todespunkt als Totenkopf */
    public static void point(GuiGraphicsExtractor g, double x, double y, MapData.Waypoint w) {
        Sprites.draw(g, Sprites.badge(w, DeuRender.totalScale(g)), x, y, 255);
    }

    /** Himmelsrichtung auf dem Rahmen */
    static void way(GuiGraphicsExtractor g, double x, double y, String name, int color) {
        Sprites.draw(g, Sprites.compass(name, color, DeuRender.totalScale(g)), x, y, 255);
    }

    /** Radar: ein runder Punkt in der Farbe der Art, mit Koepfen stattdessen das Gesicht; andere Hoehe etwas blasser */
    static void blip(GuiGraphicsExtractor g, double x, double y, Radar.Blip blip, boolean otherHeight, boolean heads) {
        double k = DeuRender.totalScale(g);
        int alpha = otherHeight ? 150 : 255;
        if (heads) {
            AbstractClientPlayer player = blip.player();
            Sprites.Sprite head = null;
            if (player != null) {
                head = Sprites.face(player.getSkin(), k);
                if (head == null) { // Skin noch nicht gelesen: so lange direkt aus der Spieltextur
                    place(g, x, y);
                    g.fill(-5, -5, 5, 5, DARK);
                    PlayerFaceExtractor.extractRenderState(g, player.getSkin(), -4, -4, 8);
                    g.pose().popMatrix();
                    return;
                }
            } else {
                Sprites.Face face = MobIcons.face(blip.entity());
                if (face != null) head = Sprites.head(face, k);
            }
            if (head != null) {
                Sprites.draw(g, head, x, y, alpha);
                return;
            }
        }
        Sprites.draw(g, Sprites.dot(blip.color() & 0xFFFFFF, k), x, y, alpha);
    }

    /**
     * Wesen und andere Spieler auf der Weltkarte, soweit das Spiel sie geladen hat; Spieler mit Namen.
     *
     * @param screenX Weltkoordinate in Bildschirmpunkte
     */
    public static void entities(GuiGraphicsExtractor g, java.util.function.DoubleUnaryOperator screenX, java.util.function.DoubleUnaryOperator screenY,
                                double reach, double centerX, double centerZ, boolean cave) {
        boolean heads = heads();
        boolean names = DeuConfig.get().worldPlayerNames;
        // in der Hoehlenansicht nur, wer etwa auf der gezeigten Ebene ist
        for (Radar.Blip blip : Radar.around(1_000_000, cave ? Radar.CAVE_HEIGHT : 0, partial())) {
            if (Math.abs(blip.x() - centerX) > reach || Math.abs(blip.z() - centerZ) > reach) continue;
            double x = screenX.applyAsDouble(blip.x()), y = screenY.applyAsDouble(blip.z());
            blip(g, x, y, blip, false, heads);
            if (names && blip.player() != null) label(g, blip.player().getName().getString(), x, y + 7, 0xFFE8ECEF);
        }
    }

    /** Biomgrenzen stark vergroessert: als duenne Linien zwischen den Bloecken */
    public static void borders(GuiGraphicsExtractor g, MapData.Layer layer, java.util.function.DoubleUnaryOperator screenX,
                               java.util.function.DoubleUnaryOperator screenY, double fromX, double fromZ, double toX, double toZ) {
        if (layer == null) return;
        MapData.Reader reader = new MapData.Reader(layer);
        int x0 = (int) Math.floor(fromX), x1 = (int) Math.ceil(toX), z0 = (int) Math.floor(fromZ), z1 = (int) Math.ceil(toZ);
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                int own = reader.biome(x, z);
                if (own == 0) continue;
                int west = reader.biome(x - 1, z), north = reader.biome(x, z - 1);
                boolean left = west != 0 && west != own, top = north != 0 && north != own;
                if (!left && !top) continue;
                place(g, screenX.applyAsDouble(x), screenY.applyAsDouble(z));
                int size = (int) Math.ceil(screenX.applyAsDouble(x + 1) - screenX.applyAsDouble(x));
                if (left) g.fill(0, 0, 1, size, 0xC0FFFFFF);
                if (top) g.fill(0, 0, size, 1, 0xC0FFFFFF);
                g.pose().popMatrix();
            }
        }
    }

    private static final float[] TRAIL_WIDTHS = {1f, 1.5f, 2.6f};

    /** schneidet ein Stueck {ax, ay, bx, by} auf die sichtbare Flaeche zu; false = ganz ausserhalb */
    public interface Clip {
        boolean cut(double[] ends);
    }

    /**
     * Die Spur als eine Linie hinter dem Spieler, die nach einer Weile von hinten her verblasst.
     *
     * @param screenX Weltposition (x, z) in Bildschirmpunkte
     * @param screenY ebenso
     */
    public static void trail(GuiGraphicsExtractor g, DoubleBinaryOperator screenX, DoubleBinaryOperator screenY, Clip clip) {
        List<MapData.Step> trail = MapData.trail();
        var player = Minecraft.getInstance().player;
        if (trail.isEmpty() || player == null) return;
        DeuConfig cfg = DeuConfig.get();
        long now = System.currentTimeMillis(), lasts = MapData.trailMs(), fades = Math.min(8_000, lasts * 2 / 5);
        double k = DeuRender.totalScale(g);
        int color = color(cfg.trailColor);
        float width = TRAIL_WIDTHS[Math.floorMod(cfg.trailWidth, TRAIL_WIDTHS.length)];
        // das letzte Stueck reicht immer bis zum Spieler
        var at = player.getPosition(partial());
        double[] ends = new double[4];
        for (int i = 1; i <= trail.size(); i++) {
            MapData.Step from = trail.get(i - 1);
            MapData.Step to = i < trail.size() ? trail.get(i) : new MapData.Step(at.x, at.z, now, Math.hypot(at.x - from.x(), at.z - from.z()) > 8);
            if (to.jump()) continue;
            double left = (lasts - (now - from.time())) / (double) fades;
            int alpha = (int) (255 * Math.max(0, Math.min(1, left)));
            if (alpha <= 3) continue;
            ends[0] = screenX.applyAsDouble(from.x(), from.z());
            ends[1] = screenY.applyAsDouble(from.x(), from.z());
            ends[2] = screenX.applyAsDouble(to.x(), to.z());
            ends[3] = screenY.applyAsDouble(to.x(), to.z());
            if (clip.cut(ends)) Sprites.line(g, ends[0], ends[1], ends[2], ends[3], width, color, alpha, k);
        }
    }

    /** Schrift mit dunklem Schatten, damit sie auf jeder Karte lesbar bleibt */
    static void shadowed(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        Ui.text(g, text, x + 1, y + 1, 0xE0000000);
        Ui.text(g, text, x, y, color);
    }

    /** Text auf dunklem Schild, mittig um x */
    public static void label(GuiGraphicsExtractor g, String text, double x, double y, int color) {
        place(g, x, y);
        int w = Ui.width(text) + 6;
        DeuRender.roundRect(g, -w / 2, -1, w, 11, 3, 0xA0101216);
        Ui.text(g, text, -w / 2 + 3, 0, color);
        g.pose().popMatrix();
    }
}

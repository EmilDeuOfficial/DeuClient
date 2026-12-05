package eu.deusmp.deucore.map;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuCore;
import eu.deusmp.deucore.DeuRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Pfeil des Spielers auf den Karten: fuer jeden Winkel in echten Bildschirm-Pixeln mit weichen Kanten gemalt, damit er
 * auch gedreht sauber bleibt. Jede Karte braucht ihre eigene Instanz, weil beide im selben Bild gezeichnet werden.
 */
public final class MapArrow {
    public static final MapArrow MINIMAP = new MapArrow("arrow_minimap"), WORLD = new MapArrow("arrow_world");

    /** halbe Kantenlaenge des Bildes in GUI-Punkten */
    private static final double HALF = 9;
    private static final double OUTLINE = 0.95;
    private static final int SAMPLES = 4, DARK = 0x101216;
    /** klein, normal, gross */
    private static final double[] SIZES = {0.8, 1, 1.35};
    private double factor = 1;
    /** Spitze, rechte Ecke, Kerbe, linke Ecke; zeigt nach oben */
    private static final double[][] SHAPE = {{0, -4.8}, {3.7, 4.1}, {0, 2.0}, {-3.7, 4.1}};

    private final Identifier id;
    private NativeImage image;
    private DynamicTexture handle;
    private int size;
    private long drawn;

    private MapArrow(String name) {
        id = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "map/" + name);
    }

    /** @param angle Drehung im Uhrzeigersinn, 0 zeigt nach oben */
    public void draw(GuiGraphicsExtractor g, float x, float y, float angle) {
        factor = SIZES[Math.floorMod(eu.deusmp.deucore.DeuConfig.get().mapArrowSize, SIZES.length)];
        double scale = DeuRender.totalScale(g);
        double half = HALF * factor;
        int pixels = Math.max(8, (int) Math.round(half * 2 * scale)) + 1;
        int color = MapView.color(eu.deusmp.deucore.DeuConfig.get().mapArrowColor);
        int step = Math.floorMod(Math.round(angle * 60 / (float) Math.PI), 120); // 3 Grad
        // ganze Bildschirm-Pixel schiebt das Bild, den Rest (in Vierteln) malt es selbst
        double left = (x - half) * scale, top = (y - half) * scale;
        int ix = (int) Math.floor(left), iy = (int) Math.floor(top);
        int fx = (int) ((left - ix) * 4), fy = (int) ((top - iy) * 4);
        long key = ((long) color << 32) | ((long) pixels << 12) | ((long) step << 4) | (fx << 2) | fy;
        if (pixels != size) {
            if (handle != null) Minecraft.getInstance().getTextureManager().release(id);
            image = new NativeImage(pixels, pixels, true);
            handle = new DynamicTexture(id::toString, image);
            Minecraft.getInstance().getTextureManager().register(id, handle);
            size = pixels;
            drawn = -1;
        }
        if (key != drawn) {
            drawn = key;
            paint(pixels, scale, fx / 4.0, fy / 4.0, step * Math.PI / 60, color);
        }
        g.pose().pushMatrix();
        g.pose().translate((float) (ix / scale), (float) (iy / scale));
        DeuRender.drawScaled(g, id, 0, 0, (float) (1 / scale), pixels, pixels, 255);
        g.pose().popMatrix();
    }

    private void paint(int pixels, double scale, double fx, double fy, double angle, int color) {
        double cos = Math.cos(angle), sin = Math.sin(angle);
        for (int j = 0; j < pixels; j++) {
            for (int i = 0; i < pixels; i++) {
                int fill = 0, edge = 0;
                for (int sy = 0; sy < SAMPLES; sy++) {
                    for (int sx = 0; sx < SAMPLES; sx++) {
                        double px = (i + (sx + 0.5) / SAMPLES - fx) / scale - HALF * factor, py = (j + (sy + 0.5) / SAMPLES - fy) / scale - HALF * factor;
                        double qx = (px * cos + py * sin) / factor, qy = (py * cos - px * sin) / factor;
                        if (inside(qx, qy)) fill++;
                        else if (distance(qx, qy) <= OUTLINE) edge++;
                    }
                }
                int covered = fill + edge;
                if (covered == 0) {
                    image.setPixel(i, j, 0);
                    continue;
                }
                int r = (((color >> 16) & 255) * fill + ((DARK >> 16) & 255) * edge) / covered;
                int g = (((color >> 8) & 255) * fill + ((DARK >> 8) & 255) * edge) / covered;
                int b = ((color & 255) * fill + (DARK & 255) * edge) / covered;
                image.setPixel(i, j, (covered * 255 / (SAMPLES * SAMPLES)) << 24 | r << 16 | g << 8 | b);
            }
        }
        handle.upload();
    }

    private static boolean inside(double x, double y) {
        boolean in = false;
        for (int i = 0, k = SHAPE.length - 1; i < SHAPE.length; k = i++) {
            double[] a = SHAPE[i], b = SHAPE[k];
            if ((a[1] > y) != (b[1] > y) && x < (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1]) + a[0]) in = !in;
        }
        return in;
    }

    private static double distance(double x, double y) {
        double best = Double.MAX_VALUE;
        for (int i = 0, k = SHAPE.length - 1; i < SHAPE.length; k = i++) {
            double[] a = SHAPE[k], b = SHAPE[i];
            double dx = b[0] - a[0], dy = b[1] - a[1];
            double t = Math.max(0, Math.min(1, ((x - a[0]) * dx + (y - a[1]) * dy) / (dx * dx + dy * dy)));
            best = Math.min(best, Math.hypot(x - a[0] - t * dx, y - a[1] - t * dy));
        }
        return best;
    }
}

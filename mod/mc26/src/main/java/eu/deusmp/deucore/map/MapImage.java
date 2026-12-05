package eu.deusmp.deucore.map;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Das Bild der Minimap in echten Bildschirm-Pixeln: gedreht, gezoomt und rund oder mit runden Ecken ausgeschnitten,
 * auf Wunsch mit Chunk-Gitter und Schleim-Chunks. Kanten zwischen Bloecken werden geglaettet, damit sie beim Laufen
 * und Drehen gleiten statt von Pixel zu Pixel zu springen. Neu berechnet wird es nur, wenn sich etwas Sichtbares
 * geaendert hat.
 */
final class MapImage {
    private static final int UNKNOWN = 0xFF0C0D10;

    private final Identifier id;
    private NativeImage image;
    private DynamicTexture handle;
    private int size;
    private long drawn;
    /** je Bildpunkt die Farbe in seiner Mitte */
    private int[] centers;

    private MapData.Reader reader;
    private MapData.Slime slime;
    private boolean grid, borders;
    private double line, edge;

    MapImage(String name) {
        id = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "map/" + name);
    }

    /**
     * @param pixels         Kantenlaenge des Bildes
     * @param blocksPerPixel Massstab
     * @param turn           Drehung der Karte
     * @param corner         Radius der Ecken in Pixeln; die halbe Kantenlaenge ergibt einen Kreis
     * @param slime          Schleim-Chunks, oder null
     */
    Identifier update(MapData.Layer layer, double x, double z, double blocksPerPixel, float turn, int pixels, int corner,
                      boolean grid, boolean borders, MapData.Slime slime) {
        // Viertelpixel: feiner sieht man den Unterschied nicht
        long key = java.util.Objects.hash(System.identityHashCode(layer), Math.round(x / blocksPerPixel * 4), Math.round(z / blocksPerPixel * 4),
                blocksPerPixel, Math.round(turn * pixels * 2), pixels, corner, grid, borders, slime != null, MapData.revision());
        if (pixels != size) {
            if (handle != null) Minecraft.getInstance().getTextureManager().release(id);
            image = new NativeImage(pixels, pixels, true);
            handle = new DynamicTexture(id::toString, image);
            Minecraft.getInstance().getTextureManager().register(id, handle);
            centers = new int[pixels * pixels];
            size = pixels;
        } else if (key == drawn) {
            return id;
        }
        drawn = key;
        this.reader = new MapData.Reader(layer);
        this.slime = slime;
        this.grid = grid;
        this.borders = borders;
        this.edge = Math.min(1, Math.max(blocksPerPixel * 1.6, 0.16));
        // eine Gitterlinie ist so breit wie ein Bildschirmpunkt, mindestens ein Bildpunkt
        this.line = Math.max(blocksPerPixel * 1.5, 0.35);

        double cos = Math.cos(turn) * blocksPerPixel, sin = Math.sin(turn) * blocksPerPixel, half = pixels / 2.0;
        for (int j = 0; j < pixels; j++) {
            double sy = j + 0.5 - half, sx = 0.5 - half;
            double wx = x + sx * cos + sy * sin, wz = z + sy * cos - sx * sin;
            for (int i = 0; i < pixels; i++, wx += cos, wz -= sin) centers[j * pixels + i] = sample(wx, wz);
        }
        for (int j = 0; j < pixels; j++) {
            double sy = j + 0.5 - half;
            for (int i = 0; i < pixels; i++) {
                double sx = i + 0.5 - half;
                // Abstand zum Rand der runden Form, fuer eine weiche Kante
                double ox = Math.abs(sx) - (half - corner), oy = Math.abs(sy) - (half - corner);
                double cover = ox > 0 && oy > 0 ? corner - Math.sqrt(ox * ox + oy * oy) + 0.5 : 1;
                if (cover <= 0) {
                    image.setPixel(i, j, 0);
                    continue;
                }
                int at = j * pixels + i, color = centers[at];
                // nur wo Nachbarn anders aussehen, liegt eine Kante im Bildpunkt: dort vier Proben mitteln
                if (i > 0 && centers[at - 1] != color || i < pixels - 1 && centers[at + 1] != color
                        || j > 0 && centers[at - pixels] != color || j < pixels - 1 && centers[at + pixels] != color) {
                    double wx = x + sx * cos + sy * sin, wz = z + sy * cos - sx * sin;
                    double ax = (cos + sin) / 4, az = (cos - sin) / 4, bx = (cos - sin) / 4, bz = (-sin - cos) / 4;
                    color = average(sample(wx + ax, wz + az), sample(wx - ax, wz - az), sample(wx + bx, wz + bz), sample(wx - bx, wz - bz));
                }
                if (cover < 1) color = (color & 0xFFFFFF) | (int) (cover * 255) << 24;
                image.setPixel(i, j, color);
            }
        }
        reader = null;
        handle.upload();
        return id;
    }

    private int sample(double wx, double wz) {
        int bx = (int) Math.floor(wx), bz = (int) Math.floor(wz);
        int color = reader.color(bx, bz);
        if (color == 0) color = UNKNOWN;
        if (slime != null && slime.at(bx >> 4, bz >> 4)) color = blend(color, 0x4CE04C, 0.38f);
        if (grid && (wx - (bx & ~15) < line || wz - (bz & ~15) < line)) color = blend(color, 0x000000, 0.35f);
        if (borders && (wx - bx < edge || wz - bz < edge)) {
            int own = reader.biome(bx, bz);
            if (own != 0 && (wx - bx < edge && differs(reader.biome(bx - 1, bz), own) || wz - bz < edge && differs(reader.biome(bx, bz - 1), own))) {
                color = blend(color, 0xFFFFFF, 0.72f);
            }
        }
        return color;
    }

    private static boolean differs(int other, int own) {
        return other != 0 && other != own;
    }

    private static int average(int a, int b, int c, int d) {
        int rb = (a & 0xFF00FF) + (b & 0xFF00FF) + (c & 0xFF00FF) + (d & 0xFF00FF);
        int g = (a & 0x00FF00) + (b & 0x00FF00) + (c & 0x00FF00) + (d & 0x00FF00);
        return 0xFF000000 | (rb >> 2) & 0xFF00FF | (g >> 2) & 0x00FF00;
    }

    private static int blend(int argb, int rgb, float amount) {
        int r = (int) (((argb >> 16) & 255) * (1 - amount) + ((rgb >> 16) & 255) * amount);
        int g = (int) (((argb >> 8) & 255) * (1 - amount) + ((rgb >> 8) & 255) * amount);
        int b = (int) ((argb & 255) * (1 - amount) + (rgb & 255) * amount);
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }
}

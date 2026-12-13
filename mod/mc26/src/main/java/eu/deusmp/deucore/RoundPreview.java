package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.NativeImage;

/**
 * Der schwarze Kasten mit der Spielerfigur im Inventar bekommt runde Ecken: in der Grafik des Inventars werden die
 * Ecken mit der Farbe des Fensters daneben gefuellt, das passt so auch im Dark Mode und zu fremden Packs.
 */
public final class RoundPreview {
    private RoundPreview() {}

    /** Lage des Kastens samt Rand in einer 256er Grafik: links, oben, rechts, unten */
    private static int[] box(String path) {
        return switch (path) {
            case "textures/gui/container/inventory.png" -> new int[] {25, 7, 76, 79};
            case "textures/gui/container/creative_inventory/tab_inventory.png" -> new int[] {72, 5, 106, 50};
            default -> null;
        };
    }

    public static boolean applies(String namespace, String path) {
        return namespace.equals("minecraft") && box(path) != null && DeuConfig.get().customButtons;
    }

    /** rundet im Bild selbst; packs mit feinerer Aufloesung werden mitgerechnet */
    public static void round(NativeImage img, String path) {
        int[] box = box(path);
        if (box == null || img.getWidth() % 256 != 0) return;
        int k = img.getWidth() / 256;
        int x0 = box[0] * k, y0 = box[1] * k, x1 = box[2] * k, y1 = box[3] * k;
        int panel = img.getPixel(x0 - k, y0 - k);
        // ohne Rand gezeichnet (Dark Mode): dann beginnt der Kasten einen Punkt weiter innen
        if (img.getPixel(x0, y0) == panel) {
            x0 += k;
            y0 += k;
            x1 -= k;
            y1 -= k;
        }
        double r = 4 * k;
        int size = (int) Math.ceil(r);
        for (int cy = 0; cy < size; cy++) {
            for (int cx = 0; cx < size; cx++) {
                double dx = cx + 0.5 - r, dy = cy + 0.5 - r;
                double outside = Math.max(0, Math.min(1, Math.sqrt(dx * dx + dy * dy) - r + 0.5));
                if (outside <= 0) continue;
                for (int[] p : new int[][] {{x0 + cx, y0 + cy}, {x1 - 1 - cx, y0 + cy}, {x0 + cx, y1 - 1 - cy}, {x1 - 1 - cx, y1 - 1 - cy}}) {
                    img.setPixel(p[0], p[1], mix(img.getPixel(p[0], p[1]), panel, outside));
                }
            }
        }
    }

    private static int mix(int from, int to, double amount) {
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (from >>> shift) & 0xFF, b = (to >>> shift) & 0xFF;
            out |= (int) Math.round(a + (b - a) * amount) << shift;
        }
        return out;
    }
}

package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.NativeImage;

/**
 * Der Rezeptbuch-Knopf: das Buch von Minecraft, in der Themefarbe getoent, auf einer runden Kachel des Clients.
 * Gezeichnet wird beim Laden aus der Grafik der laufenden Version.
 */
final class RecipeButton {
    private RecipeButton() {}

    private static final int FIELD = 0xFF1B1E24, LINE = 0xFF2E333B, HOVER = 0xFF262A31, ACCENT = 0xFF2EFF7A, OUTLINE = 0xFF0C0D10;
    /** hellstes Gruen des Buchs von Minecraft und die Farbe, die es hier bekommt */
    private static final float BRIGHTEST = 0xAD;
    private static final int LEAF = 0x2EE673;

    static boolean applies(String namespace, String path) {
        return namespace.equals("minecraft") && (path.equals("textures/gui/sprites/recipe_book/button.png")
                || path.equals("textures/gui/sprites/recipe_book/button_highlighted.png"));
    }

    /** @return die neue Grafik in vierfacher Aufloesung; unbekannte Groessen bleiben, wie sie sind */
    static NativeImage draw(NativeImage img, boolean hover) {
        int w = img.getWidth(), h = img.getHeight();
        if (w != 20 || h != 18) return img;
        Round r = new Round(w, h);
        r.box(0, 0, w, h, 4.5f, Theme.image(hover ? HOVER : FIELD), Theme.image(hover ? ACCENT : LINE), 1);
        int background = img.getPixel(3, 3);
        // im Inneren des Rahmens ist alles, was nicht Hintergrund ist, das Buch
        for (int y = 2; y < h - 2; y++) {
            for (int x = 2; x < w - 2; x++) {
                int p = img.getPixel(x, y);
                if (p == background || p >>> 24 == 0) continue;
                int color = Theme.image(tint(p));
                for (int j = 0; j < Round.F; j++) {
                    for (int i = 0; i < Round.F; i++) r.px[(y * Round.F + j) * w * Round.F + x * Round.F + i] = color;
                }
            }
        }
        NativeImage big = new NativeImage(w * Round.F, h * Round.F, false);
        for (int y = 0; y < h * Round.F; y++) {
            for (int x = 0; x < w * Round.F; x++) big.setPixel(x, y, r.px[y * w * Round.F + x]);
        }
        return big;
    }

    /** die Gruentoene des Einbands werden zum Gruen des Clients, der dunkle Umriss zu seinem Schwarz, die Seiten bleiben */
    private static int tint(int argb) {
        int red = (argb >> 16) & 255, green = (argb >> 8) & 255, blue = argb & 255;
        if (green > red + 8 && green > blue + 8) {
            float k = Math.min(1f, green / BRIGHTEST);
            return 0xFF000000 | Math.round(((LEAF >> 16) & 255) * k) << 16 | Math.round(((LEAF >> 8) & 255) * k) << 8 | Math.round((LEAF & 255) * k);
        }
        return Math.max(red, Math.max(green, blue)) < 40 ? OUTLINE : argb;
    }
}

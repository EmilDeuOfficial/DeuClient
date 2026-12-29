package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/**
 * Die Knoepfe des Rezeptbuchs auf runden Kacheln des Clients: neben dem Inventar das Buch von Minecraft in der
 * Themefarbe, neben der Suche das unveraenderte Symbol des Filters (Werkbank bzw. Ofen). Gezeichnet wird beim Laden
 * aus den Grafiken der laufenden Version.
 */
final class RecipeButton {
    private RecipeButton() {}

    private static final int FIELD = 0xFF1B1E24, LINE = 0xFF2E333B, HOVER = 0xFF262A31, ACCENT = 0xFF2EFF7A, OUTLINE = 0xFF0C0D10;
    /** hellstes Gruen des Buchs von Minecraft und die Farbe, die es hier bekommt */
    private static final float BRIGHTEST = 0xAD;
    private static final int LEAF = 0x2EE673;
    private static final int ON_FILL = 0xFF173D24;
    private static final String SPRITES = "textures/gui/sprites/recipe_book/";

    /**
     * Nach einem Mausklick behaelt Minecraft den Knopf im Fokus und zeichnet seinen farbigen Rand weiter. Der Rand soll
     * nur unter der Maus erscheinen; die Bedienung mit der Tastatur behaelt ihren Fokus.
     */
    static void tick(Minecraft mc) {
        Screen screen = mc.gui.screen();
        if (screen instanceof AbstractContainerScreen<?> && screen.getFocused() instanceof ImageButton button
                && mc.getLastInputType().isMouse() && !button.isHovered()) {
            screen.setFocused(null);
        }
    }

    /** die Seitenknoepfe, die die Fabric API ueber die Kreativ-Reiter setzt, sobald Mods eigene Reiter mitbringen */
    private static final String PAGES = "textures/gui/creative_buttons.png";

    static boolean applies(String namespace, String path) {
        if (namespace.equals("fabric")) return path.equals(PAGES);
        if (!namespace.equals("minecraft") || !path.startsWith(SPRITES) || !path.endsWith(".png")) return false;
        String name = path.substring(SPRITES.length(), path.length() - 4);
        return name.equals("button") || name.equals("button_highlighted") || name.startsWith("filter_") || name.startsWith("furnace_filter_");
    }

    /** @return die neue Grafik in vierfacher Aufloesung; unbekannte Groessen bleiben, wie sie sind */
    static NativeImage draw(NativeImage img, String path) {
        if (path.equals(PAGES)) return pages(img);
        boolean hover = path.endsWith("highlighted.png");
        return path.contains("filter_") ? filter(img, path.contains("_enabled"), hover) : toggle(img, hover);
    }

    private static NativeImage toggle(NativeImage img, boolean hover) {
        int w = img.getWidth(), h = img.getHeight();
        if (w != 20 || h != 18) return img;
        Round r = new Round(w, h);
        r.box(0, 0, w, h, 4.5f, Theme.image(hover ? HOVER : FIELD), Theme.image(hover ? ACCENT : LINE), 1);
        int background = img.getPixel(3, 3);
        // im Inneren des Rahmens ist alles, was nicht Hintergrund ist, das Buch
        for (int y = 2; y < h - 2; y++) {
            for (int x = 2; x < w - 2; x++) {
                int p = img.getPixel(x, y);
                if (p != background && p >>> 24 != 0) dot(r, x, y, Theme.image(tint(p)));
            }
        }
        return image(r);
    }

    /** an: Kachel getoent mit Rand in der Themefarbe; Haken und Kreuz von Minecraft fallen weg */
    private static NativeImage filter(NativeImage img, boolean on, boolean hover) {
        int w = img.getWidth(), h = img.getHeight();
        if (w != 26 || h != 16) return img;
        Round r = new Round(w, h);
        r.box(0, 0, w, h, 4.5f, Theme.image(on ? ON_FILL : hover ? HOVER : FIELD), Theme.image(on || hover ? ACCENT : LINE), 1);
        int background = img.getPixel(10, 2);
        // das Symbol sitzt bei Minecraft rechts (ab Punkt 12) und rueckt in die Mitte
        for (int y = 2; y < 14; y++) {
            for (int x = 12; x < 24; x++) {
                int p = img.getPixel(x, y);
                if (p != background && p >>> 24 != 0) dot(r, x - 5, y, p);
            }
        }
        return image(r);
    }

    /** sechs Felder zu 10x12: zurueck, weiter, dasselbe unter der Maus, darunter beide gesperrt. Nur der Pfeil bleibt */
    private static NativeImage pages(NativeImage img) {
        if (img.getWidth() != 256 || img.getHeight() != 256) return img;
        NativeImage out = new NativeImage(256 * Round.F, 256 * Round.F, true);
        for (int i = 0; i < 6; i++) {
            int u = i % 4 * 10, v = i < 4 ? 0 : 12;
            boolean hover = i == 2 || i == 3, off = i >= 4;
            Round r = new Round(10, 12);
            r.box(0.5f, 0.5f, 9, 11, 3f, Theme.image(off ? 0xFF14161A : hover ? HOVER : FIELD),
                    Theme.image(off ? 0xFF23262C : hover ? ACCENT : LINE), 1);
            int background = img.getPixel(u + 2, v + 2);
            for (int y = 3; y < 9; y++) {
                for (int x = 2; x < 8; x++) {
                    if (img.getPixel(u + x, v + y) != background) dot(r, x, y, off ? 0xFF4A505A : hover ? 0xFFFFFFFF : 0xFFC3CAD6);
                }
            }
            for (int y = 0; y < 12 * Round.F; y++) {
                for (int x = 0; x < 10 * Round.F; x++) out.setPixel(u * Round.F + x, v * Round.F + y, r.px[y * 10 * Round.F + x]);
            }
        }
        return out;
    }

    /** ein Punkt der Minecraft-Grafik, unveraendert scharf */
    private static void dot(Round r, int x, int y, int color) {
        for (int j = 0; j < Round.F; j++) {
            for (int i = 0; i < Round.F; i++) r.px[(y * Round.F + j) * r.w * Round.F + x * Round.F + i] = color;
        }
    }

    private static NativeImage image(Round r) {
        NativeImage big = new NativeImage(r.w * Round.F, r.h * Round.F, false);
        for (int y = 0; y < r.h * Round.F; y++) {
            for (int x = 0; x < r.w * Round.F; x++) big.setPixel(x, y, r.px[y * r.w * Round.F + x]);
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

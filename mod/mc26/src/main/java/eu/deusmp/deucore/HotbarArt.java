package eu.deusmp.deucore;

/**
 * Die dunkle Schnellleiste in vier Stilen, waehlbar in den Einstellungen des Dark Mode. Gezeichnet in den Massen der
 * Minecraft-Grafiken (Leiste 182 x 22, Auswahl 24 x 23, Zweithand 29 x 24); die Mitte eines Gegenstands liegt in der
 * Leiste bei y 11, in der Auswahl bei (12, 12).
 */
final class HotbarArt {
    private HotbarArt() {}

    static final int TILES = 0, BAR = 1, PLAIN = 2, MENU = 3;
    /** Namen im Einstellungs-Bildschirm, in der Reihenfolge der Nummern */
    static final String[] NAMES = {"Kacheln", "Leiste", "Schlicht", "Mod-Menü"};

    private static final int PANEL = 0xF213151A, PANEL_LINE = 0xFF2E333B, DIVIDER = 0x22FFFFFF;
    private static final int TILE = 0xE013151A, TILE_LINE = 0xFF30353E, CHOSEN = 0xFF181B21;
    private static final int GLASS = 0x8C07080A, CARD = 0xFF101216, CARD_SLOT = 0xFF1C1F26;

    static Round bar(int style) {
        Round r = new Round(182, 22);
        switch (style) {
            case BAR -> {
                r.box(0, 0, 182, 22, 5, PANEL, PANEL_LINE, 0.75f);
                for (int i = 1; i < 9; i++) r.shade(0.75f + 20 * i, 5, 0.5f, 12, 0.25f, DIVIDER, DIVIDER);
            }
            case PLAIN -> r.box(0, 0, 182, 22, 6, GLASS, GLASS, 0);
            case MENU -> {
                r.box(0, 0, 182, 22, 6.5f, CARD, CARD, 0);
                for (int i = 0; i < 9; i++) r.box(2 + 20 * i, 2, 18, 18, 4.5f, CARD_SLOT, CARD_SLOT, 0);
            }
            default -> {
                for (int i = 0; i < 9; i++) tile(r, 2.25f + 20 * i, 2.25f);
            }
        }
        return r;
    }

    /** @param x linke Kante der Leiste in der 29 Punkte breiten Grafik */
    static Round offhand(int style, int x) {
        Round r = new Round(29, 24);
        switch (style) {
            case BAR -> r.box(x, 1, 22, 22, 5, PANEL, PANEL_LINE, 0.75f);
            case PLAIN -> r.box(x, 1, 22, 22, 6, GLASS, GLASS, 0);
            case MENU -> {
                r.box(x, 1, 22, 22, 6.5f, CARD, CARD, 0);
                r.box(x + 2, 3, 18, 18, 4.5f, CARD_SLOT, CARD_SLOT, 0);
            }
            default -> tile(r, x + 2.25f, 3.25f);
        }
        return r;
    }

    /** @param accent Themefarbe, deckend */
    static Round selection(int style, int height, int accent) {
        Round r = new Round(24, height);
        int rgb = accent & 0xFFFFFF;
        switch (style) {
            case BAR -> {
                r.box(2, 2, 20, 20, 4, CHOSEN, CHOSEN, 0);
                r.shade(2, 2, 20, 20, 4, 0x2A000000 | rgb, 0x55000000 | rgb);
            }
            case PLAIN -> {
                r.shade(2.5f, 2.5f, 19, 19, 5, 0x26FFFFFF, 0x26FFFFFF);
                r.shade(2.5f, 2.5f, 19, 19, 5, 0x1E000000 | rgb, 0x4A000000 | rgb);
            }
            case MENU -> {
                r.box(1.5f, 1.5f, 21, 21, 6, CARD, CARD, 0);
                r.shade(3, 3, 18, 18, 4.5f, 0xFF000000 | dim(rgb), 0xFF000000 | rgb);
            }
            default -> {
                r.box(2, 2, 20, 20, 5, 0xF0181B21, 0xFF000000 | rgb, 1.25f);
                r.shade(2, 2, 20, 20, 5, 0x20000000 | rgb, 0x38000000 | rgb);
            }
        }
        return r;
    }

    private static void tile(Round r, float x, float y) {
        r.box(x, y, 17.5f, 17.5f, 4, TILE, TILE_LINE, 0.75f);
    }

    private static int dim(int rgb) {
        return ((rgb >> 16 & 255) * 55 / 100) << 16 | ((rgb >> 8 & 255) * 55 / 100) << 8 | (rgb & 255) * 55 / 100;
    }
}

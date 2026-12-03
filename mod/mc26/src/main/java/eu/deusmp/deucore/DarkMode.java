package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Eigener Dark Mode: Inventar, Behaelter und Schnellleiste im Stil des DeuClients (dunkle Flaeche, runde Ecken, Rand und
 * Fortschritt in der Themefarbe). Umgefaerbt werden beim Laden die Grafiken der laufenden Version, darum passt es auf
 * jeder Version und braucht keine eigenen Bilder. Alles Runde wird in vierfacher Aufloesung gezeichnet.
 */
public final class DarkMode {
    private DarkMode() {}

    // Farben des Spiels
    private static final int C6 = 0xC6C6C6, GREY = 0x8B8B8B, WHITE = 0xFFFFFF, SHADE = 0x373737, MID = 0x555555, BLACK = 0x000000;
    private static final int CRAFTER_SHADE = 0x383838, DARK = 0x212121, PALE = 0xADADAD, MEDIUM = 0x737373, LABEL = 0x404040;
    /** Pergament von Verzauberungstisch, Steinsaege und Webstuhl; Platzhalterrot unter dem Namensfeld des Amboss */
    private static final int[] PARCHMENT = {0x51493A, 0x6B614C, 0x211D17, 0xA09172, 0xE0CA9F, 0x544C3B};
    private static final int PLACEHOLDER = 0xFF0000;
    /** Fach zum Loeschen im Kreativinventar: Flaeche in diesem Rot */
    private static final int DELETE = 0xAB7F7F;
    private static final int DELETE_FILL = 0x35191F, DELETE_LINE = 0x7E3A45, DELETE_CROSS = 0xF0707E;
    /** Runenschrift am Verzauberungstisch, waehlbar und nicht waehlbar */
    private static final int RUNES = 0x685E4A, RUNES_OFF = 0x342F25;
    // Farben des Clients; die Gruentoene werden in die Themefarbe gedreht
    private static final int PANEL = 0x13151A, DEEP = 0x0C0D10, FIELD = 0x1D2128, TILE = 0x2B3039, LINE = 0x2E333B, DIM = 0x454B56;
    private static final int HOVER = 0x262A31, BUTTON_LINE = 0x3A3F47, KNOB_LINE = 0x5C6270, OFF_LINE = 0x22262D;
    private static final int EDGE = 0x1F7A40, ACCENT = 0x2EFF7A, TINT = 0x173D24, TEXT = 0xC9CED6, RUNE_TEXT = 0x9AA0AA;

    private static final String SPRITES = "textures/gui/sprites/";
    private static final int CLEAR = 0;

    private enum Kind { PANEL, TAB_ON, TAB_OFF, ICON, PROGRESS, BUTTON, INPUT, CHOICE, EFFECT, HIGHLIGHT_BACK, HIGHLIGHT_FRONT, HOTBAR, SELECTION, OFFHAND }

    /** Umschalten im Mod-Menue: die Grafiken werden neu geladen */
    public static void set(boolean on) {
        DeuConfig cfg = DeuConfig.get();
        if (cfg.darkMode == on) return;
        cfg.darkMode = on;
        DeuConfig.save();
        Minecraft.getInstance().reloadResourcePacks();
    }

    /** der Stil der Schnellleiste wurde geaendert, die Grafiken sind noch die alten */
    private static boolean stale;

    public static void setHotbarStyle(int style) {
        DeuConfig cfg = DeuConfig.get();
        if (cfg.hotbarStyle == style) return;
        cfg.hotbarStyle = style;
        DeuConfig.save();
        stale = true;
    }

    /** erst beim Verlassen der Einstellungen neu laden, damit man ohne Pausen durch die Stile klicken kann */
    public static void tick(Minecraft mc) {
        if (!stale || mc.gui.screen() instanceof eu.deusmp.deucore.screen.FeatureSettingsScreen) return;
        stale = false;
        mc.reloadResourcePacks();
    }

    /** Die dunkle Beschriftung der Behaelter und die Runenschrift werden auf dunklem Grund hell */
    public static int text(int color) {
        int to = switch (color & 0xFFFFFF) {
            case LABEL -> TEXT;
            case RUNES -> RUNE_TEXT;
            case RUNES_OFF -> KNOB_LINE;
            default -> -1;
        };
        return to < 0 || !DeuConfig.get().darkMode ? color : (color & 0xFF000000) | to;
    }

    public static boolean applies(String namespace, String path) {
        if (!namespace.equals("minecraft") || !DeuConfig.get().darkMode) return false;
        if (path.startsWith("textures/gui/container/") || path.startsWith(SPRITES + "container/")) return true;
        return path.equals(SPRITES + "hud/hotbar.png") || path.equals(SPRITES + "hud/hotbar_selection.png")
                || path.equals(SPRITES + "hud/hotbar_offhand_left.png") || path.equals(SPRITES + "hud/hotbar_offhand_right.png");
    }

    private static Kind kind(String path) {
        if (!path.startsWith(SPRITES)) return Kind.PANEL;
        String n = path.substring(SPRITES.length(), path.length() - ".png".length());
        if (n.equals("hud/hotbar")) return Kind.HOTBAR;
        if (n.equals("hud/hotbar_selection")) return Kind.SELECTION;
        if (n.startsWith("hud/hotbar_offhand")) return Kind.OFFHAND;
        n = n.substring("container/".length());
        if (n.startsWith("slot/")) return Kind.ICON;
        if (n.equals("slot_highlight_back")) return Kind.HIGHLIGHT_BACK;
        if (n.equals("slot_highlight_front")) return Kind.HIGHLIGHT_FRONT;
        if (n.startsWith("anvil/text_field")) return Kind.INPUT;
        if (n.startsWith("enchanting_table/enchantment_slot")) return Kind.CHOICE;
        if (n.startsWith("inventory/effect_background")) return Kind.EFFECT;
        if (n.startsWith("creative_inventory/tab_")) return n.contains("unselected") ? Kind.TAB_OFF : Kind.TAB_ON;
        if (n.endsWith("burn_progress") || n.endsWith("brew_progress") || n.endsWith("bubbles")) return Kind.PROGRESS;
        if (n.startsWith("beacon/button") || n.startsWith("stonecutter/recipe") || n.startsWith("loom/pattern") || n.contains("scroller")) return Kind.BUTTON;
        return Kind.PANEL;
    }

    /** @return dasselbe Bild (veraendert oder nicht) oder ein neues in vierfacher Aufloesung */
    public static NativeImage recolor(NativeImage img, String path) {
        int w = img.getWidth(), h = img.getHeight();
        // groesser als jede Minecraft-Grafik: eigene hochaufgeloeste Pakete bleiben, wie sie sind
        if (w > 512 || h > 512) return img;
        int[] src = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) src[y * w + x] = img.getPixel(x, y);
        }
        // Behaelter-Fenster ohne die uebliche Flaechenfarbe sind eigene Grafiken (z. B. Server-Menues): nicht anfassen
        if (path.startsWith("textures/gui/container/") && !vanillaWindow(src)) return img;
        Kind kind = kind(path);
        Image image = new Image(src, w, h);
        Round round = image.dark(kind, path);
        if (round == null) {
            // nur Farben geaendert: in das vorhandene Bild schreiben
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = y * w + x;
                    if (image.out[i] != src[i]) img.setPixel(x, y, Theme.image(image.out[i]));
                }
            }
            return img;
        }
        NativeImage big = new NativeImage(w * Round.F, h * Round.F, false);
        for (int y = 0; y < h * Round.F; y++) {
            for (int x = 0; x < w * Round.F; x++) big.setPixel(x, y, round.px[y * w * Round.F + x]);
        }
        return big;
    }

    private static boolean vanillaWindow(int[] src) {
        int opaque = 0, panel = 0;
        for (int p : src) {
            if (p >>> 24 != 255) continue;
            opaque++;
            if ((p & 0xFFFFFF) == C6) panel++;
        }
        return opaque > 0 && panel > opaque / 12;
    }

    /** deckende Farbe des Clients, in der Themefarbe */
    private static int solid(int rgb) {
        return Theme.image(0xFF000000 | rgb);
    }

    private static int alpha(int alpha, int rgb) {
        return (solid(rgb) & 0xFFFFFF) | (alpha << 24);
    }

    /** eine runde Flaeche, die erst im vergroesserten Bild gezeichnet wird */
    private record Shape(float x, float y, float w, float h, float[] radii, int fill, int border, Integer outside, boolean[] only) {}

    /** Strich mit runden Enden, ueber die Flaechen gezeichnet */
    private record Stroke(float x1, float y1, float x2, float y2, int color) {}

    /** Ein Bild waehrend des Umfaerbens */
    private static final class Image {
        private final int[] src, out;
        private final int w, h;
        private final List<Shape> shapes = new ArrayList<>();
        private final List<Stroke> strokes = new ArrayList<>();

        Image(int[] src, int w, int h) {
            this.src = src;
            this.out = src.clone();
            this.w = w;
            this.h = h;
        }

        /** Farbe eines deckenden Punktes, sonst -1 */
        private int at(int x, int y) {
            if (x < 0 || y < 0 || x >= w || y >= h || src[y * w + x] >>> 24 != 255) return -1;
            int c = src[y * w + x] & 0xFFFFFF;
            return c == CRAFTER_SHADE ? SHADE : c;
        }

        private boolean clear(int x, int y) {
            return x < 0 || y < 0 || x >= w || y >= h || src[y * w + x] >>> 24 == 0;
        }

        private void put(int x, int y, int rgb) {
            out[y * w + x] = 0xFF000000 | rgb;
        }

        /** @return das vergroesserte Bild mit den runden Flaechen; null, wenn nur Farben in {@link #out} geaendert wurden */
        Round dark(Kind kind, String path) {
            switch (kind) {
                case ICON -> icon();
                case PROGRESS -> window(kind);
                case BUTTON -> {
                    return button(path.substring(path.lastIndexOf('/') + 1));
                }
                case INPUT -> {
                    boolean off = path.contains("disabled");
                    Round r = new Round(w, h);
                    r.box(0, 0, w, h, 3, solid(off ? DEEP : FIELD), solid(off ? OFF_LINE : TILE), 1);
                    return r;
                }
                case CHOICE -> {
                    boolean off = path.contains("disabled"), hover = path.contains("highlighted");
                    Round r = new Round(w, h);
                    r.box(0, 0, w, h, 4, solid(off ? DEEP : hover ? TINT : TILE), solid(off ? OFF_LINE : hover ? ACCENT : BUTTON_LINE), 1);
                    return r;
                }
                case HIGHLIGHT_BACK, HIGHLIGHT_FRONT -> {
                    if (w != 24 || h != 24) return null;
                    Round r = new Round(w, h);
                    if (kind == Kind.HIGHLIGHT_BACK) r.box(4, 4, 16, 16, 3.5f, 0x2AFFFFFF, 0x2AFFFFFF, 1);
                    else r.box(4, 4, 16, 16, 3.5f, CLEAR, alpha(0x99, ACCENT), 1);
                    return r;
                }
                case HOTBAR -> {
                    return w == 182 && h == 22 ? HotbarArt.bar(DeuConfig.get().hotbarStyle) : null;
                }
                case SELECTION -> {
                    return w == 24 && h >= 23 ? HotbarArt.selection(DeuConfig.get().hotbarStyle, h, solid(ACCENT)) : null;
                }
                case OFFHAND -> {
                    return w == 29 && h == 24 ? HotbarArt.offhand(DeuConfig.get().hotbarStyle, path.contains("left") ? 0 : 7) : null;
                }
                default -> {
                    window(kind);
                    if (kind == Kind.PANEL) {
                        areas();
                        if (path.endsWith("container/enchanting_table.png") || path.endsWith("container/stonecutter.png")
                                || path.endsWith("container/loom.png")) {
                            insets(FIELD, true, 0, PARCHMENT);
                        } else if (path.endsWith("container/beacon.png")) {
                            insets(DEEP, false, 2, DARK);
                        } else if (path.endsWith("container/anvil.png")) {
                            for (int i = 0; i < src.length; i++) {
                                if (at(i % w, i / w) == PLACEHOLDER) put(i % w, i / w, PANEL);
                            }
                        }
                        slots();
                        if (path.endsWith("container/creative_inventory/tab_item_search.png")) fields();
                        if (path.startsWith("textures/gui/container/")) corners(kind, path.contains("creative_inventory") ? 4 : 7, 40, true, true);
                    } else if (kind == Kind.EFFECT) {
                        corners(kind, 4, 16, true, true);
                    } else {
                        boolean top = path.contains("tab_top");
                        corners(kind, 6, 12, top, !top);
                    }
                    return finish();
                }
            }
            return null;
        }

        private Round finish() {
            if (shapes.isEmpty()) return null;
            int[] base = out.clone();
            for (int i = 0; i < src.length; i++) {
                if (base[i] != src[i]) base[i] = Theme.image(base[i]);
            }
            Round r = new Round(base, w, h);
            for (Shape s : shapes) r.box(s.x, s.y, s.w, s.h, s.radii, s.fill, s.border, 1, s.outside, s.only);
            for (Stroke s : strokes) r.line(s.x1, s.y1, s.x2, s.y2, 1.5f, s.color);
            return r;
        }

        /** Umrisse in leeren Faechern (Helm, Schild ...): auf dunklem Grund gedaempft grau */
        private void icon() {
            for (int i = 0; i < src.length; i++) {
                int p = src[i], r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
                if (p >>> 24 != 0 && Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) < 24) out[i] = (p & 0xFF000000) | DIM;
            }
        }

        /** Knoepfe und Rollbalken: eine abgerundete Flaeche mit Rand */
        private Round button(String name) {
            int fill = FIELD, border = BUTTON_LINE;
            if (name.contains("scroller")) {
                boolean off = name.contains("disabled");
                fill = off ? FIELD : DIM;
                border = off ? LINE : KNOB_LINE;
            } else if (name.contains("highlighted")) {
                fill = HOVER;
                border = ACCENT;
            } else if (name.contains("selected")) {
                fill = TINT;
                border = EDGE;
            } else if (name.contains("disabled")) {
                fill = DEEP;
                border = OFF_LINE;
            }
            Round r = new Round(w, h);
            r.box(0, 0, w, h, Math.min(4.5f, Math.min(w, h) / 2f), solid(fill), solid(border), 1);
            return r;
        }

        /** Feste Farben ersetzen; der schwarze Umriss des Fensters wird zum Rand, die Schraege daneben verschwindet */
        private void window(Kind kind) {
            boolean[] outline = new boolean[src.length], bevel = new boolean[src.length];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (at(x, y) != BLACK) continue;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if (clear(x + dx, y + dy)) outline[y * w + x] = true;
                        }
                    }
                }
            }
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (!outline[y * w + x]) continue;
                    for (int dy = -2; dy <= 2; dy++) {
                        for (int dx = -2; dx <= 2; dx++) {
                            int c = at(x + dx, y + dy);
                            if (c == WHITE || c == MID) bevel[(y + dy) * w + x + dx] = true;
                        }
                    }
                }
            }
            int edge = border(kind);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int c = at(x, y);
                    if (c < 0) continue;
                    if (outline[y * w + x]) {
                        put(x, y, edge);
                        continue;
                    }
                    if (bevel[y * w + x] && kind != Kind.PROGRESS) c = C6;
                    int to = map(kind, c);
                    if (to >= 0) put(x, y, to);
                }
            }
        }

        private static int border(Kind kind) {
            return kind == Kind.TAB_OFF ? LINE : kind == Kind.PROGRESS ? DEEP : EDGE;
        }

        private static int map(Kind kind, int c) {
            if (kind == Kind.TAB_OFF) return c == C6 || c == GREY || c == WHITE || c == SHADE || c == MID || c == BLACK ? DEEP : -1;
            if (kind == Kind.TAB_ON) {
                return switch (c) {
                    case C6, GREY, WHITE, MID -> PANEL;
                    case SHADE -> LINE;
                    case BLACK -> DEEP;
                    default -> -1;
                };
            }
            if (kind == Kind.PROGRESS) {
                return switch (c) {
                    case C6 -> PANEL;
                    case WHITE -> ACCENT;
                    case GREY, SHADE, MID -> EDGE;
                    case BLACK -> DEEP;
                    default -> -1;
                };
            }
            if (kind == Kind.EFFECT && c == DARK) return PANEL; // gleiche Flaeche wie die runden Ecken
            return switch (c) {
                case C6 -> PANEL;
                case GREY -> DIM;
                case WHITE, MID, MEDIUM -> LINE;
                case SHADE, PALE -> TILE;
                case BLACK, DARK -> DEEP;
                default -> -1;
            };
        }

        /**
         * Die Ecken jedes Fensters (zusammenhaengende deckende Flaeche mit schwarzem Umriss) rund zeichnen.
         * Bei Reitern nur die Ecken, die vom Fenster weg zeigen.
         */
        private void corners(Kind kind, int radius, int smallest, boolean top, boolean bottom) {
            boolean[] seen = new boolean[src.length];
            ArrayDeque<Integer> todo = new ArrayDeque<>();
            for (int start = 0; start < src.length; start++) {
                if (seen[start] || src[start] >>> 24 == 0) continue;
                int x0 = w, y0 = h, x1 = 0, y1 = 0;
                seen[start] = true;
                todo.add(start);
                while (!todo.isEmpty()) {
                    int i = todo.poll(), x = i % w, y = i / w;
                    x0 = Math.min(x0, x);
                    y0 = Math.min(y0, y);
                    x1 = Math.max(x1, x + 1);
                    y1 = Math.max(y1, y + 1);
                    for (int next : new int[]{x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, i - w, i + w}) {
                        if (next < 0 || next >= src.length || seen[next] || src[next] >>> 24 == 0) continue;
                        seen[next] = true;
                        todo.add(next);
                    }
                }
                if (x1 - x0 < smallest || y1 - y0 < smallest) continue;
                if (top) {
                    corner(kind, radius, x0, y0, x1, y1, false, false);
                    corner(kind, radius, x0, y0, x1, y1, true, false);
                }
                if (bottom) {
                    corner(kind, radius, x0, y0, x1, y1, false, true);
                    corner(kind, radius, x0, y0, x1, y1, true, true);
                }
            }
        }

        private void corner(Kind kind, int r, int x0, int y0, int x1, int y1, boolean right, boolean low) {
            int cx = right ? x1 - r : x0, cy = low ? y1 - r : y0;
            // nur echte Fensterecken: der Umriss muss an beiden anschliessenden Kanten weiterlaufen
            if (at(right ? x1 - 1 : x0, low ? y1 - 1 - r : y0 + r) != BLACK) return;
            if (at(right ? x1 - 1 - r : x0 + r, low ? y1 - 1 : y0) != BLACK) return;
            boolean[] only = new boolean[src.length];
            for (int y = cy; y < cy + r; y++) {
                for (int x = cx; x < cx + r; x++) only[y * w + x] = true;
            }
            float[] radii = {r, r, r, r};
            shapes.add(new Shape(x0, y0, x1 - x0, y1 - y0, radii, solid(kind == Kind.TAB_OFF ? DEEP : PANEL), solid(border(kind)), CLEAR, only));
        }

        /** Grosse graue Flaechen (Haendler-Liste, Flaschen) sind Hintergrund, kleine graue Formen Zeichen (Pfeile, Plus) */
        private void areas() {
            final int size = 10;
            boolean[] area = new boolean[src.length];
            boolean any = false;
            for (int y = 0; y + size <= h; y++) {
                for (int x = 0; x + size <= w; x++) {
                    if (!filled(x, y, size)) continue;
                    any = true;
                    for (int j = 0; j < size; j++) {
                        for (int i = 0; i < size; i++) area[(y + j) * w + x + i] = true;
                    }
                }
            }
            // in die Ecken weiterwachsen, aber nicht in duenne Auslaeufer
            boolean grown = any;
            while (grown) {
                grown = false;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        if (area[y * w + x] || at(x, y) != GREY || neighbours(area, x, y) < 3) continue;
                        area[y * w + x] = true;
                        grown = true;
                    }
                }
            }
            boolean[] seen = new boolean[src.length];
            for (int start = 0; start < src.length; start++) {
                if (!area[start] || seen[start]) continue;
                List<Integer> part = new ArrayList<>();
                seen[start] = true;
                part.add(start);
                int x0 = w, y0 = h, x1 = 0, y1 = 0;
                for (int n = 0; n < part.size(); n++) {
                    int i = part.get(n), x = i % w, y = i / w;
                    x0 = Math.min(x0, x);
                    y0 = Math.min(y0, y);
                    x1 = Math.max(x1, x + 1);
                    y1 = Math.max(y1, y + 1);
                    for (int next : new int[]{x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, i - w, i + w}) {
                        if (next < 0 || next >= src.length || seen[next] || !area[next]) continue;
                        seen[next] = true;
                        part.add(next);
                    }
                }
                if (part.size() >= (x1 - x0) * (y1 - y0) * 0.85f) {
                    boolean[] only = new boolean[src.length];
                    for (int i : part) {
                        only[i] = true;
                        put(i % w, i / w, PANEL);
                    }
                    shapes.add(tile(x0, y0, x1 - x0, y1 - y0, only));
                } else {
                    for (int i : part) {
                        int x = i % w, y = i / w;
                        boolean rim = at(x + 1, y) != GREY || at(x - 1, y) != GREY || at(x, y + 1) != GREY || at(x, y - 1) != GREY;
                        put(x, y, rim ? TILE : FIELD);
                    }
                }
            }
        }

        /**
         * Eingelassene Flaechen anderer Farbe (Listen auf Pergament, Felder im Leuchtfeuer) als runde Kaesten.
         *
         * @param bevel  die Schraege direkt daneben gehoert mit in den Kasten
         * @param margin so viele Punkte Rahmen um den Kasten verschwinden in der Flaeche
         */
        private void insets(int fill, boolean bevel, int margin, int... colors) {
            boolean[] seen = new boolean[src.length];
            for (int start = 0; start < src.length; start++) {
                if (seen[start] || !any(at(start % w, start / w), colors)) continue;
                List<Integer> part = new ArrayList<>();
                seen[start] = true;
                part.add(start);
                int x0 = w, y0 = h, x1 = 0, y1 = 0;
                for (int n = 0; n < part.size(); n++) {
                    int i = part.get(n), x = i % w, y = i / w;
                    x0 = Math.min(x0, x);
                    y0 = Math.min(y0, y);
                    x1 = Math.max(x1, x + 1);
                    y1 = Math.max(y1, y + 1);
                    for (int next : new int[]{x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, i - w, i + w}) {
                        if (next < 0 || next >= src.length || seen[next] || !any(at(next % w, next / w), colors)) continue;
                        seen[next] = true;
                        part.add(next);
                    }
                }
                if (x1 - x0 < 10 || y1 - y0 < 10) continue;
                if (bevel) {
                    int midX = (x0 + x1) / 2, midY = (y0 + y1) / 2;
                    int left = edge(at(x0 - 1, midY)) ? 1 : 0, right = edge(at(x1, midY)) ? 1 : 0;
                    int up = edge(at(midX, y0 - 1)) ? 1 : 0, down = edge(at(midX, y1)) ? 1 : 0;
                    x0 -= left;
                    x1 += right;
                    y0 -= up;
                    y1 += down;
                }
                boolean[] only = new boolean[src.length];
                for (int y = Math.max(0, y0 - margin); y < Math.min(h, y1 + margin); y++) {
                    for (int x = Math.max(0, x0 - margin); x < Math.min(w, x1 + margin); x++) {
                        int c = at(x, y);
                        boolean rim = x <= x0 || y <= y0 || x >= x1 - 1 || y >= y1 - 1;
                        if (!any(c, colors) && !(rim && (edge(c) || c == BLACK))) continue;
                        put(x, y, PANEL);
                        only[y * w + x] = true;
                    }
                }
                shapes.add(new Shape(x0, y0, x1 - x0, y1 - y0, new float[]{4, 4, 4, 4}, solid(fill), solid(TILE), null, only));
            }
        }

        private static boolean edge(int c) {
            return c == SHADE || c == WHITE || c == MID;
        }

        private static boolean any(int c, int[] colors) {
            for (int color : colors) {
                if (c == color) return true;
            }
            return false;
        }

        private Shape tile(int x, int y, int tw, int th, boolean[] only) {
            float r = Math.min(4, Math.min(tw, th) / 3f);
            return new Shape(x, y, tw, th, new float[]{r, r, r, r}, solid(FIELD), solid(TILE), null, only);
        }

        private boolean filled(int x, int y, int size) {
            for (int j = 0; j < size; j++) {
                for (int i = 0; i < size; i++) {
                    if (at(x + i, y + j) != GREY) return false;
                }
            }
            return true;
        }

        private int neighbours(boolean[] area, int x, int y) {
            int n = 0;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int px = x + dx, py = y + dy;
                    if (px >= 0 && py >= 0 && px < w && py < h && area[py * w + px]) n++;
                }
            }
            return n;
        }

        /** Faecher (dunkle Kante oben/links, helle Kante unten/rechts) werden zu runden Kacheln mit Abstand */
        private void slots() {
            for (int[] s : find()) {
                int x = s[0], y = s[1], sw = s[2], sh = s[3];
                if (at(x + 1, y + 1) == DELETE) {
                    deleteSlot(x, y, sw, sh);
                    continue;
                }
                boolean[] only = new boolean[src.length];
                for (int j = 0; j < sh; j++) {
                    for (int i = 0; i < sw; i++) {
                        int ring = Math.min(Math.min(i, j), Math.min(sw - 1 - i, sh - 1 - j));
                        int c = at(x + i, y + j);
                        if (ring == 0) {
                            put(x + i, y + j, PANEL);
                        } else if (c == GREY || c == SHADE || c == WHITE) {
                            only[(y + j) * w + x + i] = true;
                            put(x + i, y + j, PANEL);
                        }
                    }
                }
                shapes.add(tile(x + 1, y + 1, sw - 2, sh - 2, only));
            }
        }

        /** Muelleimer des Kreativinventars: runde rote Kachel mit weichem Kreuz */
        private void deleteSlot(int x, int y, int sw, int sh) {
            boolean[] only = new boolean[src.length];
            for (int j = 0; j < sh; j++) {
                for (int i = 0; i < sw; i++) {
                    if (i > 0 && j > 0 && i < sw - 1 && j < sh - 1) only[(y + j) * w + x + i] = true;
                    put(x + i, y + j, PANEL);
                }
            }
            shapes.add(new Shape(x + 1, y + 1, sw - 2, sh - 2, new float[]{4, 4, 4, 4}, solid(DELETE_FILL), solid(DELETE_LINE), null, only));
            float left = x + 6, right = x + sw - 6, up = y + 6, down = y + sh - 6;
            strokes.add(new Stroke(left, up, right, down, solid(DELETE_CROSS)));
            strokes.add(new Stroke(right, up, left, down, solid(DELETE_CROSS)));
        }

        /** Eingabefelder, die Teil der Grafik sind (Suche im Kreativinventar): dunkle Kante oben/links, helle unten/rechts */
        private void fields() {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (at(x, y) != MID || at(x - 1, y) == MID || at(x, y - 1) == MID) continue;
                    int fw = 1;
                    while (at(x + fw, y) == MID) fw++;
                    int fh = 1;
                    while (at(x, y + fh) == MID) fh++;
                    fw++;
                    fh++;
                    if (fw < 40 || fh < 8 || fh > 16 || at(x + fw - 1, y + fh - 2) != WHITE || at(x + fw - 2, y + fh - 1) != WHITE) continue;
                    boolean[] only = new boolean[src.length];
                    for (int j = 0; j < fh; j++) {
                        for (int i = 0; i < fw; i++) {
                            only[(y + j) * w + x + i] = true;
                            put(x + i, y + j, PANEL);
                        }
                    }
                    shapes.add(new Shape(x, y, fw, fh, new float[]{4.5f, 4.5f, 4.5f, 4.5f}, solid(DEEP), solid(TILE), solid(PANEL), only));
                }
            }
        }

        private List<int[]> find() {
            List<int[]> found = new ArrayList<>();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (at(x, y) != SHADE || at(x - 1, y) == SHADE || at(x, y - 1) == SHADE) continue;
                    int sw = 1;
                    while (at(x + sw, y) == SHADE) sw++;
                    int sh = 1;
                    while (at(x, y + sh) == SHADE) sh++;
                    sw++;
                    sh++;
                    if (sw < 6 || sh < 6 || at(x + sw - 1, y) != GREY || at(x, y + sh - 1) != GREY) continue;
                    boolean closed = true;
                    for (int i = 1; i < sw && closed; i++) closed = at(x + i, y + sh - 1) == WHITE;
                    for (int j = 1; j < sh && closed; j++) closed = at(x + sw - 1, y + j) == WHITE;
                    if (closed) found.add(new int[]{x, y, sw, sh});
                }
            }
            return found;
        }
    }
}

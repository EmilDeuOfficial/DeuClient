package eu.deusmp.deucore.map;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuCore;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.cosmetics.SkinSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Marker der Karten (Punkte, Wegpunkt-Schildchen, Koepfe, Himmelsrichtungen, Spur) als fertige Bilder in
 * Bildschirm-Aufloesung. Ein Marker ist ein einziges weich gefiltertes Bild an einer Gleitkomma-Position: so gleitet
 * er in einem Stueck, statt dass seine Teile einzeln von Pixel zu Pixel springen.
 */
final class Sprites {
    private Sprites() {}

    static final int DARK = 0x101216;
    private static final int SAMPLES = 4, MAX = 700;
    /** Radarpunkte und Schildchen: klein, normal, gross */
    private static final double[] SIZES = {0.75, 1, 1.35};
    private static final String[] SKULL = {
            ".#####.",
            "#######",
            "#..#..#",
            "#..#..#",
            "###.###",
            ".#####.",
            ".#.#.#."};

    /** Vorderseite eines Kopfes: Ausschnitt der Textur (Anteile) und sein Seitenverhaeltnis */
    record Face(Identifier texture, float u0, float v0, float u1, float v1, float width, float height) {}

    record Sprite(Identifier id, int pixels) {}

    /** Farbe an einer Stelle, in GUI-Punkten von der Mitte aus; 0 = nichts */
    private interface Paint {
        int at(double x, double y);
    }

    /** Bild eines Quelltexts: Farben zeilenweise */
    private record Pixels(int[] argb, int width, int height) {}

    private static final Map<String, Sprite> CACHE = new HashMap<>();
    private static final Map<Identifier, Pixels> TEXTURES = new HashMap<>();
    private static final Map<String, Pixels> SKINS = new ConcurrentHashMap<>();
    private static final Pixels NONE = new Pixels(new int[0], 0, 0);
    private static int made;
    private static java.awt.Font font;
    private static boolean noFont;
    private static HttpClient http;

    /** nach einem Ressourcenwechsel oder einer neuen Themefarbe */
    static void clear() {
        for (Sprite s : CACHE.values()) Minecraft.getInstance().getTextureManager().release(s.id());
        CACHE.clear();
        TEXTURES.clear();
    }

    static void draw(GuiGraphicsExtractor g, Sprite sprite, double x, double y, int alpha) {
        double k = DeuRender.totalScale(g);
        float unit = (float) (1 / k);
        g.pose().pushMatrix();
        g.pose().translate((float) (x - sprite.pixels() / 2.0 / k), (float) (y - sprite.pixels() / 2.0 / k));
        g.pose().scale(unit, unit);
        DeuRender.drawScaled(g, sprite.id(), 0, 0, 1f, sprite.pixels(), sprite.pixels(), alpha);
        g.pose().popMatrix();
    }

    private static int pixels(double half, double k) {
        return (int) Math.ceil(half * 2 * k) + 2; // ringsum ein leerer Punkt fuer das weiche Filtern
    }

    private static Sprite sprite(String key, double half, double k, Supplier<Paint> maker, java.util.function.BiConsumer<int[], Integer> over) {
        String full = key + "@" + Math.round(k * 100);
        Sprite found = CACHE.get(full);
        if (found != null) return found;
        if (CACHE.size() >= MAX) clear();
        int size = pixels(half, k);
        Paint paint = maker.get();
        int[] out = new int[size * size];
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                long a = 0, r = 0, g = 0, b = 0;
                for (int sy = 0; sy < SAMPLES; sy++) {
                    for (int sx = 0; sx < SAMPLES; sx++) {
                        int c = paint.at((i + (sx + 0.5) / SAMPLES - size / 2.0) / k, (j + (sy + 0.5) / SAMPLES - size / 2.0) / k);
                        int alpha = c >>> 24;
                        a += alpha;
                        r += (long) ((c >> 16) & 255) * alpha;
                        g += (long) ((c >> 8) & 255) * alpha;
                        b += (long) (c & 255) * alpha;
                    }
                }
                // leere Punkte dunkel, damit beim Filtern kein heller oder schwarzer Saum entsteht
                out[j * size + i] = a == 0 ? DARK : (int) (a / (SAMPLES * SAMPLES)) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
            }
        }
        if (over != null) over.accept(out, size);
        NativeImage image = new NativeImage(size, size, true);
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) image.setPixel(i, j, out[j * size + i]);
        }
        Identifier id = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "map/sprite/" + made++);
        Minecraft.getInstance().getTextureManager().register(id, DeuRender.smooth(id, image));
        found = new Sprite(id, size);
        CACHE.put(full, found);
        return found;
    }

    /** Abstand zum Rechteck mit runden Ecken: negativ = innen */
    private static double rounded(double x, double y, double half, double radius) {
        double ox = Math.abs(x) - (half - radius), oy = Math.abs(y) - (half - radius);
        return Math.hypot(Math.max(ox, 0), Math.max(oy, 0)) + Math.min(Math.max(ox, oy), 0) - radius;
    }

    /** Punkt des Radars */
    static Sprite dot(int color, double k) {
        double size = SIZES[Math.floorMod(eu.deusmp.deucore.DeuConfig.get().radarDot, SIZES.length)];
        return sprite("dot" + color + "/" + size, 3 * size, k, () -> (px, py) -> {
            double d = Math.hypot(px, py) / size;
            return d <= 2 ? color | 0xFF000000 : d <= 3 ? 0xFF000000 | DARK : 0;
        }, null);
    }

    /** Wegpunkt: farbiges Schildchen mit Symbol oder Anfangsbuchstaben, der Todespunkt als Totenkopf */
    static Sprite badge(MapData.Waypoint w, double k) {
        String icon = w.icon == null ? "" : w.icon;
        float[] glyph = icon.isEmpty() || w.death ? null : eu.deusmp.deucore.DeuRender.iconAlpha(icon);
        // ohne Symbol: der Anfangsbuchstabe
        String letter = w.death || glyph != null || w.name.isEmpty() ? "" : w.name.substring(0, w.name.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.ROOT);
        int color = w.color | 0xFF000000;
        boolean death = w.death;
        int wanted = Math.floorMod(w.shape, 4);
        // ohne Hintergrund: nur das Symbol, in der Farbe des Punkts mit dunklem Rand; Buchstabe und Totenkopf behalten ihr Schildchen
        int shape = wanted == 3 && glyph == null ? 0 : wanted;
        // Rand, Symbol und Schrift haben die Farbe des Schildchens, nur etwas dunkler (sehr dunkle Schildchen: etwas heller)
        boolean dark = ((color >> 16) & 255) * 3 + ((color >> 8) & 255) * 6 + (color & 255) < 900;
        boolean light = !dark;
        int mark = mix(color, dark ? 0xFFFFFFFF : 0xFF000000, dark ? 0.55 : 0.42);
        double scale = SIZES[Math.floorMod(eu.deusmp.deucore.DeuConfig.get().waypointSize, SIZES.length)];
        if (shape == 3) return bare(icon, glyph, color, scale, k);
        return sprite("badge" + color + (death ? "!" : glyph != null ? icon : letter) + "s" + shape + "/" + scale, 6 * scale * (shape == 2 ? 1.2 : 1), k, () -> (px, py) -> {
            double x = px / scale, y = py / scale;
            boolean inside = switch (shape) {
                case 1 -> Math.hypot(x, y) <= 5.3;
                case 2 -> Math.abs(x) + Math.abs(y) <= 6.4;
                default -> rounded(x, y, 5, 3) <= 0;
            };
            if (inside) {
                if (death) {
                    int column = (int) Math.floor(x + 3.5), row = (int) Math.floor(y + 3.5);
                    if (column >= 0 && column < 7 && row >= 0 && row < 7 && SKULL[row].charAt(column) == '#') return mark;
                }
                if (glyph != null) {
                    // Symbol in die Mitte, etwa 7,6 Punkte gross
                    double u = x / 7.6 + 0.5, v = y / 7.6 + 0.5;
                    if (u >= 0 && u < 1 && v >= 0 && v < 1) {
                        double a = glyph[(int) (v * 256) * 256 + (int) (u * 256)] / 255.0;
                        if (a > 0) return mix(color, mark, a);
                    }
                }
                return color;
            }
            boolean rim = switch (shape) {
                case 1 -> Math.hypot(x, y) <= 6.3;
                case 2 -> Math.abs(x) + Math.abs(y) <= 7.6;
                default -> rounded(x, y, 6, 4) <= 0;
            };
            return rim ? mark : 0;
        }, letter.isEmpty() ? null : (out, size) -> letter(out, size, letter, 8.2 * k * scale, mark & 0xFFFFFF));
    }

    /** Wegpunkt ohne Schildchen: das Symbol allein, in der Farbe des Punkts mit schmalem dunklem Rand */
    private static Sprite bare(String icon, float[] glyph, int color, double scale, double k) {
        double size = 11.5;
        return sprite("bare" + color + icon + "/" + scale, 6.5 * scale, k, () -> (px, py) -> {
            double x = px / scale, y = py / scale;
            double fill = glyphAlpha(glyph, x, y, size);
            double rim = 0;
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                rim = Math.max(rim, glyphAlpha(glyph, x + Math.cos(angle) * 0.95, y + Math.sin(angle) * 0.95, size));
            }
            if (fill <= 0 && rim <= 0) return 0;
            double alpha = fill + rim * (1 - fill);
            int dark = DARK;
            double rimShare = rim * (1 - fill) / alpha, fillShare = fill / alpha;
            int r = (int) (((color >> 16) & 255) * fillShare + ((dark >> 16) & 255) * rimShare);
            int g = (int) (((color >> 8) & 255) * fillShare + ((dark >> 8) & 255) * rimShare);
            int b = (int) ((color & 255) * fillShare + (dark & 255) * rimShare);
            return (int) Math.round(alpha * 255) << 24 | r << 16 | g << 8 | b;
        }, null);
    }

    private static double glyphAlpha(float[] glyph, double x, double y, double size) {
        double u = x / size + 0.5, v = y / size + 0.5;
        if (u < 0 || u >= 1 || v < 0 || v >= 1) return 0;
        return glyph[(int) (v * 256) * 256 + (int) (u * 256)] / 255.0;
    }

    private static int mix(int from, int to, double amount) {
        int r = (int) (((from >> 16) & 255) * (1 - amount) + ((to >> 16) & 255) * amount);
        int g = (int) (((from >> 8) & 255) * (1 - amount) + ((to >> 8) & 255) * amount);
        int b = (int) ((from & 255) * (1 - amount) + (to & 255) * amount);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Himmelsrichtung auf dem Rahmen der Minimap */
    static Sprite compass(String name, int color, double k) {
        return sprite("way" + name + color, 7, k, () -> (x, y) -> Math.hypot(x, y) <= 7 ? 0xFF000000 | DARK : 0,
                (out, size) -> letter(out, size, name, 8.6 * k, color & 0xFFFFFF));
    }

    /** Stueck einer Linie von a nach b: ein quer weich auslaufender Streifen, gedreht und gestreckt */
    static void line(GuiGraphicsExtractor g, double ax, double ay, double bx, double by, float width, int color, int alpha, double k) {
        double length = Math.hypot(bx - ax, by - ay) * k;
        if (length < 0.01) return;
        int thick = (int) Math.ceil(width * k) + 2;
        Sprite strip = CACHE.get("line" + thick);
        if (strip == null) {
            NativeImage image = new NativeImage(4, thick, true);
            for (int y = 0; y < thick; y++) {
                for (int x = 0; x < 4; x++) image.setPixel(x, y, y == 0 || y == thick - 1 ? 0x00FFFFFF : 0xFFFFFFFF);
            }
            Identifier id = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "map/sprite/" + made++);
            Minecraft.getInstance().getTextureManager().register(id, DeuRender.smooth(id, image));
            strip = new Sprite(id, thick);
            CACHE.put("line" + thick, strip);
        }
        float unit = (float) (1 / k);
        g.pose().pushMatrix();
        g.pose().translate((float) ax, (float) ay);
        g.pose().rotate((float) Math.atan2(by - ay, bx - ax));
        g.pose().scale(unit, unit);
        // deckend ein halber Punkt ueber die Enden hinaus, damit an Knicken keine Luecken bleiben; durchsichtig waere
        // die Ueberlappung als dunklere Naht zu sehen
        float over = alpha >= 252 ? 0.5f : 0f;
        g.pose().translate(-over, -thick / 2f);
        g.pose().scale((float) (length + over * 2) / 4f, 1f);
        g.blit(RenderPipelines.GUI_TEXTURED, strip.id(), 0, 0, 0f, 0f, 4, thick, 4, thick, alpha << 24 | color);
        g.pose().popMatrix();
    }

    /** Kopf eines Wesens mit dunklem Rand, laengere Kante 8 Punkte; null, wenn die Textur nicht zu lesen ist */
    static Sprite head(Face face, double k) {
        Pixels texture = texture(face.texture());
        if (texture == NONE) return null;
        double scale = 8 / Math.max(face.width(), face.height());
        double w = Math.max(3, face.width() * scale), h = Math.max(3, face.height() * scale);
        return sprite("head" + face.texture() + face.u0() + "," + face.v0(), 5, k, () -> (x, y) -> {
            if (Math.abs(x) < w / 2 && Math.abs(y) < h / 2) {
                int c = sample(texture, face.u0() + (x / w + 0.5) * (face.u1() - face.u0()), face.v0() + (y / h + 0.5) * (face.v1() - face.v0()));
                return c >>> 24 < 40 ? 0xFF000000 | DARK : c | 0xFF000000;
            }
            return Math.abs(x) < w / 2 + 1 && Math.abs(y) < h / 2 + 1 ? 0xFF000000 | DARK : 0;
        }, null);
    }

    /** Gesicht eines Spielers samt Hutschicht; null, solange der Skin noch geladen wird */
    static Sprite face(PlayerSkin skin, double k) {
        String url = SkinSource.url(skin);
        Identifier texture = SkinSource.texture(skin);
        String key = url != null ? url : texture.toString();
        Pixels image = SKINS.get(key);
        if (image == null) {
            SKINS.put(key, NONE);
            if (url != null) download(key, url);
            else {
                Pixels read = texture(texture);
                if (read != NONE) SKINS.put(key, read);
            }
            image = SKINS.get(key);
        }
        if (image == NONE) return null;
        Pixels found = image;
        double rows = found.height() * 64.0 / found.width(); // 64 oder bei alten Skins 32
        return sprite("face" + key, 5, k, () -> (x, y) -> {
            if (Math.abs(x) < 4 && Math.abs(y) < 4) {
                double u = (x + 4) / 8, v = (y + 4) / 8;
                int hat = sample(found, (40 + u * 8) / 64, (8 + v * 8) / rows);
                if (hat >>> 24 > 128) return hat | 0xFF000000;
                return sample(found, (8 + u * 8) / 64, (8 + v * 8) / rows) | 0xFF000000;
            }
            return Math.abs(x) < 5 && Math.abs(y) < 5 ? 0xFF000000 | DARK : 0;
        }, null);
    }

    private static int sample(Pixels image, double u, double v) {
        int x = Math.max(0, Math.min(image.width() - 1, (int) (u * image.width())));
        int y = Math.max(0, Math.min(image.height() - 1, (int) (v * image.height())));
        return image.argb()[y * image.width() + x];
    }

    private static Pixels texture(Identifier id) {
        return TEXTURES.computeIfAbsent(id, key -> {
            try {
                var resource = Minecraft.getInstance().getResourceManager().getResource(key);
                if (resource.isEmpty()) return NONE;
                try (InputStream in = resource.get().open()) {
                    return read(in);
                }
            } catch (Exception e) {
                DeuCore.LOGGER.debug("Textur {} nicht gelesen: {}", key, e.toString());
                return NONE;
            }
        });
    }

    private static Pixels read(InputStream in) throws java.io.IOException {
        try (NativeImage image = NativeImage.read(in)) {
            int w = image.getWidth(), h = image.getHeight();
            int[] argb = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) argb[y * w + x] = image.getPixel(x, y);
            }
            return new Pixels(argb, w, h);
        }
    }

    private static void download(String key, String url) {
        URI uri;
        try {
            uri = URI.create(url.replaceFirst("^http://", "https://"));
        } catch (IllegalArgumentException e) {
            return;
        }
        // nur Mojangs Skin-Server; eigene Server koennten sonst beliebige Adressen vorgeben
        if (!"textures.minecraft.net".equals(uri.getHost())) return;
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15)).header("User-Agent", "DeuClient").build();
        http.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream()).thenAccept(answer -> {
            if (answer.statusCode() != 200) return;
            try (InputStream in = answer.body()) {
                SKINS.put(key, read(in));
            } catch (java.io.IOException e) {
                DeuCore.LOGGER.debug("Skin fuer das Radar nicht gelesen: {}", e.toString());
            }
        });
    }

    /** setzt einen Buchstaben in Inter genau in die Mitte des Bildes */
    private static void letter(int[] out, int size, String text, double fontSize, int rgb) {
        if (noFont) return;
        try {
            if (font == null) {
                try (InputStream in = Sprites.class.getResourceAsStream("/assets/deucore/font/inter_bold.ttf")) {
                    font = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, in);
                }
            }
            BufferedImage mask = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = mask.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(java.awt.RenderingHints.KEY_FRACTIONALMETRICS, java.awt.RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            var glyphs = font.deriveFont((float) fontSize).createGlyphVector(g.getFontRenderContext(), text);
            var box = glyphs.getVisualBounds();
            g.setColor(java.awt.Color.WHITE);
            g.fill(glyphs.getOutline((float) (size / 2.0 - box.getCenterX()), (float) (size / 2.0 - box.getCenterY())));
            g.dispose();
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int cover = mask.getRGB(x, y) >>> 24;
                    if (cover == 0) continue;
                    int under = out[y * size + x];
                    int r = (((under >> 16) & 255) * (255 - cover) + ((rgb >> 16) & 255) * cover) / 255;
                    int gr = (((under >> 8) & 255) * (255 - cover) + ((rgb >> 8) & 255) * cover) / 255;
                    int b = ((under & 255) * (255 - cover) + (rgb & 255) * cover) / 255;
                    out[y * size + x] = under & 0xFF000000 | r << 16 | gr << 8 | b;
                }
            }
        } catch (Throwable e) { // ohne Java-Grafik bleiben die Schildchen ohne Buchstaben
            noFont = true;
            DeuCore.LOGGER.warn("Buchstaben fuer die Karte nicht gezeichnet: {}", e.toString());
        }
    }
}

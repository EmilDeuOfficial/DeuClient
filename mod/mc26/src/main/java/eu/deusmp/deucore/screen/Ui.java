package eu.deusmp.deucore.screen;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuCore;
import eu.deusmp.deucore.Tr;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.cosmetics.Cosmetics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/**
 * UI-Bausteine des DeuClients im cleanen Client-Look:
 * glatte Inter-Schrift, weiße Linien-Icons (eingefärbt), dunkle halbtransparente Flächen.
 */
public final class Ui {
    private Ui() {}

    // ---- Farben: dunkles Glas (Hintergrund scheint durch); nur die Akzentfarbe ist farbig (und folgt dem Theme)
    public static final int BG = 0xE80C0E13;
    public static final int CARD = 0x6B252B37;
    public static final int CARD_HOVER = 0xB8343B49;
    public static final int FIELD = 0xD9141720;
    public static final int FIELD_HOVER = 0xF0272D39;
    public static final int LINE = 0x1AFFFFFF;
    /** duenne helle Kante um Glasflaechen */
    public static final int EDGE = 0x14FFFFFF;
    public static final int TEXT = 0xFFF2F3F5;
    public static final int TEXT_DIM = 0xFF8A8F99;
    public static final int GOLD = 0xFF2EFF7A;
    public static final int ACCENT = 0xFF27D86A;
    public static final int ACCENT_HOVER = 0xFF3CEB7E;
    public static final int GREEN = 0xFF1B4D2B;
    public static final int GREEN_TEXT = 0xFF86EFA6;

    /* ================= Glas und Bewegung ================= */

    /** Glasflaeche: halbtransparent, rund, mit duenner heller Kante */
    public static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
        DeuRender.roundRect(g, x, y, w, h, r, BG);
        DeuRender.roundOutline(g, x, y, w, h, r, EDGE);
    }

    /** Wert zwischen 0 und 1, der seinem Ziel weich folgt (Hover), unabhaengig von der Bildrate */
    public static final class Anim {
        private float value;
        private long last;

        public float to(boolean on) {
            long now = System.nanoTime();
            float dt = last == 0 ? 0f : Math.min(1f / 30f, (now - last) / 1_000_000_000f);
            last = now;
            value += ((on ? 1f : 0f) - value) * (float) (1 - Math.exp(-dt * 12));
            if (value < 0.005f) value = 0f;
            else if (value > 0.995f) value = 1f;
            return value;
        }
    }

    /**
     * Uebergang von 0 bis 1 (schnell los, weich aus). Er rechnet in Bildern statt nach der Uhr: dauert ein Bild lange
     * (beim ersten Oeffnen werden Icons und Schrift erzeugt), geht er trotzdem nur einen kleinen Schritt weiter,
     * statt zu springen.
     */
    public static final class Transition {
        private static final float SECONDS = 0.28f;
        private float t;
        private long last;

        /** von vorn, z. B. beim Wechsel des Reiters */
        public void restart() {
            t = 0f;
            last = 0;
        }

        /** einmal je Bild */
        public float step() {
            long now = System.nanoTime();
            if (last != 0) t = Math.min(1f, t + Math.min(1f / 60f, (now - last) / 1_000_000_000f) / SECONDS);
            last = now;
            float rest = 1f - t;
            return 1f - rest * rest * rest;
        }
    }

    /** Versatz in GUI-Punkten, auf ganze Bildschirm-Pixel gerundet (sonst zittern Kanten gegen die Schrift) */
    public static float snap(float points) {
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        return (float) (Math.round(points * scale) / scale);
    }

    /** Einblenden: eine Deckflaeche in der Farbe des Fensters, die verschwindet (shown von 0 bis 1) */
    public static void fadeCover(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float shown) {
        int alpha = Math.round((1f - shown) * 255f);
        if (alpha > 0) DeuRender.roundRect(g, x, y, w, h, r, DeuRender.argb(0x0C0E13, alpha));
    }

    // ---- Icons (Dateinamen in textures/gui/icons)
    public static final String I_GRID = "grid", I_STAR = "star", I_GEAR = "gear", I_HEART = "heart", I_CLOSE = "close";
    public static final String I_PERSON = "person", I_PEOPLE = "people", I_SEARCH = "search", I_POWER = "power", I_HOME = "home";
    public static final String I_HOURGLASS = "hourglass", I_BUTTON = "button", I_SPARKLE = "sparkle", I_WINDOW = "window";
    public static final String I_INFO = "info", I_TAG = "tag", I_ZOOM = "zoom", I_CROSS = "crosshair", I_CAPE = "mod_cape";
    public static final String I_WINGS = "mod_wings", I_HUD = "hud", I_CHAT = "chat", I_MUSIC = "music", I_EYE = "eye";
    public static final String I_GLOBE = "globe", I_PAINT = "paint", I_MOON = "moon", I_LANGUAGE = "language";
    public static final String I_SERVER = "server", I_CHEV_L = "chevron_left", I_CHEV_R = "chevron_right";
    public static final String I_MINUS = "minus", I_PLUS = "plus", I_CHECK = "check", I_LOCK = "lock", I_UNLOCK = "unlock", I_HEART_FILLED = "heart_filled", I_PLAY = "play";
    public static final String I_PAINT_BRUSH = "paint";

    /* ================= Schrift ================= */

    /*
     * Die Schrift-Textur wird ohne Filter gezeichnet: nur wenn sie mit genau der GUI-Skalierung aufgeloest ist
     * (oversample == Skalierung), liegt jedes Textur-Pixel auf einem Bildschirm-Pixel und die Schrift ist scharf.
     * Darum gibt es je GUI-Skalierung eine eigene Schrift (ui_2, ui_bold_3 ...).
     */
    /* Schriften in Viertelschritten: Index q steht fuer die Skalierung q / 4 (4 = 1x, 48 = 12x). */
    private static final int MIN_Q = 4, MAX_Q = 48;
    private static final FontDescription[] UI_FONTS = new FontDescription[MAX_Q + 1];
    private static final Style[] UI_STYLES = new Style[MAX_Q + 1];
    private static final Style[] BOLD_STYLES = new Style[MAX_Q + 1];
    private static final Style[] TITLE_STYLES = new Style[MAX_Q + 1];

    private static int quarter(double scale) {
        return Math.max(MIN_Q, Math.min(MAX_Q, (int) Math.round(scale * 4)));
    }

    private static int guiQuarter() {
        return quarter(Minecraft.getInstance().getWindow().getGuiScale());
    }

    private static FontDescription font(int q) {
        if (UI_FONTS[q] == null) UI_FONTS[q] = new FontDescription.Resource(Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "ui_x" + q));
        return UI_FONTS[q];
    }

    /** Schrift passend zur aktuellen GUI-Skalierung */
    public static FontDescription uiFont() {
        return font(guiQuarter());
    }

    public static FontDescription uiBoldFont() {
        return boldStyle().getFont();
    }

    private static Style uiStyle(int q) {
        if (UI_STYLES[q] == null) UI_STYLES[q] = Style.EMPTY.withFont(font(q));
        return UI_STYLES[q];
    }

    private static Style boldStyle() {
        return boldStyle(guiQuarter());
    }

    private static Style boldStyle(int q) {
        if (BOLD_STYLES[q] == null) {
            BOLD_STYLES[q] = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "ui_bold_x" + q)));
        }
        return BOLD_STYLES[q];
    }

    /** Kartentitel: etwas groesser und in normaler Staerke, besser lesbar als die fette kleine Schrift */
    public static MutableComponent heading(String s) {
        return heading(s, guiQuarter());
    }

    private static MutableComponent heading(String s, int q) {
        if (TITLE_STYLES[q] == null) {
            TITLE_STYLES[q] = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "ui_title_x" + q)));
        }
        return Component.literal(Tr.t(s)).setStyle(TITLE_STYLES[q]);
    }

    public static MutableComponent ui(String s) {
        return Component.literal(Tr.t(s)).setStyle(uiStyle(guiQuarter()));
    }

    /** Text in der Schrift, die zur Skalierung an dieser Stelle passt (GUI-Skalierung mal Matrix, z. B. vergroessertes HUD) */
    public static MutableComponent ui(String s, GuiGraphicsExtractor g) {
        return Component.literal(Tr.t(s)).setStyle(uiStyle(quarter(DeuRender.totalScale(g))));
    }

    /** Fremder Text (Namen) in der DeuClient-Schrift, ohne Uebersetzung */
    public static MutableComponent raw(String s) {
        return Component.literal(s).setStyle(uiStyle(guiQuarter()));
    }

    public static int rawWidth(String s) {
        return font().width(raw(s));
    }

    public static MutableComponent bold(String s) {
        return Component.literal(Tr.t(s)).setStyle(boldStyle());
    }

    private static java.util.function.Supplier<net.minecraft.world.entity.player.PlayerSkin> selfSkin;
    private static volatile net.minecraft.world.entity.player.PlayerSkin urlSkin;
    private static boolean urlSkinStarted;

    /** Laedt den Skin des Spielers von der vom Launcher uebergebenen URL (textures.minecraft.net) */
    private static void loadUrlSkin(String url) {
        urlSkinStarted = true;
        Thread t = new Thread(() -> {
            try (java.io.InputStream in = java.net.URI.create(url).toURL().openStream()) {
                byte[] bytes = in.readAllBytes();
                Minecraft.getInstance().execute(() -> {
                    try {
                        Identifier id = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "dynamic/self_skin");
                        NativeImage image = NativeImage.read(bytes);
                        // schmale Arme erkennt man am leeren Streifen neben dem rechten Arm
                        boolean slim = image.getWidth() == 64 && image.getHeight() == 64 && (image.getPixel(54, 20) >>> 24) == 0;
                        Minecraft.getInstance().getTextureManager().register(id,
                                new net.minecraft.client.renderer.texture.DynamicTexture(id::toString, image));
                        net.minecraft.core.ClientAsset.Texture body = new net.minecraft.core.ClientAsset.ResourceTexture(id, id);
                        urlSkin = new net.minecraft.world.entity.player.PlayerSkin(body, null, null,
                                slim ? net.minecraft.world.entity.player.PlayerModelType.SLIM : net.minecraft.world.entity.player.PlayerModelType.WIDE, true);
                    } catch (Exception e) {
                        DeuCore.LOGGER.warn("Skin konnte nicht gelesen werden: {}", e.toString());
                    }
                });
            } catch (Exception e) {
                DeuCore.LOGGER.warn("Skin konnte nicht geladen werden: {}", e.toString());
            }
        }, "DeuClient-Skin");
        t.setDaemon(true);
        t.start();
    }

    /** Skin des angemeldeten Spielers: in der Welt der echte, sonst der vom Launcher gelieferte */
    public static net.minecraft.world.entity.player.PlayerSkin selfSkin() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) return mc.player.getSkin();
        String url = System.getProperty("deuclient.skin");
        if (url != null && !url.isEmpty()) {
            if (!urlSkinStarted) loadUrlSkin(url);
            if (urlSkin != null) return urlSkin;
        }
        if (selfSkin == null) {
            selfSkin = mc.getSkinManager().createLookup(mc.getGameProfile(), false);
        }
        return selfSkin.get();
    }

    /** Fertig umbrochene Zeile in der DeuClient-Schrift; Texte mit eigener Schrift (Symbole) bleiben */
    public static net.minecraft.util.FormattedCharSequence themedFont(net.minecraft.util.FormattedCharSequence line) {
        FontDescription f = uiFont();
        return sink -> line.accept((i, style, cp) ->
                sink.accept(i, FontDescription.DEFAULT.equals(style.getFont()) ? style.withFont(f) : style, cp));
    }

    /** Hilfe-Text im DeuClient-Stil (dunkle abgerundete Box mit gruenem Rand) statt des violetten Vanilla-Tooltips */
    public static void tooltip(GuiGraphicsExtractor g, int mx, int my, String text, int maxW, int screenW, int screenH) {
        Font f = font();
        java.util.List<net.minecraft.util.FormattedCharSequence> lines = f.split(ui(text), maxW);
        int tw = 0;
        for (var l : lines) tw = Math.max(tw, f.width(l));
        int w = tw + 16, h = lines.size() * 11 + 9;
        int x = mx + 12, y = my + 14;
        if (x + w > screenW - 4) x = Math.max(4, mx - w - 8);
        if (y + h > screenH - 4) y = Math.max(4, screenH - 4 - h);
        DeuRender.roundRect(g, x - 1, y - 1, w + 2, h + 2, 5, 0x30FFFFFF);
        DeuRender.roundRect(g, x, y, w, h, 4, 0xF7121418);
        int ty = y + 5;
        for (var l : lines) {
            g.text(f, l, x + 8, ty, TEXT, false);
            ty += 11;
        }
    }

    /**
     * Auswahl in einer Liste von Minecraft: dunkel, abgerundet, Rand in der Themefarbe (ohne Fokus blasser).
     * Gilt auch fuer Listen anderer Mods, die diese Auswahl benutzen.
     *
     * @return true, wenn gezeichnet wurde
     */
    public static boolean selection(GuiGraphicsExtractor g, Object list, int x, int y, int w, int h, boolean focused) {
        if (!eu.deusmp.deucore.DeuConfig.get().customButtons) return false;
        DeuRender.roundRect(g, x, y, w, h, 7, 0x30FFFFFF);
        DeuRender.roundOutline(g, x, y, w, h, 7, focused ? 0x70FFFFFF : 0x38FFFFFF);
        return true;
    }

    /** Panel im DeuClient-Stil: dunkel, abgerundet, duenner gruener Rand */
    public static void themedPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        DeuRender.roundRect(g, x, y, w, h, 6, 0xF2121418);
        DeuRender.roundOutline(g, x, y, w, h, 6, 0x28FFFFFF);
    }

    /** Runder gruener Start-Button mit Play-Icon ueber dem Welt-/Server-Icon (w x h = Icon-Flaeche) */
    public static void joinButton(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hi) {
        DeuRender.roundRect(g, x, y, w, h, 6, 0xB00C0D10);
        int bs = 22, bx = x + (w - bs) / 2, by = y + (h - bs) / 2;
        DeuRender.roundRect(g, bx, by, bs, bs, 7, hi ? 0xFF2EFF7A : 0xFF1FD35F);
        iconCentered(g, I_PLAY, x + w / 2, y + h / 2, 12, 0xFF0A0D0F);
    }

    /**
     * Serverliste: Start-Knopf in der rechten Haelfte des Server-Icons (w x h = Icon-Flaeche), links bleiben die
     * Pfeile zum Umsortieren. Die Trefferflaechen sind die des Spiels.
     */
    public static void serverJoin(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hi) {
        DeuRender.roundRect(g, x, y, w, h, 6, 0xB00C0D10);
        int bw = w / 2 - 2, bx = x + w / 2 + 1, bh = 20, by = y + (h - bh) / 2;
        DeuRender.roundRect(g, bx, by, bw, bh, 5, hi ? 0xFF2EFF7A : 0xFF1FD35F);
        iconCentered(g, I_PLAY, bx + bw / 2, by + bh / 2, 10, 0xFF0A0D0F);
    }

    /** Pack wieder abwaehlen: wie der Start-Button beim Server, nur links und mit dem Pfeil zurueck */
    public static void packRemove(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hi) {
        DeuRender.roundRect(g, x, y, w, h, 6, 0xB00C0D10);
        int bw = w / 2 - 2, bx = x + 1, bh = 20, by = y + (h - bh) / 2;
        DeuRender.roundRect(g, bx, by, bw, bh, 5, hi ? 0xFF2EFF7A : 0xFF1FD35F);
        g.pose().pushMatrix();
        g.pose().translate(bx + bw / 2f, by + bh / 2f);
        g.pose().rotate((float) Math.PI);
        iconCentered(g, I_PLAY, 0, 0, 10, 0xFF0A0D0F);
        g.pose().popMatrix();
    }

    /** Pfeil zum Umsortieren eines Servers: oben bzw. unten in der linken Haelfte des Icons */
    public static void serverMove(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean up, boolean hi) {
        int size = w / 2 - 3, bx = x + 2, by = up ? y + 2 : y + h - 2 - size;
        DeuRender.roundRect(g, bx, by, size, size, 4, hi ? 0xFF2EFF7A : 0xF0171A20);
        if (!hi) DeuRender.roundOutline(g, bx, by, size, size, 4, 0x40FFFFFF);
        g.pose().pushMatrix();
        g.pose().translate(bx + size / 2f, by + size / 2f);
        g.pose().rotate((float) (up ? -Math.PI / 2 : Math.PI / 2));
        icon(g, I_CHEV_R, -4, -4, 8, hi ? 0xFF0A0D0F : 0xFFE8ECEF);
        g.pose().popMatrix();
    }

    /** Tab-Knopf im DeuClient-Stil (gewaehlt und beim Ueberfahren heller, nie mit farbigem Rand) */
    public static void themedTab(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean selected, boolean hover) {
        DeuRender.roundRect(g, x + 1, y, w - 2, h, 7, selected ? 0xF0353C49 : hover ? FIELD_HOVER : FIELD);
        DeuRender.roundOutline(g, x + 1, y, w - 2, h, 7, selected ? 0x50FFFFFF : EDGE);
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    public static int width(String s) {
        return font().width(ui(s));
    }

    /** Exakte (Gleitkomma-)Breite - fuer genaues Zentrieren und Rechtsbuendigkeit */
    public static float widthF(String s) {
        return font().getSplitter().stringWidth(ui(s));
    }

    /**
     * Text an einer Gleitkomma-Position, auf Bildschirm-Pixel gerastert (zentriert/rechtsbuendig bleibt exakt,
     * die Schrift bleibt dabei scharf, weil sie nie zwischen zwei Pixeln liegt).
     */
    public static void textAt(GuiGraphicsExtractor g, String s, float x, float y, int color) {
        double k = DeuRender.totalScale(g);
        double sx = Math.round(x * k) / k, sy = Math.round(y * k) / k;
        int ix = (int) Math.floor(sx), iy = (int) Math.floor(sy);
        float fx = (float) (sx - ix), fy = (float) (sy - iy);
        if (fx == 0f && fy == 0f) {
            text(g, s, ix, iy, color);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(fx, fy);
        text(g, s, ix, iy, color);
        g.pose().popMatrix();
    }

    public static int boldWidth(String s) {
        return font().width(bold(s));
    }

    public static void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font(), ui(s), x, y, color, false);
    }

    /**
     * Knopfflaeche mit fetter Beschriftung, in Bildschirm-Pixeln gerechnet: ueber und unter den Grossbuchstaben
     * bleibt gleich viel Platz. Dafuer wird die Flaeche notfalls einen Pixel niedriger als h (Buchstabenhoehe und
     * Knopfhoehe sind sonst nicht beide gerade oder ungerade). bg = 0 zeichnet nur die Schrift.
     */
    public static void boldButton(GuiGraphicsExtractor g, String s, int x, int y, int w, int h, int r, int bg, int color) {
        Component text = bold(s);
        double k = DeuRender.totalScale(g);
        int capHeight = (int) Math.ceil(0.727 * 8.5 * k); // Grossbuchstaben der Inter in Groesse 8,5
        int left = (int) Math.round(x * k), top = (int) Math.round(y * k);
        int width = (int) Math.round(w * k);
        int margin = ((int) Math.round(h * k) - capHeight) / 2;
        // Grundlinie: 7,5 Punkte unter der Textposition (Aufstieg 7 und 0,5 Verschiebung der Schrift)
        int textTop = top + margin + capHeight - (int) Math.floor(7.5 * k);
        float textLeft = left + (width - (float) (font().getSplitter().stringWidth(text) * k)) / 2f;

        g.pose().pushMatrix();
        g.pose().scale((float) (1 / k), (float) (1 / k));
        DeuRender.roundRect(g, left, top, width, 2 * margin + capHeight, (int) Math.round(r * k), bg);
        g.pose().translate(Math.round(textLeft), textTop);
        g.pose().scale((float) k, (float) k);
        g.text(font(), text, 0, 0, color, false);
        g.pose().popMatrix();
    }

    public static void boldText(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font(), bold(s), x, y, color, false);
    }

    public static int headingWidth(String s) {
        return font().width(heading(s));
    }

    public static void headingText(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font(), heading(s), x, y, color, false);
    }

    /** Kartentitel in hoechstens maxW: passt er nicht, etwas kleiner (mit passender Schriftaufloesung), erst dann gekuerzt */
    public static void headingFit(GuiGraphicsExtractor g, String s, int x, int y, int maxW, int color) {
        s = Tr.t(s);
        if (headingWidth(s) <= maxW) {
            headingText(g, s, x, y, color);
            return;
        }
        int full = guiQuarter();
        int smallest = Math.max(MIN_Q, (full * 3 + 3) / 4);
        int q = full - 1;
        while (q > smallest && font().width(heading(s, q)) * q > maxW * full) q--;
        q = Math.max(q, smallest);
        float k = q / (float) full;
        if (font().width(heading(s, q)) * k > maxW) {
            while (s.length() > 1 && font().width(heading(s + "…", q)) * k > maxW) s = s.substring(0, s.length() - 1);
            s = s + "…";
        }
        g.pose().pushMatrix();
        g.pose().translate(x, y + (1 - k) * 5);
        g.pose().scale(k, k);
        g.text(font(), heading(s, q), 0, 0, color, false);
        g.pose().popMatrix();
    }

    public static void centered(GuiGraphicsExtractor g, String s, int cx, int y, int color) {
        text(g, s, cx - width(s) / 2, y, color);
    }

    /** Skalierter Titel in fetter Schrift; die Groesse wird so gerundet, dass die Schrift scharf bleibt */
    public static void title(GuiGraphicsExtractor g, String s, int x, int y, float scale, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        float crisp = de.erik.glasshud.hud.HudRenderer.snapScale(scale);
        g.pose().scale(crisp, crisp);
        // Schrift mit der Aufloesung, die zur vergroesserten Darstellung passt
        g.text(font(), Component.literal(Tr.t(s)).setStyle(boldStyle(quarter(DeuRender.totalScale(g)))), 0, 0, color, false);
        g.pose().popMatrix();
    }

    public static String ellipsize(String s, int maxW) {
        s = Tr.t(s);
        if (width(s) <= maxW) return s;
        while (s.length() > 1 && width(s + "…") > maxW) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    /* ================= Icons ================= */

    public static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int color) {
        if (name.startsWith("mod_")) { // Icons aus img/*.svg
            iconSharp(g, name, x, y, size, color);
            return;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, DeuRender.icon(name), x, y, 0f, 0f, size, size, 64, 64, 64, 64, color);
    }

    public static void iconCentered(GuiGraphicsExtractor g, String name, int cx, int cy, int size, int color) {
        if (name.equals("mod_emblem")) {
            DeuRender.drawEmblem(g, cx - size / 2, cy - size / 2, size, color >>> 24);
            return;
        }
        if (name.startsWith("mod_")) { // Icons aus img/*.svg, pixelgenau
            iconSharp(g, name, cx - size / 2, cy - size / 2, size, color);
            return;
        }
        icon(g, name, cx - size / 2, cy - size / 2, size, color);
    }

    /** Scharfes Icon aus icons_hd: Textur exakt in Bildschirm-Pixeln (1 Textur-Pixel = 1 Bildschirm-Pixel) */
    public static void iconSharp(GuiGraphicsExtractor g, String name, int x, int y, int size, int color) {
        int px = Math.max(2, (int) Math.round(size * DeuRender.totalScale(g)));
        Identifier tex = DeuRender.iconPx(name, px);
        if (tex == null) return;
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0f, 0f, size, size, px, px, px, px, color);
    }

    /** Vorderseite eines Capes (eingebaut = weiche Vorschau, "custom" = eigenes Cape im 64x32-Format) */
    public static void capeFront(GuiGraphicsExtractor g, String id, int x, int y, int w, int h) {
        if ("custom".equals(id)) {
            Identifier t = eu.deusmp.deucore.cosmetics.CustomCapes.self();
            if (t != null) g.blit(RenderPipelines.GUI_TEXTURED, t, x, y, 1f, 1f, w, h, 10, 16, 64, 32);
            return;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, Cosmetics.capeUi(id), x, y, 0f, 0f, w, h, 10, 16, 10, 16);
    }

    /** Zeichnet ein Flügelpaar (Textur + gespiegelte Textur), Wurzeln in der Mitte bei cx */
    public static void wingPair(GuiGraphicsExtractor g, Identifier tex, int cx, int y, int size) {
        // rechts: normal; links: per UV gespiegelt (negative Breite) - GUI verwirft gespiegelte Flächen
        g.blit(RenderPipelines.GUI_TEXTURED, tex, cx - 2, y, 0f, 0f, size, size, 128, 128, 128, 128);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, cx - size + 2, y, 128f, 0f, size, size, -128, 128, 128, 128);
    }

    /* ================= Buttons ================= */

    /**
     * Flacher Button mit Icon und Text. Stile: NORMAL (dunkel, halbtransparent), ACCENT (gold),
     * DANGER (rot, dezent), GHOST (ohne Hintergrund), SQUARE (quadratischer Icon-Button).
     */
    public static class IconButton extends Button {
        public enum Style { NORMAL, ACCENT, DANGER, GHOST }

        private final String icon;
        private final Style style;
        private final int iconColor;
        private boolean selected;
        private boolean boldLabel;
        private boolean soft, invisible;
        private final Anim hoverAnim = new Anim();

        public IconButton(int x, int y, int w, int h, String icon, Component label, Style style, int iconColor, OnPress onPress) {
            super(x, y, w, h, label, onPress, DEFAULT_NARRATION);
            this.icon = icon;
            this.style = style;
            this.iconColor = iconColor;
        }

        public IconButton(int x, int y, int w, int h, String icon, Component label, OnPress onPress) {
            this(x, y, w, h, icon, label, Style.NORMAL, 0, onPress);
        }

        /** unsichtbare Klickflaeche ueber etwas Gezeichnetem */
        public boolean ghost() {
            return style == Style.GHOST;
        }

        public IconButton selected(boolean s) {
            this.selected = s;
            return this;
        }

        /** Auswahl nur heller statt in Akzentfarbe (Kategorie-Leiste) */
        public IconButton soft() {
            this.soft = true;
            return this;
        }

        /** reine Klickflaeche, auch ohne Aufhellen beim Ueberfahren */
        public IconButton invisible() {
            this.invisible = true;
            return this;
        }

        public IconButton bold() {
            this.boldLabel = true;
            return this;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            if (invisible) return;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hover = this.active && isHoveredOrFocused();
            float t = hoverAnim.to(hover);
            int r = Math.min(7, h / 3);
            boolean dark = false;
            switch (style) {
                case ACCENT -> {
                    DeuRender.roundRect(g, x, y, w, h, r, DeuRender.lerpArgb(ACCENT, ACCENT_HOVER, t));
                    dark = true;
                }
                case DANGER -> DeuRender.roundRect(g, x, y, w, h, r, DeuRender.lerpArgb(0x33C0394B, 0x90B4303F, t));
                case GHOST -> { if (t > 0f) DeuRender.roundRect(g, x, y, w, h, r, DeuRender.argb(0xFFFFFF, (int) (t * 0x1A))); }
                default -> {
                    if (selected && soft) {
                        DeuRender.roundRect(g, x, y, w, h, r, 0x2AFFFFFF);
                    } else if (selected) {
                        DeuRender.roundRect(g, x, y, w, h, r, DeuRender.lerpArgb(ACCENT, ACCENT_HOVER, t));
                        dark = true;
                    } else if (soft) {
                        if (t > 0f) DeuRender.roundRect(g, x, y, w, h, r, DeuRender.argb(0xFFFFFF, (int) (t * 0x16)));
                    } else {
                        DeuRender.roundRect(g, x, y, w, h, r, DeuRender.lerpArgb(FIELD, FIELD_HOVER, t));
                        DeuRender.roundOutline(g, x, y, w, h, r, EDGE);
                    }
                }
            }
            int textColor = !this.active ? 0xFF5C6270 : dark ? 0xFF0A0D0F : style == Style.DANGER ? 0xFFFF6B7D : TEXT;
            int ic = iconColor != 0 && !dark && this.active ? iconColor : textColor;
            String label = getMessage().getString();
            Component comp = boldLabel || style == Style.ACCENT || style == Style.DANGER ? Ui.bold(label) : Ui.ui(label);
            int tw = label.isEmpty() ? 0 : font().width(comp);
            int is = icon == null ? 0 : (label.isEmpty() ? Math.min(16, Math.max(h - 8, Math.min(9, h - 4))) : Math.min(12, h - 8));
            int gap = icon != null && !label.isEmpty() ? 6 : 0;
            int sx = x + (w - (is + gap + tw)) / 2;
            if (icon != null && label.isEmpty()) {
                // genau mittig, auch wenn Knopf und Icon nicht beide gerade oder ungerade gross sind
                g.pose().pushMatrix();
                g.pose().translate((w - is) / 2f, (h - is) / 2f);
                icon(g, icon, x, y, is, ic);
                g.pose().popMatrix();
            } else if (icon != null) {
                icon(g, icon, sx, y + (h - is) / 2, is, ic);
            }
            if (!label.isEmpty()) g.text(font(), comp, sx + is + gap, y + (h - 8) / 2, textColor, false);
        }
    }

    /**
     * Eintrag der Seitenleiste: Icon mit Beschriftung darunter (stacked) oder daneben. Der gewaehlte liegt auf
     * einer helleren Flaeche und hat sein Icon in der Akzentfarbe.
     */
    public static class NavButton extends Button {
        private final String icon;
        private final boolean selected, stacked;
        private final Anim hoverAnim = new Anim();

        public NavButton(int x, int y, int w, int h, String icon, String label, boolean selected, boolean stacked, OnPress onPress) {
            super(x, y, w, h, Component.literal(label), onPress, DEFAULT_NARRATION);
            this.icon = icon;
            this.selected = selected;
            this.stacked = stacked;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hover = this.active && isHoveredOrFocused();
            float t = hoverAnim.to(hover);
            int alpha = selected ? 0x26 : (int) (t * 0x16);
            if (alpha > 0) DeuRender.roundRect(g, x, y, w, h, 7, DeuRender.argb(0xFFFFFF, alpha));
            int text = selected ? TEXT : DeuRender.lerpArgb(TEXT_DIM, TEXT, t);
            int ic = selected ? GOLD : text;
            String label = getMessage().getString();
            if (stacked) {
                iconCentered(g, icon, x + w / 2, y + h / 2 - 5, 14, ic);
                centered(g, ellipsize(label, w - 2), x + w / 2, y + h - 11, text);
            } else {
                iconCentered(g, icon, x + 11, y + h / 2, 11, ic);
                Ui.text(g, ellipsize(label, w - 22), x + 21, y + (h - 8) / 2, text);
            }
        }
    }

    /** An/Aus-Schalter ("Aktiviert" grün / "Deaktiviert" grau) */
    public static class ToggleButton extends Button {
        private final boolean on;
        private final boolean locked;

        public ToggleButton(int x, int y, int w, int h, boolean on, boolean locked, OnPress onPress) {
            super(x, y, w, h, Component.literal(locked ? "Immer an" : on ? "Aktiviert" : "Deaktiviert"), onPress, DEFAULT_NARRATION);
            this.on = on;
            this.locked = locked;
            this.active = !locked;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hover = this.active && isHoveredOrFocused();
            int bg = locked ? 0xFF1A2B21 : on ? (hover ? 0xFF246539 : GREEN) : (hover ? 0xFF353A44 : 0xFF2A2E36);
            DeuRender.roundRect(g, x, y, w, h, Math.min(7, h / 2), bg);
            String label = getMessage().getString();
            int color = locked ? GOLD : on ? GREEN_TEXT : 0xFF8B909A;
            centered(g, label, x + w / 2, y + (h - 8) / 2, color);
        }
    }
}

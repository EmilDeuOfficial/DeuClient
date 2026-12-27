package eu.deusmp.deucore.screen;

import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.Features;
import eu.deusmp.deucore.Tr;
import eu.deusmp.deucore.Features.Category;
import eu.deusmp.deucore.Features.Feature;
import eu.deusmp.deucore.cosmetics.Cosmetics;
import eu.deusmp.deucore.cosmetics.CustomCapes;
import eu.deusmp.deucore.net.DeuNetwork;
import eu.deusmp.deucore.screen.Ui.IconButton;
import eu.deusmp.deucore.screen.Ui.IconButton.Style;
import eu.deusmp.deucore.screen.Ui.ToggleButton;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * DeuClient Mod-Menü (Rechts-Shift): schwebendes Glasfenster mit Seitenleiste (Mods, Capes, Flügel, HUD,
 * Themefarbe, Optionen), Kopfzeile mit Titel und Suche, Karten zum An- und Ausschalten und unten die Kategorien.
 */
public class DeuModMenuScreen extends Screen {
    public enum Tab { MODS, COSMETICS }

    private static Category lastCategory = Category.ALL;

    private String tipText; // Hilfe-Text unter der Maus
    private final Screen parent;
    private Tab tab;
    private Category category = lastCategory;
    private String query = "";
    private boolean wingsTab;
    /** Rollstand der Karten bzw. der Kollektionen; dessen Knoepfe liegen darin */
    private final SmoothScroll scroll = new SmoothScroll();
    private final ScrollBars bars = new ScrollBars();
    private EditBox search;
    private final List<Tip> tabTips = new ArrayList<>();
    private List<Feature> features = List.of();
    /** Drehung der Spielervorschau: 0 = von hinten */
    private float previewYaw = 25f;
    private boolean turning;
    /** weiches Einblenden beim Oeffnen und beim Wechsel des Reiters */
    private final Ui.Transition opening = new Ui.Transition();
    private final Ui.Transition page = new Ui.Transition();
    /** Versatz des Inhalts waehrend eines Uebergangs (die 3D-Figur macht ihn nicht von selbst mit) */
    private float slide;
    private float shown;
    private final Map<String, Ui.Anim> cardHover = new HashMap<>();

    private record Tip(int x, int y, int w, int h, String text) {}

    public DeuModMenuScreen(Screen parent) {
        this(parent, Tab.MODS);
    }

    public DeuModMenuScreen(Screen parent, Tab tab) {
        super(Component.literal("DeuClient Mod-Menü"));
        this.parent = parent;
        this.tab = tab;
    }

    /** Direkt im Fluegel-Tab oeffnen */
    public DeuModMenuScreen wings() {
        tab = Tab.COSMETICS;
        wingsTab = true;
        return this;
    }

    /** Nur fuer Testbilder (DemoMode): Spielervorschau gedreht oeffnen */
    public DeuModMenuScreen turned(float yaw) {
        previewYaw = yaw;
        return this;
    }

    /* ================= Layout ================= */

    /** Kompaktes Layout für kleine GUI-Größen (z. B. 1080p mit automatischer GUI-Skalierung) */
    private boolean compact() { return this.height < 330 || this.width < 600; }
    /* Fenster: links die Seitenleiste, rechts oben die Kopfzeile, darunter der Inhalt */
    private int winW() { return Math.min(this.width - (compact() ? 24 : 80), 600); }
    private int winH() { return Math.min(this.height - (compact() ? 20 : 48), 390); }
    private int winX() { return (this.width - winW()) / 2; }
    private int winY() { return (this.height - winH()) / 2; }
    /** Seitenleiste mit Icon ueber der Beschriftung, wenn die Hoehe dafuer reicht */
    private boolean stacked() { return winH() >= 300; }
    private int railW() { return stacked() ? 66 : 82; }
    private int topH() { return compact() ? 28 : 44; }
    /** Hoehe der Kopf-Leiste und ihrer Knoepfe */
    private int barH() { return topH() - (compact() ? 10 : 14); }
    private int barY() { return winY() + (compact() ? 5 : 8); }
    private int panelX() { return winX() + railW(); }
    private int panelW() { return winW() - railW(); }
    private int panelY() { return winY() + topH(); }
    private int panelH() { return winH() - topH(); }
    private int chipH() { return compact() ? 16 : 19; }
    private int gap() { return compact() ? 5 : 8; }
    /** Innenabstand des Panels (unten und an den Seiten gleich) */
    private int pad() { return compact() ? 6 : 10; }
    private int innerX() { return panelX() + pad(); }
    private int innerW() { return panelW() - 2 * pad(); }
    /** Kategorie-Leiste unten in der Mitte */
    private int pillH() { return chipH() + 6; }
    private int pillY() { return panelY() + panelH() - pad() - pillH(); }
    private int gridTop() { return tab == Tab.MODS ? panelY() + 2 : panelY() + pad() + chipH() + gap(); }
    private int gridW() { return innerW() - 5; } // rechts Platz fuer die Scroll-Anzeige
    private int cols() { int w = gridW(); return w >= 440 ? 4 : w >= 260 ? 3 : 2; }
    private int cardW() { return (gridW() - (cols() - 1) * gap()) / cols(); }
    private int gridH() { return pillY() - gap() - gridTop(); }
    private int baseCardH() { return compact() ? 70 : 96; }
    /** Anzahl sichtbarer Reihen: moeglichst viele, solange die Karten nicht zu klein werden */
    private int rows() {
        int avail = gridH(), min = compact() ? 62 : 84;
        int r = Math.max(1, (avail + gap()) / (baseCardH() + gap()));
        if ((avail - r * gap()) / (r + 1) >= min) r++;
        return r;
    }
    private int cardH() { return Math.max(44, Math.min(baseCardH() + 10, (gridH() - (rows() - 1) * gap()) / rows())); }
    private int stripH() { return compact() ? 16 : 22; }
    @Override
    protected void init() {
        features = Features.all(p -> new DeuModMenuScreen(p, Tab.COSMETICS));
        tabTips.clear();
        scroll.clear();
        initTabs();
        if (tab == Tab.MODS) initMods();
        else initCosmetics();
    }

    private void initTabs() {
        boolean stacked = stacked();
        int w = railW() - 12, h = stacked ? 40 : 18, step = h + (stacked ? 4 : 2), x = winX() + 6;
        int y = winY() + (stacked ? 50 : 30);
        nav(x, y, w, h, Ui.I_GRID, "Mods", tab == Tab.MODS, () -> switchTab(Tab.MODS, false));
        nav(x, y += step, w, h, Ui.I_CAPE, "Capes", tab == Tab.COSMETICS && !wingsTab, () -> switchTab(Tab.COSMETICS, false));
        nav(x, y += step, w, h, Ui.I_WINGS, "Flügel", tab == Tab.COSMETICS && wingsTab, () -> switchTab(Tab.COSMETICS, true));
        nav(x, y += step, w, h, Ui.I_PAINT_BRUSH, "Farbe", false, () -> features.stream().filter(f -> f.id().equals("theme")).findFirst()
                .ifPresent(f -> this.minecraft.gui.setScreen(new FeatureSettingsScreen(this, f))));
        // unten: HUD, Optionen, Fehler melden
        y = winY() + winH() - 6 - h;
        nav(x, y, w, h, Ui.I_INFO, "Melden", false, eu.deusmp.deucore.ReportBug::open);
        nav(x, y -= step, w, h, Ui.I_GEAR, "Optionen", false, () -> this.minecraft.gui.setScreen(eu.deusmp.deucore.compat.Platform.optionsScreen(this, this.minecraft.options)));
        nav(x, y - step, w, h, Ui.I_HUD, "HUD", false, () -> this.minecraft.gui.setScreen(new HudMoveScreen(this)));
        int cs = barH();
        addRenderableWidget(new IconButton(winX() + winW() - pad() - cs, barY(), cs, cs, Ui.I_CLOSE, Component.empty(), b -> onClose()));
    }

    private void nav(int x, int y, int w, int h, String icon, String label, boolean active, Runnable action) {
        addRenderableWidget(new Ui.NavButton(x, y, w, h, icon, label, active, stacked(), b -> action.run()));
    }

    private void switchTab(Tab t, boolean wings) {
        this.tab = t;
        this.wingsTab = wings;
        page.restart();
        scroll.reset();
        rebuildWidgets();
    }

    /* ================= Tab: Mod-Menü ================= */

    private List<Category> categories() {
        List<Category> out = new ArrayList<>();
        for (Category c : Category.values()) {
            if (c == Category.COSMETICS || c == Category.FAVORITES) continue; // Kosmetik hat eigene Reiter, Favoriten das Herz
            if (c != Category.ALL && features.stream().noneMatch(f -> f.category() == c)) continue;
            out.add(c);
        }
        return out;
    }

    private static String categoryIcon(Category c) {
        if (c == Category.ALL) return Ui.I_GRID;
        String n = c.label;
        return "Optik".equals(n) ? Ui.I_EYE : "Client".equals(n) ? Ui.I_WINDOW : Ui.I_HUD;
    }

    private int categoryW(Category c) { return Ui.width(c.label) + (compact() ? 24 : 32); }

    private int pillW() {
        int w = 0;
        for (Category c : categories()) w += categoryW(c) + 2;
        return w + 4;
    }

    private void initMods() {
        // Kategorien als Leiste unten in der Mitte
        int x = panelX() + (panelW() - pillW()) / 2 + 3, y = pillY() + 3;
        for (Category c : categories()) {
            int w = categoryW(c);
            addRenderableWidget(new IconButton(x, y, w, chipH(), categoryIcon(c), Component.literal(c.label), b -> setCategory(c)).soft().selected(c == category));
            x += w + 2;
        }
        int hs = barH(), hx = heartX();
        boolean fav = category == Category.FAVORITES;
        addRenderableWidget(new IconButton(hx, barY(), hs, hs, fav ? Ui.I_HEART_FILLED : Ui.I_HEART, Component.empty(),
                b -> setCategory(category == Category.FAVORITES ? Category.ALL : Category.FAVORITES)).selected(fav));
        tabTips.add(new Tip(hx, barY(), hs, hs, "Favoriten"));
        // Suche in der Kopfzeile
        if (search == null) {
            search = new EditBox(this.font, 0, 0, 100, 16, Component.literal("Suche"));
            search.setBordered(false);
            search.setHint(Ui.ui("Suchen...").withColor(0xFF7B828E));
            search.setResponder(s -> {
                query = s.toLowerCase(Locale.ROOT);
                scroll.reset();
                layoutCards();
            });
        }
        search.setWidth(Math.max(20, searchW() - 24));
        search.setPosition(searchX() + 20, barY() + (barH() - 8) / 2);
        addRenderableWidget(search);
        layoutCards();
    }

    private int titleW() { return Ui.boldWidth(title()) + 22; }

    private String title() { return tab == Tab.MODS ? "Mods" : wingsTab ? "Flügel" : "Capes"; }

    /** Herz links neben dem Schliessen-Knopf */
    private int heartX() { return winX() + winW() - pad() - 2 * barH() - 5; }

    private int searchX() { return innerX() + titleW(); }

    private int searchW() { return heartX() - 8 - searchX(); }

    private void setCategory(Category c) {
        category = c;
        lastCategory = c;
        scroll.reset();
        rebuildWidgets();
    }

    private List<Feature> filtered() {
        List<Feature> out = new ArrayList<>();
        for (Feature f : features) {
            if (category == Category.FAVORITES && !f.isFavorite()) continue;
            if (category != Category.ALL && category != Category.FAVORITES && f.category() != category) continue;
            if (!query.isEmpty() && !(Tr.t(f.name()) + " " + Tr.t(f.description())).toLowerCase(Locale.ROOT).contains(query)) continue;
            out.add(f);
        }
        // Favoriten zuerst
        out.sort((a, b) -> Boolean.compare(b.isFavorite(), a.isFavorite()));
        return out;
    }

    private static boolean hasSettings(Feature f) {
        return !f.settings().isEmpty() || f.customScreen() != null;
    }

    /** Baut nur die Karten-Widgets neu (Suche behält dabei den Fokus) */
    private void layoutCards() {
        for (AbstractWidget w : scroll.widgets()) removeWidget(w);
        scroll.clear();
        List<Feature> list = filtered();
        int cols = cols(), cw = cardW(), ch = cardH();
        // alle Karten auf einmal, in ihrer Lage ohne Rollen
        for (int i = 0; i < list.size(); i++) {
            Feature f = list.get(i);
            int x = innerX() + (i % cols) * (cw + gap());
            int y = gridTop() + (i / cols) * (ch + gap());
            // Herz oben links, Zahnrad oben rechts (gezeichnet in drawCards); der Rest der Karte schaltet an und aus
            rolling(new IconButton(x + 3, y + 3, 17, 17, null, Component.empty(), Style.GHOST, 0, b -> { f.toggleFavorite(); layoutCards(); }).invisible());
            if (hasSettings(f)) {
                rolling(new IconButton(x + cw - 20, y + 3, 17, 17, null, Component.empty(), Style.GHOST, 0, b -> openSettings(f)).invisible());
            }
            rolling(new IconButton(x, y, cw, ch, null, Component.empty(), Style.GHOST, 0, b -> {
                if (f.hasToggle()) {
                    f.setOn().accept(!f.isOn().getAsBoolean());
                    layoutCards();
                } else {
                    openSettings(f);
                }
            }).invisible());
        }
        int rows = (list.size() + cols - 1) / cols;
        scroll.area(gridTop(), gridTop() + gridH(), rows * (ch + gap()) - gap() - gridH());
    }

    /** ein Knopf der rollenden Flaeche: wird dort beschnitten gezeichnet */
    private void rolling(AbstractWidget widget) {
        scroll.hold(addWidget(widget));
    }

    private void openSettings(Feature f) {
        if (f.settings().isEmpty() && f.customScreen() != null) {
            if (f.hasToggle() && !f.isOn().getAsBoolean()) return; // ausgeschaltetes Modul: Menue gesperrt
            Screen s = f.customScreen().apply(this);
            if (s != null) this.minecraft.gui.setScreen(s);
        } else {
            this.minecraft.gui.setScreen(new FeatureSettingsScreen(this, f));
        }
    }

    private void drawCards(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // Kopf-Leiste: Titel, Trennstrich, Suche
        int by = barY(), bh = barH(), lx = innerX(), lw = heartX() - 5 - lx;
        DeuRender.roundRect(g, lx, by, lw, bh, 9, Ui.CARD);
        DeuRender.roundOutline(g, lx, by, lw, bh, 9, Ui.EDGE);
        g.fill(searchX() - 6, by + 6, searchX() - 5, by + bh - 6, Ui.LINE);
        Ui.icon(g, Ui.I_SEARCH, searchX() + 6, by + (bh - 9) / 2, 9, Ui.TEXT_DIM);
        // Flaeche der Kategorie-Leiste
        int bw = pillW(), bx = panelX() + (panelW() - bw) / 2;
        DeuRender.roundRect(g, bx, pillY(), bw, pillH(), 9, Ui.FIELD);
        DeuRender.roundOutline(g, bx, pillY(), bw, pillH(), 9, Ui.EDGE);

        List<Feature> list = filtered();
        int cols = cols(), cw = cardW(), ch = cardH(), sh2 = stripH();
        if (list.isEmpty()) Ui.centered(g, "Keine Funktionen gefunden.", panelX() + panelW() / 2, gridTop() + 30, Ui.TEXT_DIM);
        scroll.step();
        int top = gridTop(), bottom = top + gridH();
        g.enableScissor(panelX(), top, panelX() + panelW(), bottom);
        g.pose().pushMatrix();
        g.pose().translate(0f, -scroll.fraction());
        for (int i = 0; i < list.size(); i++) {
            Feature f = list.get(i);
            int x = innerX() + (i % cols) * (cw + gap());
            int y = top + (i / cols) * (ch + gap()) - scroll.offset();
            if (y + ch <= top || y >= bottom) continue;
            boolean hover = scroll.inside(mouseY) && mouseX >= x && mouseX < x + cw && mouseY >= y && mouseY < y + ch;
            boolean on = !f.hasToggle() || f.isOn().getAsBoolean();
            float t = cardHover.computeIfAbsent(f.id(), k -> new Ui.Anim()).to(hover);
            DeuRender.roundRect(g, x, y, cw, ch, 8, DeuRender.lerpArgb(Ui.CARD, Ui.CARD_HOVER, t));
            // Namensbalken unten: an als Verlauf in der Akzentfarbe, aus dunkelgrau
            int strip = ch - sh2;
            int top1 = on ? DeuRender.lerpArgb(0xFF27C766, Ui.ACCENT_HOVER, t * 0.6f) : DeuRender.lerpArgb(0xFF282C36, 0xFF333845, t);
            int bottom1 = on ? DeuRender.lerpArgb(0xFF17984A, 0xFF1FB357, t) : top1;
            // Balken oben gerade, unten rund wie die Karte: unten eine runde Flaeche, darueber der Verlauf. Ohne
            // Beschnitt, denn der rastet auf ganze Punkte und liesse den Balken beim Rollen zittern.
            int round = Math.min(8, sh2 / 2);
            DeuRender.roundRect(g, x, y + ch - 2 * round, cw, 2 * round, round, bottom1);
            g.fillGradient(x, y + strip, x + cw, y + ch - round, top1, bottom1);
            DeuRender.roundOutline(g, x, y, cw, ch, 8, Ui.EDGE);
            int label = !on ? 0xFFD3D7DF : bright(top1) ? 0xFF0A0D0F : 0xFFFFFFFF;
            String name = Ui.ellipsize(f.name(), cw - 8);
            Ui.boldText(g, name, x + (cw - Ui.boldWidth(name)) / 2, y + strip + (sh2 - 8) / 2, label);
            // Icon in der Mitte, beim Ueberfahren leicht angehoben
            int is = Math.max(12, Math.min(34, strip * 2 / 5));
            // Bruchteile statt ganzer Punkte: sonst huepft das Icon in zwei Stufen statt zu gleiten
            g.pose().pushMatrix();
            g.pose().translate(0f, -3f * t);
            Ui.iconCentered(g, f.icon(), x + cw / 2, y + strip / 2 + 1, is, on ? 0xFFFFFFFF : 0xFF858B97);
            g.pose().popMatrix();
            if (hasSettings(f)) {
                boolean over = hover && mouseX >= x + cw - 20 && mouseY < y + 20;
                Ui.icon(g, Ui.I_GEAR, x + cw - 16, y + 7, 9, over ? 0xFFFFFFFF : 0xFFA9AFBB);
            }
            if (f.isFavorite() || hover) {
                Ui.icon(g, f.isFavorite() ? Ui.I_HEART_FILLED : Ui.I_HEART, x + 7, y + 7, 9, f.isFavorite() ? Ui.GOLD : 0xFF7E8592);
            }
            if (hover) tipText = f.description();
        }
        scroll.draw(g, mouseX, mouseY, delta);
        g.pose().popMatrix();
        g.disableScissor();
        rollBar(g, mouseX, mouseY, panelX() + panelW() - pad() / 2 - 2);
    }

    /** helle Themefarbe (Gelb, Weiss ...): dann ist dunkle Schrift darauf besser lesbar */
    private static boolean bright(int color) {
        int c = eu.deusmp.deucore.Theme.gui(color);
        return ((c >> 16) & 0xFF) * 0.299 + ((c >> 8) & 0xFF) * 0.587 + (c & 0xFF) * 0.114 > 165;
    }

    private void rollBar(GuiGraphicsExtractor g, int mouseX, int mouseY, int x) {
        if (scroll.max() <= 0) return;
        int track = tab == Tab.MODS ? gridH() : tileBottom() - gridTop();
        bars.add(g, mouseX, mouseY, x, gridTop(), track, Math.max(16, track * track / (track + scroll.max())),
                scroll.max(), scroll.goal(), scroll::jump);
    }

    /* ================= Tab: Kosmetik ================= */

    private int previewW() { return Math.min(compact() ? 120 : 180, panelW() / 3); }
    private int listW() { return innerW() - previewW() - pad(); }
    private int previewX() { return innerX() + listW() + pad(); }
    /** Untere Grenze der Kachel-Flaeche; im Fluegel-Tab bleibt unten Platz fuer die Groessen-Einstellung */
    private int tileBottom() { return panelY() + panelH() - pad() - (wingsTab ? chipH() + gap() : 0); }
    private int sizeRowY() { return panelY() + panelH() - pad() - chipH(); }
    private int sizeButtonsX() { return innerX() + Ui.width("Flügelgröße") + 10; }

    private static final int HEADER = 15;

    /** Zeile der Kosmetik-Liste: Ueberschrift einer Kollektion (tiles null) oder eine Reihe Kacheln */
    private record Row(Cosmetics.Collection collection, List<Cosmetics.Item> tiles) {
        boolean header() { return tiles == null; }
    }

    /** Zeile mit ihrer Lage ohne Rollen */
    private record Placed(Row row, int y) {}

    private record Layout(List<Placed> rows, int perRow, int tileW, int tileH, int maxScroll) {}

    private List<Cosmetics.Collection> collections() {
        List<Cosmetics.Collection> out = new ArrayList<>();
        if (!wingsTab && CustomCapes.self() != null) { // eigenes Cape aus dem Launcher
            out.add(new Cosmetics.Collection("custom", "Eigene", List.of(new Cosmetics.Item("custom", "Eigenes")), List.of()));
        }
        boolean owner = Cosmetics.isOwner(net.minecraft.client.Minecraft.getInstance().getUser().getProfileId());
        for (Cosmetics.Collection c : Cosmetics.COLLECTIONS) {
            if (owner || !Cosmetics.OWNER_ITEM.equals(c.id())) out.add(c);
        }
        return out;
    }

    private Layout layout() {
        int gap = gap(), min = compact() ? 54 : 74;
        int width = listW() - 5; // rechts Platz fuer die Scroll-Anzeige
        int perRow = Math.max(1, (width + gap) / (min + gap));
        int tileW = (width - (perRow - 1) * gap) / perRow;
        int avail = tileBottom() - gridTop();
        // eine Ueberschrift und zwei Reihen sollen ohne Scrollen passen
        int tileH = Math.max(48, Math.min(compact() ? 84 : 118, (avail - HEADER - 2 * gap) / 2));
        List<Placed> rows = new ArrayList<>();
        int y = gridTop();
        for (Cosmetics.Collection k : collections()) {
            List<Cosmetics.Item> items = wingsTab ? k.wings() : k.capes();
            if (items.isEmpty()) continue;
            rows.add(new Placed(new Row(k, null), y));
            y += HEADER + gap;
            if (DeuConfig.get().collapsedCollections.contains(k.id())) continue;
            for (int i = 0; i < items.size(); i += perRow) {
                rows.add(new Placed(new Row(k, items.subList(i, Math.min(items.size(), i + perRow))), y));
                y += tileH + gap;
            }
        }
        return new Layout(rows, perRow, tileW, tileH, Math.max(0, y - gap - gridTop() - avail));
    }

    private static int noneWidth() { return Ui.width("Nichts anlegen") + 28; }

    private void select(String itemId) {
        DeuConfig cfg = DeuConfig.get();
        if (wingsTab) cfg.wings = itemId;
        else cfg.cape = itemId;
        DeuConfig.save();
        Cosmetics.syncToLauncher();
        DeuNetwork.sendHello();
        rebuildWidgets();
    }

    private void changeWingScale(int deltaPercent) {
        DeuConfig cfg = DeuConfig.get();
        int pct = Math.round(cfg.wingScale * 100f) + deltaPercent;
        cfg.wingScale = Math.max(50, Math.min(150, pct)) / 100f;
        DeuConfig.save();
        Cosmetics.syncToLauncher(); // die Vorschau im Launcher folgt sofort
    }

    private void initCosmetics() {
        DeuConfig cfg = DeuConfig.get();
        int toggleW = compact() ? 74 : 104;
        addRenderableWidget(new ToggleButton(innerX() + listW() - toggleW, panelY() + pad(), toggleW, chipH(), cfg.showCosmetics, false, b -> {
            cfg.showCosmetics = !cfg.showCosmetics;
            DeuConfig.save();
            DeuNetwork.sendHello();
            rebuildWidgets();
        }));
        if (wingsTab) {
            int bw = chipH() + 4, bx = sizeButtonsX();
            addRenderableWidget(new IconButton(bx, sizeRowY(), bw, chipH(), null, Component.literal("-"), b -> changeWingScale(-10)));
            addRenderableWidget(new IconButton(bx + bw + 44, sizeRowY(), bw, chipH(), null, Component.literal("+"), b -> changeWingScale(10)));
            // Owner-Aura (Partikel und schwebende Sachen) extra an und aus, rechts in derselben Zeile
            if (Cosmetics.isOwner(net.minecraft.client.Minecraft.getInstance().getUser().getProfileId())) {
                String label = cfg.auraParticles ? "Aura: An" : "Aura: Aus";
                int pw = Ui.width(Tr.t(label)) + 16;
                addRenderableWidget(new IconButton(innerX() + listW() - pw, sizeRowY(), pw, chipH(), null, Component.literal(label), b -> {
                    cfg.auraParticles = !cfg.auraParticles;
                    DeuConfig.save();
                    Cosmetics.shareChoice("auraChoice", cfg.auraParticles);
                    rebuildWidgets();
                }).selected(cfg.auraParticles));
            }
        }
        // Elytra: Cape-Textur oder Fluegel (unten in der Spielerkarte)
        int ex = previewX() + 5, ey = panelY() + panelH() - pad() - chipH() - 5, ew = previewW() - 10;
        addRenderableWidget(new IconButton(ex, ey, ew, chipH(), cfg.elytraWings ? Ui.I_WINGS : Ui.I_CAPE,
                Component.literal(cfg.elytraWings ? "Elytra: Flügel" : "Elytra: Cape"), b -> {
            cfg.elytraWings = !cfg.elytraWings;
            DeuConfig.save();
            Cosmetics.shareChoice("elytraChoice", cfg.elytraWings); // gilt fuer alle Modpacks
            rebuildWidgets();
        }));
        tabTips.add(new Tip(ex, ey, ew, chipH(), "Mit angelegter Elytra: Elytra in Cape-Textur oder deine Flügel mit Fluganimationen."));
        String selected = wingsTab ? cfg.wings : cfg.cape;
        addRenderableWidget(new IconButton(innerX(), panelY() + pad(), noneWidth(), chipH(), Ui.I_CLOSE, Component.literal("Nichts anlegen"),
                b -> select("")).selected(selected.isEmpty()));
        // unsichtbare Knoepfe ueber Ueberschriften und Kacheln (gezeichnet wird in drawCosmetics)
        Layout layout = layout();
        for (Placed p : layout.rows()) {
            Row row = p.row();
            if (row.header()) {
                String id = row.collection().id();
                rolling(new IconButton(innerX(), p.y(), listW() - 5, HEADER, null, Component.empty(), Style.GHOST, 0, b -> {
                    if (!cfg.collapsedCollections.remove(id)) cfg.collapsedCollections.add(id);
                    DeuConfig.save();
                    rebuildWidgets();
                }));
                continue;
            }
            for (int i = 0; i < row.tiles().size(); i++) {
                Cosmetics.Item it = row.tiles().get(i);
                int x = innerX() + i * (layout.tileW() + gap());
                rolling(new IconButton(x, p.y(), layout.tileW(), layout.tileH(), null, Component.empty(), Style.GHOST, 0, b -> select(it.id())));
            }
        }
        scroll.area(gridTop(), tileBottom(), layout.maxScroll());
    }

    private void drawCosmetics(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        DeuConfig cfg = DeuConfig.get();
        String selected = wingsTab ? cfg.wings : cfg.cape;
        Layout layout = layout();
        int tw = layout.tileW(), th = layout.tileH();
        scroll.step();
        g.enableScissor(panelX(), gridTop(), innerX() + listW(), tileBottom());
        g.pose().pushMatrix();
        g.pose().translate(0f, -scroll.fraction());
        for (Placed p : layout.rows()) {
            Row row = p.row();
            int y = p.y() - scroll.offset();
            if (y + (row.header() ? HEADER : th) <= gridTop() || y >= tileBottom()) continue;
            if (row.header()) {
                // Ueberschrift: Pfeil, Name, Anzahl
                boolean closed = cfg.collapsedCollections.contains(row.collection().id());
                boolean hover = scroll.inside(mouseY) && mouseX >= innerX() && mouseX < innerX() + listW() - 5 && mouseY >= y && mouseY < y + HEADER;
                DeuRender.roundRect(g, innerX(), y, listW() - 5, HEADER, 6, hover ? Ui.CARD_HOVER : Ui.CARD);
                g.pose().pushMatrix();
                g.pose().translate(innerX() + 9, y + HEADER / 2f);
                if (!closed) g.pose().rotate((float) (Math.PI / 2));
                Ui.icon(g, Ui.I_CHEV_R, -4, -4, 8, Ui.TEXT_DIM);
                g.pose().popMatrix();
                Ui.boldText(g, row.collection().name(), innerX() + 18, y + (HEADER - 8) / 2, Ui.TEXT);
                String count = String.valueOf((wingsTab ? row.collection().wings() : row.collection().capes()).size());
                Ui.text(g, count, innerX() + listW() - 11 - Ui.width(count), y + (HEADER - 8) / 2, Ui.TEXT_DIM);
                continue;
            }
            for (int i = 0; i < row.tiles().size(); i++) {
                Cosmetics.Item it = row.tiles().get(i);
                int x = innerX() + i * (tw + gap());
                boolean sel = it.id().equals(selected);
                boolean hover = scroll.inside(mouseY) && mouseX >= x && mouseX < x + tw && mouseY >= y && mouseY < y + th;
                DeuRender.roundRect(g, x, y, tw, th, 8, hover ? Ui.CARD_HOVER : Ui.CARD);
                DeuRender.roundOutline(g, x, y, tw, th, 8, sel ? 0xB0FFFFFF : Ui.EDGE);
                int art = th - 16;
                if (wingsTab) {
                    int s = Math.min((tw - 6) / 2, art - 4);
                    Ui.wingPair(g, Cosmetics.wingsUi(it.id()), x + tw / 2, y + 3 + (art - s) / 2, s);
                } else {
                    int ch = Math.min(art - 6, (tw - 10) * 16 / 10), cw = ch * 10 / 16;
                    Ui.capeFront(g, it.id(), x + (tw - cw) / 2, y + 3 + (art - ch) / 2, cw, ch);
                }
                Ui.centered(g, Ui.ellipsize(it.name(), tw - 6), x + tw / 2, y + th - 12, sel ? Ui.GOLD : Ui.TEXT);
            }
        }
        scroll.draw(g, mouseX, mouseY, delta);
        g.pose().popMatrix();
        g.disableScissor();
        rollBar(g, mouseX, mouseY, innerX() + listW() - 2);
        if (wingsTab) {
            int ty = sizeRowY() + (chipH() - 8) / 2, bw = chipH() + 4, bx = sizeButtonsX();
            Ui.text(g, "Flügelgröße", innerX(), ty, Ui.TEXT_DIM);
            Ui.centered(g, Math.round(cfg.wingScale * 100f) + " %", bx + bw + 22, ty, Ui.TEXT);
        }

        // Dein Spieler
        int px = previewX(), py = panelY() + pad(), pw = previewW(), ph = panelH() - 2 * pad();
        DeuRender.roundRect(g, px, py, pw, ph, 8, Ui.CARD);
        DeuRender.roundOutline(g, px, py, pw, ph, 8, Ui.EDGE);
        Ui.boldText(g, "DEIN SPIELER", px + (pw - Ui.boldWidth("DEIN SPIELER")) / 2, py + 7, Ui.TEXT_DIM);
        int lift = Math.round(slide);
        PlayerPreview.draw(g, px + 2, py + 19 + lift, px + pw - 2, py + ph - chipH() - 19 + lift, previewYaw);
        Ui.centered(g, "Ziehen zum Drehen", px + pw / 2, py + ph - chipH() - 16, Ui.TEXT_DIM);
    }

    /** Flaeche zum Drehen: die Spielerkarte ohne den Elytra-Knopf unten */
    private boolean overPreview(double x, double y) {
        return tab == Tab.COSMETICS && x >= previewX() && x < previewX() + previewW()
                && y >= panelY() + pad() && y < panelY() + panelH() - pad() - chipH() - 6;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && bars.press(e.x(), e.y())) return true;
        if (overPreview(e.x(), e.y())) {
            turning = true;
            return true;
        }
        return scroll.clicked(e.y(), () -> super.mouseClicked(e, doubleClick));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (bars.drag(e.y())) return true;
        if (!turning) return super.mouseDragged(e, dx, dy);
        previewYaw = (previewYaw + (float) dx * 2f) % 360f;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        bars.release();
        turning = false;
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && (tab == Tab.MODS || mouseX < previewX())) {
            // eine Raste: gut eine halbe Reihe, feine Touchpad-Schritte entsprechend weniger
            scroll.by(-scrollY * (tab == Tab.MODS ? cardH() + gap() : layout().tileH() + gap()) * 0.6);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /* ================= Zeichnen ================= */

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractBackground(g, mouseX, mouseY, delta); // Panorama/Deu-Hintergrund bzw. Spielwelt
    }

    /** Glasfenster mit abgesetzter Seitenleiste */
    private void drawWindow(GuiGraphicsExtractor g) {
        int x = winX(), y = winY(), w = winW(), h = winH();
        Ui.glass(g, x, y, w, h, 12);
        g.fill(x + railW() - 1, y + 1, x + railW(), y + h - 1, Ui.EDGE);
    }

    /** Logo oben links: eigener Schritt, weil es mit den Knoepfen der Seitenleiste laufen muss */
    private void drawLogo(GuiGraphicsExtractor g) {
        int es = stacked() ? 30 : 20;
        DeuRender.drawEmblem(g, winX() + (railW() - es) / 2, winY() + (stacked() ? 11 : 6), es, 255);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        tipText = null;
        bars.clear();
        // beim Oeffnen gleitet das Fenster weich von unten herein, beim Reiterwechsel der Inhalt
        float open = opening.step(), turn = page.step();
        shown = Math.min(open, turn);
        float windowSlide = Ui.snap((1f - open) * 18f);
        slide = windowSlide + Ui.snap((1f - turn) * 12f);
        g.pose().pushMatrix();
        g.pose().translate(0f, windowSlide);
        drawWindow(g);
        g.pose().translate(0f, slide - windowSlide);
        drawLogo(g);
        if (tab == Tab.MODS) drawCards(g, mouseX, mouseY, delta);
        else drawCosmetics(g, mouseX, mouseY, delta);
        Ui.boldText(g, title(), innerX() + 10, barY() + (barH() - 8) / 2, Ui.TEXT);
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.pose().popMatrix();
        // Inhalt einblenden: beim Oeffnen das ganze Fenster, beim Reiterwechsel nur die rechte Seite
        if (shown < 1f) {
            g.nextStratum();
            if (open < 1f) Ui.fadeCover(g, winX(), winY() + Math.round(windowSlide), winW(), winH(), 12, open);
            else Ui.fadeCover(g, panelX() + 1, panelY(), panelW() - 2, panelH() - 2, 10, turn);
        }
        for (Tip t : tabTips) {
            if (mouseX >= t.x() && mouseX < t.x() + t.w() && mouseY >= t.y() && mouseY < t.y() + t.h()) tipText = t.text();
        }
        if (tipText != null) Ui.tooltip(g, mouseX, mouseY, tipText, 220, this.width, this.height);
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}

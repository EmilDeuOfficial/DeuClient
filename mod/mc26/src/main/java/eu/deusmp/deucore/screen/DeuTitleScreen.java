package eu.deusmp.deucore.screen;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuCore;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.cosmetics.Cosmetics;
import eu.deusmp.deucore.screen.Ui.IconButton;
import eu.deusmp.deucore.screen.Ui.IconButton.Style;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Deu-Hauptmenü im cleanen Client-Look:
 *  - Mitte: Logo "DEUCLIENT", Haupt-Buttons mit Icons, "Spiel beenden"
 *  - oben rechts: Profil (Kopf + Name) und quadratische Schnellzugriffe
 *  - links: Server-Leiste mit den Servern aus der Multiplayer-Liste (Klick = verbinden)
 *  - unten rechts: Kosmetik-Karte
 */
public class DeuTitleScreen extends Screen {
    private static final int BW = 178;
    private static Supplier<PlayerSkin> skinLookup;
    private String dockTip;
    private final long openedAt = System.currentTimeMillis();
    private final Ui.Anim promoHover = new Ui.Anim();
    /** Lage der Kosmetik-Karte (nach dem Aufbau) */
    private int cardY, cardH;
    private int bh = 22, gap = 6;
    private final List<DockEntry> dock = new ArrayList<>();
    /** Pingt die Server der Leiste: der gruene Punkt erscheint nur, wenn der Server antwortet */
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private List<ServerData> pinged;

    /** Buttons anderer Mods: beschriftete und reine Symbol-Buttons */
    private final List<AbstractWidget> wide = new ArrayList<>(), small = new ArrayList<>();

    private record DockEntry(ServerData data, DeuRender.PixelImage icon) {}

    public DeuTitleScreen() {
        super(Component.literal("DeuClient"));
    }

    /** Hoehe von Logo (Emblem und Schriftzug darunter) */
    private int logoH() { return this.height < 300 ? 44 : 64; }

    /** Oberkante des Logos: Logo, Knoepfe und Karte stehen zusammen in der Mitte */
    private int logoY() {
        int block = logoH() + 10 + (3 + modRows()) * (bh + gap) + cardHeight();
        return Math.max(34, (this.height - block) / 2 - 14);
    }

    private int cardHeight() { return this.height < 300 ? 26 : 36; }

    @Override
    protected void init() {
        bh = this.height < 300 ? 20 : 28;
        gap = this.height < 300 ? 4 : 6;
        int cx = this.width / 2;
        int x = cx - BW / 2;
        collectModButtons();
        // mit Buttons anderer Mods ruecken alle zusammen, wenn das Fenster sonst zu niedrig ist
        if (!wide.isEmpty() && !fits(12)) {
            bh = 18;
            gap = 3;
            if (!fits(4)) {
                bh = 16;
                gap = 2;
            }
        }
        int y = logoY() + logoH() + 10;

        addRenderableWidget(new IconButton(x, y, BW, bh, Ui.I_PERSON, Component.translatable("menu.singleplayer"),
                b -> this.minecraft.gui.setScreen(new SelectWorldScreen(this))).bold());
        y += bh + gap;
        addRenderableWidget(new IconButton(x, y, BW, bh, Ui.I_PEOPLE, Component.translatable("menu.multiplayer"),
                b -> this.minecraft.gui.setScreen(new JoinMultiplayerScreen(this))).bold());
        y += bh + gap;
        int pair = (BW - gap) / 2;
        addRenderableWidget(new IconButton(x, y, pair, bh, Ui.I_GRID, Component.literal("Mod-Menü"),
                b -> this.minecraft.gui.setScreen(new DeuModMenuScreen(this))).bold());
        addRenderableWidget(new IconButton(x + BW - pair, y, pair, bh, Ui.I_GEAR, Component.literal("Optionen"),
                b -> this.minecraft.gui.setScreen(eu.deusmp.deucore.compat.Platform.optionsScreen(this, this.minecraft.options))).bold());
        y += bh + gap;
        // Buttons anderer Mods: beschriftete unter den eigenen, zu zweit nebeneinander
        for (int i = 0; i < wide.size(); i++) {
            AbstractWidget w = wide.get(i);
            boolean alone = i == wide.size() - 1 && i % 2 == 0;
            int half = (BW - gap) / 2;
            w.setX(i % 2 == 0 ? x : x + BW - half);
            w.setY(y);
            w.setWidth(alone ? BW : half);
            addRenderableWidget(w);
            if (i % 2 == 1 || alone) y += bh + gap;
        }
        // Kosmetik-Karte unter den Knoepfen (gezeichnet in extractRenderState)
        cardY = y;
        cardH = cardHeight();
        addRenderableWidget(new IconButton(x, cardY, BW, cardH, null, Component.empty(), Style.GHOST, 0,
                b -> this.minecraft.gui.setScreen(new DeuModMenuScreen(this, DeuModMenuScreen.Tab.COSMETICS))).invisible());

        // "Spiel beenden" ganz unten, ueber der Versionszeile
        addRenderableWidget(new IconButton(cx - 60, this.height - 44, 120, this.height < 300 ? 20 : 26, Ui.I_POWER,
                Component.literal("SPIEL BEENDEN"), b -> this.minecraft.stop()).bold());

        // oben links: Themefarbe und Kosmetik
        int s = 24;
        addRenderableWidget(new IconButton(8, 8, s, s, Ui.I_PAINT_BRUSH, Component.empty(), b -> eu.deusmp.deucore.Features.all(p -> p).stream()
                .filter(f -> f.id().equals("theme")).findFirst().ifPresent(f -> this.minecraft.gui.setScreen(new FeatureSettingsScreen(this, f)))));
        addRenderableWidget(new IconButton(8 + s + 5, 8, s, s, Ui.I_WINGS, Component.empty(),
                b -> this.minecraft.gui.setScreen(new DeuModMenuScreen(this, DeuModMenuScreen.Tab.COSMETICS))));

        // oben rechts: Mod-Menue, Optionen, Sprache
        int qx = this.width - 8 - s;
        addRenderableWidget(new IconButton(qx, 8, s, s, Ui.I_LANGUAGE, Component.empty(), b -> this.minecraft.gui.setScreen(new LanguageSelectScreen(this, this.minecraft.options, this.minecraft.getLanguageManager()))));
        qx -= s + 5;
        addRenderableWidget(new IconButton(qx, 8, s, s, Ui.I_GEAR, Component.empty(), b -> this.minecraft.gui.setScreen(eu.deusmp.deucore.compat.Platform.optionsScreen(this, this.minecraft.options))));
        qx -= s + 5;
        addRenderableWidget(new IconButton(qx, 8, s, s, Ui.I_GRID, Component.empty(), b -> this.minecraft.gui.setScreen(new DeuModMenuScreen(this))));

        // reine Symbol-Buttons anderer Mods: links neben die Schnellzugriffe
        for (AbstractWidget w : small) {
            qx -= s + 5;
            // so gross wie die eigenen Schnellzugriffe (das Symbol bleibt in der Mitte)
            w.setWidth(s);
            w.setHeight(s);
            w.setX(qx);
            w.setY(8);
            addRenderableWidget(w);
        }

        // Server-Leiste links
        loadDock();
        int dy = dockTop();
        for (DockEntry e : dock) {
            addRenderableWidget(new IconButton(6, dy, 28, 28, null, Component.empty(), Style.GHOST, 0, b -> join(e.data())));
            dy += 32;
        }
    }

    /* ---------------- Buttons anderer Mods ---------------- */

    private static final Set<String> VANILLA_KEYS = Set.of("menu.singleplayer", "menu.multiplayer", "menu.online",
            "menu.options", "menu.quit", "menu.playdemo", "menu.resetdemo", "options.language", "options.accessibility",
            "accessibility.onboarding.accessibility.button");

    /** passen Logo, Buttons und "Spiel beenden" mit diesem Abstand davor noch ueber die Versionszeile? */
    private boolean fits(int spacing) {
        return 34 + logoH() + 10 + (3 + modRows()) * (bh + gap) + cardHeight() + spacing <= this.height - 46;
    }

    private int modRows() {
        return (wide.size() + 1) / 2;
    }

    /**
     * Mods haengen ihre Buttons an Minecrafts Hauptmenue, das es hier nicht zu sehen gibt. Deshalb wird im Hintergrund
     * eines aufgebaut (dabei laufen die Mods wie gewohnt) und alles uebernommen, was nicht von Minecraft selbst ist.
     * Die Buttons bleiben dieselben, mit ihrer Funktion; gezeichnet werden sie wie alle Buttons im DeuClient-Stil.
     */
    private void collectModButtons() {
        wide.clear();
        small.clear();
        try {
            TitleScreen hidden = new TitleScreen();
            hidden.init(this.width, this.height);
            for (GuiEventListener child : hidden.children()) {
                if (!(child instanceof AbstractButton button) || vanilla(button)) continue;
                if (button.getWidth() <= button.getHeight() + 4) small.add(button);
                else wide.add(button);
            }
        } catch (RuntimeException | LinkageError e) {
            DeuCore.LOGGER.warn("Buttons anderer Mods im Hauptmenue nicht lesbar", e);
        }
    }

    private static boolean vanilla(AbstractButton button) {
        String type = button.getClass().getName();
        if (button instanceof PlainTextButton || type.endsWith(".FriendsButton") || type.endsWith(".DraftIconButton")) return true;
        return button.getMessage().getContents() instanceof TranslatableContents text && VANILLA_KEYS.contains(text.getKey());
    }

    /* ---------------- Server-Leiste ---------------- */

    private void loadDock() {
        dock.clear();
        try {
            if (pinged == null) {
                ServerList list = new ServerList(this.minecraft);
                list.load();
                pinged = new ArrayList<>();
                for (int i = 0; i < Math.min(list.size(), 6); i++) {
                    ServerData sd = list.get(i);
                    pinged.add(sd);
                    try {
                        sd.setState(ServerData.State.PINGING);
                        pinger.pingServer(sd, () -> { }, () -> { },
                                EventLoopGroupHolder.remote(this.minecraft.options.useNativeTransport()));
                    } catch (Exception ex) {
                        sd.setState(ServerData.State.UNREACHABLE);
                    }
                }
            }
            int max = Math.min(pinged.size(), Math.max(1, (this.height - 80) / 32));
            for (int i = 0; i < Math.min(max, 6); i++) {
                ServerData sd = pinged.get(i);
                DeuRender.PixelImage icon = null;
                byte[] bytes = sd.getIconBytes();
                if (bytes != null) {
                    try {
                        icon = new DeuRender.PixelImage("dock" + i, NativeImage.read(bytes));
                    } catch (Exception ex) {
                        icon = null;
                    }
                }
                dock.add(new DockEntry(sd, icon));
            }
        } catch (Exception e) {
            DeuCore.LOGGER.debug("Serverliste nicht lesbar", e);
        }
    }

    @Override
    public void tick() {
        super.tick();
        pinger.tick();
    }

    @Override
    public void removed() {
        pinger.removeAll();
        super.removed();
    }

    private int dockTop() {
        return this.height / 2 - dock.size() * 32 / 2;
    }

    private void join(ServerData data) {
        ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(data.ip), data, false, null);
    }

    private PlayerSkin skin() {
        return Ui.selfSkin();
    }

    /* ---------------- Zeichnen ---------------- */

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        float age = (System.currentTimeMillis() - openedAt) / 1000f;
        int alpha = (int) (255 * Mth.clamp(age * 1.6f, 0f, 1f));
        int cx = this.width / 2;

        // Server-Leiste
        dockTip = null;
        int dy = dockTop();
        if (!dock.isEmpty()) Ui.glass(g, 2, dy - 4, 36, dock.size() * 32 + 4, 9);
        for (DockEntry e : dock) {
            if (e.icon() != null) DeuRender.drawRounded(g, e.icon(), 8, dy + 2, 24, 0.2);
            else DeuRender.drawEmblem(g, 8, dy + 2, 24, 255);
            DeuRender.roundRect(g, 28, dy, 6, 6, 3, e.data().state() == ServerData.State.SUCCESSFUL ? 0xFF3DDC84 : 0xFF6B7280);
            if (mouseX >= 6 && mouseX < 34 && mouseY >= dy && mouseY < dy + 28) {
                dockTip = e.data().name + "\n" + e.data().ip;
            }
            dy += 32;
        }

        // Profil oben rechts
        String name = this.minecraft.getUser().getName();
        int chipW = Ui.boldWidth(name) + 34;
        int chipX = this.width - 8 - (3 + small.size()) * 29 - chipW;
        DeuRender.roundRect(g, chipX, 8, chipW, 24, 7, Ui.FIELD);
        DeuRender.roundOutline(g, chipX, 8, chipW, 24, 7, Ui.EDGE);
        PlayerFaceExtractor.extractRenderState(g, skin(), chipX + 5, 12, 16);
        Ui.boldText(g, name, chipX + 26, 16, Ui.TEXT);

        // Logo: Emblem, darunter der Schriftzug in Weiss
        int ly = logoY(), es = logoH() * 5 / 8;
        DeuRender.drawEmblem(g, cx - es / 2, ly, es, alpha);
        float ts = this.height < 300 ? 1.3f : 1.8f;
        int tw = Math.round(Ui.boldWidth("DEUCLIENT") * ts);
        Ui.title(g, "DEUCLIENT", cx - tw / 2, ly + es + 6, ts, (alpha << 24) | 0xFFFFFF);

        // Kosmetik-Karte: Kopf des Spielers, Name, Pfeil
        int kx = cx - BW / 2;
        boolean hover = mouseX >= kx && mouseX < kx + BW && mouseY >= cardY && mouseY < cardY + cardH;
        float t = promoHover.to(hover);
        DeuRender.roundRect(g, kx, cardY, BW, cardH, 8, DeuRender.lerpArgb(Ui.FIELD, Ui.FIELD_HOVER, t));
        DeuRender.roundOutline(g, kx, cardY, BW, cardH, 8, DeuRender.lerpArgb(Ui.EDGE, 0x50FFFFFF, t));
        int face = cardH - 12;
        PlayerFaceExtractor.extractRenderState(g, skin(), kx + 8, cardY + 6, face);
        int textY = cardY + (cardH - (cardH < 30 ? 8 : 18)) / 2;
        Ui.boldText(g, "Kosmetik", kx + face + 17, textY, Ui.TEXT);
        if (cardH >= 30) Ui.text(g, "Capes & Flügel", kx + face + 17, textY + 11, Ui.TEXT_DIM);
        g.pose().pushMatrix();
        g.pose().translate(3f * t, 0f);
        Ui.icon(g, Ui.I_CHEV_R, kx + BW - 17, cardY + (cardH - 9) / 2, 9, Ui.TEXT_DIM);
        g.pose().popMatrix();

        super.extractRenderState(g, mouseX, mouseY, delta);
        if (dockTip != null) Ui.tooltip(g, mouseX, mouseY, dockTip, 220, this.width, this.height);

        String version = "DeuClient " + SharedConstants.getCurrentVersion().name();
        Ui.centered(g, version, cx, this.height - 14, 0x80B9BEC8);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}

package eu.deusmp.deucore;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Einstellungen von DeuCore (config/deucore.json) - im Mod-Menü (Rechts-Shift) änderbar. */
public class DeuConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("deucore.json");
    /** Alter Dateiname vor der Umbenennung - nur noch Migrationsquelle, wird nie geschrieben */
    private static final String LEGACY_FILE = "divinecore.json";
    private static DeuConfig instance;

    // ---- Deu-Optik
    public boolean customTitleScreen = true;
    public boolean customLoadingScreen = true;
    public boolean customButtons = true;
    public boolean customBackground = true;
    public boolean particles = true;
    public boolean customPauseMenu = true;
    public boolean customWindowTitle = true;

    // ---- Client-Funktionen
    /** Deu-Zeile mit Spielername oben im F3-Bildschirm */
    public boolean f3Name = true;
    /** Eigenes Namensschild über dem Kopf in der Ansicht von hinten/vorne (F5) */
    public boolean ownNametag = true;
    /** Hintergrund der Menüs: true = verschwommenes Welt-Panorama (clean), false = Deu-Animation */
    public boolean panoramaBackground = true;
    /** Deu-Logo neben den Namen von Deu-Spielern (Namensschild + Tab-Liste) */
    public boolean logoNames = true;
    /** Zoom (gedrückt halten) */
    public boolean zoom = true;
    public int zoomKey = InputConstants.KEY_C;
    /** Zoom-Stufe: 0 = 2×, 1 = 4×, 2 = 6×, 3 = 10× */
    public int zoomLevel = 1;
    public boolean zoomSmooth = true;
    /** Eigenes Fadenkreuz */
    public boolean customCrosshair = true;
    public int crosshairStyle = 0;
    public int crosshairColor = 3;
    /** Eigene Form: 11x11 Zeichen aus 0/1 (Zeile fuer Zeile); leer = nichts gezeichnet */
    public String crosshairPixels = "";
    /** Eigene Farbe (RGB), wird bei crosshairColor = 6 benutzt */
    public int crosshairCustomColor = 0x2EFF7A;

    /** Fullbright: alles ist hell */
    public boolean fullbright = false;
    /** Taste, die Fullbright im Spiel umschaltet (0 = keine) */
    public int fullbrightKey = InputConstants.KEY_G;
    /** NoFog: Sichtweiten- und Wetternebel entfernen */
    public boolean noFog = false;
    /** NoFog auch unter Wasser */
    public boolean noFogWater = false;
    /** NoFog auch in Lava */
    public boolean noFogLava = false;
    /** Low Fire: Feuer vor den Augen tiefer; Stufe siehe LowView.NAMES */
    public boolean lowFire = false;
    public int lowFireLevel = 1;
    /** Low Shield: Schild in der Hand tiefer */
    public boolean lowShield = false;
    public int lowShieldLevel = 1;
    /** Ping in der Tab-Liste als Zahl statt als Balken */
    public boolean tabPing = true;

    /** Item Physics: Gegenstaende am Boden liegen realistisch (Mod-Menue, Rechts-Shift) */
    public boolean itemPhysics = true;
    /** Drehung in der Luft: 0 = Aus, 1 = Langsam, 2 = Normal, 3 = Schnell */
    public int itemPhysicsSpeed = 2;
    /** Flache Items (Schwerter, Kohle, ...) legen sich auf den Boden */
    public boolean itemPhysicsFlat = true;

    /** Mouse Tweaks: Ziehen und Mausrad im Inventar */
    public boolean mouseTweaks = true;
    public boolean mtRight = true;
    public boolean mtLeft = true;
    public boolean mtShift = true;
    public boolean mtWheel = true;
    /** Beim Holen mit dem Mausrad: 0 = von vorne suchen, 1 = von hinten */
    public int mtOrder = 1;
    /** Mausrad-Richtung: 0 = normal, 1 = umgekehrt, 2 = nach Lage des anderen Inventars */
    public int mtDirection = 0;
    /** 0 = Schritte wie das Mausrad, 1 = immer ein Gegenstand */
    public int mtScaling = 0;

    /** Inventar und Behaelter im dunklen Design des Clients */
    public boolean darkMode = true;
    /** Stil der dunklen Schnellleiste: 0 Kacheln, 1 Leiste, 2 Schlicht, 3 Mod-Menue */
    public int hotbarStyle = 0;
    /** Inventory Tweaks: Hand nachfuellen und sortieren */
    public boolean invTweaks = true;
    public boolean invRefill = true;
    public boolean invStacks = true;
    public boolean invFood = true;
    public boolean invTools = true;
    /** Ist das gleiche Essen aus: anderes nehmen */
    public boolean invAnyFood = false;
    /** mit der mittleren Maustaste sortieren */
    public boolean invSort = true;
    /** Sortier-Knoepfe an Inventar und Behaeltern */
    public boolean invButtons = true;
    /** Sortieren nach: siehe InventoryTweaks.SORT_BY */
    public int invSortBy = 0;
    public boolean invSortReverse = false;
    /** Anordnung bei der mittleren Taste: siehe InventoryTweaks.LAYOUTS */
    public int invSortLayout = 0;

    /** Light Overlay: zeigt, wo Monster spawnen koennen */
    public boolean lightOverlay = false;
    public int lightKey = InputConstants.KEY_F7;
    /** Reichweite, siehe LightOverlay.RADIUS_NAMES */
    public int lightRadius = 1;
    /** auch sichere Flaechen (gruen) zeigen */
    public boolean lightSafe = true;

    // ---- Cosmetics (für andere Deu-Spieler sichtbar, siehe OnlineCosmetics und DeuNetwork)
    /** Logo, Fluegel und Capes ueber den Online-Dienst teilen und sehen */
    public boolean onlineCosmetics = true;
    public String cape = "";
    public String wings = "";
    /** Beim Tragen einer Elytra: true = die gewaehlten Fluegel statt der Elytra, false = Elytra mit Cape-Textur */
    public boolean elytraWings = false;
    /** Im Kosmetik-Menue eingeklappte Kollektionen (Ids) */
    public java.util.List<String> collapsedCollections = new java.util.ArrayList<>();
    public boolean showCosmetics = true;
    /** Scout (Modul) an/aus */
    public boolean scoutEnabled = true;
    /** Discord (Modul) an/aus */
    public boolean discordEnabled = true;
    /** Gruene Akzentfarbe der Module wurde einmalig gesetzt */
    public boolean moduleThemeApplied = false;
    public boolean wingsAnimated = true;
    /** Fluegelgroesse (1.0 = Modellgroesse), einstellbar im Kosmetik-Menue */
    public float wingScale = 1.0f;
    /** Themefarbe: 0 = wie Launcher, sonst Vorgabe aus Theme.NAMES; Farbton fuer "Eigene" */
    public int themeMode = 0;
    public int themeHue = 142;

    // ---- Mod-Menü
    public List<String> favorites = new ArrayList<>();

    public static DeuConfig get() {
        if (instance == null) load();
        return instance;
    }

    /** Uebernimmt eine alte divinecore.json einmalig als deucore.json (kopieren, nie ueberschreiben). */
    private static void migrateLegacyFile() {
        try {
            Path legacy = FILE.resolveSibling(LEGACY_FILE);
            if (!Files.exists(FILE) && Files.exists(legacy)) {
                Files.copy(legacy, FILE);
                DeuCore.LOGGER.info("Config {} nach {} uebernommen", LEGACY_FILE, FILE.getFileName());
            }
        } catch (Exception e) {
            DeuCore.LOGGER.warn("{} konnte nicht uebernommen werden", LEGACY_FILE, e);
        }
    }

    public static void load() {
        migrateLegacyFile();
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
                    instance = GSON.fromJson(r, DeuConfig.class);
                }
            }
        } catch (Exception e) {
            DeuCore.LOGGER.warn("deucore.json konnte nicht gelesen werden", e);
        }
        if (instance == null) instance = new DeuConfig();
        if (instance.favorites == null) instance.favorites = new ArrayList<>();
        if (instance.cape == null) instance.cape = "";
        if (instance.wings == null) instance.wings = "";
        if (instance.hotbarStyle < 0 || instance.hotbarStyle > 3) instance.hotbarStyle = 0;
        if (!(instance.wingScale >= 0.3f && instance.wingScale <= 2.0f)) instance.wingScale = 1.0f;
        // entfernte Designs (alte Namen aus bestehenden Configs: "divine", "divinesmp") auf "nichts" zuruecksetzen
        if (instance.cape.equals("divine") || instance.cape.equals("divinesmp")) instance.cape = "";
        if (instance.wings.equals("divine")) instance.wings = "";
        // diese Funktionen sind fest eingebaut (keine Schalter mehr im Mod-Menue)
        instance.customTitleScreen = true;
        instance.customLoadingScreen = true;
        instance.customButtons = true;
        instance.customBackground = true;
        instance.customPauseMenu = true;
        instance.customWindowTitle = true;
        save();
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            DeuCore.LOGGER.warn("deucore.json konnte nicht gespeichert werden", e);
        }
    }
}

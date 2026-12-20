package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.GlassMods.GlassMod;
import eu.deusmp.deucore.net.DeuNetwork;
import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Alle Funktionen des DeuClients, wie sie im Mod-Menü als Karten erscheinen.
 * Jede Funktion hat optional einen An/Aus-Schalter, Einstellungen und ein eigenes Menü.
 */
public final class Features {
    private Features() {}

    public enum Category {
        ALL("Alle"), FAVORITES("Favoriten"), DEU("Optik"), CLIENT("Client"), COSMETICS("Kosmetik"), GLASS("Module");
        public final String label;
        Category(String label) { this.label = label; }
    }

    public enum Kind { TOGGLE, CYCLE, STEP }

    /** Eine einzelne Einstellung (Zeile im Einstellungs-Bildschirm) */
    public record Setting(String label, Kind kind, String[] names, int min, int max, int step, String suffix, IntSupplier get, IntConsumer set,
                          BooleanSupplier visible, String group) {
        public Setting(String label, Kind kind, String[] names, int min, int max, int step, String suffix, IntSupplier get, IntConsumer set) {
            this(label, kind, names, min, max, step, suffix, get, set, null, null);
        }

        public Setting(String label, Kind kind, String[] names, int min, int max, int step, String suffix, IntSupplier get, IntConsumer set,
                       BooleanSupplier visible) {
            this(label, kind, names, min, max, step, suffix, get, set, visible, null);
        }

        /** Dieselbe Einstellung in einer Unterkategorie */
        public Setting in(String group) {
            return new Setting(label, kind, names, min, max, step, suffix, get, set, visible, group);
        }

        /** false: Einstellung wird ausgeblendet, weil sie gerade nichts bewirkt */
        public boolean shown() { return visible == null || visible.getAsBoolean(); }

        public String display() {
            int v = get.getAsInt();
            if (v < 0) return "-";
            return switch (kind) {
                case TOGGLE -> v != 0 ? "§aAn" : "§cAus";
                case CYCLE -> names[Math.floorMod(v, names.length)];
                case STEP -> v + suffix;
            };
        }

        /** Klick: Schalter umlegen bzw. zum nächsten Wert (dir = +1/-1) */
        public void cycle(int dir) {
            int v = get.getAsInt();
            int next = switch (kind) {
                case TOGGLE -> v != 0 ? 0 : 1;
                case CYCLE -> Math.floorMod(v + dir, names.length);
                case STEP -> Math.max(min, Math.min(max, v + dir * step));
            };
            set.accept(next);
        }
    }

    public record Feature(String id, String name, String description, Category category, String icon, boolean isNew,
                          BooleanSupplier isOn, Consumer<Boolean> setOn, List<Setting> settings, Function<Screen, Screen> customScreen) {
        public boolean hasToggle() { return isOn != null && setOn != null; }
        public boolean isFavorite() { return DeuConfig.get().favorites.contains(id); }
        public void toggleFavorite() {
            List<String> fav = DeuConfig.get().favorites;
            if (!fav.remove(id)) fav.add(id);
            DeuConfig.save();
        }
    }

    /* ---------------- Helfer für Felder in DeuConfig ---------------- */

    private static Field field(String name) {
        try {
            return DeuConfig.class.getField(name);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    private static BooleanSupplier bool(String name) {
        Field f = field(name);
        return () -> { try { return f.getBoolean(DeuConfig.get()); } catch (IllegalAccessException e) { return false; } };
    }

    private static Consumer<Boolean> setBool(String name, boolean sync) {
        Field f = field(name);
        return v -> {
            try { f.setBoolean(DeuConfig.get(), v); } catch (IllegalAccessException ignored) {}
            DeuConfig.save();
            if (sync) DeuNetwork.sendHello();
        };
    }

    private static final String[] COLOR_PRESETS = {"Eigene", "Schwarzweiß", "Lebendig", "Blass", "Kontrastreich", "Dunkel", "Hell"};
    /** Helligkeit, Kontrast, Saettigung, Farbton je Voreinstellung (die erste ist "Eigene": nichts wird geaendert) */
    private static final int[][] COLOR_VALUES = {null, {0, 0, -100, 0}, {0, 10, 40, 0}, {5, -10, -45, 0}, {0, 40, 10, 0}, {-30, 15, 0, 0}, {30, -5, 0, 0}};

    /** Voreinstellungen fuer den Bildfilter: setzt die vier Werte; passen sie zu keiner, steht "Eigene" da */
    private static Setting colorPreset() {
        return new Setting("Voreinstellung", Kind.CYCLE, COLOR_PRESETS, 0, COLOR_PRESETS.length - 1, 1, "", () -> {
            DeuConfig c = DeuConfig.get();
            for (int i = 1; i < COLOR_VALUES.length; i++) {
                int[] v = COLOR_VALUES[i];
                if (c.colorBri == v[0] && c.colorCon == v[1] && c.colorSat == v[2] && c.colorHue == v[3]) return i;
            }
            return 0;
        }, i -> {
            int[] v = COLOR_VALUES[Math.floorMod(i, COLOR_VALUES.length)];
            if (v == null) return;
            DeuConfig c = DeuConfig.get();
            c.colorBri = v[0];
            c.colorCon = v[1];
            c.colorSat = v[2];
            c.colorHue = v[3];
        });
    }

    private static Setting toggle(String label, String name) {
        BooleanSupplier g = bool(name);
        Consumer<Boolean> s = setBool(name, false);
        return new Setting(label, Kind.TOGGLE, null, 0, 1, 1, "", () -> g.getAsBoolean() ? 1 : 0, v -> s.accept(v != 0));
    }

    private static Setting cycle(String label, String name, String... names) {
        Field f = field(name);
        return new Setting(label, Kind.CYCLE, names, 0, names.length - 1, 1, "",
                () -> { try { return f.getInt(DeuConfig.get()); } catch (IllegalAccessException e) { return 0; } },
                v -> { try { f.setInt(DeuConfig.get(), v); } catch (IllegalAccessException ignored) {} DeuConfig.save(); });
    }

    /** Zahl mit Minus und Plus; nur sichtbar, solange visible gilt (null: immer) */
    private static Setting number(String label, String name, int min, int max, int step, String suffix, BooleanSupplier visible) {
        Field f = field(name);
        return new Setting(label, Kind.STEP, null, min, max, step, suffix,
                () -> { try { return f.getInt(DeuConfig.get()); } catch (IllegalAccessException e) { return min; } },
                v -> { try { f.setInt(DeuConfig.get(), v); } catch (IllegalAccessException ignored) {} DeuConfig.save(); }, visible);
    }

    private static BooleanSupplier when(String name, int value) {
        Field f = field(name);
        return () -> { try { return f.getInt(DeuConfig.get()) == value; } catch (IllegalAccessException e) { return false; } };
    }

    /** Zahl in Prozent mit Minus und Plus, in Zehnerschritten */
    private static Setting percent(String label, String name, int min, int max) {
        Field f = field(name);
        return new Setting(label, Kind.STEP, null, min, max, 10, " %",
                () -> { try { return f.getInt(DeuConfig.get()); } catch (IllegalAccessException e) { return 100; } },
                v -> { try { f.setInt(DeuConfig.get(), v); } catch (IllegalAccessException ignored) {} DeuConfig.save(); });
    }

    private static final int[] ZOOM_KEYS = {InputConstants.KEY_C, InputConstants.KEY_V, InputConstants.KEY_X, InputConstants.KEY_Z, InputConstants.KEY_B, InputConstants.KEY_LALT};
    private static final String[] ZOOM_KEY_NAMES = {"C", "V", "X", "Z", "B", "Alt"};

    /** Tastenwahl aus einer festen Liste */
    private static Setting key(String label, String name, int[] keys, String[] names) {
        Field f = field(name);
        return new Setting(label, Kind.CYCLE, names, 0, keys.length - 1, 1, "",
                () -> { try { int k = f.getInt(DeuConfig.get()); for (int i = 0; i < keys.length; i++) if (keys[i] == k) return i; } catch (IllegalAccessException ignored) {} return 0; },
                v -> { try { f.setInt(DeuConfig.get(), keys[Math.floorMod(v, keys.length)]); } catch (IllegalAccessException ignored) {} DeuConfig.save(); });
    }

    private static Feature deu(String id, String name, String desc, String icon, String field, Setting... extra) {
        return new Feature(id, name, desc, Category.DEU, icon, false, bool(field), setBool(field, false), List.of(extra), null);
    }

    private static final java.util.Map<String, String> HUD_DESC = java.util.Map.of(
            "coords", "Zeigt deine Koordinaten und Blickrichtung.",
            "fps", "Zeigt die Bilder pro Sekunde mit Diagramm.",
            "ping", "Zeigt deinen Ping zum Server.",
            "speed", "Zeigt deine Geschwindigkeit.",
            "compass", "Kompassleiste mit Himmelsrichtungen.",
            "clock", "Zeigt die Uhrzeit und die Spielzeit.",
            "potions", "Zeigt aktive Effekte mit Zeitbalken.",
            "armor", "Zeigt deine Rüstung und das Werkzeug in der Hand mit Haltbarkeit.",
            "keys", "Zeigt gedrückte Tasten und Klicks pro Sekunde.");
    private static final java.util.Map<String, String> HUD_ICON = java.util.Map.of(
            "coords", "mod_location", "fps", "mod_fps", "ping", "mod_ping", "speed", "mod_speed", "compass", "mod_compass",
            "clock", "mod_time", "potions", "mod_color-palette", "armor", "mod_armor", "keys", "mod_keyboard");

    /** Baut die Liste aller Funktionen (Glass-Mods nur, wenn installiert) */
    public static List<Feature> all(Function<Screen, Screen> cosmeticsScreen) {
        List<Feature> list = new ArrayList<>();
        if (Spotify.installed()) {
            list.add(new Feature("spotify", "Spotify", "Spotify im Spiel: Playlists, Suche, Songtexte in der Welt und gemeinsames Hören. Öffnen mit Strg + M.",
                    Category.CLIENT, "music", true, bool("spotifyOn"), setBool("spotifyOn", false), List.of(toggle("Client-Farbe", "spotifyTheme")), Spotify::screen));
        }
        list.add(new Feature("darkmode", "Dark Mode", "Inventar, Kisten, andere Behälter und die Schnellleiste im dunklen Design des DeuClients, mit runden Ecken und deiner Themefarbe.",
                Category.DEU, "mod_darkmode", true, bool("darkMode"), DarkMode::set, List.of(
                new Setting("Schnellleiste", Kind.CYCLE, HotbarArt.NAMES, 0, HotbarArt.NAMES.length - 1, 1, "",
                        () -> DeuConfig.get().hotbarStyle, DarkMode::setHotbarStyle, () -> DeuConfig.get().darkMode)), null));
        list.add(new Feature("bettergrass", "Besseres Gras", "Grasblöcke, Pfade, Podsol, Myzel und Nylium sehen an den Seiten aus wie oben. Beim Umschalten werden die Grafiken neu geladen.",
                Category.DEU, "mod_grass", true, bool("betterGrass"), WorldTextures::setBetterGrass, List.of(), null));
        list.add(new Feature("oreoutlines", "Erz-Umrandung", "Jedes Erz bekommt einen Rand in seiner Farbe und kräftigere Brocken. Beim Umschalten werden die Grafiken neu geladen.",
                Category.DEU, "mod_ore", true, bool("oreOutlines"), WorldTextures::setOreOutlines, List.of(), null));
        list.add(deu("menulayout", "Menü-Layout", "Buttons in Haupt- und Pausemenü frei verschieben: unten links auf LAYOUT klicken und ziehen.", "grid", "menuLayoutOn"));
        list.add(new Feature("sky", "Himmel", "Dein eigener Himmel: Himmelsfarbe oder Regenbogen, Abendrot, Sterne und Wolkenfarbe. Nacht, Regen und Gewitter dunkeln die Farben weiter ab. Nur du siehst ihn.",
                Category.DEU, "mod_sky", true, bool("skyOn"), setBool("skyOn", false), List.of(
                new Setting("Himmel aus Resourcepacks", Kind.TOGGLE, null, 0, 1, 1, "", () -> DeuConfig.get().skyPacks ? 1 : 0,
                        v -> DeuConfig.get().skyPacks = v != 0, () -> SkyPackDraw.SUPPORTED).in("Resourcepacks"),
                cycle("Himmelsfarbe", "skyMode", "Wie im Spiel", "Eigene Farbe", "Regenbogen").in("Himmel"),
                number("Farbton", "skyHue", 0, 355, 5, "°", when("skyMode", 1)).in("Himmel"),
                number("Sättigung", "skySat", 0, 100, 5, " %", when("skyMode", 1)).in("Himmel"),
                number("Helligkeit", "skyBri", 10, 100, 5, " %", when("skyMode", 1)).in("Himmel"),
                number("Tempo", "skyRainbowSpeed", 1, 5, 1, "", when("skyMode", 2)).in("Himmel"),
                cycle("Morgen- und Abendrot", "sunsetMode", "Wie im Spiel", "Aus", "Eigene Farbe").in("Abendrot"),
                number("Farbton", "sunsetHue", 0, 355, 5, "°", when("sunsetMode", 2)).in("Abendrot"),
                number("Helligkeit der Sterne", "starsBright", 0, 200, 10, " %", null).in("Sterne"),
                toggle("Sterne auch am Tag", "starsDay").in("Sterne"),
                cycle("Wolkenfarbe", "cloudMode", "Wie im Spiel", "Eigene Farbe").in("Wolken"),
                number("Farbton", "cloudHue", 0, 355, 5, "°", when("cloudMode", 1)).in("Wolken"),
                number("Sättigung", "cloudSat", 0, 100, 5, " %", when("cloudMode", 1)).in("Wolken"),
                number("Helligkeit", "cloudBri", 10, 100, 5, " %", when("cloudMode", 1)).in("Wolken")), null));
        if (ColorFilter.SUPPORTED) {
            list.add(new Feature("colorfilter", "Bildfilter", "Passt Helligkeit, Kontrast, Sättigung und Farbton des ganzen Bildes an. Du wählst, ob der Filter im Spiel, in Menüs oder bei beidem wirkt.",
                    Category.DEU, "mod_color-palette", true, bool("colorOn"), setBool("colorOn", false), List.of(
                    cycle("Wirkt", "colorScope", "Spiel und Menüs", "Nur im Spiel", "Nur in Menüs").in("Filter"),
                    colorPreset().in("Filter"),
                    number("Helligkeit", "colorBri", -100, 100, 5, " %", null).in("Werte"),
                    number("Kontrast", "colorCon", -100, 100, 5, " %", null).in("Werte"),
                    number("Sättigung", "colorSat", -100, 100, 5, " %", null).in("Werte"),
                    number("Farbton", "colorHue", -180, 180, 10, "°", null).in("Werte")), null));
        }
        if (!FoodHud.REPLACED) {
            list.add(new Feature("foodhud", "Food HUD", "Sättigung und Erschöpfung auf der Hungerleiste, Vorschau für Hunger und Leben beim Halten von Essen und die Werte im Tooltip.",
                    Category.CLIENT, "mod_apple", true, bool("foodHud"), setBool("foodHud", false), List.of(
                    toggle("Sättigung", "foodHudSaturation"), toggle("Erschöpfung", "foodHudExhaustion"),
                    toggle("Vorschau beim Essen", "foodHudPreview"), toggle("Vorschau der Heilung", "foodHudHealth"),
                    toggle("Werte im Tooltip", "foodHudTooltip"), toggle("Tooltip nur mit Umschalt", "foodHudTooltipShift")), null));
        }
        if (!ShulkerPreview.REPLACED) {
            list.add(new Feature("shulker", "Shulker-Vorschau", "Fährst du über eine Shulkerkiste, siehst du ihren Inhalt als Raster. Die Enderkiste zeigt den Stand vom letzten Öffnen.",
                    Category.CLIENT, "mod_box", true, bool("shulkerPreview"), setBool("shulkerPreview", false), List.of(), null));
        }
        if (!ChatHeads.REPLACED) {
            list.add(new Feature("chatheads", "Chat-Köpfe", "Vor Chatnachrichten steht der Kopf des Spielers, der sie geschrieben hat.",
                    Category.CLIENT, "mod_chathead", true, bool("chatHeads"), setBool("chatHeads", false), List.of(), null));
        }
        if (!eu.deusmp.deucore.cosmetics.SkinLayers.REPLACED) {
            list.add(new Feature("skinlayers", "3D-Skins", "Die zweite Skin-Schicht (Hut, Jacke, Ärmel, Hosenbeine) bekommt Dicke, bei dir und anderen Spielern in der Nähe.",
                    Category.DEU, "mod_layers", true, bool("skinLayers"), setBool("skinLayers", false), List.of(), null));
        }
        if (!eu.deusmp.deucore.map.Minimap.MINIMAP_REPLACED) {
            list.add(new Feature("minimap", "Minimap", "Karte der Umgebung mit Radar, Höhlenansicht und Wegpunkten. M Weltkarte, B neuer Punkt, U Punkteliste, I und O Zoom, Z vergrößern.",
                    Category.CLIENT, "mod_minimap", true, bool("minimap"), setBool("minimap", false), List.of(
                    cycle("Größe", "minimapSize", "Klein", "Mittel", "Groß").in("Karte"),
                    percent("Feine Größe", "minimapScale", 50, 180).in("Karte"),
                    cycle("Ecke", "minimapCorner", "Oben rechts", "Oben links", "Unten rechts", "Unten links", "Frei").in("Karte"),
                    cycle("Zoom", "minimapZoom", "0,5x", "1x", "2x", "4x", "8x").in("Karte"),
                    toggle("Norden oben festhalten", "minimapNorthUp").in("Karte"),
                    toggle("Höhlen unter Tage", "minimapCave").in("Karte"),
                    cycle("Helligkeit der Höhle", "caveBright", "Dunkel", "Normal", "Hell").in("Karte"),
                    cycle("Relief", "mapRelief", "Aus", "Normal", "Stark").in("Karte"),
                    toggle("Blumen zeigen", "mapFlowers").in("Karte"),
                    toggle("Chunk-Gitter", "mapGrid").in("Karte"),
                    toggle("Biomgrenzen", "mapBiomes").in("Karte"),
                    toggle("Schleim-Chunks", "mapSlime").in("Karte"),
                    cycle("Form", "minimapShape", "Eckig", "Rund").in("Aussehen"),
                    percent("Deckkraft", "minimapAlpha", 30, 100).in("Aussehen"),
                    cycle("Rahmen", "minimapFrame", "Themefarbe", "Hell", "Dunkel", "Ohne").in("Aussehen"),
                    toggle("Himmelsrichtungen", "minimapCompass").in("Aussehen"),
                    cycle("Pfeilgröße", "mapArrowSize", "Klein", "Normal", "Groß").in("Aussehen"),
                    cycle("Pfeilfarbe", "mapArrowColor", eu.deusmp.deucore.map.MapView.COLOR_NAMES).in("Aussehen"),
                    toggle("Text unter der Karte", "minimapInfo").in("Angaben"),
                    toggle("Koordinaten", "minimapCoords").in("Angaben"),
                    toggle("Biom", "minimapBiome").in("Angaben"),
                    toggle("Uhrzeit", "minimapTime").in("Angaben"),
                    toggle("Echte Uhrzeit", "minimapClock").in("Angaben"),
                    toggle("Blickrichtung", "minimapFacing").in("Angaben"),
                    toggle("Blocklicht", "minimapLight").in("Angaben"),
                    toggle("Spieler", "radarPlayers").in("Radar"),
                    toggle("Monster", "radarHostile").in("Radar"),
                    toggle("Tiere", "radarAnimals").in("Radar"),
                    toggle("Gegenstände", "radarItems").in("Radar"),
                    toggle("Alles andere", "radarOther").in("Radar"),
                    cycle("Köpfe", "radarHeads", "Mit Tab", "Immer", "Nie").in("Radar"),
                    cycle("Punktgröße", "radarDot", "Klein", "Normal", "Groß").in("Radar"),
                    cycle("Höhenbereich", "radarLevels", "16 Blöcke", "32 Blöcke", "64 Blöcke", "Alle").in("Radar"),
                    toggle("Radar auch auf Servern", "radarServers").in("Radar"),
                    toggle("Auf der Minimap", "minimapWaypoints").in("Wegpunkte"),
                    toggle("Ferne am Rand", "minimapEdge").in("Wegpunkte"),
                    cycle("Größe der Schildchen", "waypointSize", "Klein", "Normal", "Groß").in("Wegpunkte"),
                    toggle("In der Welt zeigen", "waypointMarkers").in("Wegpunkte"),
                    cycle("Sichtweite in der Welt", "waypointRange", "Alle", "250 m", "1000 m", "5000 m").in("Wegpunkte"),
                    toggle("Entfernung anzeigen", "waypointDistance").in("Wegpunkte"),
                    toggle("Punkt beim Tod", "waypointDeath").in("Wegpunkte"),
                    toggle("Spur", "mapTrail").in("Spur"),
                    cycle("Dauer", "trailTime", "5 s", "12 s", "30 s", "60 s").in("Spur"),
                    cycle("Farbe der Spur", "trailColor", eu.deusmp.deucore.map.MapView.COLOR_NAMES).in("Spur"),
                    cycle("Breite", "trailWidth", "Dünn", "Normal", "Dick").in("Spur")), eu.deusmp.deucore.screen.MinimapMoveScreen::new));
        }
        if (!eu.deusmp.deucore.map.Minimap.WORLDMAP_REPLACED) {
            list.add(new Feature("worldmap", "Weltkarte", "Die ganze erkundete Welt auf der Taste M: verschieben, weich zoomen, per Rechtsklick Wegpunkte setzen und teleportieren.",
                    Category.CLIENT, "mod_location", true, bool("worldMap"), setBool("worldMap", false), List.of(
                    cycle("Zoom beim Öffnen", "worldZoomStart", "Wie zuletzt", "0,5x", "1x", "2x", "4x", "8x", "16x").in("Anzeige"),
                    cycle("Zoom mit dem Rad", "worldZoomSpeed", "Fein", "Normal", "Schnell").in("Anzeige"),
                    toggle("Leiste mit Koordinaten", "worldStatus").in("Anzeige"),
                    toggle("Chunk in der Leiste", "worldChunk").in("Anzeige"),
                    toggle("Chunk unter der Maus", "worldHover").in("Anzeige"),
                    toggle("Wegpunktfenster offen", "worldPanelOpen").in("Anzeige"),
                    cycle("Hintergrund", "worldBackground", "Dunkel", "Schwarz", "Grau").in("Anzeige"),
                    cycle("Relief", "mapRelief", "Aus", "Normal", "Stark").in("Karte"),
                    toggle("Blumen zeigen", "mapFlowers").in("Karte"),
                    cycle("Helligkeit der Höhle", "caveBright", "Dunkel", "Normal", "Hell").in("Karte"),
                    toggle("Biomgrenzen", "mapBiomes").in("Karte"),
                    toggle("Chunk-Gitter", "mapGrid").in("Karte"),
                    toggle("Schleim-Chunks", "mapSlime").in("Karte"),
                    toggle("Wegpunkte", "worldWaypoints").in("Karte"),
                    toggle("Wegpunktnamen", "mapNames").in("Karte"),
                    cycle("Größe der Schildchen", "waypointSize", "Klein", "Normal", "Groß").in("Karte"),
                    cycle("Pfeilgröße", "mapArrowSize", "Klein", "Normal", "Groß").in("Karte"),
                    cycle("Pfeilfarbe", "mapArrowColor", eu.deusmp.deucore.map.MapView.COLOR_NAMES).in("Karte"),
                    toggle("Wesen zeigen", "mapEntities").in("Radar"),
                    toggle("Spieler", "radarPlayers").in("Radar"),
                    toggle("Spielernamen", "worldPlayerNames").in("Radar"),
                    toggle("Monster", "radarHostile").in("Radar"),
                    toggle("Tiere", "radarAnimals").in("Radar"),
                    toggle("Gegenstände", "radarItems").in("Radar"),
                    cycle("Köpfe", "radarHeads", "Mit Tab", "Immer", "Nie").in("Radar"),
                    cycle("Punktgröße", "radarDot", "Klein", "Normal", "Groß").in("Radar"),
                    toggle("Spur", "mapTrail").in("Spur"),
                    cycle("Dauer", "trailTime", "5 s", "12 s", "30 s", "60 s").in("Spur"),
                    cycle("Farbe der Spur", "trailColor", eu.deusmp.deucore.map.MapView.COLOR_NAMES).in("Spur"),
                    cycle("Breite", "trailWidth", "Dünn", "Normal", "Dick").in("Spur")), null));
        }
        // ---- Client
        list.add(new Feature("f3name", "F3-Name", "Zeigt \"DeuClient\" und deinen Spielernamen oben im F3-Bildschirm.",
                Category.CLIENT, "mod_info", true, bool("f3Name"), setBool("f3Name", false), List.of(), null));
        list.add(new Feature("ownname", "Eigener Name", "Zeigt in der Ansicht von hinten/vorne (F5) deinen Namen über deinem Kopf - so wie andere Spieler ihn sehen.",
                Category.CLIENT, "mod_tag", true, bool("ownNametag"), setBool("ownNametag", false), List.of(), null));
        Setting themeColor = cycle("Farbe", "themeMode", Theme.NAMES);
        list.add(new Feature("theme", "Themefarbe", "Färbt Menüs, HUD und Logo des DeuClients in deiner Farbe.",
                Category.CLIENT, "mod_color-palette", true, null, null, List.of(
                new Setting("Farbe", Kind.CYCLE, Theme.NAMES, 0, Theme.CUSTOM, 1, "", themeColor.get(),
                        v -> { themeColor.set().accept(v); Theme.refresh(); }),
                new Setting("Farbton", Kind.STEP, null, 0, 355, 5, "°",
                        () -> DeuConfig.get().themeHue,
                        v -> { DeuConfig.get().themeHue = v; DeuConfig.save(); Theme.refresh(); },
                        () -> DeuConfig.get().themeMode == Theme.CUSTOM)), null));
        list.add(new Feature("logonames", "Namensicon", "Zeigt das DeuClient-Icon neben den Namen aller Spieler, die den DeuClient nutzen - über dem Kopf und in der Tab-Liste.",
                Category.CLIENT, "mod_emblem", false, bool("logoNames"), setBool("logoNames", false), List.of(), null));
        if (eu.deusmp.deucore.net.OnlineCosmetics.available()) {
            list.add(new Feature("online", "Online-Sync", "Du und andere DeuClient-Spieler seht gegenseitig Icon, Flügel und Capes. Dafür merkt sich der DeuClient-Dienst deine Spieler-ID und Auswahl.",
                    Category.CLIENT, "mod_online", false, bool("onlineCosmetics"), setBool("onlineCosmetics", false), List.of(), null));
        }
        list.add(new Feature("zoom", "Zoom", "Taste gedrückt halten zum Heranzoomen, das Mausrad zoomt weiter.",
                Category.CLIENT, "mod_zoom", true, bool("zoom"), setBool("zoom", false), List.of(
                cycle("Zoom-Stufe", "zoomLevel", Zoom.LEVEL_NAMES),
                toggle("Weicher Zoom", "zoomSmooth"),
                key("Taste", "zoomKey", ZOOM_KEYS, ZOOM_KEY_NAMES)),
                null));
        list.add(new Feature("crosshair", "Fadenkreuz", "Eigenes Fadenkreuz in DeuClient-Farben und verschiedenen Formen.",
                Category.CLIENT, "mod_crosshair", true, bool("customCrosshair"), setBool("customCrosshair", false), List.of(
                cycle("Form", "crosshairStyle", Crosshair.STYLES),
                cycle("Farbe", "crosshairColor", Crosshair.COLOR_NAMES)), p -> new eu.deusmp.deucore.screen.CrosshairEditorScreen(p)));
        list.add(new Feature("fullbright", "Fullbright", "Alles ist hell, auch in Höhlen und bei Nacht. Die Taste schaltet im Spiel um.",
                Category.CLIENT, "mod_sun", true, bool("fullbright"), setBool("fullbright", false), List.of(
                key("Taste", "fullbrightKey", Fullbright.KEYS, Fullbright.KEY_NAMES)), null));
        list.add(new Feature("nofog", "NoFog", "Entfernt den Nebel in der Ferne. Blindheit, Dunkelheit und Pulverschnee behalten ihren Nebel.",
                Category.CLIENT, "mod_fog", true, bool("noFog"), setBool("noFog", false), List.of(
                toggle("Auch unter Wasser", "noFogWater"),
                toggle("Auch in Lava", "noFogLava")), null));
        list.add(new Feature("lowfire", "Low Fire", "Zeigt das Feuer vor deinen Augen weiter unten oder blendet es ganz aus.",
                Category.CLIENT, "mod_fire", true, bool("lowFire"), setBool("lowFire", false), List.of(
                cycle("Tiefer", "lowFireLevel", LowView.NAMES)), null));
        list.add(new Feature("lowshield", "Low Shield", "Hält den Schild weiter unten oder blendet ihn ganz aus, damit er weniger verdeckt - auch beim Blocken.",
                Category.CLIENT, "mod_shield", true, bool("lowShield"), setBool("lowShield", false), List.of(
                cycle("Tiefer", "lowShieldLevel", LowView.NAMES)), null));
        list.add(new Feature("durability", "Haltbarkeit", "Zeigt im Tooltip von Werkzeugen, Waffen und Rüstung, wie viel Haltbarkeit noch übrig ist, auch ohne F3 + H.",
                Category.CLIENT, "mod_durability", true, bool("durability"), setBool("durability", false), List.of(
                cycle("Stil", "durabilityStyle", Durability.STYLES), cycle("Farben", "durabilityColors", Durability.COLORS),
                toggle("Mit Beschriftung", "durabilityHint"), toggle("Auch bei voller Haltbarkeit", "durabilityFull"),
                toggle("Nur mit Umschalt", "durabilityShift")), null));
        list.add(new Feature("tabping", "Tab-Ping", "Zeigt in der Tab-Liste den Ping jedes Spielers als Zahl.",
                Category.CLIENT, "mod_tablist", true, bool("tabPing"), setBool("tabPing", false), List.of(), null));
        list.add(new Feature("lightoverlay", "Light Overlay", "Kreuze am Boden zeigen, wo Monster spawnen: Rot immer, Gelb nur nachts, Grün nie. Die Taste schaltet im Spiel um.",
                Category.CLIENT, "mod_light", true, bool("lightOverlay"), setBool("lightOverlay", false), List.of(
                cycle("Reichweite", "lightRadius", LightOverlay.RADIUS_NAMES),
                toggle("Sichere Flächen grün zeigen", "lightSafe"),
                key("Taste", "lightKey", LightOverlay.KEYS, LightOverlay.KEY_NAMES)), null));
        list.add(new Feature("mousetweaks", "Mouse Tweaks", "Im Inventar: mit rechter Taste ziehen verteilt einzeln, mit linker Taste ziehen sammelt oder verschiebt, das Mausrad bewegt einzelne Gegenstände."
                + (MouseTweaks.REPLACED ? Tr.REPLACED : ""),
                Category.CLIENT, "mod_mouse", true, bool("mouseTweaks"), setBool("mouseTweaks", false), List.of(
                toggle("Rechte Taste ziehen: je eins ablegen", "mtRight"),
                toggle("Linke Taste ziehen: einsammeln", "mtLeft"),
                toggle("Shift und ziehen: verschieben", "mtShift"),
                toggle("Mausrad bewegt Gegenstände", "mtWheel"),
                cycle("Mausrad-Richtung", "mtDirection", MouseTweaks.DIRECTION),
                cycle("Holen aus dem Inventar", "mtOrder", MouseTweaks.SEARCH_ORDER),
                cycle("Menge je Raste", "mtScaling", MouseTweaks.SCALING)), null));
        list.add(new Feature("invtweaks", "Inventory Tweaks", "Füllt die Hand aus dem Inventar nach, wenn Blöcke, Essen oder ein Werkzeug aufgebraucht sind. Sortiert Inventar und Behälter per Knopf oder mittlerer Maustaste."
                + (InventoryTweaks.REPLACED ? Tr.REPLACED : ""),
                Category.CLIENT, "mod_restock", true, bool("invTweaks"), setBool("invTweaks", false), List.of(
                toggle("Hand nachfüllen", "invRefill").in("Nachfüllen"),
                toggle("Blöcke und Gegenstände", "invStacks").in("Nachfüllen"),
                toggle("Essen und Tränke", "invFood").in("Nachfüllen"),
                toggle("Zerbrochenes Werkzeug", "invTools").in("Nachfüllen"),
                toggle("Sonst anderes Essen nehmen", "invAnyFood").in("Nachfüllen"),
                cycle("Sortieren nach", "invSortBy", InventoryTweaks.SORT_BY).in("Sortieren"),
                toggle("Reihenfolge umkehren", "invSortReverse").in("Sortieren"),
                toggle("Sortier-Knöpfe anzeigen", "invButtons").in("Sortieren"),
                toggle("Mit mittlerer Maustaste sortieren", "invSort").in("Sortieren"),
                cycle("Anordnung der mittleren Taste", "invSortLayout", InventoryTweaks.LAYOUTS).in("Sortieren")), null));
        list.add(new Feature("itemphysics", "Item Physics", "Gegenstände auf dem Boden liegen realistisch: flache Items legen sich hin, Blöcke stehen ruhig, in der Luft und im Wasser taumeln sie.",
                Category.CLIENT, "mod_item", true, bool("itemPhysics"), setBool("itemPhysics", false), List.of(
                cycle("Drehung in der Luft", "itemPhysicsSpeed", ItemPhysics.SPEED_NAMES),
                toggle("Flache Items liegen flach", "itemPhysicsFlat")), null));


        // ---- HUD-Anzeigen: jede Anzeige ist ein eigenes Modul mit Schalter
        for (de.erik.glasshud.hud.widgets.Widget w : de.erik.glasshud.hud.widgets.Widgets.ALL) {
            final String wid = w.id;
            List<Setting> st = new ArrayList<>(HudStyle.settings(wid));
            for (de.erik.glasshud.hud.widgets.Widget.Option o : w.options) {
                final String key = o.key();
                final int def = o.def();
                st.add(new Setting(o.label(), Kind.CYCLE, o.values(), 0, o.values().length - 1, 1, "",
                        () -> de.erik.glasshud.config.HudConfig.get().w(wid).opts.getOrDefault(key, def),
                        v -> { de.erik.glasshud.config.HudConfig.get().w(wid).opts.put(key, v); de.erik.glasshud.config.HudConfig.save(); }).in("Inhalt"));
            }
            list.add(new Feature("hud_" + wid, w.name, HUD_DESC.getOrDefault(wid, ""), Category.GLASS,
                    HUD_ICON.getOrDefault(wid, Ui.I_HUD), false,
                    () -> de.erik.glasshud.config.HudConfig.get().w(wid).enabled,
                    on -> { de.erik.glasshud.config.HudConfig.get().w(wid).enabled = on; de.erik.glasshud.config.HudConfig.save(); },
                    st, null));
        }

        // ---- Glass-Mods
        for (GlassMod m : GlassMods.ALL) {
            if (!m.installed() || m.modId().equals("glasshud")) continue; // HUD: jede Anzeige hat ihre eigene Karte
            boolean scout = m.modId().equals("glassscout");
            boolean discord = m.modId().equals("discordglass");
            // Scout und Discord: dieselbe "Darstellung" wie die HUD-Elemente, alles Weitere unter "Inhalt"
            List<Setting> settings = new ArrayList<>(HudStyle.settings(scout ? HudStyle.SCOUT : HudStyle.DISCORD));
            GlassMods.Option master = null;
            for (GlassMods.Option o : m.options()) {
                if (o.field().equals("hudEnabled")) master = o;
                Kind k = switch (o.kind()) { case TOGGLE -> Kind.TOGGLE; case CYCLE -> Kind.CYCLE; case PERCENT -> Kind.STEP; };
                settings.add(new Setting(o.label(), k, o.names(), o.min(), o.max(), o.step(), k == Kind.STEP ? " %" : "",
                        () -> m.get(o), v -> m.set(o, v)).in("Inhalt"));
            }
            final GlassMods.Option mo = master;
            final String flag = m.modId().equals("glassscout") ? "scoutEnabled" : m.modId().equals("discordglass") ? "discordEnabled" : null;
            String icon = switch (m.modId()) {
                case "glasshud" -> Ui.I_HUD;
                case "discordglass" -> Ui.I_CHAT;
                default -> "mod_eye";
            };
            BooleanSupplier isOn = flag != null ? bool(flag) : mo == null ? null : () -> m.get(mo) == 1;
            Consumer<Boolean> setOn = flag != null ? setBool(flag, false) : mo == null ? null : v -> m.set(mo, v ? 1 : 0);
            if (discord) { // der Kartenschalter gilt auch fuer das per Taste ausblendbare Call-HUD
                isOn = () -> DeuConfig.get().discordEnabled && de.erik.discordglass.config.GlassConfig.get().hudEnabled;
                setOn = v -> {
                    setBool("discordEnabled", false).accept(v);
                    de.erik.discordglass.config.GlassConfig.get().hudEnabled = v;
                    de.erik.discordglass.config.GlassConfig.save();
                };
            }
            // der Scout hat keine Taste, sein Befehl steht in der Beschreibung
            String description = scout ? m.description() : m.description() + " Taste: " + m.hotkey();
            list.add(new Feature(m.modId(), m.name(), description, Category.GLASS, icon, false,
                    isOn, setOn, settings, m.screenClass() == null ? null : m::createScreen));
        }
        return list;
    }
}

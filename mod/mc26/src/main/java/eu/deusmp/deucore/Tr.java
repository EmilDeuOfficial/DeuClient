package eu.deusmp.deucore;

import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Uebersetzung der Mod-Texte: Die Texte im Code sind Deutsch und dienen als Schluessel.
 * Ist Minecraft nicht auf Deutsch gestellt, werden sie ins Englische umgesetzt.
 */
public final class Tr {
    private Tr() {}

    private static final Map<String, String> EN = new HashMap<>();
    private static final Pattern RULE_VISIBLE = Pattern.compile("sichtbar · (\\d+) online");
    private static final Pattern RULE_HOTKEY = Pattern.compile("(.*) Taste: (.*)");
    private static final Pattern RULE_VERSION = Pattern.compile("DeuClient (.*) · Rechts-Shift: Mod-Menü");

    /** Zusatz an Beschreibungen, wenn eine andere Mod die Funktion schon uebernimmt */
    static final String REPLACED = " Aus, weil dafür schon eine andere Mod installiert ist.";

    private static void p(String de, String en) {
        EN.put(de, en);
    }

    static {
        // Kategorien
        p("Alle", "All"); p("Favoriten", "Favorites"); p("Optik", "Visuals"); p("Client", "Client");
        p("Kosmetik", "Cosmetics"); p("Module", "Modules");
        // Kopf / Tabs / Allgemein
        p("MOD-MENÜ", "MOD MENU"); p("KOSMETIK", "COSMETICS"); p("Mod-Menü", "Mod menu");
        p("Suchen...", "Search..."); p("Melden", "Report"); p("Suche", "Search"); p("Zurück", "Back");
        p("Keine Funktionen gefunden.", "No features found.");
        p("Aktiviert", "Enabled"); p("Deaktiviert", "Disabled"); p("Immer an", "Always on");
        p("§aAn", "§aOn"); p("§cAus", "§cOff");
        p("SPIEL BEENDEN", "QUIT GAME");
        p("Capes", "Capes"); p("Flügel", "Wings"); p("Keine", "None"); p("Eigenes", "Custom");
        p("Kosmetik öffnen", "Open cosmetics"); p("Eigenes Menü öffnen", "Open custom menu");
        p("Alle Einstellungen findest du im eigenen Menü.", "You can find all settings in the custom menu.");
        p("Keine weiteren Einstellungen.", "No further settings.");
        p("3D-Vorschau im Spiel", "3D preview in game"); p("Für alle DeuClient-Spieler", "For all DeuClient players");
        p("GALAXIE-", "GALAXY"); p("FLÜGEL", "WINGS"); p("Capes & Flügel", "Capes & wings"); p("für alle sichtbar", "visible to all");
        // Kosmetik-Namen
        p("Dunkel", "Dark"); p("Schwarz", "Black"); p("Einstellungen", "Settings"); p("Größe zurücksetzen", "Reset size");
        p("Ausblenden", "Hide"); p("Anzeige hinzufügen", "Add element"); p("Alle Anzeigen sind aktiv", "All elements are active");
        p("Minecraft-Optionen", "Minecraft options"); p("Alles zurücksetzen", "Reset all"); p("Rechtsklick öffnet das Menü", "Right click opens the menu");
        p("Raster ausblenden", "Hide grid"); p("Raster anzeigen", "Show grid"); p("Nichts anlegen", "Wear nothing"); p("Eigene", "Own");
        p("Taste gedrückt halten zum Heranzoomen, das Mausrad zoomt weiter.", "Hold the key to zoom, the mouse wheel zooms further.");
        p("Mythos-Kollektion", "Mythos Collection"); p("Owner-Kollektion", "Owner Collection"); p("Ketten", "Chains"); p("Abgrund", "Abyss"); p("Menü-Layout", "Menu Layout"); p("Ziehe die Buttons dorthin, wo du sie haben willst.", "Drag the buttons wherever you want them."); p("Buttons in Haupt- und Pausemenü frei verschieben: unten links auf LAYOUT klicken und ziehen.", "Move the buttons of the main and pause menu freely: click LAYOUT at the bottom left and drag."); p("Aura: An", "Aura: On"); p("Aura: Aus", "Aura: Off"); p("DEIN SPIELER", "YOUR PLAYER"); p("Elytra: Flügel", "Elytra: Wings"); p("Elytra: Cape", "Elytra: Cape");
        p("Mit angelegter Elytra: Elytra in Cape-Textur oder deine Flügel mit Fluganimationen.", "With an elytra equipped: elytra in the cape texture, or your wings with flight animations.");
        p("Ziehen zum Drehen", "Drag to rotate");
        p("Rückansicht", "Back view"); p("Optionen", "Options"); p("Fehler melden", "Report a bug"); p("HUD bearbeiten", "Edit HUD"); p("Flügelgröße", "Wing size");
        p("Sternennacht", "Starry night"); p("Flamme", "Flame"); p("Eiskristall", "Ice crystal"); p("Smaragd", "Emerald");
        p("Engel", "Angel"); p("Dämon", "Demon"); p("Eis", "Ice"); p("Phönix", "Phoenix"); p("Schatten", "Shadow");
        // Funktionen
        p("F3-Name", "F3 name"); p("Spieler", "Player");
        p("HUD-Transparenz", "HUD transparency");
        p("Suchen", "Search");
        p("Discord ließ sich nicht öffnen", "Discord could not be opened");
        p("Text", "Text");
        p("Direktnachrichten", "Direct messages");
        p("Server", "Servers");
        p("Keine Textkanäle", "No text channels");
        p("In Discord schreiben", "Write in Discord");
        p("Anrufen", "Call");
        p("Nachrichten werden geladen…", "Loading messages…");
        p("Keine Nachrichten", "No messages");
        p("Nachrichten nicht lesbar", "Messages cannot be read");
        p("Direktnachrichten erscheinen hier, sobald eine neue eingeht.", "Direct messages appear here as soon as a new one arrives.");
        p("Anhang", "Attachment");
        p("Rolle", "role");
        p("Kanal", "channel");
        p("jemand", "someone");
        p("Eigene App aktiv, aber keine App-ID eingetragen", "Own app is on, but no app ID is entered");
        p("Öffne Discord, die Mod verbindet sich automatisch.", "Open Discord, the mod connects automatically.");
        p("Discord hat die Verbindung geschlossen", "Discord closed the connection");
        p("Verbindung geschlossen", "Connection closed");
        p("Discord läuft nicht (keine IPC-Pipe gefunden)", "Discord is not running (no IPC pipe found)");
        p("Senden fehlgeschlagen", "Sending failed");
        p("Beitreten fehlgeschlagen", "Joining failed");
        p("Client-Secret fehlt (Einstellungen, Eigene Discord-App)", "Client secret is missing (Settings, Own Discord app)");
        p("Ein Fenster in Discord wartet auf deine Bestätigung", "A window in Discord is waiting for your confirmation");
        p("Autorisierung abgelehnt", "Authorization declined");
        p("Anmeldung fehlgeschlagen", "Sign-in failed");
        p("Versuche es erneut oder nutze eine eigene App.", "Try again or use your own app.");
        p("Token-Tausch fehlgeschlagen", "Token exchange failed");
        p("Direktanruf", "Direct call");
        p("Im Hauptmenü", "In the main menu");
        p("Spielt Einzelspieler", "Playing singleplayer");
        p("Spielt Mehrspieler", "Playing multiplayer");
        p("Auf einem Server", "On a server");
        p("Discord: Taub geschaltet", "Discord: Deafened");
        p("Discord: Stumm geschaltet", "Discord: Muted");
        p("Strg", "Ctrl"); p("Nicht belegt", "Not bound");
        p("Call", "Call");
        p("du", "you");
        p("Nicht verbunden", "Not connected");
        p("Nicht angemeldet", "Not signed in"); p("Anmelden", "Sign in");
        p("Klicke auf \"Anmelden\", dann fragt Discord einmal nach deiner Erlaubnis.", "Click \"Sign in\" and Discord asks for your permission once.");
        p("Discord-Anmeldung abgelaufen", "Discord sign-in expired"); p("Im Discord-Menü neu anmelden.", "Sign in again in the Discord menu.");
        p("Bestätige in Discord", "Confirm in Discord");
        p("Verbinde mit Discord…", "Connecting to Discord…");
        p("Verbindung fehlgeschlagen", "Connection failed");
        p("Warte auf Discord…", "Waiting for Discord…");
        p("Klicke im Discord-Fenster auf \"Autorisieren\".", "Click \"Authorize\" in the Discord window.");
        p("Öffne die Discord-App auf diesem PC, mehr ist nicht nötig.", "Open the Discord app on this PC, nothing else is needed.");
        p("Getrennt", "Disconnected");
        p("Warte auf Discord", "Waiting for Discord");
        p("Verbinde…", "Connecting…");
        p("Bitte in Discord bestätigen", "Please confirm in Discord");
        p("Verbunden", "Connected");
        p("Fehler", "Error");
        p("Kein Treffer", "No match");
        p("Server suchen", "Search servers");
        p("Wähle links einen Kanal.", "Pick a channel on the left.");
        p("Freunde", "Friends");
        p("Noch keine. Klicke bei Personen im Call oder Chat auf den Stern.", "None yet. Click the star next to people in a call or chat.");
        p("Als Freund merken", "Add to friends");
        p("Aus Freunden entfernen", "Remove from friends");
        p("Profil in Discord öffnen", "Open profile in Discord");
        p("Freunde und Server stehen links. Zum Schreiben öffnet sich die Discord-App.", "Friends and servers are on the left. Writing opens the Discord app.");
        p("Der Chat erscheint hier, sobald eine Nachricht oder ein Anruf von dieser Person kommt.", "The chat shows up here once a message or call from this person arrives.");
        p("Overlay", "Overlay");
        p("Position", "Position");
        p("Größe und Hintergrund", "Size and background");
        p("Verbindung", "Connection");
        p("Eigene Discord-App", "Own Discord app");
        p("Redirect: http://localhost", "Redirect: http://localhost");
        p("Anmeldung zurücksetzen", "Reset login");
        p("Menü öffnen", "Open menu");
        p("Stummschalten", "Mute");
        p("Taubschalten", "Deafen");
        p("HUD ein/aus", "Toggle HUD");
        p("Call verlassen", "Leave call");
        p("Taste drücken…", "Press a key…");
        p("Rechtsklick entfernt eine Taste.", "Right click removes a key.");
        p("Application ID", "Application ID");
        p("Client Secret", "Client Secret");
        p("Öffnest du ein fremdes Inventar (/invsee), zeigt eine Karte daneben Kristalle, Totems, XP-Flaschen, Extras und das schwächste Rüstungsteil.",
                "When you open another inventory (/invsee), a card next to it shows crystals, totems, XP bottles, extras and the weakest armor piece.");
        p("Zeigt \"DeuClient\" und deinen Spielernamen oben im F3-Bildschirm.", "Shows \"DeuClient\" and your player name at the top of the F3 screen.");
        p("Eigener Name", "Own name");
        p("Zeigt in der Ansicht von hinten/vorne (F5) deinen Namen über deinem Kopf - so wie andere Spieler ihn sehen.",
                "Shows your name above your head in the back/front view (F5) - just like other players see it.");
        p("Zoom", "Zoom"); p("Taste gedrückt halten zum Heranzoomen - wie ein Fernglas.", "Hold the key to zoom in - like binoculars.");
        p("Zoom-Stufe", "Zoom level"); p("Weicher Zoom", "Smooth zoom"); p("Taste", "Key");
        p("Fadenkreuz", "Crosshair"); p("Eigenes Fadenkreuz in DeuClient-Farben und verschiedenen Formen.", "Custom crosshair in DeuClient colors and different shapes.");
        p("Form", "Shape"); p("Farbe", "Color");
        p("Fullbright", "Fullbright"); p("Alles ist hell, auch in Höhlen und bei Nacht. Die Taste schaltet im Spiel um.", "Everything is bright, even in caves and at night. The key toggles it in game.");
        p("NoFog", "NoFog"); p("Entfernt den Nebel in der Ferne. Blindheit, Dunkelheit und Pulverschnee behalten ihren Nebel.", "Removes the fog in the distance. Blindness, darkness and powder snow keep their fog.");
        p("Auch unter Wasser", "Also under water");
        p("Auch in Lava", "Also in lava");
        p("Low Fire", "Low fire"); p("Zeigt das Feuer vor deinen Augen weiter unten, wenn du brennst.", "Shows the fire in front of your eyes further down while you are burning.");
        p("Low Shield", "Low shield"); p("Hält den Schild weiter unten, damit er weniger verdeckt - auch beim Blocken.", "Holds the shield further down so it covers less, also while blocking.");
        p("Tiefer", "Lower"); p("Etwas", "A little"); p("Mittel", "Medium"); p("Stark", "A lot");
        p("Online-Sync", "Online sync"); p("Du und andere DeuClient-Spieler seht gegenseitig Icon, Flügel und Capes. Dafür merkt sich der DeuClient-Dienst deine Spieler-ID und Auswahl.", "You and other DeuClient players see each other's icon, wings and capes. For this the DeuClient service remembers your player ID and selection.");
        p("Tab-Ping", "Tab ping"); p("Zeigt in der Tab-Liste den Ping jedes Spielers als Zahl.", "Shows every player's ping as a number in the player list.");
        p("Light Overlay", "Light overlay"); p("Kreuze am Boden zeigen, wo Monster spawnen: Rot immer, Gelb nur nachts, Grün nie. Die Taste schaltet im Spiel um.", "Crosses on the ground show where monsters spawn: red any time, yellow only at night, green never. The key toggles it in game.");
        p("Reichweite", "Range"); p("8 Blöcke", "8 blocks"); p("16 Blöcke", "16 blocks"); p("24 Blöcke", "24 blocks"); p("32 Blöcke", "32 blocks"); p("Sichere Flächen grün zeigen", "Show safe spots in green");
        p("Mouse Tweaks", "Mouse Tweaks"); p("Im Inventar: mit rechter Taste ziehen verteilt einzeln, mit linker Taste ziehen sammelt oder verschiebt, das Mausrad bewegt einzelne Gegenstände.", "In inventories: dragging with the right button places single items, dragging with the left button collects or moves, the mouse wheel moves single items.");
        p("Rechte Taste ziehen: je eins ablegen", "Right drag: place one each"); p("Linke Taste ziehen: einsammeln", "Left drag: collect"); p("Shift und ziehen: verschieben", "Shift drag: move"); p("Mausrad bewegt Gegenstände", "Mouse wheel moves items");
        p("Mausrad-Richtung", "Wheel direction"); p("Umgekehrt", "Inverted"); p("Nach Lage", "Position aware"); p("Holen aus dem Inventar", "Take from the inventory"); p("Von vorne", "From the start"); p("Von hinten", "From the end");
        p("Menge je Raste", "Amount per notch"); p("Wie das Mausrad", "Like the wheel"); p("Immer eins", "Always one");
        p("Inventory Tweaks", "Inventory Tweaks"); p("Füllt die Hand aus dem Inventar nach, wenn Blöcke, Essen oder ein Werkzeug aufgebraucht sind. Sortiert Inventar und Behälter per Knopf oder mittlerer Maustaste.", "Refills your hand from the inventory when blocks, food or a tool run out. Sorts inventory and containers with a button or the middle mouse button.");
        p("Hand nachfüllen", "Refill the hand"); p("Blöcke und Gegenstände", "Blocks and items"); p("Essen und Tränke", "Food and potions"); p("Zerbrochenes Werkzeug", "Broken tools"); p("Sonst anderes Essen nehmen", "Otherwise take other food"); p("Mit mittlerer Maustaste sortieren", "Sort with the middle mouse button");
        p("Nachfüllen", "Refill"); p("Sortieren", "Sort"); p("Sortieren nach", "Sort by"); p("Kategorie", "Category"); p("Name", "Name"); p("Menge", "Amount"); p("ID", "ID");
        p("Reihenfolge umkehren", "Reverse order"); p("Sortier-Knöpfe anzeigen", "Show sort buttons"); p("Anordnung der mittleren Taste", "Middle button layout");
        p("Fortlaufend", "Continuous"); p("In Reihen", "In rows"); p("In Spalten", "In columns"); p("In Reihen sortieren", "Sort in rows"); p("In Spalten sortieren", "Sort in columns");
        p("Dark Mode", "Dark mode"); p("Himmel aus Resourcepacks", "Sky from resource packs"); p("Resourcepacks", "Resource packs"); p("Text unter der Karte", "Text below the map"); p("Bildfilter", "Color filter"); p("Passt Helligkeit, Kontrast, Sättigung und Farbton des ganzen Bildes an. Du wählst, ob der Filter im Spiel, in Menüs oder bei beidem wirkt.", "Adjusts brightness, contrast, saturation and hue of the whole picture. You choose whether the filter works in the game, in menus or both."); p("Wirkt", "Works in"); p("Spiel und Menüs", "Game and menus"); p("Nur im Spiel", "Game only"); p("Nur in Menüs", "Menus only"); p("Filter", "Filter"); p("Werte", "Values"); p("Voreinstellung", "Preset"); p("Kontrast", "Contrast"); p("Schwarzweiß", "Black and white"); p("Lebendig", "Vivid"); p("Blass", "Pale"); p("Kontrastreich", "High contrast"); p("Symbol", "Icon"); p("Abgerundet", "Rounded"); p("Raute", "Diamond"); p("Weltkarten-Einstellungen", "World map settings"); p("Minimap-Einstellungen", "Minimap settings"); p("Stil", "Style"); p("Zahlen", "Numbers"); p("Balken", "Bar"); p("Nach Zustand", "By condition"); p("Gold", "Gold"); p("Farben", "Colors"); p("Mit Beschriftung", "With label"); p("Auch bei voller Haltbarkeit", "Also at full durability"); p("Neuwertig", "Pristine"); p("Leicht beschädigt", "Slightly damaged"); p("Stark beschädigt", "Severely damaged"); p("Fast kaputt", "Nearly broken"); p("Kaputt", "Broken"); p("Himmel", "Sky"); p("Dein eigener Himmel: Himmelsfarbe oder Regenbogen, Abendrot, Sterne und Wolkenfarbe. Nacht, Regen und Gewitter dunkeln die Farben weiter ab. Nur du siehst ihn.", "Your own sky: sky color or rainbow, sunset, stars and cloud color. Night, rain and thunder darken the colors further. Only you see it."); p("Himmelsfarbe", "Sky color"); p("Wie im Spiel", "Like the game"); p("Eigene Farbe", "Own color"); p("Regenbogen", "Rainbow"); p("Morgen- und Abendrot", "Sunrise and sunset"); p("Abendrot", "Sunset"); p("Helligkeit der Sterne", "Star brightness"); p("Sterne", "Stars"); p("Sterne auch am Tag", "Stars in the daytime"); p("Wolken", "Clouds"); p("Wolkenfarbe", "Cloud color"); p("Zeigt im Tooltip von Werkzeugen, Waffen und Rüstung, wie viel Haltbarkeit noch übrig ist, auch ohne F3 + H.", "Shows in the tooltip of tools, weapons and armor how much durability is left, also without F3 + H."); p("Prozent zeigen", "Show percent"); p("Nach Zustand einfärben", "Color by condition"); p("Nur mit Umschalt", "Only with Shift"); p("Feine Größe", "Fine size"); p("Helligkeit der Höhle", "Cave brightness"); p("Relief", "Relief"); p("Blumen zeigen", "Show flowers"); p("Aussehen", "Look"); p("Rahmen", "Frame"); p("Hell", "Light"); p("Ohne", "None"); p("Pfeilgröße", "Arrow size"); p("Pfeilfarbe", "Arrow color"); p("Echte Uhrzeit", "Real time"); p("echt", "real"); p("Punktgröße", "Dot size"); p("Höhenbereich", "Height range"); p("64 Blöcke", "64 blocks"); p("Auf der Minimap", "On the minimap"); p("Ferne am Rand", "Far ones at the edge"); p("Größe der Schildchen", "Badge size"); p("Sichtweite in der Welt", "Range in the world"); p("Entfernung anzeigen", "Show distance"); p("Dauer", "Duration"); p("Farbe der Spur", "Trail color"); p("Breite", "Width"); p("Dünn", "Thin"); p("Dick", "Thick"); p("Zoom beim Öffnen", "Zoom when opening"); p("Wie zuletzt", "As last time"); p("Zoom mit dem Rad", "Wheel zoom"); p("Fein", "Fine"); p("Leiste mit Koordinaten", "Coordinate bar"); p("Chunk in der Leiste", "Chunk in the bar"); p("Chunk unter der Maus", "Chunk under the mouse"); p("Wegpunktfenster offen", "Waypoint panel open"); p("Grau", "Grey"); p("Spielernamen", "Player names"); p("Ausgeblendet", "Hidden"); p("Zeigt das Feuer vor deinen Augen weiter unten oder blendet es ganz aus.", "Shows the fire in front of your eyes lower or hides it completely."); p("Hält den Schild weiter unten oder blendet ihn ganz aus, damit er weniger verdeckt - auch beim Blocken.", "Holds the shield lower or hides it completely so it covers less, also while blocking."); p("Klicken: auf deine Karte", "Click: add to your map"); p("Auf die Karte", "Add to map"); p("Auf deiner Karte:", "Added to your map:"); p("Schon auf deiner Karte:", "Already on your map:"); p("Besseres Gras", "Better grass"); p("Erz-Umrandung", "Ore outlines"); p("Grasblöcke, Pfade, Podsol, Myzel und Nylium sehen an den Seiten aus wie oben. Beim Umschalten werden die Grafiken neu geladen.", "Grass blocks, paths, podzol, mycelium and nylium look on their sides like on top. Switching reloads the textures."); p("Jedes Erz bekommt einen Rand in seiner Farbe und kräftigere Brocken. Beim Umschalten werden die Grafiken neu geladen.", "Every ore gets a border in its color and brighter nuggets. Switching reloads the textures."); p("Biomgrenzen", "Biome borders"); p("Norden oben festhalten", "Lock north up"); p("Köpfe", "Heads"); p("Mit Tab", "With Tab"); p("Immer", "Always"); p("Nie", "Never"); p("Wesen zeigen", "Show entities"); p("Ziehen: verschieben. Rad: Zoom. Leertaste: zu dir. Rechtsklick: Menü. Tab: Köpfe.", "Drag: move. Wheel: zoom. Space: back to you. Right click: menu. Tab: heads."); p("Helligkeit", "Brightness"); p("Frei", "Free"); p("Chunk-Gitter", "Chunk grid"); p("Schleim-Chunks", "Slime chunks"); p("Alles andere", "Everything else"); p("Köpfe statt Punkte", "Heads instead of dots"); p("Spur", "Trail"); p("Wegpunktnamen", "Waypoint names"); p("Position ändern", "Change position"); p("Minimap verschieben", "Move minimap"); p("Zieh die Minimap an die gewünschte Stelle.", "Drag the minimap where you want it."); p("Verkleinern", "Zoom out"); p("Vergrößern", "Zoom in"); p("Ziehen: verschieben. Rad: Zoom. Leertaste: zu dir. Rechtsklick: Menü.", "Drag: move. Wheel: zoom. Space: back to you. Right click: menu."); p("Nächste Dimension", "Next dimension"); p("Karte als Bild speichern", "Save the map as an image"); p("Noch nichts zu speichern.", "Nothing to save yet."); p("Gespeichert:", "Saved:"); p("Im Chat teilen", "Share in chat"); p("Einblenden", "Show"); p("Karte der Umgebung mit Radar, Höhlenansicht und Wegpunkten. M Weltkarte, B neuer Punkt, U Punkteliste, I und O Zoom, Z vergrößern.", "A map of your surroundings with radar, cave view and waypoints. M world map, B new point, U point list, I and O zoom, Z enlarge."); p("Die ganze erkundete Welt auf der Taste M: verschieben, weich zoomen, per Rechtsklick Wegpunkte setzen und teleportieren.", "The whole explored world on key M: pan, zoom smoothly, set waypoints and teleport by right-clicking."); p("Eckig", "Square"); p("Rund", "Round"); p("Himmelsrichtungen", "Compass letters"); p("Höhlen unter Tage", "Cave view underground"); p("Karte", "Map"); p("Angaben", "Info"); p("Radar", "Radar"); p("Wegpunkte", "Waypoints"); p("Biom", "Biome"); p("Blocklicht", "Block light"); p("Monster", "Monsters"); p("Tiere", "Animals"); p("Gegenstände", "Items"); p("Radar auch auf Servern", "Radar on servers too"); p("In der Welt zeigen", "Show in the world"); p("Punkt beim Tod", "Point on death"); p("Licht", "Light"); p("Ost", "East"); p("Wegpunkt", "Waypoint"); p("Speichern", "Save"); p("Neuer Punkt", "New point"); p("Noch keine Wegpunkte. Mit B setzt du einen.", "No waypoints yet. Press B to add one."); p("Zu mir", "Go to me"); p("Höhle", "Cave"); p("Oberfläche", "Surface"); p("Höhe", "Height"); p("Ziehen: verschieben   Rad: Zoom   Leertaste: zu dir   Rechtsklick: Menü", "Drag: move   Wheel: zoom   Space: back to you   Right click: menu"); p("Teleportieren", "Teleport"); p("Bearbeiten", "Edit"); p("Löschen", "Delete"); p("Wegpunkt hier", "Waypoint here"); p("Koordinaten kopieren", "Copy coordinates"); p("Todespunkt", "Death point"); p("Sättigung und Erschöpfung auf der Hungerleiste, Vorschau für Hunger und Leben beim Halten von Essen und die Werte im Tooltip.", "Saturation and exhaustion on the hunger bar, a preview of hunger and health while holding food, and the values in tooltips."); p("Sättigung", "Saturation"); p("Erschöpfung", "Exhaustion"); p("Vorschau der Heilung", "Health preview"); p("Tooltip nur mit Umschalt", "Tooltip only with Shift"); p("Weltkarte", "World map"); p("Karte der Umgebung in einer Ecke, mit Koordinaten und deinen Wegpunkten (Taste B setzt einen).", "A map of your surroundings in a corner, with coordinates and your waypoints (key B adds one)."); p("Die ganze erkundete Welt auf der Taste M: verschieben, zoomen, Wegpunkte setzen.", "The whole explored world on key M: pan, zoom and set waypoints."); p("Ecke", "Corner"); p("Dreht sich mit", "Rotates with you"); p("Ziehen: verschieben   Rad: Zoom   Leertaste: zu dir   Rechtsklick: Wegpunkt setzen / entfernen", "Drag: move   Wheel: zoom   Space: back to you   Right click: add / remove waypoint"); p("Klein", "Small"); p("Groß", "Large"); p("3D-Skins", "3D skins"); p("Die zweite Skin-Schicht (Hut, Jacke, Ärmel, Hosenbeine) bekommt Dicke, bei dir und anderen Spielern in der Nähe.", "Gives the outer skin layer (hat, jacket, sleeves, trouser legs) depth, for you and players nearby."); p("Chat-Köpfe", "Chat heads"); p("Vor Chatnachrichten steht der Kopf des Spielers, der sie geschrieben hat.", "Shows the head of the player in front of their chat messages."); p("Vorschau beim Essen", "Preview while eating"); p("Werte im Tooltip", "Values in tooltips"); p("Shulker-Vorschau", "Shulker preview");
        p("Zeigt die Sättigung auf der Hungerleiste, was Essen in der Hand auffüllen würde, und die Werte im Tooltip.", "Shows saturation on the hunger bar, what the food in your hand would restore and the values in tooltips.");
        p("Fährst du über eine Shulkerkiste, siehst du ihren Inhalt als Raster. Die Enderkiste zeigt den Stand vom letzten Öffnen.", "Hover a shulker box to see its contents as a grid. The ender chest shows what it held when you last opened it."); p("Schnellleiste", "Hotbar"); p("Kacheln", "Tiles"); p("Leiste", "Bar"); p("Schlicht", "Minimal"); p("Inventar, Kisten, andere Behälter und die Schnellleiste im dunklen Design des DeuClients, mit runden Ecken und deiner Themefarbe.", "Inventory, chests, other containers and the hotbar in the dark DeuClient design, with round corners and your theme color.");
        p("Item Physics", "Item Physics"); p("Gegenstände auf dem Boden liegen realistisch: flache Items legen sich hin, Blöcke stehen ruhig, in der Luft und im Wasser taumeln sie.", "Dropped items lie on the ground: flat items lie flat, blocks stand still, in air and water they tumble.");
        p("Drehung in der Luft", "Spin in the air"); p("Flache Items liegen flach", "Flat items lie flat"); p("Langsam", "Slow"); p("Normal", "Normal"); p("Schnell", "Fast");
        p("Kreuz", "Cross"); p("Punkt", "Dot"); p("Kreuz + Punkt", "Cross + dot"); p("Kreis", "Circle"); p("Pfeil", "Arrow");
        p("Weiß", "White"); p("Violett", "Violet"); p("Grün", "Green"); p("Rot", "Red"); p("Rosa", "Pink"); p("Bernstein", "Amber");
        p("Hintergrund", "Background");
        p("Eigener Hintergrund in allen Menüs: verschwommenes Welt-Panorama oder DeuClient-Animation.", "Custom background in all menus: blurred world panorama or DeuClient animation.");
        p("Welt-Panorama (aus = DeuClient-Animation)", "World panorama (off = DeuClient animation)");
        p("Goldpartikel", "Gold particles");
        p("Pause-Menü", "Pause menu"); p("DeuClient-Overlay, Schriftzug und Mod-Menü-Button im Pause-Menü.", "DeuClient overlay, logo and mod menu button in the pause menu.");
        p("Fenstertitel", "Window title"); p("\"DeuClient - Minecraft <Version>\" als Fenstertitel.", "\"DeuClient - Minecraft <version>\" as the window title.");
        // Glass-Mods
        p("Frei verschiebbares HUD: Koordinaten, FPS, Ping, Rüstung, Trank-Timer, Tasten, Kompass.", "Freely movable HUD: coordinates, FPS, ping, armor, potion timers, keys, compass.");
        p("Zeigt deinen Discord-Call, Mitglieder, Mute/Deafen und Benachrichtigungen ingame.", "Shows your Discord call, members, mute/deafen and notifications in game.");
        p("Zeigt bei /invsee sofort Kristalle, Totems, XP-Flaschen und die schwächste Rüstung des Gegners.", "Shows crystals, totems, XP bottles and the weakest armor of the opponent right away on /invsee.");
        p("HUD-Editor öffnen", "Open HUD editor"); p("Discord-Menü öffnen", "Open Discord menu");
        p("Akzentfarbe", "Accent color"); p("Deckkraft", "Opacity"); p("Vanilla-Effektanzeige ausblenden", "Hide vanilla effect display");
        p("Call-HUD anzeigen", "Show call HUD"); p("HUD-Position", "HUD position"); p("Nur sprechende Mitglieder", "Only speaking members");
        p("Benachrichtigungen", "Notifications"); p("HUD-Deckkraft", "HUD opacity"); p("Automatisch verbinden", "Connect automatically");
        p("Anzeigen bei", "Show on"); p("Nur /invsee", "Only /invsee"); p("Jedem Container", "Any container");
        p("Extras (Goldäpfel, Perlen, Obsidian …)", "Extras (golden apples, pearls, obsidian ...)");

        // HUD-Anzeigen
        p("Größe", "Size"); p("Koordinaten", "Coordinates"); p("Kompass", "Compass"); p("Effekte", "Effects"); p("Tempo", "Speed");
        p("Rüstung", "Armor"); p("Uhrzeit", "Clock"); p("Tasten", "Keys");
        p("Zeigt deine Koordinaten und Blickrichtung.", "Shows your coordinates and facing direction.");
        p("Zeigt die Bilder pro Sekunde mit Diagramm.", "Shows frames per second with a graph.");
        p("Zeigt deinen Ping zum Server.", "Shows your ping to the server.");
        p("Spotify im Spiel: Playlists, Suche, Songtexte in der Welt und gemeinsames Hören. Öffnen mit Strg + M.", "Spotify in the game: playlists, search, lyrics in the world and listening together. Open with Ctrl + M."); p("Client-Farbe", "Client color");
        p("Zeigt deine Geschwindigkeit.", "Shows your speed.");
        p("Kompassleiste mit Himmelsrichtungen.", "Compass bar with cardinal directions.");
        p("Zeigt die Uhrzeit und die Spielzeit.", "Shows the time and the in-game time.");
        p("Zeigt aktive Effekte mit Zeitbalken.", "Shows active effects with time bars.");
        p("Zeigt deine Rüstung und das Werkzeug in der Hand mit Haltbarkeit.", "Shows your armor and the tool in your hand with durability.");
        p("Zeigt gedrückte Tasten und Klicks pro Sekunde.", "Shows pressed keys and clicks per second.");
        p("Gemeinsame Einstellungen aller HUD-Anzeigen: Farbe, Deckkraft und der Editor zum Verschieben.", "Shared settings of all HUD displays: color, opacity and the editor to move them.");
        p("Gradzahl", "Degrees"); p("Diagramm", "Graph"); p("Zeitbalken", "Time bars"); p("Einheit", "Unit"); p("Blöcke/s", "Blocks/s");
        p("Anzeige", "Display"); p("Prozent", "Percent"); p("Haltbarkeit", "Durability"); p("Aus", "Off"); p("An", "On");
        p("Werkzeug", "Tool"); p("Spielzeit", "In-game time"); p("Sekunden", "Seconds"); p("Nachkommastellen", "Decimals");
        p("Eine", "One"); p("Blickrichtung", "Facing"); p("Maustasten", "Mouse buttons"); p("Leertaste", "Space bar"); p("Klicks/Sek.", "Clicks/sec");
        // Discord / Scout
        p("Hintergrund", "Background"); p("GUI-Größe", "GUI size"); p("Feinschritt", "Fine step");
        p("Stellt die Größe der Oberfläche stufenlos ein, zum Beispiel 2,53x.", "Sets the interface size in decimals, for example 2.53x.");
        p("HUD bearbeiten", "Edit HUD"); p("Mit Rand", "With border"); p("Nur Schwarz", "Black only"); p("Transparenz", "Transparency");
        p("Position verschieben", "Move position"); p("Fertig", "Done"); p("Zurücksetzen", "Reset"); p("KATEGORIEN", "CATEGORIES");
        p("Ziehen zum Verschieben, Mausrad ändert die Größe", "Drag to move, mouse wheel changes the size");
        p("Darstellung", "Appearance"); p("Inhalt", "Content"); p("Auf alle übertragen", "Apply to all"); p("Übertragen", "Applied");
        p("Themefarbe", "Theme color"); p("Farbton", "Hue"); p("Wie Launcher", "Same as launcher"); p("Blau", "Blue"); p("Violett", "Purple");
        p("Rot", "Red"); p("Orange", "Orange"); p("Gelb", "Yellow"); p("Pink", "Pink"); p("Türkis", "Teal"); p("Weiß", "White"); p("Eigene", "Custom");
        p("Färbt Menüs, HUD und Logo des DeuClients in deiner Farbe.", "Colors the DeuClient menus, HUD and logo in your color.");
        p("Kristalle", "Crystals"); p("Totems", "Totems"); p("XP-Flaschen", "XP bottles"); p("RÜSTUNG", "ARMOR");
        p("Keine Rüstung gefunden", "No armor found"); p("schwächstes Teil markiert", "weakest piece marked");
        p("Verbinden", "Connect"); p("Trennen", "Disconnect"); p("Stumm", "Muted"); p("Mikrofon", "Microphone"); p("Taub", "Deafened");
        p("Ton", "Sound"); p("Auflegen", "Hang up"); p("Aktualisieren", "Refresh"); p("IM CALL", "IN CALL");
        p("Kein Sprachkanal", "No voice channel"); p("Lade Server…", "Loading servers…"); p("Lade Kanäle…", "Loading channels…");
        p("Keine Sprachkanäle", "No voice channels"); p("Tritt einem Kanal bei, um ihn hier zu sehen.", "Join a channel to see it here.");
        p("Beitreten", "Join"); p("(du)", "(you)"); p("weitere", "more");
        p("Zurücksetzen", "Reset"); p("Anzeigen per Maus anordnen", "Arrange displays with the mouse");
        p("um sie anzupassen.", "to adjust them.");
        p("Namensicon", "Name icon");
        p("Zeigt das DeuClient-Icon neben den Namen aller Spieler, die den DeuClient nutzen - über dem Kopf und in der Tab-Liste.", "Shows the DeuClient icon next to the names of all players using the DeuClient - above the head and in the tab list.");
        p("Eigene", "Custom"); p("Leeren", "Clear"); p("Kreuz als Vorlage", "Cross as template"); p("Fertig", "Done");
        p("Form zeichnen", "Draw shape"); p("Fadenkreuz zeichnen", "Draw crosshair"); p("Klicken und ziehen zum Malen", "Click and drag to paint"); p("Vorschau", "Preview");
        p("Oben links", "Top left"); p("Oben rechts", "Top right"); p("Unten links", "Bottom left"); p("Unten rechts", "Bottom right");
    }

    /** true, wenn Minecraft auf Deutsch steht; sonst werden die Texte englisch angezeigt */
    public static boolean german() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.options.languageCode == null) return true;
        return mc.options.languageCode.toLowerCase(Locale.ROOT).startsWith("de");
    }

    /** Uebersetzt einen deutschen Text passend zur Minecraft-Sprache (unbekannte Texte bleiben unveraendert) */
    public static String t(String de) {
        if (de == null || de.isEmpty() || german()) return de;
        String en = EN.get(de);
        if (en != null) return en;
        Matcher m = RULE_VISIBLE.matcher(de);
        if (m.matches()) return "visible · " + m.group(1) + " online";
        m = RULE_VERSION.matcher(de);
        if (m.matches()) return "DeuClient " + m.group(1) + " · Right Shift: Mod menu";
        if (de.endsWith(REPLACED)) return t(de.substring(0, de.length() - REPLACED.length())) + " Off because another mod for this is already installed.";
        m = RULE_HOTKEY.matcher(de);
        if (m.matches()) return t(m.group(1)) + " Key: " + m.group(2).replace("Strg", "Ctrl");
        return de;
    }
}

package eu.deusmp.deucore;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Himmel aus Resourcepacks im OptiFine-Format: liest {@code optifine/sky/world0|world-1|world1/*.properties}, rechnet
 * pro Bild aus, wie stark es gerade zu sehen ist (Uhrzeit, Ein- und Ausblenden, Wetter) und liefert Drehung und Mischart.
 * Gezeichnet wird in {@link SkyPackDraw}. Ein Bild ist ein Himmelswuerfel aus 3 mal 2 Feldern.
 */
public final class SkyPacks {
    private SkyPacks() {}

    /** Mischarten wie bei OptiFine */
    public static final int ALPHA = 0, ADD = 1, SUBTRACT = 2, MULTIPLY = 3, DODGE = 4, BURN = 5, SCREEN = 6, REPLACE = 7, OVERLAY = 8;
    private static final String[] BLENDS = {"alpha", "add", "subtract", "multiply", "dodge", "burn", "screen", "replace", "overlay"};

    public static final class Layer {
        public Identifier texture;
        public int blend = ADD;
        /** Zeiten in Ticks 0..23999 (0 = 6:00 Uhr), -1 = nicht gesetzt */
        int startFadeIn = -1, endFadeIn = -1, startFadeOut = -1, endFadeOut = -1;
        public boolean rotate;
        public float speed = 1f;
        /** Achse im Himmel-Koordinatensystem (schon umgerechnet) */
        public float[] axis = {1f, 0f, 0f};
        boolean clear = true, rain, thunder;
        int number;
        String name;
    }

    /** die Packs, aus denen gelesen wurde: nach jedem Neuladen sind es andere (der Manager selbst bleibt derselbe) */
    private static List<PackResources> loadedFor = List.of();
    private static String loadedDimension = "";
    private static List<Layer> loaded = List.of();

    /** Alle Himmel-Ebenen dieser Dimension aus den aktiven Resourcepacks, in der Reihenfolge der Dateinummern */
    public static List<Layer> layers(String dimension) {
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        List<PackResources> packs = rm.listPacks().toList();
        if (packs.equals(loadedFor) && dimension.equals(loadedDimension)) return loaded;
        loadedFor = packs;
        loadedDimension = dimension;
        loaded = load(rm, dimension);
        return loaded;
    }

    /** "world0", "world-1" oder "world1" aus dem Namen der Dimension */
    public static String folder(String dimensionName) {
        if (dimensionName.contains("the_nether")) return "world-1";
        if (dimensionName.contains("the_end")) return "world1";
        return "world0";
    }

    private static List<Layer> load(ResourceManager rm, String dimension) {
        List<Layer> out = new ArrayList<>();
        try {
            String base = "optifine/sky/" + dimension;
            Map<Identifier, Resource> found = rm.listResources(base, id -> id.getPath().endsWith(".properties"));
            for (Map.Entry<Identifier, Resource> e : found.entrySet()) {
                Layer layer = parse(rm, e.getKey(), e.getValue());
                if (layer != null) out.add(layer);
            }
        } catch (RuntimeException ex) {
            DeuCore.LOGGER.warn("[Himmel] Himmel-Packs lesen fehlgeschlagen: {}", ex.toString());
        }
        out.sort(Comparator.<Layer>comparingInt(l -> l.number).thenComparing(l -> l.name));
        if (!out.isEmpty()) DeuCore.LOGGER.info("[Himmel] {} Himmel-Ebenen aus Resourcepacks ({})", out.size(), dimension);
        return List.copyOf(out);
    }

    private static Layer parse(ResourceManager rm, Identifier file, Resource resource) {
        Properties p = new Properties();
        try (InputStream in = resource.open()) {
            p.load(in);
        } catch (Exception ex) {
            return null;
        }
        String path = file.getPath();
        int slash = path.lastIndexOf('/');
        String dir = slash < 0 ? "" : path.substring(0, slash + 1);
        String fileName = path.substring(slash + 1);
        String stem = fileName.substring(0, fileName.length() - ".properties".length());

        Layer l = new Layer();
        l.name = stem;
        l.number = number(stem);

        String source = p.getProperty("source", stem + ".png").trim();
        l.texture = source(file.getNamespace(), dir, source);
        if (l.texture == null || rm.getResource(l.texture).isEmpty()) return null;

        l.blend = blend(p.getProperty("blend", "add").trim());
        l.startFadeIn = time(p.getProperty("startFadeIn"));
        l.endFadeIn = time(p.getProperty("endFadeIn"));
        l.startFadeOut = time(p.getProperty("startFadeOut"));
        l.endFadeOut = time(p.getProperty("endFadeOut"));
        if (l.startFadeOut < 0 && l.endFadeIn >= 0 && l.startFadeIn >= 0 && l.endFadeOut >= 0) {
            l.startFadeOut = wrap(l.endFadeOut - duration(l.startFadeIn, l.endFadeIn));
        }
        l.rotate = Boolean.parseBoolean(p.getProperty("rotate", "false").trim());
        l.speed = number(p.getProperty("speed"), 1f);
        float[] a = axis(p.getProperty("axis"));
        // im Pack gelten Welt-Achsen (z zeigt zum Himmelspol); der Himmel ist um 90 Grad gedreht gezeichnet
        l.axis = new float[]{a[2], a[1], -a[0]};

        String weather = p.getProperty("weather", "clear");
        l.clear = l.rain = l.thunder = false;
        for (String w : weather.trim().split("\\s+")) {
            switch (w.toLowerCase()) {
                case "clear" -> l.clear = true;
                case "rain" -> l.rain = true;
                case "thunder" -> l.thunder = true;
                default -> {
                }
            }
        }
        if (!l.clear && !l.rain && !l.thunder) l.clear = true;
        return l;
    }

    private static int number(String stem) {
        int end = stem.length();
        int start = end;
        while (start > 0 && Character.isDigit(stem.charAt(start - 1))) start--;
        if (start == end) return Integer.MAX_VALUE;
        try {
            return Integer.parseInt(stem.substring(start));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    /** "name.png", "./name.png", "ns:path.png" oder "assets/ns/path.png" */
    private static Identifier source(String namespace, String dir, String source) {
        try {
            if (source.startsWith("assets/")) {
                String rest = source.substring("assets/".length());
                int i = rest.indexOf('/');
                if (i > 0) return Identifier.fromNamespaceAndPath(rest.substring(0, i), rest.substring(i + 1));
            }
            if (source.startsWith("~/")) return Identifier.fromNamespaceAndPath("minecraft", "optifine/" + source.substring(2));
            int colon = source.indexOf(':');
            if (colon > 0) return Identifier.fromNamespaceAndPath(source.substring(0, colon), source.substring(colon + 1));
            if (source.startsWith("./")) source = source.substring(2);
            return Identifier.fromNamespaceAndPath(namespace, dir + source);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int blend(String name) {
        for (int i = 0; i < BLENDS.length; i++) if (BLENDS[i].equalsIgnoreCase(name)) return i;
        return ADD;
    }

    private static float number(String text, float fallback) {
        if (text == null) return fallback;
        try {
            return Float.parseFloat(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static float[] axis(String text) {
        float[] def = {0f, 0f, 1f};
        if (text == null) return def;
        String[] parts = text.trim().split("\\s+");
        if (parts.length != 3) return def;
        try {
            float[] a = {Float.parseFloat(parts[0]), Float.parseFloat(parts[1]), Float.parseFloat(parts[2])};
            return a[0] == 0 && a[1] == 0 && a[2] == 0 ? def : a;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** "6:30" oder "06:30:00" in Ticks, 6:00 Uhr ist Tick 0; -1 bei Fehler */
    private static int time(String text) {
        if (text == null) return -1;
        String[] parts = text.trim().split(":");
        if (parts.length < 2) return -1;
        try {
            int hour = Integer.parseInt(parts[0].trim()), minute = Integer.parseInt(parts[1].trim());
            int second = parts.length > 2 ? Integer.parseInt(parts[2].trim()) : 0;
            hour -= 6;
            if (hour < 0) hour += 24;
            return wrap(Math.round(hour * 1000f + minute * 1000f / 60f + second * 1000f / 3600f));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static int wrap(int t) {
        t %= 24000;
        return t < 0 ? t + 24000 : t;
    }

    private static int duration(int from, int to) {
        int d = to - from;
        return d < 0 ? d + 24000 : d;
    }

    private static boolean between(int t, int from, int to) {
        if (from <= to) return t >= from && t <= to;
        return t >= from || t <= to;
    }

    /** Wie stark die Ebene zur Uhrzeit {@code time} (0..23999) bei diesem Wetter zu sehen ist, 0 bis 1 */
    public static float brightness(Layer l, int time, float rain, float thunder) {
        float position;
        if (l.startFadeIn < 0 || l.endFadeIn < 0 || l.endFadeOut < 0 || l.startFadeOut < 0) {
            position = 1f;
        } else if (between(time, l.startFadeIn, l.endFadeIn)) {
            int len = duration(l.startFadeIn, l.endFadeIn);
            position = len <= 0 ? 1f : duration(l.startFadeIn, time) / (float) len;
        } else if (between(time, l.endFadeIn, l.startFadeOut)) {
            position = 1f;
        } else if (between(time, l.startFadeOut, l.endFadeOut)) {
            int len = duration(l.startFadeOut, l.endFadeOut);
            position = len <= 0 ? 0f : 1f - duration(l.startFadeOut, time) / (float) len;
        } else {
            position = 0f;
        }
        float clear = 1f - rain, rainOnly = Math.max(0f, rain - thunder);
        float weather = (l.clear ? clear : 0f) + (l.rain ? rainOnly : 0f) + (l.thunder ? thunder : 0f);
        return Math.max(0f, Math.min(1f, position * Math.max(0f, Math.min(1f, weather))));
    }

    /** Drehung der Ebene in Grad: Tageszeit mal Tempo, bei krummem Tempo kommt ein Anteil pro Tag dazu */
    public static float angle(Layer l, long clock, float celestial) {
        float start = 0f;
        if (l.speed != Math.round(l.speed)) {
            long day = (clock + 18000L) / 24000L;
            double perDay = l.speed % 1.0f;
            start = (float) ((day * perDay) % 1.0);
        }
        return 360f * (start + celestial * l.speed);
    }
}

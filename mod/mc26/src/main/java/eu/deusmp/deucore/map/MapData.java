package eu.deusmp.deucore.map;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.DeuCore;
import eu.deusmp.deucore.Tr;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Kartendaten fuer Minimap und Weltkarte: die Draufsicht aller erkundeten Bloecke in Kacheln von 256 x 256, gespeichert
 * je Welt (bzw. Server) und Dimension unter config/deucore-map, dazu eine Hoehlenschicht nur im Speicher und die
 * Wegpunkte. Gelesen werden nur geladene Chunks.
 */
public final class MapData {
    private MapData() {}

    public static final int SIZE = 256;
    private static final int NEW_PER_TICK = 10, REFRESH_PER_TICK = 4, CAVE_NEW_PER_TICK = 40, CAVE_REFRESH_PER_TICK = 4, MAX_REGIONS = 96;
    /** laenger als so viele Nanosekunden je Tick liest die Hoehlenansicht nicht ein */
    private static final long CAVE_BUDGET = 5_000_000;
    private static final long SAVE_MS = 30_000;
    public static final int UNKNOWN_HEIGHT = Integer.MIN_VALUE;
    public static final int[] COLORS = {0xFFFF5A5A, 0xFFFFB640, 0xFFF4E04D, 0xFF5CE07A, 0xFF4DD2FF, 0xFF5B7CFF, 0xFFB57BFF, 0xFFFF7FD1};

    public static final class Waypoint {
        public String name;
        public int x, y, z, color;
        public String dimension;
        public boolean hidden, death;
        /** Symbol im Schildchen (Name eines Icons, siehe WaypointEditScreen.ICONS); leer: der Anfangsbuchstabe */
        public String icon = "";
        /** Form des Schildchens: 0 abgerundet, 1 Kreis, 2 Raute */
        public int shape;
    }

    public static final class Region {
        public final int x, z;
        public final Identifier texture;
        private final NativeImage image;
        /** dieselben Farben wie im Bild, schnell zu lesen */
        private final int[] colors = new int[SIZE * SIZE];
        /** Biom je Block, 0 = unbekannt; sonst die Stelle in BIOMES plus eins */
        private final short[] biomes = new short[SIZE * SIZE];
        /** Biomgrenzen als Bild fuer die Weltkarte, erst bei Bedarf */
        private Identifier borderTexture;
        private DynamicTexture borderHandle;
        private NativeImage borderImage;
        private boolean bordersChanged = true;
        private long bordersAt;
        private final DynamicTexture handle;
        private boolean changed, unsaved;
        private long used;

        private Region(int x, int z, Identifier texture, NativeImage image, DynamicTexture handle) {
            this.x = x;
            this.z = z;
            this.texture = texture;
            this.image = image;
            this.handle = handle;
        }

        /** vor dem Zeichnen: geaenderte Bildpunkte auf die Grafikkarte bringen */
        public void upload() {
            if (!changed) return;
            changed = false;
            handle.upload();
        }
    }

    /** Eine Ansicht der Welt: die Oberflaeche einer Dimension (mit Ordner) oder die Hoehle um den Spieler (ohne) */
    public static final class Layer {
        private final Path folder;
        private final Map<Long, Region> regions = new LinkedHashMap<>();
        private final Map<Long, Boolean> missing = new HashMap<>();

        private Layer(Path folder) {
            this.folder = folder;
        }
    }

    private static final List<Waypoint> WAYPOINTS = new ArrayList<>();
    /** Namen aller auf dieser Karte gesehenen Biome */
    private static final List<String> BIOMES = new ArrayList<>();
    private static boolean biomesNew;
    private static ClientLevel level;
    private static Path root, waypointFile;
    private static Layer surface, cave, other;
    private static String dimension = "", otherDimension = "";
    private static int cursor, nearCursor, caveCursor, textures, caveY;
    /** seit dem Betreten der Welt schon eingelesene Chunks */
    private static final java.util.Set<Long> SCANNED = new java.util.HashSet<>(), CAVE_SCANNED = new java.util.HashSet<>();
    private static List<int[]> rings = List.of();
    private static int ringsRange = -1;
    private static boolean underground;
    /** bis dahin will die Weltkarte die Hoehlenansicht sehen, auch ueber Tage */
    private static long caveWanted;
    private static int painted;
    private static long savedAt;
    /** steigt, sobald sich ein Bildpunkt aendert */
    private static int revision;

    /** jeden Client-Tick: Welt wechseln, ein paar Chunks um den Spieler nachziehen, ab und zu speichern */
    static void tick(Minecraft mc) {
        if (mc.level != level) open(mc, mc.level);
        if (level == null || mc.player == null) return;
        step(mc.player.getX(), mc.player.getZ());
        // anders gemalt: alles Geladene noch einmal lesen
        DeuConfig cfg = DeuConfig.get();
        int look = cfg.mapRelief * 100 + cfg.caveBright * 10 + (cfg.mapFlowers ? 1 : 0);
        if (look != painted) {
            painted = look;
            SCANNED.clear();
            CAVE_SCANNED.clear();
        }
        int range = Math.max(2, Math.min(16, mc.options.renderDistance().get()));
        BlockPos at = mc.player.blockPosition();
        int centerX = at.getX() >> 4, centerZ = at.getZ() >> 4;
        List<int[]> around = around(range);
        // zuerst, was noch fehlt, vom Spieler aus nach aussen
        int fresh = 0;
        for (int i = 0; i < around.size() && fresh < NEW_PER_TICK; i++) {
            int cx = centerX + around.get(i)[0], cz = centerZ + around.get(i)[1];
            long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
            if (SCANNED.contains(key)) continue;
            LevelChunk chunk = ready(cx, cz);
            if (chunk == null) continue;
            scan(chunk, cx, cz, at.getY(), surface);
            SCANNED.add(key);
            fresh++;
        }
        // dann auffrischen: ganz nah oft, den Rest reihum
        for (int n = 0; n < REFRESH_PER_TICK; n++) {
            nearCursor = (nearCursor + 1) % 9;
            cursor = (cursor + 1) % around.size();
            int[] offset = n == 0 ? around.get(Math.min(nearCursor, around.size() - 1)) : around.get(cursor);
            int cx = centerX + offset[0], cz = centerZ + offset[1];
            LevelChunk chunk = ready(cx, cz);
            if (chunk != null) scan(chunk, cx, cz, at.getY(), surface);
        }
        // unter Tage: kein Himmelslicht und ueber dem Kopf kommt noch Erde
        // tief im Wasser zaehlt die Stelle ueber dem Wasser: im offenen Meer bleibt die Oberflaeche zu sehen
        BlockPos.MutableBlockPos head = at.above().mutable();
        for (int i = 0; i < 128 && !level.getBlockState(head).getFluidState().isEmpty(); i++) head.setY(head.getY() + 1);
        underground = !level.dimensionType().hasCeiling() && level.getBrightness(LightLayer.SKY, head) == 0
                && level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()) > head.getY() + 2;
        if (underground || System.currentTimeMillis() < caveWanted) caves(around, centerX, centerZ, at.getY());
        if (System.currentTimeMillis() - savedAt > SAVE_MS) {
            save();
            trim(surface, centerX >> 4, centerZ >> 4);
            trim(cave, centerX >> 4, centerZ >> 4);
        }
    }

    /**
     * Die Hoehlenansicht: alle geladenen Chunks vom Spieler nach aussen. Aendert sich seine Hoehe, wird in derselben
     * Reihenfolge neu gelesen und die alte Ansicht dabei ueberschrieben, statt erst alles zu leeren.
     */
    private static void caves(List<int[]> around, int centerX, int centerZ, int y) {
        int moved = Math.abs(y - caveY);
        if (moved > 4) {
            if (moved > 24) release(cave);
            CAVE_SCANNED.clear();
            caveY = y;
        }
        long end = System.nanoTime() + CAVE_BUDGET;
        int fresh = 0;
        for (int i = 0; i < around.size() && fresh < CAVE_NEW_PER_TICK && System.nanoTime() < end; i++) {
            int cx = centerX + around.get(i)[0], cz = centerZ + around.get(i)[1];
            long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
            if (CAVE_SCANNED.contains(key)) continue;
            LevelChunk chunk = loaded(cx, cz);
            if (chunk == null) continue;
            scanCave(chunk, cx, cz, caveY);
            // ohne Nachbarn fehlen die Waende am Rand: spaeter noch einmal
            if (ready(cx, cz) != null) CAVE_SCANNED.add(key);
            fresh++;
        }
        for (int n = 0; n < CAVE_REFRESH_PER_TICK && System.nanoTime() < end; n++) {
            caveCursor = (caveCursor + 1) % around.size();
            int cx = centerX + around.get(caveCursor)[0], cz = centerZ + around.get(caveCursor)[1];
            LevelChunk chunk = loaded(cx, cz);
            if (chunk != null) scanCave(chunk, cx, cz, caveY);
        }
    }

    /** die Weltkarte zeigt gerade die Hoehlenansicht: dann wird sie auch ueber Tage eingelesen */
    public static void wantCave() {
        caveWanted = System.currentTimeMillis() + 500;
    }

    /** alle Chunk-Abstaende bis zu dieser Weite, die naechsten zuerst */
    private static List<int[]> around(int range) {
        if (range != ringsRange) {
            List<int[]> all = new ArrayList<>();
            for (int dz = -range; dz <= range; dz++) {
                for (int dx = -range; dx <= range; dx++) all.add(new int[]{dx, dz});
            }
            all.sort(java.util.Comparator.comparingInt((int[] o) -> o[0] * o[0] + o[1] * o[1]).thenComparingDouble(o -> Math.atan2(o[1], o[0])));
            rings = all;
            ringsRange = range;
        }
        return rings;
    }

    /** @return der Chunk, wenn der Client ihn wirklich hat; level.hasChunk sagt dort immer ja */
    private static LevelChunk loaded(int cx, int cz) {
        return level.getChunkSource().getChunkNow(cx, cz);
    }

    /**
     * @return der Chunk, wenn auch alle Nachbarn geladen sind. Biom und Grasfarbe am Rand schauen in den Nachbarn; fehlt
     * er, kaemen dort falsche Grenzen und Streifen heraus.
     */
    private static LevelChunk ready(int cx, int cz) {
        LevelChunk chunk = loaded(cx, cz);
        if (chunk == null) return null;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (loaded(cx + dx, cz + dz) == null) return null;
            }
        }
        return chunk;
    }

    private static void open(Minecraft mc, ClientLevel next) {
        save();
        release(surface);
        release(cave);
        release(other);
        surface = null;
        cave = null;
        other = null;
        otherDimension = "";
        WAYPOINTS.clear();
        level = next;
        root = null;
        waypointFile = null;
        underground = false;
        revision++;
        TRAIL.clear();
        BIOMES.clear();
        biomesNew = false;
        Palette.clear();
        Sprites.clear();
        SCANNED.clear();
        CAVE_SCANNED.clear();
        if (next == null) return;
        String world;
        if (mc.getSingleplayerServer() != null) {
            world = "sp_" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
        } else {
            world = "mp_" + (mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "server");
        }
        root = FabricLoader.getInstance().getConfigDir().resolve("deucore-map").resolve(clean(world));
        dimension = clean(next.dimension().identifier().toString());
        surface = new Layer(root.resolve(dimension));
        cave = new Layer(null);
        waypointFile = root.resolve("waypoints.json");
        readNotes();
        try {
            if (Files.exists(waypointFile)) {
                Type list = new TypeToken<List<Waypoint>>() {}.getType();
                List<Waypoint> read = new Gson().fromJson(Files.readString(waypointFile, StandardCharsets.UTF_8), list);
                if (read != null) WAYPOINTS.addAll(read);
            }
        } catch (Exception e) {
            DeuCore.LOGGER.warn("Wegpunkte nicht gelesen: {}", e.toString());
        }
    }

    private static String clean(String name) {
        return name.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static void release(Layer layer) {
        if (layer == null) return;
        for (Region r : layer.regions.values()) release(r);
        layer.regions.clear();
        layer.missing.clear();
    }

    private static void release(Region region) {
        Minecraft.getInstance().getTextureManager().release(region.texture);
        if (region.borderTexture != null) Minecraft.getInstance().getTextureManager().release(region.borderTexture);
    }

    /* ---------------- Spur ---------------- */

    /** ein Punkt des Wegs mit seinem Zeitpunkt; jump = hierher teleportiert */
    public record Step(double x, double z, long time, boolean jump) {}

    private static final long[] TRAIL_TIMES = {5_000, 12_000, 30_000, 60_000};

    /** so lange bleibt die Spur */
    public static long trailMs() {
        return TRAIL_TIMES[Math.floorMod(DeuConfig.get().trailTime, TRAIL_TIMES.length)];
    }
    private static final List<Step> TRAIL = new ArrayList<>();

    /** alle halbe Bloecke ein Punkt der Spur; alte fallen heraus */
    private static void step(double x, double z) {
        long now = System.currentTimeMillis();
        long keep = trailMs();
        while (!TRAIL.isEmpty() && now - TRAIL.get(0).time() > keep) TRAIL.remove(0);
        if (TRAIL.isEmpty()) {
            TRAIL.add(new Step(x, z, now, true));
            return;
        }
        Step last = TRAIL.get(TRAIL.size() - 1);
        double far = Math.hypot(x - last.x(), z - last.z());
        if (far >= 0.5) TRAIL.add(new Step(x, z, now, far > 8));
    }

    /** der Weg der letzten Sekunden, aeltester Punkt zuerst */
    public static List<Step> trail() {
        return TRAIL;
    }

    private static void readNotes() {
        try {
            Path biomes = root.resolve("biomes.txt");
            if (Files.exists(biomes)) BIOMES.addAll(Files.readAllLines(biomes, StandardCharsets.UTF_8));
        } catch (IOException e) {
            DeuCore.LOGGER.warn("Biome nicht gelesen: {}", e.toString());
        }
    }

    private static void saveNotes() {
        if (root == null || !biomesNew) return;
        try {
            Files.createDirectories(root);
            Files.write(root.resolve("biomes.txt"), BIOMES, StandardCharsets.UTF_8);
            biomesNew = false;
        } catch (IOException e) {
            DeuCore.LOGGER.warn("Biome nicht gespeichert: {}", e.toString());
        }
    }

    /* ---------------- Ansichten ---------------- */

    /** Dimension, in der der Spieler ist (Ordnername) */
    public static String dimension() {
        return dimension;
    }

    /** "minecraft_the_nether" als Name zum Anzeigen: "The Nether" */
    public static String dimensionName(String dim) {
        String name = dim.startsWith("minecraft_") ? dim.substring("minecraft_".length()) : dim;
        StringBuilder out = new StringBuilder();
        for (String word : name.split("_")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    /** alle Dimensionen dieser Welt, von denen es eine Karte gibt, die aktuelle zuerst */
    public static List<String> dimensions() {
        List<String> found = new ArrayList<>();
        found.add(dimension);
        if (root != null && Files.isDirectory(root)) {
            try (Stream<Path> all = Files.list(root)) {
                all.filter(Files::isDirectory).map(p -> p.getFileName().toString()).filter(n -> !n.equals(dimension)).sorted().forEach(found::add);
            } catch (IOException e) {
                DeuCore.LOGGER.warn("Karten nicht aufgelistet: {}", e.toString());
            }
        }
        return found;
    }

    public static Layer surface(String dim) {
        if (root == null) return null;
        if (dim.equals(dimension)) return surface;
        if (!dim.equals(otherDimension)) {
            release(other);
            other = new Layer(root.resolve(dim));
            otherDimension = dim;
        }
        return other;
    }

    public static Layer cave() {
        return cave;
    }

    public static boolean underground() {
        return underground;
    }

    /** die Ansicht um den Spieler: unter Tage die Hoehle, sonst die Oberflaeche */
    public static Layer current() {
        return underground && DeuConfig.get().minimapCave ? cave : surface;
    }

    public static int revision() {
        return revision;
    }

    /* ---------------- Einlesen ---------------- */

    private static void scan(LevelChunk chunk, int cx, int cz, int eye, Layer layer) {
        Region region = region(layer, Math.floorDiv(cx, 16), Math.floorDiv(cz, 16), true);
        if (region == null) return;
        boolean roof = level.dimensionType().hasCeiling();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int ox = Math.floorMod(cx, 16) * 16, oz = Math.floorMod(cz, 16) * 16;
        LevelChunk above = loaded(cx, cz - 1);
        LevelChunk left = loaded(cx - 1, cz);
        // Hoehen der Spalte links davon, fuer das Relief
        int[] west = new int[16];
        for (int z = 0; z < 16; z++) west[z] = left == null ? UNKNOWN_HEIGHT : surface(left, pos, (cx << 4) - 1, (cz << 4) + z, roof, eye + 8);
        for (int x = 0; x < 16; x++) {
            int north = above == null ? UNKNOWN_HEIGHT : surface(above, pos, (cx << 4) + x, (cz << 4) - 1, roof, eye + 8);
            for (int z = 0; z < 16; z++) {
                int height = surface(chunk, pos, (cx << 4) + x, (cz << 4) + z, roof, eye + 8);
                int color = color(chunk, pos, (cx << 4) + x, height, (cz << 4) + z, north, west[z]);
                north = height;
                west[z] = height;
                biome(region, ox + x, oz + z, pos.set((cx << 4) + x, height, (cz << 4) + z), layer);
                if (color != 0) paint(layer, region, ox + x, oz + z, color);
            }
        }
    }

    private static void paint(Layer layer, Region region, int px, int pz, int color) {
        if (region.colors[pz * SIZE + px] == color) return;
        region.colors[pz * SIZE + px] = color;
        NativeImage image = region.image;
        image.setPixel(px, pz, color);
        region.changed = true;
        region.unsaved = layer.folder != null;
        revision++;
    }

    private static void biome(Region region, int px, int pz, BlockPos pos, Layer layer) {
        String name = level.getBiome(pos).getRegisteredName();
        int index = BIOMES.indexOf(name) + 1;
        if (index == 0) {
            BIOMES.add(name);
            index = BIOMES.size();
            biomesNew = true;
        }
        if (region.biomes[pz * SIZE + px] == index) return;
        region.biomes[pz * SIZE + px] = (short) index;
        region.bordersChanged = true;
        region.unsaved = layer.folder != null;
        revision++;
    }

    /** @return der Name des Bioms mit dieser Nummer, oder null */
    public static String biomeName(int index) {
        return index > 0 && index <= BIOMES.size() ? BIOMES.get(index - 1) : null;
    }

    /** @return das gemerkte Biom an dieser Stelle, oder null */
    public static String biomeAt(Layer layer, int x, int z) {
        return layer == null ? null : biomeName(new Reader(layer).biome(x, z));
    }

    /** die Biomgrenzen einer Kachel als halb durchsichtiges Bild */
    static Identifier borders(Layer layer, Region region) {
        if (region.borderTexture == null) {
            NativeImage image = new NativeImage(SIZE, SIZE, true);
            Identifier id = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "map/borders/" + textures++);
            DynamicTexture handle = new DynamicTexture(id::toString, image);
            Minecraft.getInstance().getTextureManager().register(id, handle);
            region.borderImage = image;
            region.borderTexture = id;
            region.borderHandle = handle;
            region.bordersAt = 0;
            region.bordersChanged = true;
        }
        if (region.bordersChanged && System.currentTimeMillis() - region.bordersAt > 700) {
            region.bordersChanged = false;
            region.bordersAt = System.currentTimeMillis();
            Reader reader = new Reader(layer);
            NativeImage out = region.borderImage;
            for (int pz = 0; pz < SIZE; pz++) {
                for (int px = 0; px < SIZE; px++) {
                    int own = region.biomes[pz * SIZE + px];
                    boolean edge = false;
                    if (own != 0) {
                        int wx = region.x * SIZE + px, wz = region.z * SIZE + pz;
                        int west = reader.biome(wx - 1, wz), north = reader.biome(wx, wz - 1);
                        edge = west != 0 && west != own || north != 0 && north != own;
                    }
                    out.setPixel(px, pz, edge ? 0xA0FFFFFF : 0);
                }
            }
            region.borderHandle.upload();
        }
        return region.borderTexture;
    }

    /** Hoehe des obersten sichtbaren Blocks; unter einer Decke (Nether) der erste Boden unter dem Spieler */
    private static int surface(LevelChunk chunk, BlockPos.MutableBlockPos pos, int x, int z, boolean roof, int eye) {
        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        if (roof) {
            y = Math.min(y, eye);
            for (int i = 0; i < 64 && !chunk.getBlockState(pos.set(x, y, z)).isAir(); i++) y--;
        }
        for (int i = 0; i < 64; i++) {
            BlockState state = chunk.getBlockState(pos.set(x, y, z));
            if (Palette.visible(level, state, pos) && !Palette.thin(level, state, pos)) break;
            y--;
        }
        return y;
    }

    /** Farbe mit Relief: heller, wo das Gelaende nach Norden und Westen abfaellt, dunkler im Schatten und in der Tiefe */
    private static int color(LevelChunk chunk, BlockPos.MutableBlockPos pos, int x, int y, int z, int north, int west) {
        BlockState state = chunk.getBlockState(pos.set(x, y, z));
        if (!Palette.visible(level, state, pos)) return 0;
        if (state.getFluidState().is(FluidTags.WATER)) return water(chunk, pos, x, y, z);
        float slope = 0;
        if (north != UNKNOWN_HEIGHT) slope += soft(y - north) * 0.24f;
        if (west != UNKNOWN_HEIGHT) slope += soft(y - west) * 0.13f;
        float height = Math.max(-0.18f, Math.min(0.2f, (y - 72) * 0.0032f));
        // die Texturen sind ohne Licht gemalt: etwas heller sieht es wie im Spiel bei Tag aus
        float relief = RELIEF[Math.floorMod(DeuConfig.get().mapRelief, RELIEF.length)];
        return shade(vivid(Palette.color(level, state, pos.set(x, y, z))), 1.19f + (slope + height) * relief);
    }

    private static final float[] RELIEF = {0f, 1f, 1.7f}, CAVE_LIGHT = {0.78f, 1f, 1.28f};

    /** etwas satter: gemittelte Texturfarben wirken auf der Karte sonst stumpf */
    private static int vivid(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int grey = (r * 3 + g * 6 + b) / 10;
        r = Math.max(0, Math.min(255, grey + (r - grey) * 9 / 8));
        g = Math.max(0, Math.min(255, grey + (g - grey) * 9 / 8));
        b = Math.max(0, Math.min(255, grey + (b - grey) * 9 / 8));
        return r << 16 | g << 8 | b;
    }

    /** Hoehenunterschied zwischen -1 und 1: schon eine Stufe ist gut zu sehen, Klippen werden nicht schwarz oder weiss */
    private static float soft(int difference) {
        return difference / (Math.abs(difference) + 0.9f);
    }

    /** Wasser: flach scheint der Grund durch, tief wird es satt und dunkel */
    private static int water(LevelChunk chunk, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        // die Farbe des Wassers selbst, auch wo Seegras oder Tang darin steht
        int water = Palette.color(level, Blocks.WATER.defaultBlockState(), pos.set(x, y, z));
        int deep = 1;
        while (deep < 32 && chunk.getBlockState(pos.set(x, y - deep, z)).getFluidState().is(FluidTags.WATER)) deep++;
        BlockState ground = chunk.getBlockState(pos);
        int floor = Palette.visible(level, ground, pos) ? Palette.color(level, ground, pos) : water;
        float cover = (float) (0.93 - 0.31 * Math.exp(-(deep - 1) / 4.0));
        return shade(vivid(mix(floor, water, cover)), 1.14f - Math.min(0.42f, deep * 0.022f));
    }

    private static int mix(int from, int to, float amount) {
        int r = (int) (((from >> 16) & 255) * (1 - amount) + ((to >> 16) & 255) * amount);
        int g = (int) (((from >> 8) & 255) * (1 - amount) + ((to >> 8) & 255) * amount);
        int b = (int) ((from & 255) * (1 - amount) + (to & 255) * amount);
        return r << 16 | g << 8 | b;
    }

    /* ---------------- Hoehle ---------------- */

    private static final int CAVE_UP = 3, CAVE_OPEN = 16, CAVE_DOWN = 36;
    /** nichts Offenes in der Naehe: Fels */
    private static final int ROCK = Integer.MAX_VALUE;
    private static final int ROCK_COLOR = 0xFF16181C, WALL_COLOR = 0xFF4A4E57, VOID_COLOR = 0xFF08090B;

    /**
     * Die Hoehle um die Hoehe des Spielers: der Boden jedes offenen Raums in seiner Farbe, mit Relief und je tiefer
     * desto dunkler; Fels ist dunkel, mit einer helleren Wand an seinem Rand.
     */
    private static void scanCave(LevelChunk chunk, int cx, int cz, int eye) {
        Region region = region(cave, Math.floorDiv(cx, 16), Math.floorDiv(cz, 16), true);
        if (region == null) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // Boeden samt einer Spalte ringsum aus den Nachbarn, fuer Waende und Relief
        int[] floors = new int[18 * 18];
        for (int dz = -1; dz <= 16; dz++) {
            for (int dx = -1; dx <= 16; dx++) {
                boolean outX = dx < 0 || dx > 15, outZ = dz < 0 || dz > 15;
                LevelChunk source = outX || outZ ? outX && outZ ? null : loaded(cx + (dx < 0 ? -1 : dx > 15 ? 1 : 0), cz + (dz < 0 ? -1 : dz > 15 ? 1 : 0)) : chunk;
                floors[(dz + 1) * 18 + dx + 1] = source == null ? ROCK : floor(source, pos, (cx << 4) + dx, (cz << 4) + dz, eye);
            }
        }
        int ox = Math.floorMod(cx, 16) * 16, oz = Math.floorMod(cz, 16) * 16;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int at = (z + 1) * 18 + x + 1, y = floors[at], color;
                if (y == ROCK) {
                    boolean wall = floors[at - 1] != ROCK || floors[at + 1] != ROCK || floors[at - 18] != ROCK || floors[at + 18] != ROCK;
                    color = wall ? WALL_COLOR : ROCK_COLOR;
                } else if (y == UNKNOWN_HEIGHT) {
                    color = VOID_COLOR;
                } else {
                    color = caveColor(chunk, pos, (cx << 4) + x, y, (cz << 4) + z, eye, floors[at - 18], floors[at - 1]);
                }
                paint(cave, region, ox + x, oz + z, color);
            }
        }
    }

    /** @return Hoehe des ersten Bodens in einem offenen Raum nahe der Hoehe eye, ROCK oder UNKNOWN_HEIGHT (zu tief) */
    private static int floor(LevelChunk chunk, BlockPos.MutableBlockPos pos, int x, int z, int eye) {
        boolean open = false;
        for (int y = eye + CAVE_UP; y >= eye - CAVE_DOWN; y--) {
            BlockState state = chunk.getBlockState(pos.set(x, y, z));
            if (state.isAir() || state.getFluidState().isEmpty() && Palette.thin(level, state, pos)) {
                open = true;
            } else if (open) {
                return y;
            } else if (y < eye - CAVE_OPEN) {
                return ROCK;
            }
        }
        return open ? UNKNOWN_HEIGHT : ROCK;
    }

    private static int caveColor(LevelChunk chunk, BlockPos.MutableBlockPos pos, int x, int y, int z, int eye, int north, int west) {
        BlockState state = chunk.getBlockState(pos.set(x, y, z));
        if (state.getFluidState().is(FluidTags.LAVA)) return shade(Palette.color(level, state, pos), 1.18f);
        int base = state.getFluidState().is(FluidTags.WATER) ? water(chunk, pos, x, y, z) : Palette.color(level, state, pos);
        float light = 1.17f - Math.max(-3, Math.min(30, eye - 1 - y)) * 0.022f;
        if (north != ROCK && north != UNKNOWN_HEIGHT) light += soft(y - north) * 0.17f;
        if (west != ROCK && west != UNKNOWN_HEIGHT) light += soft(y - west) * 0.09f;
        return shade(base, Math.max(0.4f, Math.min(1.36f, light)) * CAVE_LIGHT[Math.floorMod(DeuConfig.get().caveBright, CAVE_LIGHT.length)]);
    }

    private static int shade(int rgb, float light) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * light));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * light));
        int b = Math.min(255, (int) ((rgb & 255) * light));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** @return true, wenn ueber diese Kachel schon Bescheid bekannt ist, ohne eine Datei zu lesen */
    static boolean known(Layer layer, int x, int z) {
        if (layer == null) return true;
        long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
        return layer.regions.containsKey(key) || layer.missing.containsKey(key);
    }

    /**
     * @param create auch anlegen, wenn es noch keine Datei gibt
     * @return die Kachel oder null
     */
    static Region region(Layer layer, int x, int z, boolean create) {
        if (layer == null) return null;
        long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
        Region region = layer.regions.get(key);
        if (region == null) {
            if (!create && layer.missing.containsKey(key)) return null;
            Path file = layer.folder == null ? null : layer.folder.resolve("r." + x + "." + z + ".png");
            NativeImage image = null;
            try {
                if (file != null && Files.exists(file)) {
                    try (InputStream in = Files.newInputStream(file)) {
                        image = NativeImage.read(in);
                    }
                    if (image.getWidth() != SIZE || image.getHeight() != SIZE) {
                        image.close();
                        image = null;
                    }
                }
            } catch (IOException e) {
                DeuCore.LOGGER.warn("Kartenkachel {} nicht gelesen: {}", file, e.toString());
            }
            if (image == null) {
                if (!create) {
                    layer.missing.put(key, true);
                    return null;
                }
                image = new NativeImage(SIZE, SIZE, true);
            }
            layer.missing.remove(key);
            Identifier id = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "map/" + textures++);
            DynamicTexture handle = new DynamicTexture(id::toString, image);
            Minecraft.getInstance().getTextureManager().register(id, handle);
            region = new Region(x, z, id, image, handle);
            for (int py = 0; py < SIZE; py++) {
                for (int px = 0; px < SIZE; px++) region.colors[py * SIZE + px] = image.getPixel(px, py);
            }
            readBiomes(layer, region);
            region.changed = true;
            layer.regions.put(key, region);
            revision++;
        }
        region.used = System.currentTimeMillis();
        return region;
    }

    private static void readBiomes(Layer layer, Region region) {
        if (layer.folder == null) return;
        Path file = layer.folder.resolve("b." + region.x + "." + region.z + ".png");
        if (!Files.exists(file)) return;
        try (InputStream in = Files.newInputStream(file); NativeImage stored = NativeImage.read(in)) {
            if (stored.getWidth() != SIZE || stored.getHeight() != SIZE) return;
            for (int py = 0; py < SIZE; py++) {
                for (int px = 0; px < SIZE; px++) region.biomes[py * SIZE + px] = (short) (stored.getPixel(px, py) & 0xFFFF);
            }
        } catch (IOException e) {
            DeuCore.LOGGER.warn("Biome {} nicht gelesen: {}", file, e.toString());
        }
    }

    private static void writeBiomes(Layer layer, Region region) throws IOException {
        try (NativeImage stored = new NativeImage(SIZE, SIZE, true)) {
            for (int py = 0; py < SIZE; py++) {
                for (int px = 0; px < SIZE; px++) stored.setPixel(px, py, 0xFF000000 | region.biomes[py * SIZE + px] & 0xFFFF);
            }
            stored.writeToFile(layer.folder.resolve("b." + region.x + "." + region.z + ".png"));
        }
    }

    /** Liest einzelne Bildpunkte; merkt sich die zuletzt benutzte Kachel */
    static final class Reader {
        private final Layer layer;
        private int lastX = Integer.MIN_VALUE, lastZ;
        private int[] colors;
        private short[] biomes;

        Reader(Layer layer) {
            this.layer = layer;
        }

        /** @return die Farbe des Blocks oder 0, wenn er unbekannt ist */
        int color(int x, int z) {
            at(x, z);
            return colors == null ? 0 : colors[(z & 255) << 8 | x & 255];
        }

        /** @return die Nummer des Bioms oder 0 */
        int biome(int x, int z) {
            at(x, z);
            return biomes == null ? 0 : biomes[(z & 255) << 8 | x & 255];
        }

        private void at(int x, int z) {
            int rx = x >> 8, rz = z >> 8;
            if (rx == lastX && rz == lastZ) return;
            lastX = rx;
            lastZ = rz;
            Region region = region(layer, rx, rz, false);
            colors = region == null ? null : region.colors;
            biomes = region == null ? null : region.biomes;
        }
    }

    static void save() {
        savedAt = System.currentTimeMillis();
        if (surface == null) return;
        saveNotes();
        for (Region r : surface.regions.values()) {
            if (!r.unsaved) continue;
            try {
                Files.createDirectories(surface.folder);
                r.image.writeToFile(surface.folder.resolve("r." + r.x + "." + r.z + ".png"));
                writeBiomes(surface, r);
                r.unsaved = false;
            } catch (IOException e) {
                DeuCore.LOGGER.warn("Kartenkachel nicht gespeichert: {}", e.toString());
            }
        }
    }

    /** weit entfernte, lange nicht gezeigte Kacheln aus dem Speicher nehmen */
    private static void trim(Layer layer, int regionX, int regionZ) {
        Iterator<Region> all = layer.regions.values().iterator();
        long old = System.currentTimeMillis() - SAVE_MS;
        while (layer.regions.size() > MAX_REGIONS && all.hasNext()) {
            Region r = all.next();
            if (r.used > old || r.unsaved || Math.abs(r.x - regionX) <= 1 && Math.abs(r.z - regionZ) <= 1) continue;
            release(r);
            all.remove();
        }
    }

    /** Hoehe, auf der man an dieser Stelle steht, oder UNKNOWN_HEIGHT, wenn der Chunk nicht geladen ist */
    public static int height(int x, int z) {
        if (level == null || level.dimensionType().hasCeiling()) return UNKNOWN_HEIGHT;
        LevelChunk chunk = loaded(x >> 4, z >> 4);
        return chunk == null ? UNKNOWN_HEIGHT : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15) + 1;
    }

    /**
     * Teleportiert per Befehl (braucht Cheats bzw. Rechte auf dem Server). Ohne Hoehe wird im Einzelspieler der Boden
     * gesucht, sonst bleibt die jetzige Hoehe.
     */
    public static void teleport(String dim, int x, int y, int z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (y == UNKNOWN_HEIGHT && dim.equals(dimension)) y = height(x, z);
        var server = mc.getSingleplayerServer();
        if (y == UNKNOWN_HEIGHT && server != null) {
            server.execute(() -> {
                for (ServerLevel candidate : server.getAllLevels()) {
                    if (!clean(candidate.dimension().identifier().toString()).equals(dim) || candidate.dimensionType().hasCeiling()) continue;
                    int top = candidate.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15) + 1;
                    mc.execute(() -> send(dim, x, String.valueOf(top), z));
                    return;
                }
                mc.execute(() -> send(dim, x, "~", z));
            });
            return;
        }
        send(dim, x, y == UNKNOWN_HEIGHT ? "~" : String.valueOf(y), z);
    }

    private static void send(String dim, int x, String y, int z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String id = dim.startsWith("minecraft_") ? "minecraft:" + dim.substring("minecraft_".length()) : dim.replaceFirst("_", ":");
        mc.player.connection.sendCommand("execute in " + id + " run tp @s " + (x + 0.5) + " " + y + " " + (z + 0.5));
    }

    /* ---------------- Schleim-Chunks ---------------- */

    /** Chunks, in denen Schleime spawnen koennen */
    public static final class Slime {
        private final long seed;
        private final Map<Long, Boolean> known = new HashMap<>();

        private Slime(long seed) {
            this.seed = seed;
        }

        public boolean at(int cx, int cz) {
            return known.computeIfAbsent(((long) cx << 32) | (cz & 0xFFFFFFFFL),
                    k -> WorldgenRandom.seedSlimeChunk(cx, cz, seed, 987234911L).nextInt(10) == 0);
        }
    }

    private static Slime slime;

    /** @return null, wenn der Seed nicht bekannt ist (nur im Einzelspieler) oder es nicht die Oberwelt ist */
    public static Slime slime(String dim) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || !dim.equals("minecraft_overworld")) return null;
        long seed = server.overworld().getSeed();
        if (slime == null || slime.seed != seed) slime = new Slime(seed);
        return slime;
    }

    /* ---------------- Wegpunkte ---------------- */

    /** Wegpunkte der aktuellen Dimension */
    public static List<Waypoint> waypoints() {
        return waypoints(dimension);
    }

    public static List<Waypoint> waypoints(String dim) {
        return WAYPOINTS.stream().filter(w -> dim.equals(w.dimension)).toList();
    }

    /** die sichtbaren Wegpunkte einer Dimension */
    public static List<Waypoint> shown(String dim) {
        return WAYPOINTS.stream().filter(w -> !w.hidden && dim.equals(w.dimension)).toList();
    }

    /** ein neuer, noch nicht gespeicherter Wegpunkt mit Vorschlag fuer Name und Farbe */
    public static Waypoint draft(String dim, int x, int y, int z) {
        Waypoint w = new Waypoint();
        w.name = Tr.t("Wegpunkt") + " " + (WAYPOINTS.size() + 1);
        w.x = x;
        w.y = y;
        w.z = z;
        w.color = COLORS[WAYPOINTS.size() % COLORS.length];
        w.dimension = dim;
        return w;
    }

    /** neu aufnehmen oder Aenderungen speichern */
    public static void put(Waypoint waypoint) {
        if (!WAYPOINTS.contains(waypoint)) WAYPOINTS.add(waypoint);
        store();
    }

    public static void add(int x, int y, int z) {
        put(draft(dimension, x, y, z));
    }

    public static void remove(Waypoint waypoint) {
        WAYPOINTS.remove(waypoint);
        store();
    }

    /** Todespunkt: es gibt immer nur den letzten */
    static void death(int x, int y, int z) {
        WAYPOINTS.removeIf(w -> w.death);
        Waypoint w = draft(dimension, x, y, z);
        w.name = Tr.t("Todespunkt");
        w.color = 0xFFFF3B3B;
        w.death = true;
        put(w);
    }

    private static void store() {
        if (waypointFile == null) return;
        try {
            Files.createDirectories(waypointFile.getParent());
            Files.writeString(waypointFile, new Gson().toJson(WAYPOINTS), StandardCharsets.UTF_8);
        } catch (IOException e) {
            DeuCore.LOGGER.warn("Wegpunkte nicht gespeichert: {}", e.toString());
        }
    }
}

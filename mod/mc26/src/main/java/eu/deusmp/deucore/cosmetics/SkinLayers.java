package eu.deusmp.deucore.cosmetics;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.DeuCore;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 3D-Skins (wie die Mod 3D Skin Layers): die zweite Skin-Schicht (Hut, Jacke, Aermel, Hosenbeine) wird statt als
 * flache Huelle Pixel fuer Pixel mit Dicke gezeichnet. Welche Pixel es gibt, steht im Skin des Spielers; gezeichnet
 * wird mit der Textur, die das Spiel ohnehin geladen hat.
 */
public final class SkinLayers {
    private SkinLayers() {}

    public static final boolean REPLACED = FabricLoader.getInstance().isModLoaded("skinlayers3d");
    /** weiter weg als 24 Bloecke sieht man die Dicke nicht mehr */
    public static final double RANGE_SQ = 24 * 24;
    /** Reihenfolge der Teile: Kopf, Rumpf, rechter Arm, linker Arm, rechtes Bein, linkes Bein */
    public static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;
    /** Werte je Ecke: Ort (Skin-Pixel am Koerperteil), Textur, Richtung */
    private static final int FLOATS = 8;

    public static final class Mesh {
        private final float[][] parts = new float[6][];

        public boolean has(int part) {
            return parts[part].length > 0;
        }
    }

    private static final Mesh LOADING = new Mesh();
    private static final Map<String, Mesh> MESHES = new ConcurrentHashMap<>();
    private static HttpClient http;

    /**
     * @param url     Adresse des Skins bei Mojang, null fuer die mitgelieferten Skins
     * @param texture Textur des Skins im Spiel
     * @return das Netz, sobald der Skin gelesen ist; sonst null
     */
    public static Mesh get(String url, Identifier texture, boolean slim) {
        if (REPLACED || !DeuConfig.get().skinLayers) return null;
        String key = (url != null ? url : texture.toString()) + (slim ? "|slim" : "");
        Mesh mesh = MESHES.get(key);
        if (mesh == null) {
            MESHES.put(key, LOADING);
            if (url != null) download(key, url, slim);
            else read(key, texture, slim);
            return null;
        }
        return mesh == LOADING ? null : mesh;
    }

    private static void download(String key, String url, boolean slim) {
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
            if (answer.statusCode() == 200) build(key, answer.body(), slim);
        }).exceptionally(error -> {
            DeuCore.LOGGER.debug("Skin fuer 3D-Schicht nicht geladen: {}", error.toString());
            return null;
        });
    }

    private static void read(String key, Identifier texture, boolean slim) {
        try {
            var resource = Minecraft.getInstance().getResourceManager().getResource(texture);
            if (resource.isPresent()) build(key, resource.get().open(), slim);
        } catch (Exception e) {
            DeuCore.LOGGER.debug("Skin {} fuer 3D-Schicht nicht gelesen: {}", texture, e.toString());
        }
    }

    private static void build(String key, InputStream in, boolean slim) {
        try (in; NativeImage image = NativeImage.read(in)) {
            int k = image.getWidth() / 64;
            if (k < 1 || image.getWidth() > 1024) return;
            boolean modern = image.getHeight() >= image.getWidth();
            int arm = slim ? 3 : 4;
            Mesh mesh = new Mesh();
            mesh.parts[HEAD] = part(image, k, 32, 0, 8, 8, 8, -4, -8, -4, 0.9f);
            mesh.parts[BODY] = modern ? part(image, k, 16, 32, 8, 12, 4, -4, 0, -2, 0.55f) : new float[0];
            mesh.parts[RIGHT_ARM] = modern ? part(image, k, 40, 32, arm, 12, 4, 1 - arm, -2, -2, 0.55f) : new float[0];
            mesh.parts[LEFT_ARM] = modern ? part(image, k, 48, 48, arm, 12, 4, -1, -2, -2, 0.55f) : new float[0];
            mesh.parts[RIGHT_LEG] = modern ? part(image, k, 0, 32, 4, 12, 4, -2, 0, -2, 0.55f) : new float[0];
            mesh.parts[LEFT_LEG] = modern ? part(image, k, 0, 48, 4, 12, 4, -2, 0, -2, 0.55f) : new float[0];
            MESHES.put(key, mesh);
        } catch (Exception e) {
            DeuCore.LOGGER.debug("Skin fuer 3D-Schicht unlesbar: {}", e.toString());
        }
    }

    /** die sechs Seiten eines Quaders aus dem Skin-Aufbau von Minecraft */
    private static float[] part(NativeImage image, int k, int u, int v, int w, int h, int d, float x, float y, float z, float depth) {
        List<float[]> quads = new ArrayList<>();
        float x1 = x + w, y1 = y + h, z1 = z + d;
        face(quads, image, k, u + d, v + d, w, h, new float[]{x, y, z}, new float[]{1, 0, 0}, new float[]{0, 1, 0}, new float[]{0, 0, -1}, depth);
        face(quads, image, k, u + d + w + d, v + d, w, h, new float[]{x1, y, z1}, new float[]{-1, 0, 0}, new float[]{0, 1, 0}, new float[]{0, 0, 1}, depth);
        face(quads, image, k, u, v + d, d, h, new float[]{x, y, z1}, new float[]{0, 0, -1}, new float[]{0, 1, 0}, new float[]{-1, 0, 0}, depth);
        face(quads, image, k, u + d + w, v + d, d, h, new float[]{x1, y, z}, new float[]{0, 0, 1}, new float[]{0, 1, 0}, new float[]{1, 0, 0}, depth);
        face(quads, image, k, u + d, v, w, d, new float[]{x, y, z1}, new float[]{1, 0, 0}, new float[]{0, 0, -1}, new float[]{0, -1, 0}, depth);
        face(quads, image, k, u + d + w, v, w, d, new float[]{x, y1, z1}, new float[]{1, 0, 0}, new float[]{0, 0, -1}, new float[]{0, 1, 0}, depth);
        float[] all = new float[quads.size() * 4 * FLOATS];
        for (int i = 0; i < quads.size(); i++) System.arraycopy(quads.get(i), 0, all, i * 4 * FLOATS, 4 * FLOATS);
        return all;
    }

    /** eine Seite: jedes sichtbare Pixel bekommt eine Deckflaeche und Seiten dort, wo kein Nachbar anschliesst */
    private static void face(List<float[]> quads, NativeImage image, int k, int u, int v, int w, int h,
                             float[] origin, float[] right, float[] down, float[] out, float depth) {
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                if (!solid(image, k, u + i, v + j)) continue;
                float tu = (u + i + 0.5f) / 64f, tv = (v + j + 0.5f) / (image.getHeight() / (float) k);
                // am Rand der Seite bis ueber die Kante ziehen, damit die Ecken geschlossen sind
                float a0 = i == 0 ? -depth : i, a1 = i == w - 1 ? w + depth : i + 1;
                float b0 = j == 0 ? -depth : j, b1 = j == h - 1 ? h + depth : j + 1;
                quad(quads, origin, right, down, out, tu, tv, out, a0, b0, depth, a1, b0, depth, a1, b1, depth, a0, b1, depth);
                if (i == 0 || !solid(image, k, u + i - 1, v + j)) {
                    quad(quads, origin, right, down, out, tu, tv, negate(right), a0, b0, 0, a0, b0, depth, a0, b1, depth, a0, b1, 0);
                }
                if (i == w - 1 || !solid(image, k, u + i + 1, v + j)) {
                    quad(quads, origin, right, down, out, tu, tv, right, a1, b0, 0, a1, b0, depth, a1, b1, depth, a1, b1, 0);
                }
                if (j == 0 || !solid(image, k, u + i, v + j - 1)) {
                    quad(quads, origin, right, down, out, tu, tv, negate(down), a0, b0, 0, a1, b0, 0, a1, b0, depth, a0, b0, depth);
                }
                if (j == h - 1 || !solid(image, k, u + i, v + j + 1)) {
                    quad(quads, origin, right, down, out, tu, tv, down, a0, b1, 0, a1, b1, 0, a1, b1, depth, a0, b1, depth);
                }
            }
        }
    }

    private static boolean solid(NativeImage image, int k, int u, int v) {
        int x = u * k + k / 2, y = v * k + k / 2;
        return x < image.getWidth() && y < image.getHeight() && (image.getPixel(x, y) >>> 24) > 24;
    }

    private static float[] negate(float[] a) {
        return new float[]{-a[0], -a[1], -a[2]};
    }

    /** Ecken als (entlang rechts, entlang unten, nach aussen); die Reihenfolge wird zur Richtung passend gedreht */
    private static void quad(List<float[]> quads, float[] o, float[] r, float[] d, float[] n, float u, float v, float[] normal, float... c) {
        float[][] p = new float[4][3];
        for (int i = 0; i < 4; i++) {
            for (int axis = 0; axis < 3; axis++) p[i][axis] = o[axis] + r[axis] * c[i * 3] + d[axis] * c[i * 3 + 1] + n[axis] * c[i * 3 + 2];
        }
        float ax = p[1][0] - p[0][0], ay = p[1][1] - p[0][1], az = p[1][2] - p[0][2];
        float bx = p[2][0] - p[0][0], by = p[2][1] - p[0][1], bz = p[2][2] - p[0][2];
        boolean flip = (ay * bz - az * by) * normal[0] + (az * bx - ax * bz) * normal[1] + (ax * by - ay * bx) * normal[2] < 0;
        float[] quad = new float[4 * FLOATS];
        for (int i = 0; i < 4; i++) {
            float[] point = p[flip ? 3 - i : i];
            float[] values = {point[0], point[1], point[2], u, v, normal[0], normal[1], normal[2]};
            System.arraycopy(values, 0, quad, i * FLOATS, FLOATS);
        }
        quads.add(quad);
    }

    /** Zeichnet ein Teil; die Lage kommt vom Koerperteil, an dem es haengt */
    public static void draw(PoseStack.Pose at, VertexConsumer out, Mesh mesh, int part, int light, int overlay) {
        float[] q = mesh.parts[part];
        Vector3f pos = new Vector3f(), normal = new Vector3f();
        for (int i = 0; i < q.length; i += FLOATS) {
            at.pose().transformPosition(q[i] / 16f, q[i + 1] / 16f, q[i + 2] / 16f, pos);
            at.transformNormal(q[i + 5], q[i + 6], q[i + 7], normal);
            out.addVertex(pos.x, pos.y, pos.z, 0xFFFFFFFF, q[i + 3], q[i + 4], overlay, light, normal.x, normal.y, normal.z);
        }
    }
}

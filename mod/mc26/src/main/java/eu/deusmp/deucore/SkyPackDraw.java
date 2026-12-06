package eu.deusmp.deucore;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.List;
import java.util.Optional;

/** Zeichnet die Himmel-Ebenen aus Resourcepacks (siehe {@link SkyPacks}) als Himmelswuerfel hinter Sonne und Mond. */
public final class SkyPackDraw {
    private SkyPackDraw() {}

    /** Himmel aus Resourcepacks gibt es nur dort, wo diese Klasse zeichnen kann (siehe die gleichnamige Klasse der anderen Versionen) */
    public static final boolean SUPPORTED = true;

    private static GpuBuffer cube;
    private static final RenderPipeline[] PIPELINES = new RenderPipeline[9];
    private static boolean failed, announced, drawnOnce;

    /** Laedt die Grafiken der Himmel-Ebenen, noch bevor gezeichnet wird */
    public static void prepare(ClientLevel level) {
        if (failed) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            List<SkyPacks.Layer> layers = SkyPacks.layers(SkyPacks.folder(level.dimension().toString()));
            if (!announced) {
                announced = true;
                DeuCore.LOGGER.info("[Himmel] Himmel aus Resourcepacks: {} Ebenen fuer {}", layers.size(), level.dimension());
            }
            for (SkyPacks.Layer layer : layers) mc.getTextureManager().getTexture(layer.texture);
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            DeuCore.LOGGER.warn("[Himmel] Himmel aus Resourcepacks abgeschaltet", e);
        }
    }

    /** Wird am Anfang von "Sonne, Mond und Sterne" gerufen: die Pose ist noch nicht gedreht, der Himmel ist hier schon gezeichnet */
    public static void draw(RenderPass pass, PoseStack pose, float sunAngle, float rainBrightness) {
        if (failed) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        List<SkyPacks.Layer> layers = SkyPacks.layers(SkyPacks.folder(level.dimension().toString()));
        if (layers.isEmpty()) return;
        if (!drawnOnce) {
            drawnOnce = true;
            DeuCore.LOGGER.info("[Himmel] Zeichne {} Ebenen", layers.size());
        }
        try {
            float rain = Math.max(0f, Math.min(1f, 1f - rainBrightness));
            float thunder = Math.min(rain, level.getThunderLevel(1f));
            long clock = level.getOverworldClockTime();
            int time = (int) (((clock % 24000L) + 24000L) % 24000L);
            float celestial = sunAngle / (float) (Math.PI * 2);

            pose.pushPose();
            pose.rotateDegrees(Axis.YP, -90f);
            Matrix4f base = RenderSystem.getModelViewMatrixCopy().mul(pose.last().pose());
            pose.popPose();

            for (SkyPacks.Layer layer : layers) {
                float b = SkyPacks.brightness(layer, time, rain, thunder);
                if (b < 1.0E-4f) continue;
                Matrix4f m = new Matrix4f(base);
                if (layer.rotate) {
                    float[] a = layer.axis;
                    float len = (float) Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
                    if (len > 1.0E-6f) m.rotate((float) Math.toRadians(SkyPacks.angle(layer, clock, celestial)), a[0] / len, a[1] / len, a[2] / len);
                }
                drawLayer(pass, mc, layer, m, b);
            }
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            DeuCore.LOGGER.warn("[Himmel] Himmel aus Resourcepacks abgeschaltet", e);
        }
    }

    private static void drawLayer(RenderPass pass, Minecraft mc, SkyPacks.Layer layer, Matrix4f matrix, float b) {
        AbstractTexture texture = mc.getTextureManager().getTexture(layer.texture);
        Vector4f color = switch (layer.blend) {
            case SkyPacks.ALPHA, SkyPacks.ADD, SkyPacks.REPLACE -> new Vector4f(1f, 1f, 1f, b);
            case SkyPacks.MULTIPLY -> new Vector4f(b, b, b, b);
            default -> new Vector4f(b, b, b, 1f);
        };
        GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(matrix, color);
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        pass.pushDebugGroup(() -> "DeuCore sky pack");
        pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline(layer.blend)));
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", transform);
        pass.setUniform("Sampler0", texture.getTextureView(), texture.getSampler());
        pass.setVertexBuffer(0, cube().slice());
        pass.setIndexBuffer(indices.getBuffer(36), indices.type());
        pass.drawIndexed(36, 1, 0, 0, 0);
        pass.popDebugGroup();
    }

    private static RenderPipeline pipeline(int blend) {
        RenderPipeline p = PIPELINES[blend];
        if (p != null) return p;
        ColorTargetState target = switch (blend) {
            case SkyPacks.ALPHA -> new ColorTargetState(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA));
            case SkyPacks.SUBTRACT -> new ColorTargetState(new BlendFunction(BlendFactor.ONE_MINUS_DST_COLOR, BlendFactor.ZERO));
            case SkyPacks.MULTIPLY -> new ColorTargetState(new BlendFunction(BlendFactor.ZERO, BlendFactor.SRC_COLOR));
            case SkyPacks.DODGE -> new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE));
            case SkyPacks.BURN -> new ColorTargetState(new BlendFunction(BlendFactor.ZERO, BlendFactor.ONE_MINUS_SRC_COLOR));
            case SkyPacks.SCREEN -> new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_COLOR));
            case SkyPacks.REPLACE -> new ColorTargetState(Optional.empty(), ColorTargetState.DEFAULT.format(), ColorTargetState.WRITE_ALL);
            case SkyPacks.OVERLAY -> new ColorTargetState(new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.SRC_COLOR));
            default -> new ColorTargetState(new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE));
        };
        p = RenderPipeline.builder()
                .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withLocation("pipeline/deucore_sky_pack_" + blend)
                .withVertexShader("core/position_tex_color")
                .withFragmentShader("core/position_tex_color")
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withColorTargetState(target)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .build();
        PIPELINES[blend] = p;
        return p;
    }

    /**
     * Der Wuerfel: sechs Seiten, jede ein Viereck bei y = -100, gedreht und mit dem passenden Feld der 3 mal 2 grossen
     * Grafik belegt (Feld = Seite % 3 und Seite / 3).
     */
    private static GpuBuffer cube() {
        if (cube != null) return cube;
        Matrix4f a = new Matrix4f().rotateX((float) Math.PI / 2).rotateZ(-(float) Math.PI / 2);
        Matrix4f[] sides = new Matrix4f[6];
        sides[4] = new Matrix4f(a);
        sides[1] = new Matrix4f(a).rotateX((float) Math.PI / 2);
        sides[0] = new Matrix4f(a).rotateX(-(float) Math.PI / 2);
        sides[5] = new Matrix4f(a).rotateZ((float) Math.PI / 2);
        sides[2] = new Matrix4f(a).rotateZ((float) Math.PI);
        sides[3] = new Matrix4f(a).rotateZ((float) Math.PI * 1.5f);

        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(24 * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize())) {
            BufferBuilder bb = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int side = 0; side < 6; side++) {
                float u0 = (side % 3) / 3f, v0 = (side / 3) / 2f, u1 = u0 + 1f / 3f, v1 = v0 + 0.5f;
                Matrix4f m = sides[side];
                bb.addVertex(m, -100f, -100f, -100f).setUv(u0, v0).setColor(-1);
                bb.addVertex(m, -100f, -100f, 100f).setUv(u0, v1).setColor(-1);
                bb.addVertex(m, 100f, -100f, 100f).setUv(u1, v1).setColor(-1);
                bb.addVertex(m, 100f, -100f, -100f).setUv(u1, v0).setColor(-1);
            }
            try (MeshData mesh = bb.buildOrThrow()) {
                cube = RenderSystem.getDevice().createBuffer(() -> "DeuCore sky pack cube", 40, mesh.vertexBuffer());
            }
        }
        return cube;
    }
}

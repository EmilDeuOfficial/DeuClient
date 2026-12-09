package eu.deusmp.deucore;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

import java.util.Optional;

/**
 * Bildfilter ueber das ganze Bild (Helligkeit, Kontrast, Saettigung, Farbton), wahlweise nur im Spiel, nur in Menues
 * oder beides. Nach dem Zeichnen der Oberflaeche wird das fertige Bild kopiert und durch einen kleinen Shader zurueck in
 * das Hauptbild geschrieben. Die Werte reisen in der Farbe des Vierecks, so braucht der Shader keine eigenen Uniforms.
 */
public final class ColorFilter {
    private ColorFilter() {}

    /** Den Filter gibt es nur, wo diese Klasse zeichnen kann (siehe die gleichnamige Klasse der anderen Versionen) */
    public static final boolean SUPPORTED = true;

    private static TextureTarget copy;
    private static RenderPipeline pipeline;
    private static GpuBuffer quad;
    private static int quadKey;
    private static boolean failed;

    private static boolean identity(DeuConfig c) {
        return c.colorBri == 0 && c.colorCon == 0 && c.colorSat == 0 && c.colorHue == 0;
    }

    /** Wird nach dem Zeichnen der Oberflaeche gerufen */
    public static void apply() {
        DeuConfig cfg = DeuConfig.get();
        if (failed || !cfg.colorOn || identity(cfg)) return;
        Minecraft mc = Minecraft.getInstance();
        boolean menu = mc.gui.screen() != null;
        if (cfg.colorScope == 1 && menu || cfg.colorScope == 2 && !menu) return;
        try {
            RenderTarget main = mc.gameRenderer.mainRenderTarget();
            if (copy == null || copy.width != main.width || copy.height != main.height) {
                if (copy != null) copy.destroyBuffers();
                copy = new TextureTarget("DeuCore color filter", main.width, main.height, false, GpuFormat.RGBA8_UNORM);
            }
            RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(main.getColorTexture(), copy.getColorTexture(), 0, 0, 0, 0, 0, main.width, main.height);
            GpuBuffer vertices = quad(cfg);
            RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            GpuBuffer indexBuffer = indices.getBuffer(6);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "DeuCore color filter",
                    main.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(pipeline());
                pass.bindTexture("Sampler0", copy.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                pass.setVertexBuffer(0, vertices.slice());
                pass.setIndexBuffer(indexBuffer, indices.type());
                pass.drawIndexed(6, 1, 0, 0, 0);
            }
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            DeuCore.LOGGER.warn("[Farbfilter] abgeschaltet", e);
        }
    }

    private static RenderPipeline pipeline() {
        if (pipeline == null) {
            Identifier shader = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "core/color_filter");
            pipeline = RenderPipeline.builder()
                    .withLocation("pipeline/deucore_color_filter")
                    .withVertexShader(shader)
                    .withFragmentShader(shader)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withColorTargetState(new ColorTargetState(Optional.empty(), ColorTargetState.DEFAULT.format(), ColorTargetState.WRITE_ALL))
                    .withCull(false)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .build();
        }
        return pipeline;
    }

    private static int channel(int value, int range) {
        return Math.max(0, Math.min(255, Math.round((value + range) * 255f / (range * 2f))));
    }

    /** Das Viereck ueber das ganze Bild; die Werte stecken in seiner Farbe (r Helligkeit, g Kontrast, b Saettigung, a Farbton) */
    private static GpuBuffer quad(DeuConfig cfg) {
        int argb = channel(cfg.colorHue, 180) << 24 | channel(cfg.colorBri, 100) << 16 | channel(cfg.colorCon, 100) << 8 | channel(cfg.colorSat, 100);
        if (quad != null && quadKey == argb) return quad;
        if (quad != null) quad.close();
        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(4 * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize())) {
            BufferBuilder bb = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            bb.addVertex(-1f, -1f, 0f).setUv(0f, 0f).setColor(argb);
            bb.addVertex(1f, -1f, 0f).setUv(1f, 0f).setColor(argb);
            bb.addVertex(1f, 1f, 0f).setUv(1f, 1f).setColor(argb);
            bb.addVertex(-1f, 1f, 0f).setUv(0f, 1f).setColor(argb);
            try (MeshData mesh = bb.buildOrThrow()) {
                quad = RenderSystem.getDevice().createBuffer(() -> "DeuCore color filter quad", 32, mesh.vertexBuffer());
            }
        }
        quadKey = argb;
        return quad;
    }
}

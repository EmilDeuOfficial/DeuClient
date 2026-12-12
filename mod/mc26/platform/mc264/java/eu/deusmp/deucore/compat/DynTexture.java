package eu.deusmp.deucore.compat;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

import java.util.function.Supplier;

/** Ersatz fuer das weggefallene DynamicTexture: ein Bild im Speicher, das als Textur angemeldet und neu hochgeladen wird. */
public class DynTexture implements AutoCloseable {
    private final Supplier<String> label;
    private final NativeImage image;
    /** vor dem Anmelden setzbar (z. B. weiches Filtern) */
    protected GpuSampler sampler;
    private TextureResources resources;

    public DynTexture(Supplier<String> label, NativeImage image) {
        this.label = label;
        this.image = image;
    }

    public NativeImage getPixels() {
        return image;
    }

    /** meldet die Textur unter diesem Namen an (und laedt sie dabei hoch) */
    public static void register(Identifier id, DynTexture texture) {
        GpuSampler s = texture.sampler != null ? texture.sampler : RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST);
        texture.resources = TextureResources.from2dImage(texture.label, texture.image, s);
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture.resources));
    }

    /** das geaenderte Bild neu auf die Grafikkarte schreiben */
    public void upload() {
        if (resources == null) return;
        int w = image.getWidth(), h = image.getHeight();
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(resources.texture(), MemoryUtil.memByteBuffer(image.getPointer(), w * h * 4), 0, 0, 0, 0, w, h);
    }

    @Override
    public void close() {
        image.close();
    }
}

package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Wegpunkte in der Welt: das Wackeln der Kamera so berechnen wie Minecraft selbst. */
@Mixin(GameRenderer.class)
public interface ViewBobAccessor {
    @Invoker("bobHurt")
    void deucore$bobHurt(PoseStack stack, float partial);

    @Invoker("bobView")
    void deucore$bobView(PoseStack stack, float partial);
}

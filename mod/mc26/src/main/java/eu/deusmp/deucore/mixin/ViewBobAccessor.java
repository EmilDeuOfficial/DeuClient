package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Wegpunkte in der Welt: das Wackeln der Kamera so berechnen wie Minecraft selbst. */
@Mixin(GameRenderer.class)
public interface ViewBobAccessor {
    @Invoker("bobHurt")
    void deucore$bobHurt(CameraRenderState camera, PoseStack stack);

    @Invoker("bobView")
    void deucore$bobView(CameraRenderState camera, PoseStack stack);
}

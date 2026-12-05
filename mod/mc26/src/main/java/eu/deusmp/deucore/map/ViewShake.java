package eu.deusmp.deucore.map;

import com.mojang.blaze3d.vertex.PoseStack;
import eu.deusmp.deucore.mixin.ViewBobAccessor;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/** Das Wackeln der Kamera beim Laufen und bei Treffern, wie es das Bild der Welt bewegt. */
final class ViewShake {
    private ViewShake() {}

    static Matrix4f now(float partial) {
        Minecraft mc = Minecraft.getInstance();
        PoseStack stack = new PoseStack();
        var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        ViewBobAccessor bob = (ViewBobAccessor) mc.gameRenderer;
        bob.deucore$bobHurt(camera, stack);
        if (mc.options.bobView().get()) bob.deucore$bobView(camera, stack);
        return stack.last().pose();
    }
}

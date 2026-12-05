package eu.deusmp.deucore.map;

import com.mojang.blaze3d.vertex.PoseStack;
import eu.deusmp.deucore.mixin.ViewBobAccessor;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/** Das Wackeln der Kamera beim Laufen und bei Treffern (bis 1.21.11 ohne Zustandsobjekt). */
final class ViewShake {
    private ViewShake() {}

    static Matrix4f now(float partial) {
        Minecraft mc = Minecraft.getInstance();
        PoseStack stack = new PoseStack();
        ViewBobAccessor bob = (ViewBobAccessor) mc.gameRenderer;
        bob.deucore$bobHurt(stack, partial);
        if (mc.options.bobView().get()) bob.deucore$bobView(stack, partial);
        return stack.last().pose();
    }
}

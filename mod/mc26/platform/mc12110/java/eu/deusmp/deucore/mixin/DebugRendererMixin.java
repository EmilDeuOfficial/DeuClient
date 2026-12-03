package eu.deusmp.deucore.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import eu.deusmp.deucore.LightOverlay;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Zeichnet die Kreuze des Light Overlays in die Welt (bis 1.21.10 als Linien beim Debug-Zeichnen). */
@Mixin(DebugRenderer.class)
public abstract class DebugRendererMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void deucore$light(PoseStack pose, Frustum frustum, MultiBufferSource.BufferSource buffers, double camX, double camY, double camZ, boolean late, CallbackInfo ci) {
        List<LightOverlay.Mark> marks = LightOverlay.marks();
        if (marks.isEmpty()) return;
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        PoseStack.Pose last = pose.last();
        for (LightOverlay.Mark mark : marks) {
            float x = (float) (mark.x() - camX);
            float y = (float) (mark.y() + 0.01 - camY);
            float z = (float) (mark.z() - camZ);
            deucore$line(lines, last, x + 0.22f, y, z + 0.22f, x + 0.78f, z + 0.78f, mark.color());
            deucore$line(lines, last, x + 0.78f, y, z + 0.22f, x + 0.22f, z + 0.78f, mark.color());
        }
    }

    private static void deucore$line(VertexConsumer lines, PoseStack.Pose pose, float x1, float y, float z1, float x2, float z2, int color) {
        float dx = x2 - x1, dz = z2 - z1;
        float length = (float) Math.sqrt(dx * dx + dz * dz);
        lines.addVertex(pose, x1, y, z1).setColor(color).setNormal(pose, dx / length, 0, dz / length);
        lines.addVertex(pose, x2, y, z2).setColor(color).setNormal(pose, dx / length, 0, dz / length);
    }
}

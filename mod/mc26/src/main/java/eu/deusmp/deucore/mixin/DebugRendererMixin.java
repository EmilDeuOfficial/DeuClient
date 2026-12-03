package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.LightOverlay;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zeichnet die Kreuze des Light Overlays in die Welt (ab 1.21.11 mit Minecrafts Hilfslinien). */
@Mixin(DebugRenderer.class)
public abstract class DebugRendererMixin {
    @Inject(method = "emitGizmos", at = @At("TAIL"))
    private void deucore$light(Frustum frustum, double camX, double camY, double camZ, float partial, CallbackInfo ci) {
        for (LightOverlay.Mark mark : LightOverlay.marks()) {
            double y = mark.y() + 0.01;
            Gizmos.line(new Vec3(mark.x() + 0.22, y, mark.z() + 0.22), new Vec3(mark.x() + 0.78, y, mark.z() + 0.78), mark.color(), 2.0f);
            Gizmos.line(new Vec3(mark.x() + 0.78, y, mark.z() + 0.22), new Vec3(mark.x() + 0.22, y, mark.z() + 0.78), mark.color(), 2.0f);
        }
    }
}

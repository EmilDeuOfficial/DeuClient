package eu.deusmp.deucore.map;

import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.Zoom;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Wegpunkte in der Welt: das Schildchen dort, wo der Punkt im Bild liegt; angepeilt mit Name und Entfernung. */
final class WorldMarkers {
    private WorldMarkers() {}

    static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        DeuConfig cfg = DeuConfig.get();
        if (!cfg.waypointMarkers || !Minimap.minimap() && !Minimap.worldmap() || mc.player == null || mc.level == null) return;
        Camera camera = mc.gameRenderer.mainCamera();
        Vec3 eye = camera.position();
        double yaw = Math.toRadians(camera.yRot()), pitch = Math.toRadians(camera.xRot());
        double sinYaw = Math.sin(yaw), cosYaw = Math.cos(yaw), sinPitch = Math.sin(pitch), cosPitch = Math.cos(pitch);
        // Abstand der Bildebene in Bildpunkten, aus dem senkrechten Sichtfeld
        double focal = g.guiHeight() / 2.0 / Math.tan(Math.toRadians(Zoom.worldFov(camera)) / 2);
        Matrix4f shake = ViewShake.now(delta.getGameTimeDeltaPartialTick(false));
        Vector3f seen = new Vector3f();
        int[] ranges = {0, 250, 1000, 5000};
        int range = ranges[Math.floorMod(cfg.waypointRange, ranges.length)];
        for (MapData.Waypoint w : MapData.shown(MapData.dimension())) {
            double dx = w.x + 0.5 - eye.x, dy = w.y + 1.0 - eye.y, dz = w.z + 0.5 - eye.z;
            if (range > 0 && dx * dx + dz * dz > (double) range * range) continue;
            double ahead = -dx * sinYaw * cosPitch - dy * sinPitch + dz * cosYaw * cosPitch;
            // im Kamera-Raum (rechts, oben, hinten) wie die Welt mitwackeln
            shake.transformPosition(seen.set((float) (-dx * cosYaw - dz * sinYaw),
                    (float) (-dx * sinYaw * sinPitch + dy * cosPitch + dz * cosYaw * sinPitch), (float) -ahead));
            double depth = -seen.z, right = seen.x, up = seen.y;
            if (depth < 0.2) continue; // hinter der Kamera
            double sx = g.guiWidth() / 2.0 + right / depth * focal, sy = g.guiHeight() / 2.0 - up / depth * focal;
            if (sx < -20 || sy < -20 || sx > g.guiWidth() + 20 || sy > g.guiHeight() + 20) continue;
            MapView.point(g, sx, sy, w);
            if (Math.abs(sx - g.guiWidth() / 2.0) >= 10 || Math.abs(sy - g.guiHeight() / 2.0) >= 10) continue;
            int distance = (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
            MapView.label(g, w.name, sx, sy + 10, 0xFFFFFFFF);
            if (cfg.waypointDistance) MapView.label(g, distance + " m", sx, sy + 22, 0xFFC9CFD6);
        }
    }
}

package eu.deusmp.deucore.map;

import com.mojang.blaze3d.vertex.PoseStack;
import eu.deusmp.deucore.DeuCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Kopf eines Wesens fuer das Radar (wie bei Xaero): die Vorderseite des groessten Quaders im Kopf seines Modells,
 * ausgeschnitten aus seiner Textur. Das klappt auch bei Wesen aus anderen Mods.
 */
final class MobIcons {
    private MobIcons() {}

    private static final Map<Entity, Optional<Sprites.Face>> CACHE = new WeakHashMap<>();

    /** @return null, wenn es fuer dieses Wesen keinen Kopf gibt */
    static Sprites.Face face(Entity entity) {
        return CACHE.computeIfAbsent(entity, e -> Optional.ofNullable(find(e))).orElse(null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Sprites.Face find(Entity entity) {
        try {
            if (!(entity instanceof LivingEntity)) return null;
            EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
            if (!(renderer instanceof LivingEntityRenderer living)) return null;
            LivingEntityRenderState state = (LivingEntityRenderState) living.createRenderState(entity, 1f);
            Identifier texture = living.getTextureLocation(state);
            ModelPart head = head(living.getModel().root());
            if (head == null) return null;
            Sprites.Face[] best = {null};
            head.visit(new PoseStack(), (pose, path, index, cube) -> {
                float width = cube.maxX - cube.minX, height = cube.maxY - cube.minY;
                if (best[0] != null && width * height <= best[0].width() * best[0].height()) return;
                for (ModelPart.Polygon polygon : cube.polygons) {
                    if (polygon.normal().z() > -0.9f) continue; // nur die Vorderseite
                    float u0 = 1, v0 = 1, u1 = 0, v1 = 0;
                    for (var corner : polygon.vertices()) {
                        u0 = Math.min(u0, corner.u());
                        v0 = Math.min(v0, corner.v());
                        u1 = Math.max(u1, corner.u());
                        v1 = Math.max(v1, corner.v());
                    }
                    if (u1 > u0 && v1 > v0) best[0] = new Sprites.Face(texture, u0, v0, u1, v1, width, height);
                }
            });
            return best[0];
        } catch (RuntimeException e) {
            DeuCore.LOGGER.warn("Kein Radar-Kopf fuer {}: {}", entity.getType(), e.toString());
            return null;
        }
    }

    /** @return null, wenn das Modell keinen Kopf hat; dann bleibt es beim Punkt */
    private static ModelPart head(ModelPart root) {
        for (String name : new String[]{"head", "head_parts"}) {
            if (root.hasChild(name)) return root.getChild(name);
        }
        if (root.hasChild("body") && root.getChild("body").hasChild("head")) return root.getChild("body").getChild("head");
        return root.hasChild("cube") ? root.getChild("cube") : null; // Schleime bestehen nur aus dem Wuerfel
    }
}

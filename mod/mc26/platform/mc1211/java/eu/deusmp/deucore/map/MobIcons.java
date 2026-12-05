package eu.deusmp.deucore.map;

import com.mojang.blaze3d.vertex.PoseStack;
import eu.deusmp.deucore.DeuCore;
import eu.deusmp.deucore.mixin.AgeableListModelAccessor;
import eu.deusmp.deucore.mixin.CubeAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/** Kopf eines Wesens fuer das Radar, bis 1.21.1: dort gibt es noch keine Zustaende und zwei Arten von Modellen. */
final class MobIcons {
    private MobIcons() {}

    private static final Map<Entity, Optional<Sprites.Face>> CACHE = new WeakHashMap<>();

    static Sprites.Face face(Entity entity) {
        return CACHE.computeIfAbsent(entity, e -> Optional.ofNullable(find(e))).orElse(null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Sprites.Face find(Entity entity) {
        try {
            if (!(entity instanceof LivingEntity)) return null;
            EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
            if (!(renderer instanceof LivingEntityRenderer living)) return null;
            Identifier texture = renderer.getTextureLocation(entity);
            EntityModel model = living.getModel();
            List<ModelPart> parts = new ArrayList<>();
            if (model instanceof HierarchicalModel<?> tree) {
                ModelPart root = tree.root();
                for (String name : new String[]{"head", "head_parts", "cube"}) {
                    if (root.hasChild(name)) {
                        parts.add(root.getChild(name));
                        break;
                    }
                }
            } else if (model instanceof AgeableListModel<?>) {
                ((AgeableListModelAccessor) model).deucore$headParts().forEach(parts::add);
            }
            Sprites.Face[] best = {null};
            for (ModelPart part : parts) {
                part.visit(new PoseStack(), (pose, path, index, cube) -> {
                    float width = cube.maxX - cube.minX, height = cube.maxY - cube.minY;
                    if (best[0] != null && width * height <= best[0].width() * best[0].height()) return;
                    for (var polygon : ((CubeAccessor) cube).deucore$polygons()) {
                        if (polygon.normal.z() > -0.9f) continue;
                        float u0 = 1, v0 = 1, u1 = 0, v1 = 0;
                        for (var corner : polygon.vertices) {
                            u0 = Math.min(u0, corner.u);
                            v0 = Math.min(v0, corner.v);
                            u1 = Math.max(u1, corner.u);
                            v1 = Math.max(v1, corner.v);
                        }
                        if (u1 > u0 && v1 > v0) best[0] = new Sprites.Face(texture, u0, v0, u1, v1, width, height);
                    }
                });
            }
            return best[0];
        } catch (RuntimeException e) {
            DeuCore.LOGGER.warn("Kein Radar-Kopf fuer {}: {}", entity.getType(), e.toString());
            return null;
        }
    }
}

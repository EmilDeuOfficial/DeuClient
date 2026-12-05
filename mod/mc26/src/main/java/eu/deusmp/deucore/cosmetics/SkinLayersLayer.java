package eu.deusmp.deucore.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Zeichnet die 3D-Skin-Schicht an die Koerperteile (siehe {@link SkinLayers}). */
public class SkinLayersLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public SkinLayersLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        SkinLayers.Mesh mesh = ((DeuAvatarState) state).deucore$getSkinMesh();
        if (mesh == null || state.isInvisible) return;
        int parts = ((DeuAvatarState) state).deucore$getSkinParts();
        PlayerModel model = getParentModel();
        ModelPart[] at = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
        RenderType type = RenderTypes.entityTranslucent(SkinSource.texture(state.skin));
        int overlay = OverlayTexture.pack(OverlayTexture.u(0f), OverlayTexture.v(state.hasRedOverlay));
        for (int i = 0; i < at.length; i++) {
            if ((parts & 1 << i) == 0) continue;
            int part = i;
            pose.pushPose();
            at[i].translateAndRotate(pose);
            collector.submitCustomGeometry(pose, type, (p, vc) -> SkinLayers.draw(p, vc, mesh, part, light, overlay));
            pose.popPose();
        }
    }
}

package eu.deusmp.deucore.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Bis 1.21.8: zeichnet die 3D-Skin-Schicht an die Koerperteile (siehe {@link SkinLayers}). */
public class SkinLayersLayer extends RenderLayer<PlayerRenderState, PlayerModel> {
    public SkinLayersLayer(RenderLayerParent<PlayerRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, PlayerRenderState state, float yRot, float xRot) {
        SkinLayers.Mesh mesh = ((DeuAvatarState) state).deucore$getSkinMesh();
        if (mesh == null || state.isInvisible) return;
        int parts = ((DeuAvatarState) state).deucore$getSkinParts();
        PlayerModel model = getParentModel();
        ModelPart[] at = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(SkinSource.texture(state.skin)));
        int overlay = OverlayTexture.pack(OverlayTexture.u(0f), OverlayTexture.v(state.hasRedOverlay));
        for (int i = 0; i < at.length; i++) {
            if ((parts & 1 << i) == 0) continue;
            pose.pushPose();
            at[i].translateAndRotate(pose);
            SkinLayers.draw(pose.last(), out, mesh, i, light, overlay);
            pose.popPose();
        }
    }
}

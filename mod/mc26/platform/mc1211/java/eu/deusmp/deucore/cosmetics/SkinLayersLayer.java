package eu.deusmp.deucore.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Bis 1.21.1: zeichnet die 3D-Skin-Schicht an die Koerperteile (siehe {@link SkinLayers}). */
public class SkinLayersLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public SkinLayersLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    /** Bit je Koerperteil, das bei diesem Spieler dreidimensional gezeichnet wird; 0 = flache Schicht von Minecraft */
    public static int parts(AbstractClientPlayer player) {
        if (player.isInvisible() || player.isSpectator()
                || player.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > SkinLayers.RANGE_SQ) return 0;
        SkinLayers.Mesh mesh = SkinSource.mesh(player.getSkin());
        if (mesh == null) return 0;
        PlayerModelPart[] shown = {PlayerModelPart.HAT, PlayerModelPart.JACKET, PlayerModelPart.RIGHT_SLEEVE, PlayerModelPart.LEFT_SLEEVE,
                PlayerModelPart.RIGHT_PANTS_LEG, PlayerModelPart.LEFT_PANTS_LEG};
        int parts = 0;
        for (int i = 0; i < shown.length; i++) {
            // unter einem Helm bleibt der Hut, wie er ist
            if (i == SkinLayers.HEAD && !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) continue;
            if (player.isModelPartShown(shown[i]) && mesh.has(i)) parts |= 1 << i;
        }
        return parts;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        int parts = parts(player);
        if (parts == 0) return;
        SkinLayers.Mesh mesh = SkinSource.mesh(player.getSkin());
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        ModelPart[] at = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(SkinSource.texture(player.getSkin())));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0f);
        for (int i = 0; i < at.length; i++) {
            if ((parts & 1 << i) == 0) continue;
            pose.pushPose();
            at[i].translateAndRotate(pose);
            SkinLayers.draw(pose.last(), out, mesh, i, light, overlay);
            pose.popPose();
        }
    }
}

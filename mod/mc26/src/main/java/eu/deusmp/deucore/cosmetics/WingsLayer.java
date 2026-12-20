package eu.deusmp.deucore.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import eu.deusmp.deucore.DeuConfig;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.Items;

/**
 * 3D-Fluegel am Ruecken des Spielers. Das Modell (Blockbench, siehe {@link WingModel} und tools/wings/SPEC.md)
 * wird als rechter Fluegel erstellt, der linke ist gespiegelt. Am Koerper befestigt (folgt Schleichen/Drehen),
 * mit prozeduraler Animation: Oeffnungswinkel, Flap, flexende Armsegmente und wiegende Federn.
 */
public class WingsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    /**
     * Nur zum Testen: jede Flaeche immer doppelt zeichnen (umgekehrte Windung, negierte Normale).
     * Normal nicht noetig: entityTranslucent schneidet keine Rueckseiten weg und beleuchtet sie ueber gl_FrontFacing.
     * Der zweite Durchgang wird automatisch zugeschaltet, falls die Pipeline doch Rueckseiten wegschneidet.
     */
    private static final boolean FORCE_TWO_SIDED = false;

    public WingsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
        String wings = ((DeuAvatarState) state).deucore$getWings();
        if (wings == null || wings.isEmpty() || state.isInvisible) return;
        int elytraPose = ((DeuAvatarState) state).deucore$getElytraPose();
        // mit Elytra keine zusätzlichen Flügel - ausser sie ersetzen die Elytra
        if (state.chestEquipment.is(Items.ELYTRA) && elytraPose < 0) return;

        WingModel model = WingModel.get(wings);
        if (model == null) return; // Modell fehlt oder ist defekt (wurde einmal gemeldet)

        boolean flying = state.fallFlyingTimeInTicks > 4;
        float t = state.ageInTicks;

        WingModel.Anim anim = new WingModel.Anim();
        anim.open = flying ? 55f : (state.isCrouching ? 16f : 6f); // in Ruhe eng am Koerper, nur im Flug weit gespreizt
        anim.time = t;
        if (DeuConfig.get().wingsAnimated) {
            anim.flapAmp = flying ? 24f : 5f;
            anim.flapPhase = t * (flying ? 0.8f : 0.1f);
            anim.swayAmp = flying ? 4f : 2.5f;
        }

        if (elytraPose >= 0 && model.hasClips(ElytraWings.CLIPS)) {
            // Blockbench-Animationen statt der prozeduralen Bewegung
            anim.clips = ElytraWings.CLIPS;
            anim.weights = ElytraWings.weights(state.id, elytraPose);
            anim.seconds = DeuConfig.get().wingsAnimated ? t / 20f : 0f;
        }

        // leichter Eigenglanz: Flügel bleiben auch nachts sichtbar
        int blockLight = Math.max(light & 0xFFFF, 0xB0);
        final int glow = (light & 0xFFFF0000) | blockLight;
        RenderType type = RenderTypes.entityTranslucent(Cosmetics.wingsTexture(wings));
        final boolean twoSided = FORCE_TWO_SIDED || type.pipeline().isCull();

        pose.pushPose();
        this.getParentModel().body.translateAndRotate(pose);
        float scale = ((DeuAvatarState) state).deucore$getWingScale(); // Fluegelgroesse (Einstellung im Kosmetik-Menue)
        // Rueckseite des Koerpers bei z = 2/16, ein Brustpanzer traegt ein Pixel auf; jedes Modell wird mit seiner
        // eigenen Ansatztiefe genau dort angelegt (Schulterblätter, 3/16 unter dem Hals)
        float back = state.chestEquipment.isEmpty() || state.chestEquipment.is(Items.ELYTRA) ? 2f : 3f;
        pose.translate(0f, 3f / 16f, (back - model.contactDepth() * scale) / 16f);
        if (scale > 0.05f && Math.abs(scale - 1f) > 0.001f) pose.scale(scale, scale, scale);
        collector.submitCustomGeometry(pose, type, (p, vc) -> {
            WingModel.QuadSink sink = (x, y, z, u, v, nx, ny, nz) ->
                    vc.addVertex(x, y, z, 0xFFFFFFFF, u, v, OverlayTexture.NO_OVERLAY, glow, nx, ny, nz);
            // beide Fluegel (rechts wie im Modell, links gespiegelt), nach Kameraabstand sortiert
            model.renderSorted(p.pose(), anim, twoSided, sink);
        });
        pose.popPose();
        if (Cosmetics.OWNER_ITEM.equals(wings) && ((DeuAvatarState) state).deucore$getAura()) submitAura(pose, collector, t);
    }

    private static void submitAura(PoseStack pose, SubmitNodeCollector collector, float t) {
        WingModel aura = WingModel.get("owner_aura");
        if (aura == null) return;
        WingModel.Anim anim = new WingModel.Anim();
        anim.time = t;
        RenderType type = RenderTypes.entityTranslucent(Cosmetics.wingsTexture("owner_aura"));
        // zwei Schichten, die gegeneinander um den Spieler kreisen und dabei auf und ab schweben
        for (int i = 0; i < 2; i++) {
            float turn = (float) Math.toRadians((i == 0 ? t * 2.2f : 130f - t * 3.1f) % 360f);
            float size = i == 0 ? 1.3f : 0.95f;
            float bob = (float) Math.sin(t * 0.09f + i * 2.4f) * 0.09f;
            pose.pushPose();
            pose.translate(0f, 1.44f - i * 0.22f + bob, 0f); // Modellraum: Y nach unten, die Fuesse liegen bei 1.5
            collector.submitCustomGeometry(pose, type, (p, vc) -> aura.renderSorted(layer(p.pose(), turn, size), anim, false,
                    (x, y, z, u, v, nx, ny, nz) -> vc.addVertex(x, y, z, 0xFFFFFFFF, u, v, OverlayTexture.NO_OVERLAY, 0xF000F0, nx, ny, nz)));
            pose.popPose();
        }
    }

    /** Matrix einer Schicht: um die Hochachse gedreht und skaliert (direkt, PoseStack dreht je nach Version anders) */
    private static org.joml.Matrix4f layer(org.joml.Matrix4f base, float turn, float size) {
        return new org.joml.Matrix4f(base).rotateY(turn).scale(size);
    }
}

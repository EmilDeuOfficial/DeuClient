package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.cosmetics.SkinLayers;
import eu.deusmp.deucore.cosmetics.SkinLayersLayer;
import eu.deusmp.deucore.cosmetics.WingsLayer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bis 1.21.1: Fluegel-Ebene an den Spieler-Zeichner haengen. */
@Mixin(PlayerRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    @SuppressWarnings("unchecked")
    private void deucore$addWings(EntityRendererProvider.Context ctx, boolean slim, CallbackInfo ci) {
        ((LivingEntityRendererAccessor) this).deucore$addLayer(new WingsLayer((PlayerRenderer) (Object) this));
        ((LivingEntityRendererAccessor) this).deucore$addLayer(new SkinLayersLayer((PlayerRenderer) (Object) this));
    }

    /** die flache Schicht dort ausblenden, wo die dreidimensionale gezeichnet wird */
    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void deucore$skinLayers(AbstractClientPlayer player, CallbackInfo ci) {
        int parts = SkinLayersLayer.parts(player);
        if (parts == 0) return;
        PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) (Object) this).getModel();
        if ((parts & 1 << SkinLayers.HEAD) != 0) model.hat.visible = false;
        if ((parts & 1 << SkinLayers.BODY) != 0) model.jacket.visible = false;
        if ((parts & 1 << SkinLayers.RIGHT_ARM) != 0) model.rightSleeve.visible = false;
        if ((parts & 1 << SkinLayers.LEFT_ARM) != 0) model.leftSleeve.visible = false;
        if ((parts & 1 << SkinLayers.RIGHT_LEG) != 0) model.rightPants.visible = false;
        if ((parts & 1 << SkinLayers.LEFT_LEG) != 0) model.leftPants.visible = false;
    }
}

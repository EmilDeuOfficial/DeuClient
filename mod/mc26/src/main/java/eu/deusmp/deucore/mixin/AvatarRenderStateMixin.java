package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.cosmetics.DeuAvatarState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Speichert pro gerendertem Spieler, welche Deu-Flügel er trägt. */
@Mixin(AvatarRenderState.class)
public abstract class AvatarRenderStateMixin implements DeuAvatarState {
    @Unique
    private String deucore$wings = "";

    @Unique
    private int deucore$elytraPose = -1;

    @Unique
    private float deucore$wingScale = 1f;

    @org.spongepowered.asm.mixin.Unique
    private boolean deucore$aura = true;

    @Unique
    private eu.deusmp.deucore.cosmetics.SkinLayers.Mesh deucore$skinMesh;

    @Unique
    private int deucore$skinParts;

    @Override
    public eu.deusmp.deucore.cosmetics.SkinLayers.Mesh deucore$getSkinMesh() {
        return deucore$skinMesh;
    }

    @Override
    public int deucore$getSkinParts() {
        return deucore$skinParts;
    }

    @Override
    public void deucore$setSkin(eu.deusmp.deucore.cosmetics.SkinLayers.Mesh mesh, int parts) {
        this.deucore$skinMesh = mesh;
        this.deucore$skinParts = parts;
    }

    @Override
    public float deucore$getWingScale() {
        return deucore$wingScale;
    }

    @Override
    public void deucore$setWingScale(float scale) {
        this.deucore$wingScale = scale;
    }

    @Override
    public boolean deucore$getAura() {
        return deucore$aura;
    }

    @Override
    public void deucore$setAura(boolean aura) {
        this.deucore$aura = aura;
    }

    @Override
    public int deucore$getElytraPose() {
        return deucore$elytraPose;
    }

    @Override
    public void deucore$setElytraPose(int pose) {
        this.deucore$elytraPose = pose;
    }

    @Override
    public String deucore$getWings() {
        return deucore$wings;
    }

    @Override
    public void deucore$setWings(String wings) {
        this.deucore$wings = wings;
    }
}

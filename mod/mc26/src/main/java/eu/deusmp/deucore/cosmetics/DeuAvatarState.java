package eu.deusmp.deucore.cosmetics;

/** Zusatzdaten am AvatarRenderState (per Mixin): welche Flügel der Spieler trägt, wie groß, und ob sie die Elytra ersetzen. */
public interface DeuAvatarState {
    String deucore$getWings();

    void deucore$setWings(String wings);

    float deucore$getWingScale();

    void deucore$setWingScale(float scale);

    /** Owner-Aura dieses Spielers eingeschaltet? */
    boolean deucore$getAura();

    void deucore$setAura(boolean aura);

    /** Pose der Fluegel, die die Elytra ersetzen (siehe {@link ElytraWings}); -1 = normale Elytra */
    /** Netz der 3D-Skin-Schicht, null: flache Schicht von Minecraft */
    SkinLayers.Mesh deucore$getSkinMesh();

    /** Bit je Koerperteil (Reihenfolge wie in SkinLayers), das dreidimensional gezeichnet wird */
    int deucore$getSkinParts();

    void deucore$setSkin(SkinLayers.Mesh mesh, int parts);

    int deucore$getElytraPose();

    void deucore$setElytraPose(int pose);
}

package eu.deusmp.deucore;

/** Low Fire und Low Shield: Feuer und Schild in der Ich-Perspektive tiefer, damit man mehr sieht. */
public final class LowView {
    private LowView() {}

    /** Stufen im Mod-Menue */
    public static final String[] NAMES = {"Etwas", "Mittel", "Stark"};
    // auch bei "Stark" bleiben Feuer und Schild noch zu sehen
    private static final float[] FIRE = {0.03f, 0.065f, 0.1f};
    private static final float[] SHIELD = {0.04f, 0.08f, 0.12f};

    /** So weit rutscht das Feuer nach unten; 0 = aus */
    public static float fire() {
        DeuConfig cfg = DeuConfig.get();
        return cfg.lowFire ? FIRE[Math.floorMod(cfg.lowFireLevel, FIRE.length)] : 0f;
    }

    /** So weit rutscht der Schild nach unten; 0 = aus */
    public static float shield() {
        DeuConfig cfg = DeuConfig.get();
        return cfg.lowShield ? SHIELD[Math.floorMod(cfg.lowShieldLevel, SHIELD.length)] : 0f;
    }
}

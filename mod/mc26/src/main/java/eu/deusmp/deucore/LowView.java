package eu.deusmp.deucore;

/** Low Fire und Low Shield: Feuer und Schild in der Ich-Perspektive tiefer, damit man mehr sieht. */
public final class LowView {
    private LowView() {}

    /** Stufen im Mod-Menue */
    public static final String[] NAMES = {"Etwas", "Mittel", "Stark", "Ausgeblendet"};
    private static final int HIDDEN = 3;
    // auch bei "Stark" bleiben Feuer und Schild noch zu sehen
    private static final float[] FIRE = {0.07f, 0.12f, 0.17f};
    private static final float[] SHIELD = {0.08f, 0.14f, 0.2f};

    /** So weit rutscht das Feuer nach unten; 0 = aus */
    public static float fire() {
        DeuConfig cfg = DeuConfig.get();
        return cfg.lowFire && !fireHidden() ? FIRE[Math.floorMod(cfg.lowFireLevel, FIRE.length)] : 0f;
    }

    /** So weit rutscht der Schild nach unten; 0 = aus */
    public static float shield() {
        DeuConfig cfg = DeuConfig.get();
        return cfg.lowShield && !shieldHidden() ? SHIELD[Math.floorMod(cfg.lowShieldLevel, SHIELD.length)] : 0f;
    }

    public static boolean fireHidden() {
        DeuConfig cfg = DeuConfig.get();
        return cfg.lowFire && Math.floorMod(cfg.lowFireLevel, NAMES.length) == HIDDEN;
    }

    public static boolean shieldHidden() {
        DeuConfig cfg = DeuConfig.get();
        return cfg.lowShield && Math.floorMod(cfg.lowShieldLevel, NAMES.length) == HIDDEN;
    }
}

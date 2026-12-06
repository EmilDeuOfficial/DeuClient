package eu.deusmp.deucore;

import net.minecraft.world.phys.Vec3;

/**
 * Eigener Himmel: Himmelsfarbe (auch als Regenbogen), Abendrot, Sterne und Wolkenfarbe. Die Mixins der jeweiligen
 * Version geben die Farben des Spiels hier hinein und nehmen die geaenderten zurueck. Tag und Nacht, Regen und Gewitter
 * dunkeln die eigene Farbe genauso ab wie die des Spiels.
 */
public final class Sky {
    private Sky() {}

    /** Helligkeit des Himmels bei klarem Tag in der Ebene: dann gilt die eigene Farbe voll */
    private static final float DAY = 0.64f;

    private static boolean on() {
        return DeuConfig.get().skyOn;
    }

    /* ---------------- Farben als Zahlen 0..1 ---------------- */

    private static float luma(float[] c) {
        return 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2];
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /** Farbton 0..1, Saettigung 0..1, Helligkeit 0..1 als {r, g, b} */
    static float[] hsb(float hue, float saturation, float brightness) {
        hue = hue - (float) Math.floor(hue);
        float h = hue * 6f, f = h - (float) Math.floor(h);
        float p = brightness * (1 - saturation), q = brightness * (1 - saturation * f), t = brightness * (1 - saturation * (1 - f));
        return switch ((int) h % 6) {
            case 0 -> new float[]{brightness, t, p};
            case 1 -> new float[]{q, brightness, p};
            case 2 -> new float[]{p, brightness, t};
            case 3 -> new float[]{p, q, brightness};
            case 4 -> new float[]{t, p, brightness};
            default -> new float[]{brightness, p, q};
        };
    }

    private static float[] unpack(int argb) {
        return new float[]{(argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f};
    }

    private static int pack(int alpha, float[] c) {
        return alpha << 24 | Math.round(clamp(c[0]) * 255) << 16 | Math.round(clamp(c[1]) * 255) << 8 | Math.round(clamp(c[2]) * 255);
    }

    /* ---------------- Himmel ---------------- */

    /** @param c {r, g, b} des Himmels, wird bei eigener Farbe ersetzt */
    private static void sky(float[] c) {
        DeuConfig cfg = DeuConfig.get();
        if (!on() || cfg.skyMode == 0) return;
        float hue = cfg.skyHue / 360f;
        if (cfg.skyMode == 2) {
            // Regenbogen: ein Durchlauf dauert je nach Tempo eine Minute bis zwölf Sekunden
            double period = 60_000.0 / Math.max(1, Math.min(5, cfg.skyRainbowSpeed));
            hue = (float) (System.currentTimeMillis() % (long) period / period);
        }
        float[] own = hsb(hue, cfg.skySat / 100f, cfg.skyBri / 100f);
        float light = clamp(luma(c) / DAY);
        for (int i = 0; i < 3; i++) c[i] = own[i] * light;
    }

    public static int sky(int argb) {
        if (!on() || DeuConfig.get().skyMode == 0) return argb;
        float[] c = unpack(argb);
        sky(c);
        return pack(argb >>> 24, c);
    }

    public static Vec3 sky(Vec3 vanilla) {
        if (!on() || DeuConfig.get().skyMode == 0) return vanilla;
        float[] c = {(float) vanilla.x, (float) vanilla.y, (float) vanilla.z};
        sky(c);
        return new Vec3(c[0], c[1], c[2]);
    }

    public static org.joml.Vector3fc sky(org.joml.Vector3fc vanilla) {
        if (!on() || DeuConfig.get().skyMode == 0) return vanilla;
        float[] c = {vanilla.x(), vanilla.y(), vanilla.z()};
        sky(c);
        return new org.joml.Vector3f(c[0], c[1], c[2]);
    }

    /* ---------------- Abendrot ---------------- */

    /** @param c {r, g, b, Staerke}: die Staerke bleibt, ausser das Abendrot ist aus */
    private static void sunset(float[] c) {
        DeuConfig cfg = DeuConfig.get();
        if (!on() || cfg.sunsetMode == 0) return;
        if (cfg.sunsetMode == 1) {
            c[3] = 0f;
            return;
        }
        float[] own = hsb(cfg.sunsetHue / 360f, 0.75f, 1f);
        c[0] = own[0];
        c[1] = own[1];
        c[2] = own[2];
    }

    public static int sunset(int argb) {
        if (!on() || DeuConfig.get().sunsetMode == 0) return argb;
        float[] c = unpack(argb);
        sunset(c);
        return pack(Math.round(clamp(c[3]) * 255), c);
    }

    public static float[] sunsetArray(float[] vanilla) {
        if (vanilla == null || !on() || DeuConfig.get().sunsetMode == 0) return vanilla;
        float[] c = vanilla.clone();
        sunset(c);
        return c;
    }

    public static org.joml.Vector4fc sunset(org.joml.Vector4fc vanilla) {
        if (vanilla == null || !on() || DeuConfig.get().sunsetMode == 0) return vanilla;
        float[] c = {vanilla.x(), vanilla.y(), vanilla.z(), vanilla.w()};
        sunset(c);
        return new org.joml.Vector4f(c[0], c[1], c[2], c[3]);
    }

    /* ---------------- Sterne ---------------- */

    public static float stars(float vanilla) {
        DeuConfig cfg = DeuConfig.get();
        if (!on() || cfg.starsBright == 100 && !cfg.starsDay) return vanilla;
        float v = cfg.starsDay ? Math.max(vanilla, 0.6f) : vanilla;
        return clamp(v * cfg.starsBright / 100f);
    }

    /* ---------------- Wolken ---------------- */

    private static void clouds(float[] c) {
        DeuConfig cfg = DeuConfig.get();
        if (!on() || cfg.cloudMode == 0) return;
        float[] own = hsb(cfg.cloudHue / 360f, cfg.cloudSat / 100f, cfg.cloudBri / 100f);
        float light = clamp(luma(c));
        for (int i = 0; i < 3; i++) c[i] = own[i] * light;
    }

    public static int clouds(int argb) {
        if (!on() || DeuConfig.get().cloudMode == 0) return argb;
        float[] c = unpack(argb);
        clouds(c);
        return pack(argb >>> 24, c);
    }

    public static Vec3 clouds(Vec3 vanilla) {
        if (!on() || DeuConfig.get().cloudMode == 0) return vanilla;
        float[] c = {(float) vanilla.x, (float) vanilla.y, (float) vanilla.z};
        clouds(c);
        return new Vec3(c[0], c[1], c[2]);
    }
}

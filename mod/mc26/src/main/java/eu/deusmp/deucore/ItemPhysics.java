package eu.deusmp.deucore;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;

/**
 * Item Physics: Gegenstaende am Boden liegen, statt zu schweben und sich zu drehen.
 * Flache Items (Schwerter, Kohle, ...) legen sich hin, Bloecke stehen ruhig mit fester Ausrichtung,
 * in der Luft und im Wasser taumeln sie. Rein optisch, die Spielphysik bleibt unveraendert.
 *
 * Der Renderer kennt den Boden-Zustand erst beim Zeichnen nicht mehr (Zustand wird vorher gelesen), deshalb
 * wird er beim Auslesen in das unbenutzte Wackel-Offset des Render-Zustands geschrieben (je 1000 pro Stufe).
 */
public final class ItemPhysics {
    private ItemPhysics() {}

    public static final int AIR = 0, GROUND = 1, WATER = 2;
    private static final float STEP = 1000f;
    /** Drehgeschwindigkeit in der Luft: Aus, Langsam, Normal, Schnell */
    public static final String[] SPEED_NAMES = {"Aus", "Langsam", "Normal", "Schnell"};
    private static final float[] SPEEDS = {0f, 0.5f, 1f, 2f};

    /** Merkt sich den Zustand (Luft/Boden/Wasser) im Wackel-Offset des Render-Zustands */
    public static float mark(float bobOffset, int mode) {
        return bobOffset + mode * STEP;
    }

    public static int modeOf(float marked) {
        return Math.max(0, (int) (marked / STEP));
    }

    private static float seedOf(float marked) {
        return marked - modeOf(marked) * STEP;
    }

    /**
     * Setzt die Lage des Items neu. Der Aufruf kommt direkt vor dem Zeichnen: der Stapel hat dann noch das
     * Schweben und Drehen von Minecraft oben drauf, das wird verworfen und die eigene Lage gesetzt.
     *
     * @param marked   Wackel-Offset mit Zustand (siehe mark)
     * @param ageTicks Alter in Ticks mit Teil-Tick
     * @param block    true: dreidimensionales Modell (Block), false: flache Grafik
     */
    public static void apply(PoseStack pose, float marked, float ageTicks, boolean block) {
        DeuConfig cfg = DeuConfig.get();
        int mode = modeOf(marked);
        float seed = seedOf(marked);
        float speed = SPEEDS[Math.floorMod(cfg.itemPhysicsSpeed, SPEEDS.length)];
        boolean lieFlat = cfg.itemPhysicsFlat && !block;

        pose.popPose();
        pose.pushPose();

        Matrix4f m = new Matrix4f();
        if (mode == GROUND || speed == 0f) {
            // Boden: feste, fuer jedes Item zufaellige Ausrichtung
            if (lieFlat) m.translate(0f, 0.022f, 0f).rotateY(seed).rotateX((float) (Math.PI / 2));
            else if (block) m.translate(0f, -0.0625f, 0f).rotateY(seed);
            else m.translate(0f, 0.25f, 0f).rotateY(seed);
        } else {
            // Luft/Wasser: um die Mitte taumeln (Block: Mitte des Modells liegt 0.1875 ueber dem Ursprung)
            float t = ageTicks * speed * (mode == WATER ? 0.3f : 1f);
            float pivot = block ? 0.1875f : 0f;
            m.translate(0f, 0.125f, 0f)
                    .rotateY(seed + t * 0.11f)
                    .rotateX(seed * 2f + t * 0.23f)
                    .rotateZ(t * 0.17f)
                    .translate(0f, -pivot, 0f);
        }
        pose.mulPose(m);
    }
}

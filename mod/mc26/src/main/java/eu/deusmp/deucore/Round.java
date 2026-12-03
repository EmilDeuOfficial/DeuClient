package eu.deusmp.deucore;

/**
 * Ein Bild in vierfacher Aufloesung, in das abgerundete Flaechen mit weichen Kanten gezeichnet werden. Alle Angaben in
 * Punkten des Spiels; die Grafik wird im Spiel in ihrer urspruenglichen Groesse gezeichnet, nur eben feiner.
 */
final class Round {
    static final int F = 4;

    /** Groesse in Punkten des Spiels */
    final int w, h;
    /** F-fach vergroessert, ARGB */
    final int[] px;

    /** leeres (durchsichtiges) Bild */
    Round(int w, int h) {
        this.w = w;
        this.h = h;
        this.px = new int[w * F * h * F];
    }

    /** vorhandenes Bild vergroessern, ohne es weichzuzeichnen */
    Round(int[] base, int w, int h) {
        this(w, h);
        for (int y = 0; y < h * F; y++) {
            for (int x = 0; x < w * F; x++) px[y * w * F + x] = base[(y / F) * w + x / F];
        }
    }

    /** Rechteck mit runden Ecken: Rand (Breite line) und Fuellung; was ausserhalb der Rundung liegt, bleibt */
    void box(float x, float y, float bw, float bh, float radius, int fill, int border, float line) {
        box(x, y, bw, bh, new float[]{radius, radius, radius, radius}, fill, border, line, null, null);
    }

    /**
     * @param radii   Radien oben links, oben rechts, unten rechts, unten links
     * @param outside Farbe innerhalb des Rechtecks, aber ausserhalb der Rundung; null: bleibt wie sie ist
     * @param only    nur diese Punkte des Spiels (y * w + x) veraendern; null: alle
     */
    void box(float x, float y, float bw, float bh, float[] radii, int fill, int border, float line, Integer outside, boolean[] only) {
        int x0 = Math.max(0, (int) Math.floor(x * F)), x1 = Math.min(w * F, (int) Math.ceil((x + bw) * F));
        int y0 = Math.max(0, (int) Math.floor(y * F)), y1 = Math.min(h * F, (int) Math.ceil((y + bh) * F));
        for (int j = y0; j < y1; j++) {
            for (int i = x0; i < x1; i++) {
                if (only != null && !only[(j / F) * w + i / F]) continue;
                float dx = (i + 0.5f) / F - (x + bw / 2), dy = (j + 0.5f) / F - (y + bh / 2);
                float r = dx < 0 ? (dy < 0 ? radii[0] : radii[3]) : (dy < 0 ? radii[1] : radii[2]);
                float qx = Math.abs(dx) - bw / 2 + r, qy = Math.abs(dy) - bh / 2 + r;
                // Abstand zur Kante: negativ innen
                float d = (float) Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - r;
                int at = j * w * F + i;
                int inside = mix(border, fill, clamp(0.5f - (d + line) * F));
                px[at] = mix(outside == null ? px[at] : outside, inside, clamp(0.5f - d * F));
            }
        }
    }

    /** Abgerundete Flaeche mit senkrechtem Verlauf, ueber das Vorhandene gelegt */
    void shade(float x, float y, float bw, float bh, float radius, int top, int bottom) {
        for (int j = 0; j < h * F; j++) {
            float v = (j + 0.5f) / F;
            int color = mix(top, bottom, clamp((v - y) / bh));
            for (int i = 0; i < w * F; i++) {
                over(j * w * F + i, color, clamp(0.5f - distance((i + 0.5f) / F, v, x, y, bw, bh, radius) * F));
            }
        }
    }

    /** weicher Schein um eine abgerundete Flaeche, spread Punkte weit nach aussen */
    void glow(float x, float y, float bw, float bh, float radius, float spread, int color) {
        for (int j = 0; j < h * F; j++) {
            for (int i = 0; i < w * F; i++) {
                float d = distance((i + 0.5f) / F, (j + 0.5f) / F, x, y, bw, bh, radius);
                if (d <= 0 || d >= spread) continue;
                float t = 1 - d / spread;
                over(j * w * F + i, color, t * t);
            }
        }
    }

    /** Strich mit runden Enden */
    void line(float x1, float y1, float x2, float y2, float width, int color) {
        float vx = x2 - x1, vy = y2 - y1, length = vx * vx + vy * vy;
        for (int j = 0; j < h * F; j++) {
            for (int i = 0; i < w * F; i++) {
                float u = (i + 0.5f) / F - x1, v = (j + 0.5f) / F - y1;
                float t = clamp((u * vx + v * vy) / length);
                float d = (float) Math.hypot(u - t * vx, v - t * vy) - width / 2;
                over(j * w * F + i, color, clamp(0.5f - d * F));
            }
        }
    }

    /** Abstand zur Kante eines Rechtecks mit runden Ecken: negativ innen */
    private static float distance(float u, float v, float x, float y, float bw, float bh, float r) {
        float qx = Math.abs(u - (x + bw / 2)) - bw / 2 + r, qy = Math.abs(v - (y + bh / 2)) - bh / 2 + r;
        return (float) Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - r;
    }

    /** eine Farbe mit der Deckung cover ueber einen Punkt legen */
    private void over(int at, int color, float cover) {
        float top = (color >>> 24) / 255f * cover;
        if (top <= 0) return;
        float below = (px[at] >>> 24) / 255f * (1 - top), alpha = top + below;
        int out = Math.round(alpha * 255) << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            out |= Math.round((((color >> shift) & 255) * top + ((px[at] >> shift) & 255) * below) / alpha) << shift;
        }
        px[at] = out;
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    /** Zwischenfarbe; durchsichtige Anteile faerben nicht ab */
    private static int mix(int a, int b, float t) {
        if (t <= 0) return a;
        if (t >= 1) return b;
        float aa = (a >>> 24) * (1 - t), ba = (b >>> 24) * t, alpha = aa + ba;
        if (alpha < 0.5f) return 0;
        int out = Math.round(alpha) << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            out |= Math.round((((a >> shift) & 255) * aa + ((b >> shift) & 255) * ba) / alpha) << shift;
        }
        return out;
    }
}

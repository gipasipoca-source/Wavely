package it.valori.wavely;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.util.ArrayList;
import java.util.List;

/**
 * I colori vivi presi dalla copertina: la tinta della barra, le tre onde e la serie per il visualizer.
 * Come il player della tendina di Samsung: una copertina oro dà una barra arancio intenso con onde arancio, gialle e pesca.
 */
final class Vivid {
    /** Tonalità della copertina e tonalità della barra: i gialli vanno verso l'arancio, i verdi acqua verso l'azzurro, il resto quasi non cambia. */
    private static final float[] FROM = {0, 20, 36, 56, 75, 100, 150, 173, 200, 230, 360}, TO = {0, 14, 23, 44, 66, 100, 156, 192, 207, 230, 360};
    private static final int BINS = 36;
    static final int[] GREYS = {0xFFFFFFFF, 0xFFAEB4C0, 0xFF737B8C};

    private Vivid() {
    }

    static int[] pixels(Bitmap art) {
        Bitmap s = Artwork.software(Bitmap.createScaledBitmap(Artwork.software(art), 32, 32, true));
        int[] p = new int[32 * 32];
        s.getPixels(p, 0, 32, 0, 0, 32, 32);
        return p;
    }

    /** La tinta della barra; "otherwise" se la copertina è in bianco e nero. */
    static int accent(int[] pixels, int otherwise) {
        List<float[]> all = hues(pixels);
        return all.isEmpty() ? otherwise : bar(all.get(0)[0], all.get(0)[1]);
    }

    private static int bar(float hue, float sat) {
        int i = 1;
        while (hue > FROM[i]) i++;
        float h = TO[i - 1] + (TO[i] - TO[i - 1]) * (hue - FROM[i - 1]) / (FROM[i] - FROM[i - 1]);
        // Arancio e giallo sono intensi solo a tinta piena; rossi, blu e viola a tinta piena si leggono male sul nero.
        boolean warm = h >= 12 && h < 70;
        float s = warm ? 1 : h >= 210 || h < 12 ? .74f : .82f;
        s *= Math.min(1, .3f + sat * 1.6f);
        int c = hsv(h, s, warm ? .9f : 1);
        // I blu sono scuri per natura: si schiariscono quanto basta per vederli sul nero.
        while (Color.luminance(c) < .16f) c = hsv(h, s -= .02f, 1);
        return c;
    }

    /** I colori delle tre onde per una tinta: la stessa, una vicina e una chiara. Vale anche per le tinte scelte a mano. */
    static int[] waves(int accent) {
        float[] c = new float[3];
        Color.colorToHSV(accent, c);
        // Bianco o grigio: tre trasparenze, altrimenti le onde non si distinguono.
        if (c[1] < .1f) return new int[]{accent, 0x99000000 | accent & 0xFFFFFF, 0xCCFFFFFF};
        boolean warm = c[0] >= 12 && c[0] < 70;
        // Per l'arancio il vicino è il giallo; per l'azzurro il verde acqua.
        int near = warm ? hsv(Math.min(62, c[0] + 31), Math.min(c[1], .82f), 1) : hsv(c[0] - 13, c[1] * .6f, 1);
        return new int[]{hsv(c[0], c[1], 1), near, hsv(c[0] - (warm ? 5 : 10), c[1] * .4f, 1)};
    }

    /** Da 3 a 5 colori diversi presenti nella copertina, in ordine di tonalità. Se ne ha uno solo, si aggiungono i suoi vicini. */
    static int[] many(int[] pixels) {
        List<float[]> all = hues(pixels);
        if (all.isEmpty()) return GREYS;
        List<Integer> out = new ArrayList<>();
        int[] w = waves(bar(all.get(0)[0], all.get(0)[1]));
        if (all.size() == 1) return w;
        if (all.size() == 2) {
            out.add(w[1]);
            for (float[] h : all) out.add(hsv(h[0], strong(h[1]), 1));
        } else {
            // Si parte dopo il salto più grande, così i colori vicini restano vicini nella sfumatura.
            all.sort((a, b) -> Float.compare(a[0], b[0]));
            int n = all.size(), start = 0;
            float gap = 0;
            for (int i = 0; i < n; i++) {
                float g = (all.get(i)[0] - all.get((i + n - 1) % n)[0] + 360) % 360;
                if (g > gap) {
                    gap = g;
                    start = i;
                }
            }
            for (int i = 0; i < n; i++) {
                float[] h = all.get((start + i) % n);
                out.add(hsv(h[0], strong(h[1]), 1));
            }
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    private static float strong(float sat) {
        return Math.max(.5f, Math.min(.88f, sat * 1.2f));
    }

    /** Le tonalità che contano, dalla più presente: {tonalità, saturazione}, al massimo 5 e lontane tra loro. Vuota se non c'è colore. */
    private static List<float[]> hues(int[] pixels) {
        float[] c = new float[3], weight = new float[BINS], sat = new float[BINS];
        double[] x = new double[BINS], y = new double[BINS];
        for (int p : pixels) {
            Color.colorToHSV(p, c);
            float w = c[1] * c[1] * c[2];
            int i = Math.min(BINS - 1, (int) (c[0] * BINS / 360));
            weight[i] += w;
            sat[i] += w * c[1];
            x[i] += w * Math.cos(Math.toRadians(c[0]));
            y[i] += w * Math.sin(Math.toRadians(c[0]));
        }
        List<float[]> out = new ArrayList<>();
        float first = 0;
        while (out.size() < 5) {
            // Si contano tre fette vicine: una tinta a cavallo di due fette vale intera.
            int best = -1;
            float most = 0;
            for (int i = 0; i < BINS; i++) {
                float w = weight[(i + BINS - 1) % BINS] + weight[i] + weight[(i + 1) % BINS];
                if (weight[i] > 0 && w > most) {
                    most = w;
                    best = i;
                }
            }
            if (best < 0 || most < pixels.length * .0035f || most < first * .06f) break;
            if (first == 0) first = most;
            double sx = 0, sy = 0;
            float s = 0;
            for (int d = -1; d <= 1; d++) {
                int i = (best + d + BINS) % BINS;
                sx += x[i];
                sy += y[i];
                s += sat[i];
            }
            out.add(new float[]{(float) ((Math.toDegrees(Math.atan2(sy, sx)) + 360) % 360), s / most});
            for (int d = -2; d <= 2; d++) weight[(best + d + BINS) % BINS] = 0;
        }
        return out;
    }

    private static int hsv(float h, float s, float v) {
        return Color.HSVToColor(new float[]{(h + 360) % 360, s, v});
    }
}

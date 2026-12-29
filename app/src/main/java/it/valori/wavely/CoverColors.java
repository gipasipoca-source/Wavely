package it.valori.wavely;

import android.graphics.Bitmap;
import android.graphics.Color;

/**
 * Il tema "Copertina": due colori della copertina che scendono verso uno sfondo quasi nero, e una tinta per cursori e pulsanti.
 * La luminosità è limitata, così il testo bianco si legge con qualsiasi copertina.
 */
final class CoverColors {
    /** Luminosità massima dei due colori di sfondo e minima della tinta (0-1, come nelle regole di contrasto WCAG). */
    private static final float TOP_MAX = .10f, MIDDLE_MAX = .055f, ACCENT_MIN = .40f;
    /** Senza copertina: gli stessi toni dello sfondo del widget. */
    static final CoverColors NONE = new CoverColors(177, .75f, 195, .7f);

    final int top, middle, end, accent, onAccent;
    /** La scheda sopra lo sfondo, a tinta unita: per le finestre. */
    final int card;

    private CoverColors(float hue, float sat, float hue2, float sat2) {
        top = dark(hue, sat, .72f, TOP_MAX);
        middle = dark(hue2, sat2, .5f, MIDDLE_MAX);
        end = VisualStyle.blend(new int[]{0xFF08080B, middle}, .12f);
        card = VisualStyle.blend(new int[]{0xFF0C0C10, middle}, .5f);
        accent = light(hue, sat);
        onAccent = 0xFF0B0B0D;
    }

    static CoverColors of(Bitmap art) {
        if (art == null) return NONE;
        Bitmap s = Artwork.software(Bitmap.createScaledBitmap(Artwork.software(art), 24, 24, true));
        int[] pixels = new int[s.getWidth() * s.getHeight()];
        s.getPixels(pixels, 0, s.getWidth(), 0, 0, s.getWidth(), s.getHeight());
        return of(pixels);
    }

    static CoverColors of(int[] pixels) {
        float[] hsv = new float[3], hue = new float[12], sat = new float[12], weight = new float[12];
        for (int p : pixels) {
            Color.colorToHSV(p, hsv);
            float w = hsv[1] * hsv[1] * hsv[2];
            int i = Math.min(11, (int) (hsv[0] / 30f));
            weight[i] += w;
            hue[i] += w * hsv[0];
            sat[i] += w * hsv[1];
        }
        int a = 0;
        for (int i = 1; i < 12; i++) if (weight[i] > weight[a]) a = i;
        // Bianco e nero: gradiente grigio e tinta chiara, come la copertina.
        if (weight[a] < pixels.length * .0035f) return new CoverColors(230, .06f, 230, .06f);
        // Il secondo colore dev'essere diverso dal primo e contare davvero; altrimenti si resta sulla stessa tonalità.
        int b = a;
        for (int i = 0; i < 12; i++) {
            int far = Math.min(Math.abs(i - a), 12 - Math.abs(i - a));
            if (far >= 2 && weight[i] > weight[a] * .15f && (b == a || weight[i] > weight[b])) b = i;
        }
        return new CoverColors(hue[a] / weight[a], sat[a] / weight[a], hue[b] / weight[b], sat[b] / weight[b]);
    }

    private static int dark(float hue, float sat, float value, float max) {
        int c;
        do {
            c = Color.HSVToColor(new float[]{hue, sat, value});
            value -= .02f;
        } while (Color.luminance(c) > max);
        return c;
    }

    private static int light(float hue, float sat) {
        int c;
        sat = Math.min(sat, .72f);
        do {
            c = Color.HSVToColor(new float[]{hue, Math.max(0, sat), 1f});
            sat -= .02f;
        } while (Color.luminance(c) < ACCENT_MIN);
        return c;
    }

    /** Per la pagina: le variabili CSS del tema. */
    String json() {
        return "{\"--ca\":\"" + hex(top) + "\",\"--cb\":\"" + hex(middle) + "\",\"--ce\":\"" + hex(end) + "\",\"--cs\":\"" + hex(card)
                + "\",\"--accent\":\"" + hex(accent) + "\",\"--onacc\":\"" + hex(onAccent) + "\"}";
    }

    private static String hex(int c) {
        return String.format("#%06x", c & 0xFFFFFF);
    }
}

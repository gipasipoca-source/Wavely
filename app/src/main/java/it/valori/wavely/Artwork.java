package it.valori.wavely;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Sfondo del widget: la copertina ritagliata alla misura giusta, scurita ed eventualmente sfocata. */
final class Artwork {
    private static final int MAX_WIDTH = 1080;

    private Artwork() {
    }

    static Bitmap background(Context c, Bitmap art, int width, int height) {
        float k = Math.min(1f, MAX_WIDTH / (float) Math.max(1, width));
        int w = Math.max(1, Math.round(width * k)), h = Math.max(1, Math.round(height * k));
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (art == null) {
            p.setShader(new LinearGradient(0, 0, w, h, new int[]{0xFF0B3A3C, 0xFF061A1D, 0xFF030607}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, p);
            p.setShader(new RadialGradient(w / 2f, h * .1f, w * .45f, 0x5529B6B0, 0x0029B6B0, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, p);
            return out;
        }
        Bitmap src = software(art);
        if (Prefs.blur(c)) src = soften(src);
        float s = Math.max(w / (float) src.getWidth(), h / (float) src.getHeight());
        Matrix m = new Matrix();
        m.setScale(s, s);
        m.postTranslate((w - src.getWidth() * s) / 2f, (h - src.getHeight() * s) / 2f);
        canvas.drawBitmap(src, m, p);
        int dim = Math.round(Prefs.dim(c) * 2.3f);
        canvas.drawColor(Color.argb(dim, 0, 0, 0));
        // Bordi un po' più scuri: testi e pulsanti restano leggibili anche su copertine chiare.
        int edge = Color.argb(Math.min(255, 40 + dim / 2), 0, 0, 0);
        p.setShader(new LinearGradient(0, 0, w, 0, new int[]{edge, 0, 0, edge}, new float[]{0, .3f, .7f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, p);
        p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0, 0, edge}, new float[]{0, .4f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, p);
        return out;
    }

    /** I player possono dare immagini "hardware", che non si possono disegnare né leggere: se ne fa una copia normale. */
    static Bitmap software(Bitmap b) {
        if (b.getConfig() != Bitmap.Config.HARDWARE) return b;
        Bitmap copy = b.copy(Bitmap.Config.ARGB_8888, false);
        return copy == null ? b : copy;
    }

    /** Sfocatura leggera e veloce: si riduce a tappe e si riallarga a tappe con il filtro bilineare. */
    private static Bitmap soften(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        Bitmap x = b;
        while (Math.min(w, h) > 40) {
            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
            x = Bitmap.createScaledBitmap(x, w, h, true);
        }
        for (int i = 0; i < 3; i++) {
            w *= 2;
            h *= 2;
            x = Bitmap.createScaledBitmap(x, w, h, true);
        }
        return x;
    }

    /** Il colore più vivo della copertina, abbastanza chiaro da vedersi sullo sfondo scuro. */
    static int accent(Bitmap art) {
        if (art == null) return Prefs.DEFAULT_ACCENT;
        Bitmap s = software(Bitmap.createScaledBitmap(software(art), 24, 24, true));
        float[] hsv = new float[3], sum = new float[12], weight = new float[12];
        for (int y = 0; y < s.getHeight(); y++) {
            for (int x = 0; x < s.getWidth(); x++) {
                Color.colorToHSV(s.getPixel(x, y), hsv);
                float w = hsv[1] * hsv[1] * hsv[2];
                int i = Math.min(11, (int) (hsv[0] / 30f));
                weight[i] += w;
                sum[i] += w * hsv[0];
            }
        }
        int best = 0;
        for (int i = 1; i < 12; i++) if (weight[i] > weight[best]) best = i;
        // Copertina in bianco e nero: resta il colore di partenza.
        if (weight[best] < 2f) return Prefs.DEFAULT_ACCENT;
        return Color.HSVToColor(new float[]{sum[best] / weight[best], .72f, 1f});
    }
}

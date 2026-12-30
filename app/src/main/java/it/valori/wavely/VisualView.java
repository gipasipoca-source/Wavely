package it.valori.wavely;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** Disegna il visualizer. Non sa da dove arrivano i dati: riceve le altezze, da 0 a 1. */
final class VisualView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;
    private VisualStyle style = new VisualStyle();
    private int[] colors = {0xFFFFFFFF};
    private float[] level = new float[0];
    /** Solo per "peaks": il punto più alto di ogni barra, che resta un attimo e poi scende. */
    private final Peaks peaks = new Peaks();
    private long last;
    private float gain = 1;
    private Shader shader;

    VisualView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void style(VisualStyle s, int cover, int[] covers) {
        style = s;
        colors = s.colors(cover, covers);
        shader = null;
        invalidate();
    }

    /** @param g quanta parte dell'altezza usare, da 0 a 1 */
    void level(float[] l, float g) {
        level = l;
        gain = g;
        long now = SystemClock.uptimeMillis();
        peaks.feed(l, Math.min(.1f, (now - last) / 1000f));
        last = now;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        shader = null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int n = level.length, w = getWidth(), h = getHeight();
        if (n == 0 || w == 0) return;
        boolean curve = "wave".equals(style.shape) || "line".equals(style.shape) || "ribbon".equals(style.shape);
        if (curve) curve(canvas, n, w, h);
        else {
            float step = (float) w / n, thick = Math.max(density, step * .62f);
            for (int i = 0; i < n; i++) {
                paint.setColor(style.blend ? VisualStyle.blend(colors, n == 1 ? 0 : (float) i / (n - 1)) : colors[i % colors.length]);
                float x = step * i + (step - thick) / 2;
                float v = level[i] * gain;
                switch (style.shape) {
                    case "dots":
                        dots(canvas, x, thick, step, v, h);
                        break;
                    case "mirror":
                        mirror(canvas, x, thick, v, h);
                        break;
                    case "blocks":
                        blocks(canvas, x, thick, v, h);
                        break;
                    case "peaks":
                        peak(canvas, x, thick, v, peaks.at(i) * gain, h);
                        break;
                    default:
                        bar(canvas, x, thick, v, h);
                }
            }
        }
    }

    private void bar(Canvas canvas, float x, float thick, float v, int h) {
        float r = Math.min(thick / 2, 5 * density), top = h - Math.max(2 * density, v * h);
        // In basso senza curva: la barra esce dal bordo.
        canvas.save();
        canvas.clipRect(x, 0, x + thick, h);
        canvas.drawRoundRect(x, top, x + thick, h + r, r, r, paint);
        canvas.restore();
    }

    private void dots(Canvas canvas, float x, float thick, float step, float v, int h) {
        float size = Math.min(thick, 7 * density), gap = Math.max(size + 1.5f * density, Math.min(step, size * 1.5f));
        int all = Math.max(1, (int) (h / gap)), lit = Math.max(1, Math.round(v * all));
        for (int i = 0; i < lit; i++) canvas.drawCircle(x + thick / 2, h - gap * (i + .5f), size / 2, paint);
    }

    /** Dal centro verso l'alto e verso il basso, in parti uguali. */
    private void mirror(Canvas canvas, float x, float thick, float v, int h) {
        float r = Math.min(thick / 2, 5 * density), half = Math.max(density, v * h / 2);
        canvas.drawRoundRect(x, h / 2f - half, x + thick, h / 2f + half, r, r, paint);
    }

    /** Come le luci di un vecchio stereo: tacche accese una sopra l'altra. */
    private void blocks(Canvas canvas, float x, float thick, float v, int h) {
        float tall = 5 * density, gap = tall + 2 * density, r = Math.min(thick / 2, 1.5f * density);
        int all = Math.max(1, (int) (h / gap)), lit = Math.max(1, Math.round(v * all));
        for (int i = 0; i < lit; i++) canvas.drawRoundRect(x, h - gap * i - tall, x + thick, h - gap * i, r, r, paint);
    }

    /** Una barra con sopra una tacca che scende più piano. */
    private void peak(Canvas canvas, float x, float thick, float v, float top, int h) {
        float tall = 3 * density, gap = 2 * density, room = h - tall - gap;
        float bar = Math.max(2 * density, v * room), y = h - Math.max(bar, top * room) - gap, r = Math.min(thick / 2, tall / 2);
        canvas.drawRect(x, h - bar, x + thick, h, paint);
        canvas.drawRoundRect(x, y - tall, x + thick, y, r, r, paint);
    }

    private void curve(Canvas canvas, int n, int w, int h) {
        if (shader == null && colors.length > 1) {
            int[] c = colors;
            float[] at = null;
            if (!style.blend) {
                // Colori netti anche nella curva: ogni colore occupa la sua parte.
                c = new int[colors.length * 2];
                at = new float[c.length];
                for (int i = 0; i < colors.length; i++) {
                    c[2 * i] = c[2 * i + 1] = colors[i];
                    at[2 * i] = (float) i / colors.length;
                    at[2 * i + 1] = (float) (i + 1) / colors.length;
                }
            }
            shader = new LinearGradient(0, 0, w, 0, c, at, Shader.TileMode.CLAMP);
        }
        paint.setColor(colors[0]);
        paint.setShader(shader);
        if ("ribbon".equals(style.shape)) {
            ribbon(canvas, n, w, h);
            paint.setShader(null);
            return;
        }
        boolean line = "line".equals(style.shape);
        float pad = line ? 2 * density : 0, room = h - 2 * pad, step = (float) w / (n - 1);
        path.rewind();
        float x0 = 0, y0 = h - pad - level[0] * gain * room;
        path.moveTo(0, y0);
        for (int i = 1; i < n; i++) {
            float x = step * i, y = h - pad - level[i] * gain * room, mid = (x0 + x) / 2;
            path.cubicTo(mid, y0, mid, y, x, y);
            x0 = x;
            y0 = y;
        }
        if (line) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3 * density);
        } else {
            path.lineTo(w, h);
            path.lineTo(0, h);
            path.close();
        }
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
    }

    /** Una fascia piena attorno al centro: la curva di sopra all'andata, quella di sotto al ritorno. */
    private void ribbon(Canvas canvas, int n, int w, int h) {
        float step = (float) w / (n - 1), middle = h / 2f;
        path.rewind();
        path.moveTo(0, middle - half(0, h));
        for (int i = 1; i < n; i++) ribbonTo(step * (i - 1), step * i, middle - half(i - 1, h), middle - half(i, h));
        path.lineTo(w, middle + half(n - 1, h));
        for (int i = n - 2; i >= 0; i--) ribbonTo(step * (i + 1), step * i, middle + half(i + 1, h), middle + half(i, h));
        path.close();
        canvas.drawPath(path, paint);
    }

    private float half(int i, int h) {
        return Math.max(density, level[i] * gain * h / 2);
    }

    private void ribbonTo(float x0, float x, float y0, float y) {
        float mid = (x0 + x) / 2;
        path.cubicTo(mid, y0, mid, y, x, y);
    }
}

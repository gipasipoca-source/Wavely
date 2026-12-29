package it.valori.wavely;

/**
 * Dai dati di Visualizer (FFT a 8 bit) all'altezza delle barre, da 0 a 1: bassi a sinistra, acuti a destra.
 * Le barre salgono subito e scendono piano. Il volume si adatta da solo, così anche un brano piano si vede. Java puro.
 */
final class Spectrum {
    private static final double LOW = 45, HIGH = 14000;
    /** Quanti decibel stanno tra una barra a terra e una piena. */
    private static final float RANGE = 34;

    private final float[] level;
    private float top = 30;

    Spectrum(int bars) {
        level = new float[bars];
    }

    float[] level() {
        return level;
    }

    /** Vero se nell'ultimo dato c'era del suono. */
    static boolean sound(byte[] fft) {
        for (int i = 2; i < fft.length; i++) if (fft[i] > 2 || fft[i] < -2) return true;
        return false;
    }

    /** @param rate campioni al secondo; @param dt secondi dall'ultima volta */
    void feed(byte[] fft, int rate, float dt) {
        int bins = fft.length / 2;
        float width = (float) rate / fft.length, loud = 0;
        float[] db = new float[level.length];
        for (int b = 0; b < level.length; b++) {
            double from = LOW * Math.pow(HIGH / LOW, (double) b / level.length) / width;
            double to = LOW * Math.pow(HIGH / LOW, (double) (b + 1) / level.length) / width;
            float m = 0;
            if (to - from < 1) {
                // Nei bassi una barra è più stretta di un dato: si sfuma tra i due vicini.
                double at = (from + to) / 2;
                int i = (int) at;
                float f = (float) (at - i);
                m = size(fft, i, bins) * (1 - f) + size(fft, i + 1, bins) * f;
            } else {
                for (int i = (int) Math.ceil(from); i < to; i++) m = Math.max(m, size(fft, i, bins));
            }
            // Nella musica gli acuti sono più deboli: si alzano un po', altrimenti la destra resterebbe sempre ferma.
            db[b] = m <= 1 ? 0 : (float) (20 * Math.log10(m)) + 12f * b / level.length;
            loud = Math.max(loud, db[b]);
        }
        top = loud > top ? top + (loud - top) * Math.min(1, dt * 8) : Math.max(24, top - dt * 2.5f);
        for (int b = 0; b < level.length; b++) {
            float v = db[b] <= 0 ? 0 : Math.max(0, Math.min(1, 1 - (top - db[b]) / RANGE));
            step(b, v * v * (3 - 2 * v), dt);
        }
    }

    /** Senza musica le barre scendono a zero. Vero quando sono tutte a terra. */
    boolean fall(float dt) {
        boolean flat = true;
        for (int b = 0; b < level.length; b++) {
            step(b, 0, dt);
            flat &= level[b] < .005f;
        }
        return flat;
    }

    private void step(int b, float v, float dt) {
        float speed = v > level[b] ? 22 : 6;
        level[b] += (v - level[b]) * Math.min(1, dt * speed);
    }

    private static float size(byte[] fft, int bin, int bins) {
        if (bin < 1 || bin >= bins) return 0;
        return (float) Math.hypot(fft[2 * bin], fft[2 * bin + 1]);
    }
}

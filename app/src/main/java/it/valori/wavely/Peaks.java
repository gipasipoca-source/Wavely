package it.valori.wavely;

/** I picchi delle barre: salgono subito, restano fermi un attimo e poi scendono a velocità costante. Java puro. */
final class Peaks {
    /** Secondi fermi in cima, e quanta altezza (da 0 a 1) perdono al secondo: a musica ferma arrivano a terra con le barre. */
    private static final float HOLD = .25f, FALL = 1.5f;

    private float[] top = new float[0], still = new float[0];

    /** @param dt secondi dall'ultima volta */
    void feed(float[] level, float dt) {
        if (top.length != level.length) {
            top = new float[level.length];
            still = new float[level.length];
        }
        for (int i = 0; i < level.length; i++) {
            still[i] += dt;
            if (still[i] > HOLD) top[i] -= FALL * dt;
            if (level[i] >= top[i]) {
                top[i] = level[i];
                still[i] = 0;
            }
        }
    }

    float at(int i) {
        return i < top.length ? top[i] : 0;
    }
}

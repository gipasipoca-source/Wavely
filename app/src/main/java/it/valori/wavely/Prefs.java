package it.valori.wavely;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

/** Impostazioni dell'app e del widget. */
final class Prefs {
    static final int DEFAULT_ACCENT = 0xFF2FC8FF, DEFAULT_DIM = 45;

    private Prefs() {
    }

    static SharedPreferences of(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    /** Quanto si scurisce la copertina, da 0 a 100. */
    static int dim(Context c) {
        return Math.max(0, Math.min(100, of(c).getInt("dim", DEFAULT_DIM)));
    }

    static boolean blur(Context c) {
        return of(c).getBoolean("blur", false);
    }

    /** "cover" (dalla copertina) oppure un colore "#rrggbb". */
    static String accent(Context c) {
        return of(c).getString("accent", "#2fc8ff");
    }

    static int accentColor(Context c, int fromCover) {
        String a = accent(c);
        if ("cover".equals(a)) return fromCover;
        try {
            return Color.parseColor(a);
        } catch (IllegalArgumentException e) {
            return DEFAULT_ACCENT;
        }
    }

    /** Il player da seguire: il nome del pacchetto, o vuoto per seguire quello che suona. */
    static String player(Context c) {
        return of(c).getString("player", "");
    }

    /** Che cosa apre il pulsante dell'uscita audio: "panel" (quello di Wavely), "system", "bluetooth" o "volume". */
    static String output(Context c) {
        return of(c).getString("output", "panel");
    }
}

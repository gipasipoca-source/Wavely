package it.valori.wavely;

import android.content.Context;
import android.content.res.Configuration;

/** Temi dell'app, quelli di Voltly (mancano Dieselpunk e Giornale) più "cover", con i colori della copertina. "auto" segue Android. Il widget non cambia con il tema. */
final class Theme {
    static final int BG_LIGHT = 0xFFF2F2F4, BG_DARK = 0xFF000000;
    static final int FUTURE_BG = 0xFF04050E;

    private Theme() {
    }

    static boolean valid(String t) {
        return "auto".equals(t) || "light".equals(t) || "dark".equals(t) || "amoled".equals(t) || "dynamic".equals(t)
                || "cover".equals(t) || "futuristic".equals(t);
    }

    static String get(Context c) {
        String t = Prefs.of(c).getString("theme", "auto");
        // Fino alla 1.4.0 al posto di "Copertina" c'era "Giornale".
        if ("newspaper".equals(t)) return "cover";
        return valid(t) ? t : "auto";
    }

    static void set(Context c, String theme) {
        if (valid(theme)) Prefs.of(c).edit().putString("theme", theme).apply();
    }

    static boolean systemNight(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    static boolean night(Context c) {
        switch (get(c)) {
            case "dark":
            case "amoled":
            case "futuristic":
            case "cover":
                return true;
            case "light":
                return false;
            default:
                return systemNight(c);
        }
    }
}

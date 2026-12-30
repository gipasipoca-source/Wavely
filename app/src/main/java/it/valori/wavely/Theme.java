package it.valori.wavely;

import android.content.Context;
import android.content.res.Configuration;

/** Temi dell'app, quelli di Voltly (mancano Dieselpunk, Giornale e Futuristico) più "cover", con i colori della copertina, che è quello predefinito. "auto" segue Android. Il widget non cambia con il tema. */
final class Theme {
    static final int BG_LIGHT = 0xFFF2F2F4, BG_DARK = 0xFF000000;
    /** Il tema di chi non ne ha mai scelto uno. */
    static final String DEFAULT = "cover";

    private Theme() {
    }

    static boolean valid(String t) {
        return "auto".equals(t) || "light".equals(t) || "dark".equals(t) || "amoled".equals(t) || "dynamic".equals(t)
                || "cover".equals(t);
    }

    static String get(Context c) {
        String t = Prefs.of(c).getString("theme", DEFAULT);
        // Chi aveva un tema tolto ("newspaper" fino alla 1.4.0, "futuristic" fino alla 1.8.2) passa a quello predefinito.
        return valid(t) ? t : DEFAULT;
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
            case "cover":
                return true;
            case "light":
                return false;
            default:
                return systemNight(c);
        }
    }
}

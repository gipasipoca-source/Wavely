package it.valori.wavely;

import android.content.Context;
import android.content.res.Configuration;

/** Temi dell'app, gli stessi di Voltly (manca il Dieselpunk): "auto" segue Android. Il widget non cambia con il tema. */
final class Theme {
    static final int BG_LIGHT = 0xFFF2F2F4, BG_DARK = 0xFF000000;
    static final int PAPER_LIGHT = 0xFFF4ECD8, PAPER_DARK = 0xFF0D0B08, FUTURE_BG = 0xFF04050E;

    private Theme() {
    }

    static boolean valid(String t) {
        return "auto".equals(t) || "light".equals(t) || "dark".equals(t) || "amoled".equals(t) || "dynamic".equals(t)
                || "newspaper".equals(t) || "futuristic".equals(t);
    }

    static String get(Context c) {
        String t = Prefs.of(c).getString("theme", "auto");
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
                return true;
            case "light":
                return false;
            default:
                return systemNight(c);
        }
    }
}

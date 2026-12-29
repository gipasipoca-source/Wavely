package it.valori.wavely;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Lingua dell'app, come in Voltly. Scelta: "auto" (la lingua del telefono, o inglese se non c'è) o una di ALL.
 * I testi sono in res/values (inglese) e res/values-xx; quelli della pagina in index.html (italiano) e lang.js.
 */
final class Lang {
    static final List<String> ALL = Arrays.asList("it", "en", "de", "fr", "es");

    private Lang() {
    }

    static boolean valid(String l) {
        return "auto".equals(l) || ALL.contains(l);
    }

    /** La scelta salvata: "auto" o una di ALL. */
    static String pref(Context c) {
        String l = Prefs.of(c).getString("lang", "auto");
        return valid(l) ? l : "auto";
    }

    static void set(Context c, String choice) {
        if (valid(choice)) Prefs.of(c).edit().putString("lang", choice).apply();
    }

    /** La lingua in uso, una di ALL. */
    static String get(Context c) {
        String p = pref(c);
        if (!"auto".equals(p)) return p;
        String phone = Resources.getSystem().getConfiguration().getLocales().get(0).getLanguage();
        return ALL.contains(phone) ? phone : "en";
    }

    static Locale locale(Context c) {
        return Locale.forLanguageTag(get(c));
    }

    /** Un testo nella lingua in uso, che può essere diversa da quella del telefono. */
    static String s(Context c, int id) {
        Configuration f = new Configuration(c.getResources().getConfiguration());
        f.setLocale(locale(c));
        return c.createConfigurationContext(f).getString(id);
    }
}

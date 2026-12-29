package it.valori.wavely;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Quando cercare una versione nuova e quando avvisare. All'apertura dell'app si cerca al massimo una volta all'ora
 * (un quarto d'ora se l'ultima volta è fallita), e si può spegnere. L'avviso per la stessa versione torna dopo un giorno.
 * Niente controlli in secondo piano. Lo scaricamento è in Installer.
 */
final class Updates {
    static final long HOUR = 3600_000L, RETRY = 900_000L, DAY = 24 * HOUR;

    private static boolean checking, error;

    private Updates() {
    }

    // ---- Regole

    /** Un orologio spostato indietro (ultimo tentativo nel futuro) non blocca per sempre. */
    static boolean due(long now, long last, boolean failed) {
        return last <= 0 || now < last || now - last >= (failed ? RETRY : HOUR);
    }

    static boolean noticeDue(String latest, String seen, long seenAt, long now) {
        return seen.isEmpty() || UpdateRules.isNewer(latest, seen) || now < seenAt || now - seenAt >= DAY;
    }

    static boolean available(Context c) {
        return UpdateRules.isNewer(kv(c).getString("latest", ""), BuildConfig.VERSION_NAME);
    }

    // ---- Controllo

    private static SharedPreferences kv(Context c) {
        return c.getSharedPreferences("updates", Context.MODE_PRIVATE);
    }

    /** "changed" si chiama all'inizio e alla fine, da un thread qualsiasi. */
    static void check(Context context, boolean manual, Runnable changed) {
        Context c = context.getApplicationContext();
        SharedPreferences p = kv(c);
        long now = System.currentTimeMillis();
        synchronized (Updates.class) {
            if (checking) return;
            if (!manual && (!p.getBoolean("auto", true) || !due(now, p.getLong("attempt", 0), p.getBoolean("failed", false)))) return;
            checking = true;
            error = false;
        }
        p.edit().putLong("attempt", now).apply();
        changed.run();
        new Thread(() -> {
            ReleaseInfo r = null;
            try {
                r = UpdateChecker.fetch();
            } catch (Exception e) {
                // Senza rete, o GitHub non risponde: si riprova più tardi. Solo chi ha cercato a mano vede l'errore.
            }
            finish(c, r, manual);
            changed.run();
        }, "updates").start();
    }

    static void finish(Context c, ReleaseInfo r, boolean manual) {
        SharedPreferences.Editor e = kv(c).edit().putBoolean("failed", r == null);
        if (r != null) e.putString("latest", r.version).putString("target", r.target).putString("page", r.page)
                .putString("notes", r.notes).putLong("size", r.size).putBoolean("checked", true);
        e.apply();
        synchronized (Updates.class) {
            checking = false;
            error = r == null && manual;
        }
    }

    static void setAuto(Context c, boolean on) {
        kv(c).edit().putBoolean("auto", on).apply();
    }

    static void seen(Context c) {
        kv(c).edit().putString("seen", kv(c).getString("latest", "")).putLong("seenAt", System.currentTimeMillis()).apply();
    }

    static void download(Context c) {
        SharedPreferences p = kv(c);
        Installer.start(c, p.getString("latest", ""), p.getString("target", ""), p.getLong("size", 0));
    }

    /** La pagina della Release, per scaricare a mano: sempre un indirizzo di questo repository. */
    static String page(Context c) {
        String s = kv(c).getString("page", "");
        return UpdateRules.isReleasePage(s) ? s : UpdateRules.RELEASES_PAGE;
    }

    // ---- Stato per la pagina

    static String json(Context c) {
        SharedPreferences p = kv(c);
        String latest = p.getString("latest", "");
        boolean available = available(c);
        try {
            synchronized (Updates.class) {
                String status = checking ? "checking" : error ? "error" : available ? "available" : p.getBoolean("checked", false) ? "uptodate" : "none";
                return new JSONObject().put("status", status).put("available", available).put("latest", latest)
                        .put("auto", p.getBoolean("auto", true))
                        .put("notes", available ? ReleaseNotes.forLanguage(p.getString("notes", ""), Lang.get(c)) : "")
                        .put("apk", UpdateRules.isApkDownload(p.getString("target", "")))
                        .put("notice", available && noticeDue(latest, p.getString("seen", ""), p.getLong("seenAt", 0), System.currentTimeMillis()))
                        .put("dl", Installer.json()).toString().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
            }
        } catch (JSONException e) {
            return "{}";
        }
    }
}

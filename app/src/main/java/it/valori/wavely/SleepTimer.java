package it.valori.wavely;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

/**
 * Mette in pausa la musica dopo un tempo scelto o alla fine del brano. La scelta è salvata: vale anche se Android chiude Wavely.
 * Mentre la musica suona il telefono resta sveglio e basta un timer interno; la sveglia di sistema e i cambi di brano fanno da riserva.
 */
final class SleepTimer {
    static final int MIN = 5, MAX = 120;
    /** Un timer scaduto da più di così (telefono spento, app bloccata) si dimentica invece di fermare la musica a sorpresa. */
    private static final long STALE = 30 * 60_000, SONG_STALE = 3 * 3_600_000;
    /** La pausa a fine brano arriva appena prima della fine, così il successivo non parte. */
    private static final long BEFORE_END = 350;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Runnable next;

    private SleepTimer() {
    }

    static void minutes(Context c, int m) {
        long at = System.currentTimeMillis() + Math.max(MIN, Math.min(MAX, m)) * 60_000L;
        save(c, at, null);
        try {
            c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(c));
        } catch (RuntimeException e) {
            // resta il timer interno
        }
        check(c);
    }

    static void endOfSong(Context c) {
        Player p = Player.get(c);
        if (!p.active()) return;
        c.getSystemService(AlarmManager.class).cancel(alarm(c));
        save(c, System.currentTimeMillis(), key(p));
        check(c);
    }

    static void cancel(Context c) {
        c.getSystemService(AlarmManager.class).cancel(alarm(c));
        if (next != null) main.removeCallbacks(next);
        Prefs.of(c).edit().remove("sleepAt").remove("sleepSong").remove("sleepBoot").apply();
    }

    private static void save(Context c, long at, String song) {
        Prefs.of(c).edit().putLong("sleepAt", at).putString("sleepSong", song).putInt("sleepBoot", boot(c)).apply();
    }

    private static int boot(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }

    private static PendingIntent alarm(Context c) {
        return MusicWidget.command(c, "sleep");
    }

    private static String key(Player p) {
        return p.title() + "\n" + p.artist();
    }

    /** Quanto manca in ms; -1 se è spento, -2 se si aspetta la fine del brano. */
    static long left(Context c) {
        long at = Prefs.of(c).getLong("sleepAt", 0);
        if (at == 0) return -1;
        return Prefs.of(c).getString("sleepSong", null) != null ? -2 : Math.max(0, at - System.currentTimeMillis());
    }

    /** Ferma la musica se è ora, altrimenti si rimette in attesa. Si chiama a ogni cambio del player. */
    static void check(Context c) {
        if (next != null) main.removeCallbacks(next);
        long at = Prefs.of(c).getLong("sleepAt", 0);
        if (at == 0) return;
        String song = Prefs.of(c).getString("sleepSong", null);
        long late = System.currentTimeMillis() - at, wait;
        if (Prefs.of(c).getInt("sleepBoot", 0) != boot(c) || late > (song == null ? STALE : SONG_STALE)) {
            cancel(c);
            return;
        }
        Player p = Player.get(c);
        if (song == null) {
            wait = -late;
        } else {
            // Tra un brano e l'altro il titolo può mancare per un attimo: si aspetta il prossimo avviso.
            if (!p.active()) return;
            if (p.finished()) {
                // La coda è finita da sola: non c'è più niente da fermare.
                cancel(c);
                return;
            }
            wait = key(p).equals(song) ? p.remaining() : 0;
            if (wait < 0) return;
            if (wait > 0) wait = Math.max(0, wait - BEFORE_END);
        }
        if (wait <= 0) {
            cancel(c);
            p.pauseAll();
            p.changed();
            return;
        }
        Context app = c.getApplicationContext();
        next = () -> check(app);
        main.postDelayed(next, wait);
    }
}

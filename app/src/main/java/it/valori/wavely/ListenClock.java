package it.valori.wavely;

/**
 * Misura quanto si ascolta davvero ogni brano: conta il tempo reale in cui il player suona, non le pause e non i salti.
 * Java puro: l'ora arriva da fuori, così si prova senza telefono.
 */
final class ListenClock {
    /** Sotto questa durata il brano è stato saltato: non si scrive. */
    static final long MIN = 10_000;
    /** Dopo una pausa così lunga lo stesso brano è un ascolto nuovo. */
    static final long NEW_AFTER = 30 * 60_000;

    interface Sink {
        void save(Play p);
    }

    static final class Play {
        /** Ora di inizio (ms dal 1970): è anche l'identificativo. */
        long start;
        /** Ultimo momento in cui suonava. */
        long last;
        long ms, duration;
        String title = "", artist = "", app = "";

        boolean same(String t, String a, String p) {
            return title.equals(t) && artist.equals(a) && app.equals(p);
        }

        /** Vale come ascolto se è durato almeno 30 secondi, o metà brano se è corto (la regola usata di solito dai servizi musicali). */
        boolean counts() {
            return ms >= (duration > 0 ? Math.min(30_000, duration / 2) : 30_000);
        }
    }

    private final Sink sink;
    private Play now;
    private long since = -1, lastPosition;

    ListenClock(Sink sink) {
        this.sink = sink;
    }

    /** L'ultimo ascolto scritto: se Wavely era stata chiusa a metà brano si continua quello. */
    void resume(Play p) {
        if (now == null) now = p;
    }

    void forget() {
        now = null;
        since = -1;
    }

    /**
     * @param elapsed ora che non torna mai indietro, in ms
     * @param wall    ora del calendario, in ms
     */
    void sample(long elapsed, long wall, String title, String artist, String app, boolean playing, long position, long duration) {
        if (now != null && since >= 0) {
            long d = Math.max(0, elapsed - since);
            now.ms += d;
            now.last = wall;
            lastPosition += d;
            if (now.ms >= MIN) sink.save(now);
        }
        since = -1;
        if (now != null && (!now.same(title, artist, app) || playing && wall - now.last > NEW_AFTER || restarted(position))) now = null;
        if (title.isEmpty()) return;
        if (playing) {
            if (now == null) {
                now = new Play();
                now.start = now.last = wall;
                now.title = title;
                now.artist = artist;
                now.app = app;
            }
            since = elapsed;
        }
        if (now != null) now.duration = duration;
        lastPosition = position;
    }

    /** Lo stesso brano è ricominciato da solo dopo la fine (ripetizione). Tornare indietro a metà brano non conta. */
    private boolean restarted(long position) {
        long d = now.duration;
        return d > 0 && now.ms >= d / 2 && lastPosition >= d * 9 / 10 && position < d / 10;
    }
}

package it.valori.wavely;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** La cronologia degli ascolti, in un database che resta sul telefono (escluso anche dal backup di Android su Google). */
final class Listens extends SQLiteOpenHelper {
    private static final int TOP = 5, RECENT = 50;
    private static Listens instance;

    static synchronized Listens get(Context c) {
        if (instance == null) instance = new Listens(c.getApplicationContext());
        return instance;
    }

    private final ExecutorService writer = Executors.newSingleThreadExecutor();

    private Listens(Context c) {
        super(c, "ascolti.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE plays (start INTEGER PRIMARY KEY, last INTEGER NOT NULL, ms INTEGER NOT NULL, duration INTEGER NOT NULL,"
                + " title TEXT NOT NULL, artist TEXT NOT NULL, app TEXT NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        // una sola versione
    }

    // ---- Scrittura

    void save(ListenClock.Play p) {
        ContentValues v = new ContentValues();
        v.put("start", p.start);
        v.put("last", p.last);
        v.put("ms", p.ms);
        v.put("duration", p.duration);
        v.put("title", p.title);
        v.put("artist", p.artist);
        v.put("app", p.app);
        writer.execute(() -> {
            try {
                getWritableDatabase().insertWithOnConflict("plays", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            } catch (RuntimeException e) {
                // Memoria piena o simili: si perde questo ascolto, non la musica.
            }
        });
    }

    void clear() {
        writer.execute(() -> {
            try {
                getWritableDatabase().delete("plays", null, null);
            } catch (RuntimeException e) {
                // si può riprovare
            }
        });
    }

    // ---- Lettura

    private List<ListenClock.Play> read(String where, String[] args, String order) {
        List<ListenClock.Play> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("plays", new String[]{"start", "last", "ms", "duration", "title", "artist", "app"},
                where, args, null, null, order)) {
            while (c.moveToNext()) {
                ListenClock.Play p = new ListenClock.Play();
                p.start = c.getLong(0);
                p.last = c.getLong(1);
                p.ms = c.getLong(2);
                p.duration = c.getLong(3);
                p.title = c.getString(4);
                p.artist = c.getString(5);
                p.app = c.getString(6);
                l.add(p);
            }
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
        return l;
    }

    ListenClock.Play latest() {
        List<ListenClock.Play> l = read(null, null, "start DESC LIMIT 1");
        return l.isEmpty() ? null : l.get(0);
    }

    /** I dati della scheda: la settimana (da lunedì) o il mese che sta "back" periodi prima di oggi. */
    String json(boolean month, int back, Locale locale) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone), from = start(today, month, back), to = month ? from.plusMonths(1) : from.plusWeeks(1);
        long a = from.atStartOfDay(zone).toInstant().toEpochMilli(), b = to.atStartOfDay(zone).toInstant().toEpochMilli();
        String[] range = {String.valueOf(a), String.valueOf(b)};
        try {
            JSONObject o = summary(read("start >= ? AND start < ?", range, "start DESC"), from, to, zone);
            o.put("label", label(from, to, month, locale)).put("today", ChronoUnit.DAYS.between(from, today))
                    .put("older", !read("start < ?", new String[]{range[0]}, "start DESC LIMIT 1").isEmpty());
            return o.toString();
        } catch (JSONException e) {
            return "{}";
        }
    }

    static LocalDate start(LocalDate today, boolean month, int back) {
        return month ? today.withDayOfMonth(1).minusMonths(back)
                : today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(back);
    }

    static String label(LocalDate from, LocalDate to, boolean month, Locale locale) {
        String lang = locale.getLanguage();
        if (month) return DateTimeFormatter.ofPattern("es".equals(lang) ? "LLLL 'de' yyyy" : "LLLL yyyy", locale).format(from);
        LocalDate end = to.minusDays(1);
        boolean same = from.getMonth() == end.getMonth();
        if ("en".equals(lang)) {
            DateTimeFormatter day = DateTimeFormatter.ofPattern("MMMM d", locale);
            return day.format(from) + " – " + (same ? String.valueOf(end.getDayOfMonth()) : day.format(end));
        }
        String number = "de".equals(lang) ? "d." : "d";
        DateTimeFormatter full = DateTimeFormatter.ofPattern(number + ("es".equals(lang) ? " 'de' MMMM" : " MMMM"), locale);
        return (same ? DateTimeFormatter.ofPattern(number, locale) : full).format(from) + " – " + full.format(end);
    }

    /** Somme, classifiche e ultimi brani. "plays" va dal più recente. */
    static JSONObject summary(List<ListenClock.Play> plays, LocalDate from, LocalDate to, ZoneId zone) throws JSONException {
        long[] days = new long[(int) ChronoUnit.DAYS.between(from, to)];
        long total = 0;
        Map<String, long[]> artists = new HashMap<>(), songs = new HashMap<>();
        JSONArray recent = new JSONArray();
        for (ListenClock.Play p : plays) {
            total += p.ms;
            int day = (int) ChronoUnit.DAYS.between(from, Instant.ofEpochMilli(p.start).atZone(zone).toLocalDate());
            if (day >= 0 && day < days.length) days[day] += p.ms;
            if (!p.artist.isEmpty()) add(artists, p.artist, p);
            add(songs, p.title + "\n" + p.artist, p);
            if (recent.length() < RECENT) recent.put(new JSONObject().put("t", p.title).put("a", p.artist).put("at", p.start));
        }
        JSONArray d = new JSONArray(), top = new JSONArray(), best = new JSONArray();
        for (long ms : days) d.put(ms);
        for (Map.Entry<String, long[]> e : first(artists, 0)) top.put(new JSONObject().put("n", e.getKey()).put("ms", e.getValue()[0]));
        for (Map.Entry<String, long[]> e : first(songs, 1)) {
            String[] k = e.getKey().split("\n", 2);
            best.put(new JSONObject().put("t", k[0]).put("a", k[1]).put("c", e.getValue()[1]));
        }
        return new JSONObject().put("total", total).put("days", d).put("songs", songs.size()).put("artists", artists.size())
                .put("topArtists", top).put("topSongs", best).put("recent", recent);
    }

    /** {tempo, ascolti} */
    private static void add(Map<String, long[]> m, String key, ListenClock.Play p) {
        long[] v = m.computeIfAbsent(key, k -> new long[2]);
        v[0] += p.ms;
        if (p.counts()) v[1]++;
    }

    /** I primi per tempo (0) o per numero di ascolti (1); a parità decide l'altro valore, poi il nome. */
    private static List<Map.Entry<String, long[]>> first(Map<String, long[]> m, int by) {
        List<Map.Entry<String, long[]>> l = new ArrayList<>(m.entrySet());
        l.removeIf(e -> e.getValue()[1] == 0);
        l.sort((x, y) -> {
            int c = Long.compare(y.getValue()[by], x.getValue()[by]);
            if (c == 0) c = Long.compare(y.getValue()[1 - by], x.getValue()[1 - by]);
            return c != 0 ? c : x.getKey().compareTo(y.getKey());
        });
        return l.subList(0, Math.min(TOP, l.size()));
    }
}

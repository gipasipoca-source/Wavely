package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ListensTest {
    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private final Map<Long, long[]> saved = new LinkedHashMap<>();
    private final ListenClock clock = new ListenClock(p -> saved.put(p.start, new long[]{p.ms, p.counts() ? 1 : 0}));
    private long now = 1_000_000;

    private void at(long plus, String title, boolean playing, long pos) {
        now += plus;
        clock.sample(now, now, title, "A", "app", playing, pos, 200_000);
    }

    @Test
    public void contaSoloQuandoSuona() {
        at(0, "Uno", true, 0);
        at(40_000, "Uno", false, 40_000);
        at(600_000, "Uno", true, 40_000);
        at(20_000, "Due", true, 0);
        assertEquals(1, saved.size());
        assertEquals(60_000, saved.values().iterator().next()[0]);
    }

    @Test
    public void iBraniSaltatiNonSiScrivono() {
        at(0, "Uno", true, 0);
        at(5_000, "Due", true, 0);
        at(20_000, "Tre", true, 0);
        assertEquals(1, saved.size());
        assertEquals("sotto i 30 secondi non è un ascolto", 0, saved.values().iterator().next()[1]);
    }

    @Test
    public void laRipetizioneEUnNuovoAscoltoIlSaltoIndietroNo() {
        at(0, "Uno", true, 0);
        at(100_000, "Uno", true, 5_000);
        assertEquals(1, saved.size());
        at(194_000, "Uno", true, 0);
        at(50_000, "Uno", true, 50_000);
        assertEquals(2, saved.size());
    }

    @Test
    public void dopoUnaLungaPausaEUnNuovoAscolto() {
        at(0, "Uno", true, 0);
        at(40_000, "Uno", false, 40_000);
        at(ListenClock.NEW_AFTER + 1, "Uno", true, 40_000);
        at(40_000, "Uno", false, 80_000);
        assertEquals(2, saved.size());
    }

    @Test
    public void riprendeSeWavelyEraStataChiusa() {
        ListenClock.Play p = new ListenClock.Play();
        p.start = now - 60_000;
        p.last = now;
        p.ms = 60_000;
        p.title = "Uno";
        p.artist = "A";
        p.app = "app";
        clock.resume(p);
        at(1_000, "Uno", true, 61_000);
        at(10_000, "Uno", true, 71_000);
        assertEquals(1, saved.size());
        assertEquals(70_000, saved.get(p.start)[0]);
    }

    private static ListenClock.Play play(LocalDateTime t, String title, String artist, long ms) {
        ListenClock.Play p = new ListenClock.Play();
        p.start = t.atZone(ROME).toInstant().toEpochMilli();
        p.ms = ms;
        p.duration = 200_000;
        p.title = title;
        p.artist = artist;
        return p;
    }

    @Test
    public void sommeEClassifiche() throws Exception {
        LocalDate from = Listens.start(LocalDate.of(2026, 12, 31), false, 0), to = from.plusWeeks(1);
        assertEquals(LocalDate.of(2026, 12, 28), from);
        assertEquals("28 dicembre – 3 gennaio", Listens.label(from, to, false, Locale.ITALY));
        assertEquals("December 28 – January 3", Listens.label(from, to, false, Locale.US));
        assertEquals("28. Dezember – 3. Januar", Listens.label(from, to, false, Locale.GERMAN));
        assertEquals("21. – 27. Dezember", Listens.label(from.minusWeeks(1), from, false, Locale.GERMAN));
        assertEquals("28 de diciembre – 3 de enero", Listens.label(from, to, false, new Locale("es")));
        assertEquals("28 décembre – 3 janvier", Listens.label(from, to, false, Locale.FRENCH));
        assertEquals("December 21 – 27", Listens.label(from.minusWeeks(1), from, false, Locale.US));
        assertEquals("novembre 2026", Listens.label(Listens.start(LocalDate.of(2026, 12, 31), true, 1), LocalDate.of(2026, 12, 1), true, Locale.ITALY));
        List<ListenClock.Play> l = new ArrayList<>();
        l.add(play(from.plusDays(6).atTime(23, 59), "Uno", "A", 100_000));
        l.add(play(from.atTime(9, 0), "Uno", "A", 100_000));
        l.add(play(from.atTime(8, 0), "Due", "B", 190_000));
        l.add(play(from.atTime(0, 1), "Saltato", "C", 12_000));
        JSONObject o = Listens.summary(l, from, to, ROME);
        assertEquals(402_000, o.getLong("total"));
        assertEquals(302_000, o.getJSONArray("days").getLong(0));
        assertEquals(100_000, o.getJSONArray("days").getLong(6));
        assertEquals("A", o.getJSONArray("topArtists").getJSONObject(0).getString("n"));
        assertEquals(2, o.getJSONArray("topSongs").getJSONObject(0).getInt("c"));
        assertEquals("i brani saltati non entrano in classifica", 2, o.getJSONArray("topSongs").length());
        assertEquals(4, o.getJSONArray("recent").length());
    }

    @Test
    public void ilDatabaseScriveLeggeECancella() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        Listens db = Listens.get(c);
        ListenClock.Play p = play(LocalDateTime.now(ROME), "Uno", "A", 60_000);
        p.start = p.last = System.currentTimeMillis();
        db.save(p);
        db.save(p);
        for (int i = 0; i < 100 && db.latest() == null; i++) Thread.sleep(20);
        Thread.sleep(100);
        JSONObject o = new JSONObject(db.json(false, 0, Locale.ITALY));
        assertEquals(60_000, o.getLong("total"));
        assertFalse(o.getBoolean("older"));
        assertTrue(new JSONObject(db.json(true, 1, Locale.ITALY)).getJSONArray("recent").length() == 0);
        db.clear();
        for (int i = 0; i < 100 && db.latest() != null; i++) Thread.sleep(20);
        assertEquals(null, db.latest());
    }
}

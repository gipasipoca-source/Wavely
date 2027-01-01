package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;

/** Costruisce il widget come farebbe la Home e lo disegna in build/widget-*.png. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "it-w411dp-h891dp-560dpi")
public class WidgetTest {
    private final Context c = RuntimeEnvironment.getApplication();
    private MediaController k;

    private void play(boolean playing, long pos) {
        play(playing, pos, "No More", "Disturbed");
    }

    private void play(boolean playing, long pos, String title, String artist) {
        Settings.Secure.putString(c.getContentResolver(), "enabled_notification_listeners", MusicListener.component(c).flattenToString());
        boolean first = k == null;
        if (first) k = new MediaSession(c, "test").getController();
        String cover = System.getProperty("cover", "");
        Bitmap art = cover.isEmpty() ? null : BitmapFactory.decodeFile(cover);
        if (art == null) {
            art = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            art.eraseColor(Color.rgb(20, 130, 120));
        }
        MediaMetadata m = new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist).putLong(MediaMetadata.METADATA_KEY_DURATION, 232000)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).build();
        PlaybackState p = new PlaybackState.Builder().setActions(PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_PLAY_PAUSE)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, 1f, SystemClock.elapsedRealtime()).build();
        Shadows.shadowOf(k).setMetadata(m);
        Shadows.shadowOf(k).setPlaybackState(p);
        Shadows.shadowOf(k).setPackageName("test.player");
        if (first) Shadows.shadowOf(c.getSystemService(android.media.session.MediaSessionManager.class)).addController(k);
        else {
            Shadows.shadowOf(k).executeOnMetadataChanged(m);
            Shadows.shadowOf(k).executeOnPlaybackStateChanged(p);
        }
        Player.get(c).start();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100));
    }

    private View draw(String name, RemoteViews v, int w, int h) throws Exception {
        float d = c.getResources().getDisplayMetrics().density;
        FrameLayout parent = new FrameLayout(c);
        View x = v.apply(c, parent);
        parent.addView(x, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int pw = Math.round(w * d), ph = Math.round(h * d);
        parent.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY));
        parent.layout(0, 0, pw, ph);
        save(name, parent);
        return x;
    }

    private void save(String name, View parent) throws Exception {
        Bitmap b = Bitmap.createBitmap(parent.getWidth(), parent.getHeight(), Bitmap.Config.ARGB_8888);
        parent.draw(new Canvas(b));
        File f = new File("build/widget-" + name + ".png");
        try (FileOutputStream o = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    @Test
    public void playing() throws Exception {
        play(true, 61000);
        Player p = Player.get(c);
        assertTrue(p.playing());
        View x = draw("playing", MusicWidget.build(c, 383, 161), 383, 161);
        assertEquals("No More  •  Disturbed", ((TextView) x.findViewById(R.id.title)).getText().toString());
        assertEquals("01:01", ((TextView) x.findViewById(R.id.elapsed)).getText().toString());
        assertEquals(MusicWidget.ZONES, ((ViewGroup) x.findViewById(R.id.seek_zones)).getChildCount());
        assertNotNull(x.findViewById(R.id.wave));
        assertEquals(View.VISIBLE, x.findViewById(R.id.wave).getVisibility());
        draw("tall", MusicWidget.build(c, 383, 220), 383, 220);
        draw("low", MusicWidget.build(c, 340, 110), 340, 110);
        draw("narrow", MusicWidget.build(c, 270, 170), 270, 170);
        p.like();
        assertTrue(p.liked());
        Prefs.of(c).edit().putBoolean("blur", true).putString("accent", "cover").apply();
        draw("liked", MusicWidget.build(c, 383, 161), 383, 161);
    }

    /** Sfondo trasparente: negli angoli non c'è niente, le scritte sono bianche; poi la copertina torna. */
    @Test
    public void clear() throws Exception {
        play(true, 61000);
        Prefs.of(c).edit().putBoolean("clear", true).apply();
        for (int h : new int[]{161, 110}) {
            View x = draw("clear-" + h, MusicWidget.build(c, 383, h), 383, h);
            assertEquals(View.GONE, x.findViewById(R.id.cover).getVisibility());
            Bitmap b = BitmapFactory.decodeFile("build/widget-clear-" + h + ".png");
            assertEquals(0, Color.alpha(b.getPixel(b.getWidth() / 2, 8)));
            assertEquals(0, Color.alpha(b.getPixel(12, b.getHeight() / 2)));
        }
        View x = MusicWidget.build(c, 383, 161).apply(c, new FrameLayout(c));
        for (int id : new int[]{R.id.output_name, R.id.title, R.id.elapsed, R.id.total})
            assertEquals(Color.WHITE, ((TextView) x.findViewById(id)).getCurrentTextColor());
        Prefs.of(c).edit().putBoolean("clear", false).apply();
        MusicWidget.build(c, 383, 161).reapply(c, x);
        assertEquals(View.VISIBLE, x.findViewById(R.id.cover).getVisibility());
        assertEquals(0xA6FFFFFF, ((TextView) x.findViewById(R.id.total)).getCurrentTextColor());
    }

    private static final String LONG = "The River Runs Black (Outlaw Country Rock)";

    /** Un titolo lungo scorre, aggiornare il widget o metterlo in pausa non lo fa ripartire, un altro brano sì. */
    @Test
    public void longTitleScrolls() throws Exception {
        play(true, 22000, LONG, "Dusty Roads");
        draw("scroll-low", MusicWidget.build(c, 383, 110), 383, 110);
        View x = draw("scroll-0", MusicWidget.build(c, 383, 161), 383, 161);
        ViewGroup slot = x.findViewById(R.id.title_scroll);
        assertEquals(View.VISIBLE, slot.getVisibility());
        assertEquals(View.GONE, x.findViewById(R.id.title).getVisibility());
        View lane = slot.getChildAt(0), row = x.findViewById(R.id.scroll_row);
        assertEquals(LONG + "  •  Dusty Roads", ((TextView) x.findViewById(R.id.scroll_first)).getText().toString());
        assertTrue(row.getWidth() > 2 * slot.getWidth());
        assertEquals(row.getWidth(), 2 * x.findViewById(R.id.scroll_second).getLeft());
        assertNotNull(((TextView) x.findViewById(R.id.scroll_first)).getLayout());
        assertEquals(1, ((TextView) x.findViewById(R.id.scroll_first)).getLineCount());

        android.view.animation.Animation a = row.getAnimation();
        assertNotNull(a);
        // Scorre di continuo: una sosta a fine giro sembrava un blocco.
        long lap = a.getDuration();
        assertEquals(0, a.getStartOffset());
        long from = android.view.animation.AnimationUtils.currentAnimationTimeMillis();
        a.setStartTime(from);
        float half = row.getWidth() / 2f, speed = half / lap;
        // Tre giri, un fotogramma ogni 16 ms come sul telefono: il testo avanza sempre, anche al passaggio da un giro all'altro.
        float last = shift(a, from);
        int still = 0;
        for (long at = 16; at < 3 * lap; at += 16) {
            float now = shift(a, from + at), step = last - now;
            if (step < 0) step += half;
            assertTrue(at + ": " + step, step < 40 * speed);
            if (step < 8 * speed) still++;
            last = now;
        }
        assertTrue("Fotogrammi fermi: " + still, still <= 6);
        // Quanto si vede a metà e a tre quarti del giro. Fuori da una finestra l'ora del disegno è sempre 0.
        for (int part : new int[]{2, 3}) {
            a.setStartTime(-lap * part / 4);
            // Il primo disegno mostra ancora la posizione di prima.
            for (int i = 0; i < 2; i++) save("scroll-" + part, (View) x.getParent());
        }

        MusicWidget.build(c, 383, 161).reapply(c, x);
        assertSame(lane, slot.getChildAt(0));
        assertSame(a, x.findViewById(R.id.scroll_row).getAnimation());
        assertEquals(1, slot.getChildCount());

        play(false, 23000, LONG, "Dusty Roads");
        assertEquals(false, Player.get(c).playing());
        MusicWidget.build(c, 383, 161).reapply(c, x);
        assertEquals(View.VISIBLE, slot.getVisibility());
        assertSame(a, x.findViewById(R.id.scroll_row).getAnimation());

        play(true, 0, LONG + " II", "Dusty Roads");
        MusicWidget.build(c, 383, 161).reapply(c, x);
        assertNotSame(lane, slot.getChildAt(0));
        assertEquals(1, slot.getChildCount());

        play(true, 0, "No More", "Disturbed");
        MusicWidget.build(c, 383, 161).reapply(c, x);
        assertEquals(View.GONE, slot.getVisibility());
        assertEquals(View.VISIBLE, x.findViewById(R.id.title).getVisibility());
    }

    private static float shift(android.view.animation.Animation a, long at) {
        android.view.animation.Transformation t = new android.view.animation.Transformation();
        a.getTransformation(at, t);
        float[] m = new float[9];
        t.getMatrix().getValues(m);
        return m[android.graphics.Matrix.MTRANS_X];
    }

    /** I titoli che ci stanno restano fermi, e la velocità resta simile per ogni lunghezza. */
    @Test
    public void shortTitleStays() throws Exception {
        play(true, 61000);
        View x = MusicWidget.build(c, 383, 161).apply(c, new FrameLayout(c));
        assertEquals(View.GONE, x.findViewById(R.id.title_scroll).getVisibility());
        for (int step = 260; step < 1400; step += 10) {
            float speed = step / (float) MusicWidget.LAPS[MusicWidget.lap(step)][0];
            assertTrue(step + ": " + speed, speed > 28 && speed < 42);
        }
    }

    /** Il pallino avanza di circa un pixel alla volta, senza aggiornare il widget più spesso del necessario. */
    @Test
    public void dotMovesSmoothly() {
        int bar = 850;
        for (int sec : new int[]{119, 180, 232, 400, 850, 3600}) {
            int steps = MusicWidget.steps(sec * 1000L, bar);
            assertTrue(sec + ": " + steps, bar / (float) sec / steps <= 1.01f);
            assertTrue(sec + ": " + steps, steps == 1 || bar / (float) sec / (steps - 1) > 1);
        }
        assertEquals(1, MusicWidget.steps(0, bar));
        assertEquals(8, MusicWidget.steps(20000, bar));
    }

    @Test
    public void ends() throws Exception {
        play(true, 232000);
        draw("end", MusicWidget.build(c, 383, 161), 383, 161);
    }

    @Test
    public void paused() throws Exception {
        play(false, 0);
        View x = draw("paused", MusicWidget.build(c, 383, 161), 383, 161);
        assertEquals(View.INVISIBLE, x.findViewById(R.id.wave).getVisibility());
    }

    @Test
    public void withoutAccess() throws Exception {
        Settings.Secure.putString(c.getContentResolver(), "enabled_notification_listeners", "");
        View x = draw("empty", MusicWidget.build(c, 383, 161), 383, 161);
        assertEquals(c.getString(R.string.needs_access), ((TextView) x.findViewById(R.id.title)).getText().toString());
        draw("preview", new RemoteViews(c.getPackageName(), R.layout.widget_preview), 383, 161);
    }

    /** Aggiungere o togliere il widget avvisa l'app aperta, che nasconde o rimostra il tasto. */
    @Test
    public void addAndRemoveTellTheApp() {
        android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(c);
        int[] calls = {0};
        Player.get(c).setListener(() -> calls[0]++);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100));
        calls[0] = 0;
        assertEquals(false, MusicWidget.any(c));
        int id = Shadows.shadowOf(m).createWidget(MusicWidget.class, R.layout.widget);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100));
        assertTrue(MusicWidget.any(c));
        assertTrue(calls[0] > 0);
        calls[0] = 0;
        new MusicWidget().onDeleted(c, new int[]{id});
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100));
        assertTrue(calls[0] > 0);
        Player.get(c).setListener(null);
    }
}

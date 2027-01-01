package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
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

    private void play(boolean playing, long pos) {
        Settings.Secure.putString(c.getContentResolver(), "enabled_notification_listeners", MusicListener.component(c).flattenToString());
        MediaSession s = new MediaSession(c, "test");
        MediaController k = s.getController();
        String cover = System.getProperty("cover", "");
        Bitmap art = cover.isEmpty() ? null : BitmapFactory.decodeFile(cover);
        if (art == null) {
            art = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            art.eraseColor(Color.rgb(20, 130, 120));
        }
        MediaMetadata m = new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "No More")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Disturbed").putLong(MediaMetadata.METADATA_KEY_DURATION, 232000)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).build();
        PlaybackState p = new PlaybackState.Builder().setActions(PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_PLAY_PAUSE)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, 1f, SystemClock.elapsedRealtime()).build();
        Shadows.shadowOf(k).setMetadata(m);
        Shadows.shadowOf(k).setPlaybackState(p);
        Shadows.shadowOf(k).setPackageName("test.player");
        Shadows.shadowOf(c.getSystemService(android.media.session.MediaSessionManager.class)).addController(k);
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
        Bitmap b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
        parent.draw(new Canvas(b));
        File f = new File("build/widget-" + name + ".png");
        try (FileOutputStream o = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        return x;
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

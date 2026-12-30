package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Looper;
import android.provider.Settings;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** L'ultima copertina resta a player chiuso e quando Wavely riparte da zero. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35)
public class LastCoverTest {
    private final Context c = RuntimeEnvironment.getApplication();
    private MediaController open;

    @Before
    public void fresh() {
        Settings.Secure.putString(c.getContentResolver(), "enabled_notification_listeners", MusicListener.component(c).flattenToString());
        reboot();
    }

    /** Un processo nuovo: resta solo quello che è su disco. */
    private void reboot() {
        ReflectionHelpers.setStaticField(Player.class, "instance", null);
    }

    private void play(String title, Integer color) throws Exception {
        close();
        MediaMetadata.Builder m = new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title);
        if (color != null) {
            Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            b.eraseColor(color);
            m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b);
        }
        open = new MediaSession(c, title).getController();
        Shadows.shadowOf(open).setMetadata(m.build());
        Shadows.shadowOf(open).setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build());
        Shadows.shadowOf(open).setPackageName("test.player");
        Shadows.shadowOf(c.getSystemService(MediaSessionManager.class)).addController(open);
        settle();
    }

    private void close() throws Exception {
        if (open != null) Shadows.shadowOf(c.getSystemService(MediaSessionManager.class)).clearControllers();
        open = null;
        settle();
    }

    /** Oltre i 2,5 secondi dopo i quali una copertina vecchia sparisce, e con il file scritto. */
    private void settle() throws Exception {
        Player.get(c).start();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4));
        ExecutorService loader = ReflectionHelpers.getField(Player.get(c), "loader");
        loader.submit(() -> { }).get(10, TimeUnit.SECONDS);
    }

    private void assertCover(int color) {
        Bitmap b = Player.get(c).art();
        assertNotNull(b);
        int p = b.getPixel(32, 32);
        assertTrue(Integer.toHexString(p), Math.abs(Color.red(p) - Color.red(color)) < 6
                && Math.abs(Color.green(p) - Color.green(color)) < 6 && Math.abs(Color.blue(p) - Color.blue(color)) < 6);
    }

    @Test
    public void staysAfterClosingAndRestart() throws Exception {
        play("Uno", 0xFFC02040);
        play("Due", 0xFF2060C0);
        close();
        assertFalse(Player.get(c).active());
        assertCover(0xFF2060C0);
        int accent = Player.get(c).coverColor();
        reboot();
        settle();
        assertFalse(Player.get(c).active());
        assertCover(0xFF2060C0);
        // Anche i colori presi dalla copertina, a meno della compressione.
        assertEquals(Color.blue(accent), Color.blue(Player.get(c).coverColor()), 12);
    }

    /** Dopo un riavvio lo stesso brano torna a volte senza copertina: si tiene la sua, non quella di un altro. */
    @Test
    public void sameTrackKeepsItOtherTrackDoesNot() throws Exception {
        play("Uno", 0xFFC02040);
        // Stesso album, stessa immagine: va ricordato il brano nuovo.
        play("Due", 0xFFC02040);
        reboot();
        play("Due", null);
        assertCover(0xFFC02040);
        play("Tre", null);
        assertNull(Player.get(c).art());
        reboot();
        settle();
        assertNull(Player.get(c).art());
    }
}

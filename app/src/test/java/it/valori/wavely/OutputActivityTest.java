package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Context;
import android.media.AudioManager;
import android.view.View;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class OutputActivityTest {
    private static PillSlider slider(View v) {
        if (v instanceof PillSlider) return (PillSlider) v;
        for (int i = 0; v instanceof ViewGroup && i < ((ViewGroup) v).getChildCount(); i++) {
            PillSlider s = slider(((ViewGroup) v).getChildAt(i));
            if (s != null) return s;
        }
        return null;
    }

    /** Chi nella 1.1.0 aveva toccato «Selettore» continuava a vedere la finestra di Android al posto del pannello. */
    @Test
    public void ilPannelloSiApreAncheConLaVecchiaSceltaSalvata() {
        Application c = RuntimeEnvironment.getApplication();
        Prefs.of(c).edit().putString("output", "system").commit();
        AudioManager audio = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 6, 0);
        OutputActivity a = Robolectric.buildActivity(OutputActivity.class).setup().get();
        assertFalse(a.isFinishing());
        assertNull(shadowOf(a).getNextStartedActivity());
        assertEquals(6, slider(a.getWindow().getDecorView()).value());
    }
}

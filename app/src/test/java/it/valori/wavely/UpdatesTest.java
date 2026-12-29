package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class UpdatesTest {
    private static final String BASE = "https://github.com/gipasipoca-source/Wavely/releases/";

    private static ReleaseInfo release(String version, String target) {
        return new ReleaseInfo(version, target, BASE + "tag/" + version, "", "## Novità\n- **Una** cosa\n\n## What's new\n- One thing", 10);
    }

    @Test
    public void soloFileDiQuestoRepository() {
        assertTrue(UpdateRules.isApkDownload(BASE + "download/1.7.0/Wavely-1.7.0.apk"));
        assertFalse(UpdateRules.isApkDownload("https://github.com/altro/Wavely/releases/download/1.7.0/Wavely-1.7.0.apk"));
        assertFalse(UpdateRules.isApkDownload("http://github.com/gipasipoca-source/Wavely/releases/download/1.7.0/a.apk"));
        assertFalse(UpdateRules.isApkDownload(BASE + "download/../../../altro/a.apk"));
        assertFalse(UpdateRules.isDownloadRedirect("https://githubusercontent.com.altro.it/a.apk"));
        assertEquals(BASE + "tag/1.7.0", UpdateRules.downloadTarget(Arrays.asList("https://altro.it/a.apk"), BASE + "tag/1.7.0"));
    }

    @Test
    public void versioniConfrontateComeNumeri() {
        assertTrue(UpdateRules.isNewer("1.10.0", "1.9.3"));
        assertTrue(UpdateRules.isNewer("v2.0", "1.9.3"));
        assertFalse(UpdateRules.isNewer("1.7", "1.7.0"));
        assertFalse(UpdateRules.isNewer("beta", "1.7.0"));
    }

    @Test
    public void controllaUnaVoltaAllOraEAvvisaUnaVoltaAlGiorno() {
        long t = 1_000 * Updates.HOUR;
        assertTrue(Updates.due(t, 0, false));
        assertFalse(Updates.due(t, t - Updates.HOUR + 1, false));
        assertTrue(Updates.due(t, t - Updates.HOUR, false));
        assertTrue(Updates.due(t, t - Updates.RETRY, true));
        assertFalse(Updates.noticeDue("2.0", "2.0", t - 1, t));
        assertTrue(Updates.noticeDue("2.1", "2.0", t - 1, t));
        assertTrue(Updates.noticeDue("2.0", "2.0", t - Updates.DAY, t));
    }

    @Test
    public void statoPerLaPagina() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        Lang.set(c, "it");
        Updates.finish(c, release("99.0", BASE + "download/99.0/Wavely-99.0.apk"), false);
        JSONObject o = new JSONObject(Updates.json(c));
        assertEquals("available", o.getString("status"));
        assertEquals("• Una cosa", o.getString("notes"));
        assertTrue(o.getBoolean("apk") && o.getBoolean("notice"));
        Updates.seen(c);
        Lang.set(c, "de");
        o = new JSONObject(Updates.json(c));
        assertFalse(o.getBoolean("notice"));
        assertEquals("• One thing", o.getString("notes"));
        // Senza rete: l'errore si vede solo se si è cercato a mano, e la versione trovata prima resta.
        Updates.finish(c, null, false);
        assertEquals("available", new JSONObject(Updates.json(c)).getString("status"));
        Updates.finish(c, null, true);
        assertEquals("error", new JSONObject(Updates.json(c)).getString("status"));
        // Dopo l'aggiornamento la versione installata è l'ultima.
        Updates.finish(c, release(BuildConfig.VERSION_NAME, ""), false);
        assertEquals("uptodate", new JSONObject(Updates.json(c)).getString("status"));
    }
}

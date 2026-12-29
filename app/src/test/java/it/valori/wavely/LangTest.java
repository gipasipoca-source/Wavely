package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class LangTest {
    private final Context c = RuntimeEnvironment.getApplication();

    @Test
    public void laSceltaVincePoiVieneIlTelefono() {
        RuntimeEnvironment.setQualifiers("fr");
        assertEquals("fr", Lang.get(c));
        assertEquals("Ce téléphone", Lang.s(c, R.string.this_phone));
        Lang.set(c, "de");
        assertEquals("Dieses Telefon", Lang.s(c, R.string.this_phone));
        Lang.set(c, "it");
        assertEquals("Questo telefono", Lang.s(c, R.string.this_phone));
        Lang.set(c, "xx");
        assertEquals("it", Lang.pref(c));
        Lang.set(c, "auto");
        RuntimeEnvironment.setQualifiers("ja");
        assertEquals("en", Lang.get(c));
        assertEquals("This phone", Lang.s(c, R.string.this_phone));
    }

    @Test
    public void ilWidgetParlaLaLinguaScelta() {
        Lang.set(c, "es");
        View v = MusicWidget.build(c, 370, 165).apply(c, new FrameLayout(c));
        assertEquals("Canción siguiente", v.findViewById(R.id.next).getContentDescription());
        assertEquals("Toca para activar Wavely", ((android.widget.TextView) v.findViewById(R.id.title)).getText().toString());
    }

    @Test
    public void ogniLinguaHaTutteLeVociDellaPagina() throws Exception {
        String js = new String(Files.readAllBytes(Paths.get("src/main/assets/lang.js")), "UTF-8");
        JSONObject all = new JSONObject(js.substring(js.indexOf('{'), js.lastIndexOf('}') + 1));
        Set<String> first = null;
        for (String l : Lang.ALL) {
            if ("it".equals(l)) continue;
            Set<String> keys = new HashSet<>();
            for (Iterator<String> i = all.getJSONObject(l).keys(); i.hasNext(); ) {
                String k = i.next();
                keys.add(k);
                assertFalse(l + ": " + k, all.getJSONObject(l).getString(k).trim().isEmpty());
            }
            if (first == null) first = keys;
            assertEquals(l, first, keys);
        }
        assertTrue(first != null && first.size() > 100);
    }
}

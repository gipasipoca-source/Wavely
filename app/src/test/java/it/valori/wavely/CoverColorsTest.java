package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class CoverColorsTest {
    private static int[] cover(int main, int second, int howMany) {
        int[] p = new int[576];
        Arrays.fill(p, main);
        Arrays.fill(p, 0, howMany, second);
        return p;
    }

    private static double contrast(int a, int b) {
        double x = Color.luminance(a) + .05, y = Color.luminance(b) + .05;
        return Math.max(x, y) / Math.min(x, y);
    }

    private static float hue(int c) {
        float[] h = new float[3];
        Color.colorToHSV(c, h);
        return h[0];
    }

    /** Il colore che si vede con sopra del bianco o del nero trasparente. */
    private static int over(int back, int front, float alpha) {
        return VisualStyle.blend(new int[]{back, front}, alpha);
    }

    @Test
    public void iTestiSiLeggonoConQualsiasiCopertina() {
        for (int h = 0; h < 360; h += 10) {
            for (float s = 0; s <= 1; s += .25f) {
                for (float v = 0; v <= 1; v += .25f) {
                    CoverColors k = CoverColors.of(cover(Color.HSVToColor(new float[]{h, s, v}), Color.WHITE, 60));
                    String who = h + " " + s + " " + v;
                    for (int bg : new int[]{k.top, k.middle, k.end}) {
                        int card = over(bg, Color.BLACK, .34f);
                        assertTrue(who, contrast(Color.WHITE, bg) >= 4.5);
                        assertTrue(who, contrast(over(bg, Color.WHITE, .78f), bg) >= 4.5);
                        assertTrue(who, contrast(k.accent, card) >= 4.5);
                    }
                    assertTrue(who, contrast(k.accent, k.card) >= 4.5);
                    assertTrue(who, contrast(k.onAccent, k.accent) >= 4.5);
                }
            }
        }
    }

    @Test
    public void prendeIDueColoriPrincipali() {
        CoverColors k = CoverColors.of(cover(0xFFFF7A00, 0xFF2030E0, 200));
        assertEquals(29, hue(k.top), 3);
        assertEquals(235, hue(k.middle), 5);
        assertEquals(29, hue(k.accent), 3);
    }

    @Test
    public void biancoENeroRestaGrigio() {
        CoverColors k = CoverColors.of(cover(0xFF808080, Color.WHITE, 200));
        float[] h = new float[3];
        Color.colorToHSV(k.top, h);
        assertTrue(h[1] < .1f);
        assertNotEquals(CoverColors.NONE.top, k.top);
    }

    @Test
    public void chiUsavaUnTemaToltoPassaACopertina() {
        Context c = RuntimeEnvironment.getApplication();
        for (String old : new String[]{"newspaper", "futuristic"}) {
            Prefs.of(c).edit().putString("theme", old).apply();
            assertEquals("cover", Theme.get(c));
            assertTrue(Theme.night(c));
            Theme.set(c, "light");
            Theme.set(c, old);
            assertEquals("light", Theme.get(c));
        }
    }

    @Test
    public void copertinaPredefinitaSenzaToccareChiHaScelto() {
        Context c = RuntimeEnvironment.getApplication();
        assertEquals("cover", Theme.get(c));
        assertTrue(Theme.night(c));
        for (String t : new String[]{"auto", "light", "dark", "amoled", "dynamic"}) {
            Theme.set(c, t);
            assertEquals(t, Theme.get(c));
        }
    }

    @Test
    @Config(sdk = {33, 35})
    public void leSchermateSiApronoColTemaCopertina() {
        Theme.set(RuntimeEnvironment.getApplication(), "cover");
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(a.getWindow().getDecorView().getBackground() instanceof GradientDrawable);
        assertEquals(CoverColors.NONE.card, Palette.of(a).card);
        Robolectric.buildActivity(OutputActivity.class).setup();
    }
}

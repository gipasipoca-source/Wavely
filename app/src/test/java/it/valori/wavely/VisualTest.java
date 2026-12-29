package it.valori.wavely;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class VisualTest {
    private static final int RATE = 48000, SIZE = 1024;

    /** Un suono puro: tutta la forza in un punto solo dello spettro. */
    private static byte[] tone(double hz, int force) {
        byte[] f = new byte[SIZE];
        int bin = (int) Math.round(hz * SIZE / RATE);
        f[2 * bin] = (byte) force;
        return f;
    }

    private static int highest(float[] l) {
        int b = 0;
        for (int i = 1; i < l.length; i++) if (l[i] > l[b]) b = i;
        return b;
    }

    private static float[] after(byte[] fft, int times) {
        Spectrum s = new Spectrum(40);
        for (int i = 0; i < times; i++) s.feed(fft, RATE, .03f);
        return s.level();
    }

    @Test
    public void bassiASinistraAcutiADestra() {
        int low = highest(after(tone(100, 90), 30)), mid = highest(after(tone(1000, 90), 30)), high = highest(after(tone(9000, 90), 30));
        assertTrue(low + " " + mid + " " + high, low < 10 && mid > 15 && mid < 28 && high > 33);
    }

    @Test
    public void nelSilenzioRestaFermo() {
        byte[] quiet = new byte[SIZE];
        assertFalse(Spectrum.sound(quiet));
        for (float v : after(quiet, 30)) assertEquals(0, v, 0);
        // La componente continua e il rumore di arrotondamento non sono musica.
        quiet[0] = 100;
        quiet[40] = 1;
        assertFalse(Spectrum.sound(quiet));
        assertTrue(Spectrum.sound(tone(440, 40)));
    }

    @Test
    public void ancheUnBranoPianoRiempieLeBarre() {
        float[] l = after(tone(1000, 14), 300);
        assertTrue("" + l[highest(l)], l[highest(l)] > .8f && l[highest(l)] <= 1f);
    }

    @Test
    public void inPausaScendeATerra() {
        Spectrum s = new Spectrum(20);
        for (int i = 0; i < 30; i++) s.feed(tone(1000, 90), RATE, .03f);
        assertFalse(s.fall(.03f));
        boolean flat = false;
        for (int i = 0; i < 60 && !flat; i++) flat = s.fall(.03f);
        assertTrue(flat);
    }

    @Test
    public void valoriFuoriMisuraRestanoNeiLimiti() {
        VisualStyle v = VisualStyle.parse("{\"on\":true,\"shape\":\"boh\",\"color\":\"many\",\"many\":[\"#ff0000\",\"no\"],\"height\":9999,\"opacity\":100,\"width\":1,\"bottom\":-5,\"count\":0}");
        assertTrue(v.on);
        assertEquals("bars", v.shape);
        assertArrayEquals(new int[]{0xFFFF0000, 0xFFFFFFFF}, v.many);
        assertEquals(240, v.height);
        assertEquals(VisualStyle.MAX_OPACITY, v.opacity);
        assertEquals(30, v.width);
        assertEquals(0, v.bottom);
        assertEquals(10, v.count);
        assertEquals(v.json(), VisualStyle.parse(v.json()).json());
        assertFalse(VisualStyle.parse("rotto").on);
    }

    @Test
    public void lAltezzaSegueIlVolume() {
        assertEquals(0, VisualStyle.gain(0, 15), 0);
        assertEquals(1, VisualStyle.gain(15, 15), .001f);
        float before = 0;
        for (int v = 1; v <= 15; v++) {
            assertTrue(VisualStyle.gain(v, 15) > before);
            before = VisualStyle.gain(v, 15);
        }
        assertFalse(VisualStyle.parse("{\"on\":true}").lock);
        assertTrue(VisualStyle.parse(VisualStyle.parse("{\"lock\":true}").json()).lock);
    }

    @Test
    public void coloriDallaCopertinaUnoSoloOPiuDiUno() {
        VisualStyle v = new VisualStyle();
        assertArrayEquals(new int[]{0xFF123456}, v.colors(0xFF123456, v.many));
        v.color = "one";
        assertArrayEquals(new int[]{v.one}, v.colors(0xFF123456, v.many));
        v.color = "many";
        assertArrayEquals(v.many, v.colors(0xFF123456, null));
        v = VisualStyle.parse("{\"color\":\"covers\"}");
        assertArrayEquals(Vivid.GREYS, v.colors(0xFF123456, Vivid.GREYS));
        int[] two = {0xFF000000, 0xFFFF0064};
        assertEquals(two[0], VisualStyle.blend(two, 0));
        assertEquals(two[1], VisualStyle.blend(two, 1));
        assertEquals(0xFF800032, VisualStyle.blend(two, .5f));
    }
}

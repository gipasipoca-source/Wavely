package it.valori.wavely;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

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
    public void chiNonHaSceltoNienteParteDaiValoriPredefiniti() {
        VisualStyle v = VisualStyle.parse("{}");
        assertEquals("bars", v.shape);
        assertEquals("covers", v.color);
        assertEquals(44, v.count);
        assertEquals(130, v.height);
        assertEquals(80, v.opacity);
        // Chi aveva già salvato le sue scelte le ritrova.
        v = VisualStyle.parse("{\"color\":\"cover\",\"height\":90,\"opacity\":70,\"count\":40}");
        assertEquals("cover", v.color);
        assertEquals(90, v.height);
        assertEquals(70, v.opacity);
        assertEquals(40, v.count);
    }

    /** Con la musica alta ogni stile riempie più spazio che nel silenzio; da fermo resta un segno, tranne che per l'onda. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void ogniStileSiDisegna() {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        for (String shape : VisualStyle.SHAPES) {
            VisualStyle s = VisualStyle.parse("{\"shape\":\"" + shape + "\"}");
            assertEquals(shape, s.shape);
            int quiet = painted(c, s, 0), loud = painted(c, s, .9f);
            assertTrue(shape + " " + quiet + " " + loud, loud > quiet && (quiet > 0 || "wave".equals(shape)));
        }
    }

    private static int painted(android.content.Context c, VisualStyle s, float v) {
        VisualView w = new VisualView(c);
        w.style(s, 0xFFFFFFFF, new int[]{0xFFFF7A00, 0xFFFFD84D});
        w.layout(0, 0, 400, 130);
        float[] l = new float[s.count];
        for (int i = 0; i < l.length; i++) l[i] = v * (i % 5 + 1) / 5;
        w.level(l, 1);
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(400, 130, android.graphics.Bitmap.Config.ARGB_8888);
        w.draw(new android.graphics.Canvas(b));
        int n = 0;
        for (int y = 0; y < 130; y++) for (int x = 0; x < 400; x++) if (b.getPixel(x, y) >>> 24 > 127) n++;
        return n;
    }

    @Test
    public void iPicchiRestanoPoiScendono() {
        Peaks p = new Peaks();
        p.feed(new float[]{.8f}, .03f);
        p.feed(new float[]{.2f}, .1f);
        assertEquals(.8f, p.at(0), 0);
        for (int i = 0; i < 6; i++) p.feed(new float[]{.2f}, .1f);
        assertTrue(p.at(0) < .8f && p.at(0) >= .2f);
        for (int i = 0; i < 20; i++) p.feed(new float[]{.2f}, .1f);
        assertEquals(.2f, p.at(0), 0);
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
        v.color = "cover";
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

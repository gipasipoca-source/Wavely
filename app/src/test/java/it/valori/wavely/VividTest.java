package it.valori.wavely;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Color;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class VividTest {
    private static float[] hsv(int c) {
        float[] h = new float[3];
        Color.colorToHSV(c, h);
        return h;
    }

    private static int[] cover(int... colors) {
        int[] p = new int[900];
        for (int i = 0; i < p.length; i++) p[i] = colors[i * colors.length / p.length];
        return p;
    }

    /** I colori campionati dal player di Samsung con la copertina oro di "Northstar": barra #e55800, onde #ff6201, #fff82f, #ffb494. */
    @Test
    public void laCopertinaOroDaBarraArancioEOndeCalde() {
        int bar = Vivid.accent(cover(Color.HSVToColor(new float[]{36, .8f, .35f})), 0);
        assertEquals(23, hsv(bar)[0], 2);
        assertTrue(hsv(bar)[1] > .95f);
        int[] w = Vivid.waves(bar);
        assertEquals(23, hsv(w[0])[0], 2);
        assertEquals(56, hsv(w[1])[0], 4);
        assertEquals(18, hsv(w[2])[0], 2);
    }

    /** Barra #2ad2ff e onde verde acqua con la copertina di "No More". */
    @Test
    public void laCopertinaVerdeAcquaDaBarraAzzurra() {
        int bar = Vivid.accent(cover(Color.HSVToColor(new float[]{173, .8f, .4f})), 0);
        assertEquals(192, hsv(bar)[0], 2);
        assertEquals(180, hsv(Vivid.waves(bar)[1])[0], 3);
    }

    @Test
    public void laBarraSiVedeConOgniTinta() {
        for (int h = 0; h < 360; h += 5) for (float s = .2f; s <= 1; s += .2f) {
            int bar = Vivid.accent(cover(Color.HSVToColor(new float[]{h, s, .6f})), 0xFF2FC8FF);
            assertTrue(h + " " + s + " " + Color.luminance(bar), Color.luminance(bar) > .13f);
        }
    }

    @Test
    public void biancoENeroTieneIlColoreDiPartenza() {
        int[] grey = cover(0xFF101010, 0xFF808080, 0xFFFFFFFF);
        assertEquals(0xFF2FC8FF, Vivid.accent(grey, 0xFF2FC8FF));
        assertArrayEquals(Vivid.GREYS, Vivid.many(grey));
    }

    @Test
    public void piuColoriDallaCopertina() {
        int[] m = Vivid.many(cover(0xFFC01818, 0xFFC01818, 0xFF1C8C84, 0xFF2040C0));
        assertEquals(3, m.length);
        for (float want : new float[]{0, 176, 228}) {
            boolean found = false;
            for (int c : m) found |= Math.abs((hsv(c)[0] - want + 540) % 360 - 180) < 4;
            assertTrue(want + " in " + Arrays.toString(m), found);
        }
        // Una tinta sola: si aggiungono le vicine, così non resta piatto.
        assertEquals(3, Arrays.stream(Vivid.many(cover(0xFF8A5A10))).distinct().count());
        assertEquals(3, Arrays.stream(Vivid.many(cover(0xFF8A5A10, 0xFF1030A0))).distinct().count());
    }
}

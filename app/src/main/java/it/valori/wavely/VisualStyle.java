package it.valori.wavely;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Come si presenta il visualizer. Quello che arriva dalla pagina si controlla qui: valori fuori misura si riportano nei limiti. */
final class VisualStyle {
    /** Sopra l'80% Android blocca i tocchi sulle app che stanno sotto. */
    static final int MAX_OPACITY = 80;
    static final int MAX_COLORS = 6;

    static final String[] SHAPES = {"bars", "dots", "wave", "line", "mirror", "blocks", "peaks", "ribbon"};

    boolean on;
    /** Anche sopra la schermata di blocco (serve LockScreen). */
    boolean lock;
    /** Una di SHAPES. */
    String shape = "bars";
    /** "cover", "covers" (più colori della copertina), "one" o "many". */
    String color = "covers";
    int one = 0xFF2FC8FF;
    int[] many = {0xFF2FC8FF, 0xFFA98BFF, 0xFFFF5C8A};
    /** Più colori: vero se sfumano uno nell'altro, falso se si alternano barra per barra. */
    boolean blend = true;
    /** Altezza (con il volume al massimo) e distanza dal fondo in dp, larghezza e opacità in percentuale. */
    int height = 130, bottom = 0, width = 100, opacity = MAX_OPACITY, count = 44;

    static VisualStyle of(Context c) {
        return parse(Prefs.of(c).getString("visual", "{}"));
    }

    static VisualStyle parse(String json) {
        VisualStyle v = new VisualStyle();
        JSONObject o;
        try {
            o = new JSONObject(json);
        } catch (JSONException e) {
            return v;
        }
        v.on = o.optBoolean("on", false);
        v.lock = o.optBoolean("lock", false);
        v.shape = pick(o.optString("shape"), v.shape, SHAPES);
        v.color = pick(o.optString("color"), v.color, "cover", "covers", "one", "many");
        v.one = color(o.optString("one"), v.one);
        JSONArray a = o.optJSONArray("many");
        if (a != null && a.length() >= 2) {
            v.many = new int[Math.min(MAX_COLORS, a.length())];
            for (int i = 0; i < v.many.length; i++) v.many[i] = color(a.optString(i), 0xFFFFFFFF);
        }
        v.blend = o.optBoolean("blend", true);
        v.height = limit(o.optInt("height", v.height), 30, 240);
        v.bottom = limit(o.optInt("bottom", v.bottom), 0, 300);
        v.width = limit(o.optInt("width", v.width), 30, 100);
        v.opacity = limit(o.optInt("opacity", v.opacity), 20, MAX_OPACITY);
        v.count = limit(o.optInt("count", v.count), 10, 80);
        return v;
    }

    String json() {
        try {
            JSONArray a = new JSONArray();
            for (int c : many) a.put(hex(c));
            return new JSONObject().put("on", on).put("lock", lock).put("shape", shape).put("color", color).put("one", hex(one)).put("many", a)
                    .put("blend", blend).put("height", height).put("bottom", bottom).put("width", width).put("opacity", opacity)
                    .put("count", count).toString();
        } catch (JSONException e) {
            return "{}";
        }
    }

    /** I colori da usare: uno solo, o più d'uno da sinistra a destra. */
    int[] colors(int cover, int[] covers) {
        return "many".equals(color) ? many : "covers".equals(color) ? covers : new int[]{"one".equals(color) ? one : cover};
    }

    /** Il colore a "at" (0-1) lungo la sfumatura. */
    static int blend(int[] c, float at) {
        if (c.length == 1) return c[0];
        float p = Math.max(0, Math.min(1, at)) * (c.length - 1);
        int i = Math.min(c.length - 2, (int) p);
        float f = p - i;
        int r = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = c[i] >> shift & 0xFF, b = c[i + 1] >> shift & 0xFF;
            r = r << 8 | Math.round(a + (b - a) * f);
        }
        return r;
    }

    /** Quanta parte dell'altezza si usa: cresce con il volume; appena si sente qualcosa le barre si vedono già. */
    static float gain(int volume, int max) {
        return volume <= 0 || max <= 0 ? 0 : .15f + .85f * Math.min(1, (float) volume / max);
    }

    private static String pick(String s, String otherwise, String... allowed) {
        for (String a : allowed) if (a.equals(s)) return a;
        return otherwise;
    }

    private static int color(String s, int otherwise) {
        return s.matches("#[0-9a-fA-F]{6}") ? 0xFF000000 | Integer.parseInt(s.substring(1), 16) : otherwise;
    }

    private static String hex(int c) {
        return String.format("#%06x", c & 0xFFFFFF);
    }

    private static int limit(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}

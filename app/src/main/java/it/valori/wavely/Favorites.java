package it.valori.wavely;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Elenco dei brani messi tra i preferiti dal widget o dall'app, salvato solo sul telefono. */
final class Favorites {
    private static final int MAX = 500;

    private Favorites() {
    }

    static String json(Context c) {
        return Prefs.of(c).getString("favorites", "[]");
    }

    private static JSONArray load(Context c) {
        try {
            return new JSONArray(json(c));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static int find(JSONArray a, String title, String artist) {
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && title.equals(o.optString("t")) && artist.equals(o.optString("a"))) return i;
        }
        return -1;
    }

    static boolean has(Context c, String title, String artist) {
        return find(load(c), title, artist) >= 0;
    }

    /**
     * Per la pagina: prima i "mi piace" letti da Metrolist (con "m"), poi quelli messi con gli altri player.
     * I vecchi senza player sono di quando Wavely non leggeva l'elenco: dopo la prima lettura vale quello di Metrolist.
     */
    static String all(Context c) {
        Metrolist m = Metrolist.get(c);
        JSONArray out = new JSONArray(), mine = load(c);
        try {
            if (m.synced()) {
                for (Metrolist.Song s : m.songs()) out.put(new JSONObject().put("t", s.title).put("a", s.artist).put("id", s.id).put("m", 1));
            }
            for (int i = 0; i < mine.length(); i++) {
                JSONObject o = mine.optJSONObject(i);
                if (o != null && (!m.synced() || !o.optString("p").isEmpty())) out.put(o);
            }
        } catch (JSONException e) {
            return "[]";
        }
        return out.toString();
    }

    static void set(Context c, String title, String artist, String pkg, boolean on) {
        if (title.isEmpty()) return;
        JSONArray a = load(c), out = new JSONArray();
        int at = find(a, title, artist);
        if (on == at >= 0) return;
        try {
            if (on) out.put(new JSONObject().put("t", title).put("a", artist).put("p", pkg == null ? "" : pkg));
            for (int i = 0; i < a.length() && out.length() < MAX; i++) if (i != at) out.put(a.get(i));
        } catch (JSONException e) {
            return;
        }
        Prefs.of(c).edit().putString("favorites", out.toString()).apply();
    }
}

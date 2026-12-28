package it.valori.wavely;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Ricorda il cuore dei brani per i player che non dicono se un brano piace. Resta solo sul telefono. */
final class Favorites {
    private static final int MAX = 500;

    private Favorites() {
    }

    private static JSONArray load(Context c) {
        try {
            return new JSONArray(Prefs.of(c).getString("favorites", "[]"));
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

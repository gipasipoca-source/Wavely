package it.valori.wavely;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.provider.MediaStore;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** I player tra cui scegliere: app musicali installate e app che hanno audio aperto adesso. */
final class Players {
    private Players() {
    }

    static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    static String json(Context c, List<String> open) {
        PackageManager pm = c.getPackageManager();
        Set<String> all = new LinkedHashSet<>(open);
        for (ResolveInfo r : pm.queryIntentServices(new Intent("android.media.browse.MediaBrowserService"), 0)) all.add(r.serviceInfo.packageName);
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH), 0)) all.add(r.activityInfo.packageName);
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            if (r.activityInfo.applicationInfo.category == ApplicationInfo.CATEGORY_AUDIO) all.add(r.activityInfo.packageName);
        }
        String chosen = Prefs.player(c);
        if (!chosen.isEmpty()) all.add(chosen);
        all.remove(c.getPackageName());

        List<String[]> rows = new ArrayList<>();
        for (String p : all) {
            // Senza icona nel launcher sono pezzi di sistema (per esempio il Bluetooth), non player.
            if (pm.getLaunchIntentForPackage(p) != null) rows.add(new String[]{p, label(c, p)});
        }
        rows.sort((a, b) -> a[1].compareToIgnoreCase(b[1]));
        JSONArray out = new JSONArray();
        for (String[] r : rows) {
            try {
                out.put(new JSONObject().put("p", r[0]).put("n", r[1]).put("i", icon(pm, r[0])));
            } catch (JSONException e) {
                // si salta
            }
        }
        return out.toString();
    }

    private static String icon(PackageManager pm, String pkg) {
        try {
            Drawable d = pm.getApplicationIcon(pkg);
            Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, 96, 96);
            d.draw(new Canvas(b));
            ByteArrayOutputStream s = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.PNG, 100, s);
            return "data:image/png;base64," + Base64.encodeToString(s.toByteArray(), Base64.NO_WRAP);
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }
}

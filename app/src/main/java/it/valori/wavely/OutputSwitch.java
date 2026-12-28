package it.valori.wavely;

import android.Manifest;
import android.annotation.TargetApi;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.MediaRoute2Info;
import android.media.MediaRouter2;
import android.media.RouteDiscoveryPreference;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/**
 * Sposta la musica del telefono su un altro dispositivo già collegato, anche se la suona un'altra app.
 * Android lo concede dalla versione 14 alle app con il permesso "Dispositivi nelle vicinanze": senza, mostra solo l'uscita in uso.
 */
@TargetApi(34)
final class OutputSwitch {
    static final String[] PERMISSIONS = {Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN};

    private final MediaRouter2 router;
    private final MediaRouter2.RouteCallback onRoutes = new MediaRouter2.RouteCallback() {
        @Override
        public void onRoutesUpdated(List<MediaRoute2Info> routes) {
            retry();
        }
    };
    private final Context context;
    private Output wanted;

    static boolean supported() {
        return Build.VERSION.SDK_INT >= 34;
    }

    static boolean allowed(Context c) {
        for (String p : PERMISSIONS) if (c.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    /** Da creare solo con il permesso già dato: Android lo guarda quando ci si registra. */
    OutputSwitch(Context c) {
        context = c.getApplicationContext();
        router = MediaRouter2.getInstance(context);
        router.registerRouteCallback(context.getMainExecutor(), onRoutes,
                new RouteDiscoveryPreference.Builder(List.of(MediaRoute2Info.FEATURE_LIVE_AUDIO), false).build());
    }

    void close() {
        wanted = null;
        router.unregisterRouteCallback(onRoutes);
    }

    /** Chiede il passaggio; se Android non ha ancora mandato l'elenco dei dispositivi lo fa appena arriva. */
    void to(Output o) {
        wanted = o;
        retry();
    }

    /** Non insiste più. */
    void forget() {
        wanted = null;
    }

    private void retry() {
        if (wanted == null) return;
        MediaRoute2Info r = route(wanted);
        if (r == null) return;
        wanted = null;
        router.transferTo(r);
    }

    private MediaRoute2Info route(Output o) {
        List<MediaRoute2Info> same = new ArrayList<>();
        for (MediaRoute2Info r : router.getRoutes()) {
            if (r.isSystemRoute() && o.kind.equals(Output.kind(r.getType()))) same.add(r);
        }
        for (MediaRoute2Info r : same) if (o.name.contentEquals(r.getName())) return r;
        // Il nome può essere scritto diversamente (cuffie rinominate): se ce n'è uno solo di quel tipo è lui.
        return same.size() == 1 ? same.get(0) : null;
    }
}

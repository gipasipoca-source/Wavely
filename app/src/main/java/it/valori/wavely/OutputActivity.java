package it.valori.wavely;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;

/** Schermata invisibile: apre il selettore dell'uscita audio (o quello scelto in Dettagli) e si chiude subito. */
public class OutputActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        open(this);
        finish();
    }

    static void open(Activity a) {
        String mode = Prefs.output(a);
        if ("bluetooth".equals(mode) && launch(a, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))) return;
        if ("system".equals(mode) && systemSwitcher(a)) return;
        launch(a, new Intent(Settings.Panel.ACTION_VOLUME));
    }

    private static boolean launch(Activity a, Intent i) {
        try {
            a.startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Il selettore dell'interfaccia di sistema, lo stesso del player nella tendina. Falso se questo telefono non ce l'ha. */
    private static boolean systemSwitcher(Context c) {
        String pkg = Player.get(c).packageName();
        Intent i = new Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                .setPackage("com.android.systemui")
                .putExtra("package_name", pkg == null ? c.getPackageName() : pkg);
        if (c.getPackageManager().queryBroadcastReceivers(i, 0).isEmpty()) return false;
        c.sendBroadcast(i);
        return true;
    }
}

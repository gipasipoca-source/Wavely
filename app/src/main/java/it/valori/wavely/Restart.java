package it.valori.wavely;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Telefono riacceso o Wavely appena aggiornata: il visualizer torna pronto senza dover aprire l'app. */
public class Restart extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        MusicListener.wake(c);
        Player.get(c).start();
        KeepAlive.sync(c);
    }
}

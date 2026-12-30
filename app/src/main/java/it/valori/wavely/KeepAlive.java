package it.valori.wavely;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;

/**
 * Tiene Wavely attiva finché il visualizer è acceso, con una notifica fissa e silenziosa.
 * Senza, dopo un po' che l'app non si usa il telefono la ferma e il visualizer non compare quando parte la musica.
 */
public class KeepAlive extends Service {
    private static final String CHANNEL = "visualizer", OFF = "it.valori.wavely.VISUAL_OFF";
    private static final int ID = 7;
    private static final long RETRY = 15000;

    private static KeepAlive live;
    /** L'ultima volta che si è chiesto ad Android di avviarlo; 0 se si può richiedere subito. */
    private static long asked;

    static boolean wanted(Context c) {
        return Visual.get(c).style().on && Visual.canHear(c) && Visual.canDraw(c);
    }

    /** Avvia o ferma il servizio secondo le impostazioni. Si può chiamare spesso: se è già a posto non fa niente. */
    static void sync(Context c) {
        if (!wanted(c)) {
            asked = 0;
            if (live != null) live.stop();
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (live != null || asked > 0 && now - asked < RETRY) return;
        asked = now;
        try {
            c.startForegroundService(new Intent(c, KeepAlive.class));
        } catch (RuntimeException e) {
            // Da chiusa Android può vietarlo: si riprova al prossimo cambio, quando la finestra del visualizer è visibile.
        }
    }

    /** Lingua cambiata o permesso appena dato: la notifica si rifà. */
    static void refresh() {
        if (live != null) live.show();
    }

    static boolean canNotify(Context c) {
        return c.getSystemService(NotificationManager.class).areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED);
    }

    /** Vero se il telefono non mette Wavely a riposo per risparmiare batteria. */
    static boolean unlimited(Context c) {
        return c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName());
    }

    @Override
    public void onCreate() {
        super.onCreate();
        live = this;
        show();
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && OFF.equals(i.getAction())) {
            VisualStyle s = VisualStyle.parse(Visual.get(this).style().json());
            s.on = false;
            Visual.get(this).style(s);
            stop();
            return START_NOT_STICKY;
        }
        // Dopo una chiusura forzata Android lo riapre da qui: si torna a seguire i player.
        MusicListener.wake(this);
        Player.get(this).start();
        Visual.get(this).update();
        if (!wanted(this)) {
            stop();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private void show() {
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(ID, notification());
        } catch (RuntimeException e) {
            stop();
        }
    }

    private Notification notification() {
        NotificationChannel ch = new NotificationChannel(CHANNEL, Lang.s(this, R.string.keep_channel), NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(this, 4, new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent off = PendingIntent.getService(this, 5, new Intent(this, KeepAlive.class).setAction(OFF),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_visualizer)
                .setContentTitle(Lang.s(this, R.string.keep_title))
                .setContentText(Lang.s(this, R.string.keep_text))
                .setContentIntent(open)
                .setOngoing(true)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_SECRET)
                .addAction(new Notification.Action.Builder((Icon) null, Lang.s(this, R.string.keep_off), off).build())
                .build();
    }

    private void stop() {
        live = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (live == this) live = null;
        asked = 0;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}

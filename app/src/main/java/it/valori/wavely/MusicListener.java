package it.valori.wavely;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.media.session.MediaSession;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Il permesso di accesso alle notifiche è il solo modo che Android dà per conoscere il brano in riproduzione negli altri player.
 * Le notifiche non si leggono: si guarda solo quella del player attivo, e solo se manca la copertina.
 */
public class MusicListener extends NotificationListenerService {
    private static MusicListener live;

    static ComponentName component(Context c) {
        return new ComponentName(c, MusicListener.class);
    }

    static boolean allowed(Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        if (on == null) return false;
        for (String s : on.split(":")) if (component(c).equals(ComponentName.unflattenFromString(s))) return true;
        return false;
    }

    /** Se Android ha chiuso il servizio (aggiornamento dell'app, poca memoria) gli si chiede di riaprirlo. */
    static void wake(Context c) {
        if (live == null && allowed(c)) {
            try {
                requestRebind(component(c));
            } catch (RuntimeException e) {
                // Android lo riaprirà da solo
            }
        }
    }

    @Override
    public void onListenerConnected() {
        live = this;
        Player.get(this).restart();
    }

    @Override
    public void onListenerDisconnected() {
        live = null;
        Player.get(this).refresh();
        wake(getApplicationContext());
    }

    @Override
    public void onDestroy() {
        live = null;
        super.onDestroy();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // non serve: i cambi arrivano dalla sessione del player
    }

    /** La copertina mostrata nella notifica di quel player, se c'è. */
    static Bitmap coverOf(MediaSession.Token token) {
        MusicListener s = live;
        if (s == null || token == null) return null;
        try {
            StatusBarNotification[] all = s.getActiveNotifications();
            if (all == null) return null;
            for (StatusBarNotification n : all) {
                MediaSession.Token t = n.getNotification().extras.getParcelable(Notification.EXTRA_MEDIA_SESSION);
                if (!token.equals(t)) continue;
                Icon icon = n.getNotification().getLargeIcon();
                Drawable d = icon == null ? null : icon.loadDrawable(s);
                if (d instanceof BitmapDrawable) return ((BitmapDrawable) d).getBitmap();
            }
        } catch (RuntimeException e) {
            return null;
        }
        return null;
    }
}

package it.valori.wavely;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;

/**
 * Le finestre normali delle app stanno sotto la schermata di blocco: solo quelle di un servizio di accessibilità stanno sopra.
 * Il servizio serve a questo e basta: non riceve eventi e non può leggere lo schermo (vedi res/xml/lock_screen.xml).
 */
public class LockScreen extends AccessibilityService {
    private static LockScreen live;

    /** Vero se nelle impostazioni di Android l'interruttore è acceso. */
    static boolean allowed(Context c) {
        if (live != null) return true;
        String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (on == null) return false;
        ComponentName me = new ComponentName(c, LockScreen.class);
        for (String s : on.split(":")) if (me.equals(ComponentName.unflattenFromString(s))) return true;
        return false;
    }

    /** Chi può disegnare adesso sopra la schermata di blocco; null se il telefono è sbloccato o manca il permesso. */
    static LockScreen over(Context c) {
        return live != null && c.getSystemService(KeyguardManager.class).isKeyguardLocked() ? live : null;
    }

    @Override
    protected void onServiceConnected() {
        live = this;
        Player.get(this).start();
        Visual.get(this).update();
    }

    @Override
    public boolean onUnbind(Intent i) {
        gone();
        return false;
    }

    @Override
    public void onDestroy() {
        gone();
        super.onDestroy();
    }

    private void gone() {
        if (live != this) return;
        live = null;
        Visual.get(this).update();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        // non se ne chiede nessuno
    }

    @Override
    public void onInterrupt() {
        // niente da interrompere
    }
}

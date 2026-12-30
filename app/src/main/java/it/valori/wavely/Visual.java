package it.valori.wavely;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.input.InputManager;
import android.media.AudioManager;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.Visualizer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowManager;

/**
 * Il visualizer sopra le altre app: una finestra che lascia passare i tocchi, visibile solo mentre la musica suona a schermo acceso.
 * I dati vengono dall'audio che il telefono sta riproducendo (non dal microfono), quindi vanno bene anche le cuffie.
 * Se Android non dà il suono le barre restano ferme: non si inventa nessun movimento.
 */
final class Visual {
    /** "off", "permission", "waiting" (musica ferma), "live" o "silent" (la musica va ma il suono non arriva). */
    interface States {
        String OFF = "off", PERMISSION = "permission", WAITING = "waiting", LIVE = "live", SILENT = "silent";
    }

    private static final int FRAME = 28;
    /** Dopo questo tempo senza suono si prova un altro modo di leggerlo. */
    private static final long TRY_NEXT = 2500;

    private static Visual instance;

    static synchronized Visual get(Context c) {
        if (instance == null) instance = new Visual(c.getApplicationContext());
        return instance;
    }

    /** Ogni quanti disegni si guardano il volume e la schermata di blocco. */
    private static final int LOOK = 8;

    private final Context context, windows;
    /** Dove sta la finestra adesso: sopra le app, o sopra la schermata di blocco se "over" non è null. */
    private Context host;
    private LockScreen over;
    private final AudioManager audio;
    private final Handler main = new Handler(Looper.getMainLooper());
    private VisualStyle style;
    private VisualView view;
    private Spectrum spectrum;
    private Visualizer source;
    private byte[] fft;
    /** La sessione audio che il player ha annunciato; 0 se non l'ha fatto. */
    private int playerSession, sourceSession;
    private long lastSound, lastFrame, lastTry;
    private boolean wanted, looping, heard;
    private float gain, gainTo;
    private int frames;

    private Visual(Context c) {
        context = c;
        Display d = c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        windows = c.createWindowContext(d, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        host = windows;
        audio = c.getSystemService(AudioManager.class);
        style = VisualStyle.of(c);
        IntentFilter f = new IntentFilter(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        f.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        c.registerReceiver(onSession, f, Context.RECEIVER_EXPORTED);
        // Schermo girato: la larghezza va rifatta.
        c.registerComponentCallbacks(new ComponentCallbacks() {
            @Override
            public void onConfigurationChanged(Configuration n) {
                if (view != null) place();
            }

            @Override
            public void onLowMemory() {
                // niente da liberare
            }
        });
    }

    /** I player annunciano agli equalizzatori la loro sessione audio: serve se il suono generale non è leggibile. */
    private final BroadcastReceiver onSession = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            int id = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0);
            if (id <= 0) return;
            if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction())) playerSession = id;
            else if (id == playerSession) playerSession = 0;
        }
    };

    // ---- Permessi e stato

    static boolean canHear(Context c) {
        return c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean canDraw(Context c) {
        return Settings.canDrawOverlays(c);
    }

    String state() {
        if (!style.on) return States.OFF;
        if (!canHear(context) || !canDraw(context)) return States.PERMISSION;
        if (!wanted) return States.WAITING;
        return !heard || SystemClock.elapsedRealtime() - lastSound > 2 * TRY_NEXT ? States.SILENT : States.LIVE;
    }

    VisualStyle style() {
        return style;
    }

    void style(VisualStyle s) {
        boolean bars = spectrum == null || spectrum.level().length != s.count;
        style = s;
        Prefs.of(context).edit().putString("visual", s.json()).apply();
        if (bars && view != null) spectrum = new Spectrum(s.count);
        if (view != null) place();
        update();
    }

    // ---- Quando si vede

    /** Si chiama a ogni cambio del player, dello schermo e delle impostazioni. */
    void update() {
        Player p = Player.get(context);
        boolean show = style.on && p.audible() && canHear(context) && canDraw(context);
        if (show && !wanted) {
            lastSound = lastFrame = SystemClock.elapsedRealtime();
            heard = false;
        }
        wanted = show;
        if (show && view == null) open();
        move();
        // Dopo open(): da chiusa, Android lascia avviare il servizio solo se la finestra è già visibile.
        KeepAlive.sync(context);
        if (view == null) return;
        view.style(style, p.coverColor(), p.coverMany());
        if (!style.on || !canDraw(context) || !p.screenOn()) close();
        else loop();
    }

    private WindowManager manager() {
        return host.getSystemService(WindowManager.class);
    }

    private LockScreen lock() {
        return style.lock ? LockScreen.over(context) : null;
    }

    /** Telefono bloccato o sbloccato: la finestra passa dall'altra parte senza interrompere l'ascolto. */
    private void move() {
        if (view == null || lock() == over) return;
        remove();
        attach();
        if (view == null) close();
    }

    private void open() {
        attach();
        if (view == null) return;
        spectrum = new Spectrum(style.count);
        volume();
        gain = gainTo;
    }

    private void attach() {
        over = lock();
        host = over == null ? windows : over;
        VisualView v = new VisualView(host);
        try {
            manager().addView(v, params());
        } catch (RuntimeException e) {
            // Permesso tolto in questo momento, o finestre vietate dal telefono.
            return;
        }
        view = v;
        Player p = Player.get(context);
        view.style(style, p.coverColor(), p.coverMany());
    }

    private void place() {
        try {
            manager().updateViewLayout(view, params());
        } catch (RuntimeException e) {
            close();
        }
    }

    private WindowManager.LayoutParams params() {
        float d = host.getResources().getDisplayMetrics().density;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                Math.round(manager().getMaximumWindowMetrics().getBounds().width() * style.width / 100f), Math.round(style.height * d),
                over == null ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        p.y = Math.round(style.bottom * d);
        p.setFitInsetsTypes(0);
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        // Se la finestra coprisse di più, Android bloccherebbe i tocchi sull'app sotto.
        p.alpha = Math.min(style.opacity / 100f, context.getSystemService(InputManager.class).getMaximumObscuringOpacityForTouch());
        p.setTitle("Wavely visualizer");
        return p;
    }

    private void close() {
        main.removeCallbacks(frame);
        looping = false;
        silence();
        remove();
    }

    private void remove() {
        if (view != null) {
            try {
                manager().removeViewImmediate(view);
            } catch (RuntimeException e) {
                // già tolta da Android
            }
        }
        view = null;
    }

    // ---- Suono

    /** Il volume impostato sul telefono (con le cuffie, il loro). Se è fisso conta come massimo. */
    private void volume() {
        gainTo = audio.isVolumeFixed() ? 1 : audio.isStreamMute(AudioManager.STREAM_MUSIC) ? 0 : VisualStyle.gain(
                audio.getStreamVolume(AudioManager.STREAM_MUSIC), audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }

    private void listen(int session) {
        silence();
        sourceSession = session;
        try {
            Visualizer v = new Visualizer(session);
            v.setEnabled(false);
            v.setCaptureSize(Math.min(1024, Visualizer.getCaptureSizeRange()[1]));
            v.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);
            fft = new byte[v.getCaptureSize()];
            v.setEnabled(true);
            source = v;
        } catch (RuntimeException e) {
            // Non disponibile adesso: si riprova.
            source = null;
        }
    }

    private void silence() {
        if (source == null) return;
        try {
            source.release();
        } catch (RuntimeException e) {
            // già chiuso
        }
        source = null;
    }

    private void loop() {
        if (looping) return;
        looping = true;
        lastFrame = SystemClock.elapsedRealtime();
        frame.run();
    }

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            if (view == null) return;
            long now = SystemClock.elapsedRealtime();
            if (frames++ % LOOK == 0) {
                volume();
                move();
                if (view == null) return;
            }
            float dt = Math.min(.1f, (now - lastFrame) / 1000f);
            lastFrame = now;
            if (wanted) hear(now, dt);
            else if (spectrum.fall(dt)) {
                close();
                return;
            }
            gain += (gainTo - gain) * Math.min(1, dt * 8);
            view.level(spectrum.level(), gain);
            main.postDelayed(this, FRAME);
        }
    };

    private void hear(long now, float dt) {
        if (source == null && now - lastSound < 100) listen(0);
        boolean ok = false;
        try {
            ok = source != null && source.getFft(fft) == Visualizer.SUCCESS && Spectrum.sound(fft);
            if (ok) spectrum.feed(fft, source.getSamplingRate() / 1000, dt);
        } catch (RuntimeException e) {
            silence();
        }
        if (ok) {
            lastSound = now;
            heard = true;
            return;
        }
        spectrum.fall(dt);
        if (now - lastSound > TRY_NEXT && now - lastTry > TRY_NEXT) {
            lastTry = now;
            // Prima tutto il suono del telefono, poi solo quello del player; a turno, finché uno dei due risponde.
            listen(sourceSession == 0 && playerSession > 0 ? playerSession : 0);
        }
    }
}

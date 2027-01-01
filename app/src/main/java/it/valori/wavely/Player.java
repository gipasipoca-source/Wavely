package it.valori.wavely;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.Rating;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.support.v4.media.session.MediaControllerCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Il brano in riproduzione, qualunque sia l'app che lo suona, e i suoi comandi.
 * Tutto sul thread principale, tranne il caricamento delle copertine date come indirizzo.
 */
final class Player {
    interface Listener {
        /** Qualcosa è cambiato (brano, stato, copertina, uscita). */
        void onPlayer();
    }

    private static Player instance;

    static synchronized Player get(Context c) {
        if (instance == null) instance = new Player(c.getApplicationContext());
        return instance;
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final MediaSessionManager sessions;
    private final AudioManager audio;
    private final List<MediaController> watched = new ArrayList<>();
    private final List<String> seen = new ArrayList<>();
    private MediaController current;
    private MediaControllerCompat compat;
    private Listener listener;
    private boolean started, screenOn = true, ticking;
    private long outputChecked;

    private String artKey = "", savedKey = "";
    private Bitmap art;
    private int artVersion;
    private int coverAccent = Prefs.DEFAULT_ACCENT;
    private int[] coverMany = Vivid.waves(Prefs.DEFAULT_ACCENT);
    private CoverColors coverColors = CoverColors.NONE;
    private Output output;
    private final ListenClock clock;

    private Player(Context c) {
        context = c;
        sessions = c.getSystemService(MediaSessionManager.class);
        audio = c.getSystemService(AudioManager.class);
        Listens listens = Listens.get(c);
        clock = new ListenClock(listens::save);
        clock.resume(listens.latest());
        LastCover last = LastCover.read(c);
        if (last != null) {
            artKey = savedKey = last.key;
            show(last.art);
        }
    }

    // ---- Avvio

    private final MediaSessionManager.OnActiveSessionsChangedListener onSessions = list -> choose(list);

    /** Android scorda chi ascolta le sessioni quando l'accesso alle notifiche viene tolto: appena torna ci si registra di nuovo. */
    void restart() {
        if (started) {
            sessions.removeOnActiveSessionsChangedListener(onSessions);
            try {
                sessions.addOnActiveSessionsChangedListener(onSessions, MusicListener.component(context), main);
            } catch (SecurityException e) {
                // ci riprova la prossima connessione
            }
        }
        start();
    }

    /** Comincia a seguire i player. Si può chiamare più volte: senza permesso non fa niente. */
    void start() {
        if (!started && MusicListener.allowed(context)) {
            try {
                sessions.addOnActiveSessionsChangedListener(onSessions, MusicListener.component(context), main);
                started = true;
                screenOn = context.getSystemService(PowerManager.class).isInteractive();
                IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
                f.addAction(Intent.ACTION_SCREEN_OFF);
                f.addAction(Intent.ACTION_USER_PRESENT);
                context.registerReceiver(onScreen, f);
                audio.registerAudioDeviceCallback(onDevices, main);
            } catch (SecurityException e) {
                started = false;
            }
        }
        refresh();
    }

    private final BroadcastReceiver onScreen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            screenOn = !Intent.ACTION_SCREEN_OFF.equals(i.getAction());
            if (screenOn) {
                // Dopo una lunga pausa un avviso può essersi perso: si rilegge chi sta suonando.
                MusicListener.wake(context);
                refresh();
            } else tick();
            Visual.get(context).update();
        }
    };

    private final AudioDeviceCallback onDevices = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] d) {
            changed();
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] d) {
            changed();
        }
    };

    /** Rilegge i player attivi. */
    void refresh() {
        List<MediaController> list = null;
        try {
            if (MusicListener.allowed(context)) list = sessions.getActiveSessions(MusicListener.component(context));
        } catch (SecurityException e) {
            list = null;
        }
        choose(list);
    }

    // ---- Scelta del player

    private final MediaController.Callback onController = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState s) {
            pick();
            changed();
        }

        @Override
        public void onMetadataChanged(MediaMetadata m) {
            changed();
        }

        @Override
        public void onAudioInfoChanged(MediaController.PlaybackInfo i) {
            changed();
        }

        @Override
        public void onSessionDestroyed() {
            refresh();
        }
    };

    private void choose(List<MediaController> list) {
        for (MediaController c : watched) c.unregisterCallback(onController);
        watched.clear();
        String chosen = Prefs.player(context);
        seen.clear();
        if (list != null) {
            for (MediaController c : list) {
                seen.add(c.getPackageName());
                if (chosen.isEmpty() || chosen.equals(c.getPackageName())) watched.add(c);
            }
        }
        for (MediaController c : watched) c.registerCallback(onController, main);
        pick();
        changed();
    }

    /** I player con una sessione aperta adesso, anche quelli che non si seguono. */
    List<String> open() {
        return new ArrayList<>(seen);
    }

    /** Vince chi sta suonando; se nessuno suona resta quello di prima, altrimenti il più recente con un brano. */
    private void pick() {
        MediaController best = null, same = null;
        for (MediaController c : watched) {
            if (current != null && c.getSessionToken().equals(current.getSessionToken())) same = c;
        }
        if (same != null && moving(same)) best = same;
        for (MediaController c : watched) if (best == null && moving(c)) best = c;
        if (best == null) best = same;
        for (MediaController c : watched) if (best == null && c.getMetadata() != null) best = c;
        boolean changed = best == null ? current != null
                : current == null || !best.getSessionToken().equals(current.getSessionToken());
        current = best;
        if (!changed) return;
        if (compat != null) compat.unregisterCallback(onCompat);
        compat = null;
        if (current != null) {
            try {
                compat = new MediaControllerCompat(context, MediaSessionCompat.Token.fromToken(current.getSessionToken()));
                compat.registerCallback(onCompat, main);
            } catch (RuntimeException e) {
                compat = null;
            }
        }
    }

    private final MediaControllerCompat.Callback onCompat = new MediaControllerCompat.Callback() {
        @Override
        public void onSessionReady() {
            changed();
        }

        @Override
        public void onRepeatModeChanged(int mode) {
            changed();
        }
    };

    private static boolean moving(MediaController c) {
        PlaybackState s = c.getPlaybackState();
        if (s == null) return false;
        switch (s.getState()) {
            case PlaybackState.STATE_PLAYING:
            case PlaybackState.STATE_BUFFERING:
            case PlaybackState.STATE_FAST_FORWARDING:
            case PlaybackState.STATE_REWINDING:
            case PlaybackState.STATE_SKIPPING_TO_NEXT:
            case PlaybackState.STATE_SKIPPING_TO_PREVIOUS:
            case PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM:
                return true;
            default:
                return false;
        }
    }

    // ---- Avvisi e aggiornamento al secondo

    void setListener(Listener l) {
        listener = l;
    }

    private final Runnable announce = this::tell;

    private void tell() {
        output = Output.now(context, current);
        String pkg = packageName();
        if (pkg != null && !pkg.equals(Prefs.of(context).getString("lastPlayer", null))) {
            Prefs.of(context).edit().putString("lastPlayer", pkg).apply();
        }
        listen();
        SleepTimer.check(context);
        readArt();
        Visual.get(context).update();
        MusicWidget.updateAll(context);
        if (listener != null) listener.onPlayer();
        tick();
    }

    /** Quanto si ascolta: si misura a ogni cambio e, mentre la musica va, ogni tanto. */
    private void listen() {
        main.removeCallbacks(measure);
        String app = packageName();
        clock.sample(SystemClock.elapsedRealtime(), System.currentTimeMillis(), title(), artist(), app == null ? "" : app,
                sounding(), position(), duration());
        if (sounding()) main.postDelayed(measure, 20000);
    }

    private final Runnable measure = this::listen;

    /** Cancella la cronologia; il brano in ascolto riparte da zero. */
    void forgetListens() {
        clock.forget();
        Listens.get(context).clear();
        listen();
        changed();
    }

    /** I player mandano più avvisi di fila per lo stesso cambio: se ne fa uno solo. */
    void changed() {
        main.removeCallbacks(announce);
        main.postDelayed(announce, 60);
    }

    private final Runnable step = new Runnable() {
        @Override
        public void run() {
            ticking = false;
            // Il passaggio da cuffie ad altoparlante a volte non dà avvisi: si ricontrolla ogni tanto.
            long at = SystemClock.elapsedRealtime();
            if (at - outputChecked > 3500) {
                outputChecked = at;
                Output now = Output.now(context, current);
                if (!now.same(output)) {
                    changed();
                    return;
                }
            }
            MusicWidget.updateProgress(context);
            tick();
        }
    };

    /** Il widget avanza solo se la musica va, lo schermo è acceso e un widget c'è davvero. */
    private void tick() {
        boolean need = playing() && screenOn && MusicWidget.any(context);
        if (!need) {
            main.removeCallbacks(step);
            ticking = false;
        } else if (!ticking) {
            ticking = true;
            int pace = MusicWidget.pace(context);
            main.postDelayed(step, pace - position() % 1000 % pace + 20);
        }
    }

    // ---- Copertina

    private void readArt() {
        // Player chiuso o senza brano: resta la copertina dell'ultimo ascoltato.
        if (!active()) return;
        MediaMetadata m = current == null ? null : current.getMetadata();
        Bitmap b = null;
        String uri = null;
        if (m != null) {
            b = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
            if (b == null) uri = firstUri(m);
            if (b == null && uri == null) b = MusicListener.coverOf(current.getSessionToken());
        }
        String key = title() + "\n" + artist() + "\n" + packageName() + "\n" + uri;
        if (uri != null) {
            if (key.equals(artKey)) return;
            artKey = key;
            Bitmap shown = MusicListener.coverOf(current.getSessionToken());
            if (shown != null) setArt(shown);
            else clearLater();
            load(Uri.parse(uri), key);
            return;
        }
        boolean newTrack = !key.equals(artKey);
        artKey = key;
        // Stesso brano e per un attimo nessuna copertina: si tiene quella che c'è.
        if (b == null) {
            if (newTrack) clearLater();
            return;
        }
        setArt(b);
    }

    private final Runnable clear = () -> {
        setArt(null);
        changed();
    };

    /** Al cambio di brano la copertina nuova arriva un attimo dopo: intanto resta quella vecchia, così il widget non lampeggia. */
    private void clearLater() {
        main.removeCallbacks(clear);
        if (art != null) main.postDelayed(clear, 2500);
    }

    private static String firstUri(MediaMetadata m) {
        for (String k : new String[]{MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI,
                MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI}) {
            String u = m.getString(k);
            // Solo immagini già sul telefono: l'app usa la rete soltanto per i suoi aggiornamenti.
            if (u != null && (u.startsWith("content:") || u.startsWith("android.resource:"))) return u;
        }
        return null;
    }

    private void setArt(Bitmap b) {
        main.removeCallbacks(clear);
        boolean same = b == art || b != null && art != null && b.sameAs(art);
        if (!same || !artKey.equals(savedKey)) {
            String key = savedKey = artKey;
            loader.execute(() -> LastCover.save(context, key, b));
        }
        if (!same) show(b);
    }

    private void show(Bitmap b) {
        art = b;
        artVersion++;
        int[] pixels = b == null ? null : Vivid.pixels(b);
        coverAccent = b == null ? Prefs.DEFAULT_ACCENT : Vivid.accent(pixels, Prefs.DEFAULT_ACCENT);
        coverMany = b == null ? Vivid.waves(Prefs.DEFAULT_ACCENT) : Vivid.many(pixels);
        coverColors = CoverColors.of(b);
    }

    private void load(Uri uri, String key) {
        loader.execute(() -> {
            Bitmap b;
            try {
                b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), uri), (d, info, src) -> {
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    int side = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                    if (side > 1080) d.setTargetSampleSize((side + 1079) / 1080);
                });
            } catch (Exception e) {
                return;
            }
            main.post(() -> {
                if (!key.equals(artKey)) return;
                setArt(b);
                changed();
            });
        });
    }

    Bitmap art() {
        return art;
    }

    int artVersion() {
        return artVersion;
    }

    int accent() {
        return Prefs.accentColor(context, coverAccent);
    }

    // ---- Stato

    boolean active() {
        return current != null && !title().isEmpty();
    }

    boolean playing() {
        return current != null && moving(current);
    }

    /** Suona davvero: non sta caricando né saltando. */
    private boolean sounding() {
        PlaybackState s = current == null ? null : current.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    /** La musica esce da questo telefono (o dalle sue cuffie) e lo schermo è acceso. */
    boolean audible() {
        return screenOn && playing() && (current.getPlaybackInfo() == null
                || current.getPlaybackInfo().getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL);
    }

    boolean screenOn() {
        return screenOn;
    }

    /** I colori del tema "Copertina". */
    CoverColors coverColors() {
        return coverColors;
    }

    int coverColor() {
        return coverAccent;
    }

    int[] coverMany() {
        return coverMany;
    }

    /** Quanto manca alla fine del brano in ms, alla velocità attuale; -1 se è in pausa o non si sa. */
    long remaining() {
        if (!sounding() || duration() <= 0) return -1;
        float speed = current.getPlaybackState().getPlaybackSpeed();
        return Math.round(Math.max(0, duration() - position()) / (speed > 0 ? speed : 1));
    }

    /** Fermo in fondo al brano: la coda è finita. */
    boolean finished() {
        return !playing() && duration() > 0 && position() >= duration() - 1000;
    }

    /** Mette in pausa tutti i player seguiti che suonano. */
    void pauseAll() {
        for (MediaController c : watched) if (moving(c)) c.getTransportControls().pause();
    }

    private String text(String... keys) {
        MediaMetadata m = current == null ? null : current.getMetadata();
        if (m == null) return "";
        for (String k : keys) {
            CharSequence s = m.getText(k);
            if (s != null && s.toString().trim().length() > 0) return s.toString().trim();
        }
        return "";
    }

    String title() {
        return text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
    }

    String artist() {
        return text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
    }

    String packageName() {
        return current == null ? null : current.getPackageName();
    }

    String appName() {
        String p = packageName();
        if (p == null) return "";
        try {
            PackageManager pm = context.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    long duration() {
        MediaMetadata m = current == null ? null : current.getMetadata();
        return m == null ? 0 : Math.max(0, m.getLong(MediaMetadata.METADATA_KEY_DURATION));
    }

    long position() {
        PlaybackState s = current == null ? null : current.getPlaybackState();
        if (s == null) return 0;
        boolean run = s.getState() == PlaybackState.STATE_PLAYING;
        return SessionRules.position(s.getPosition(), s.getLastPositionUpdateTime(), SystemClock.elapsedRealtime(),
                s.getPlaybackSpeed(), run, duration());
    }

    boolean canSeek() {
        return duration() > 0 && has(PlaybackState.ACTION_SEEK_TO);
    }

    private boolean has(long action) {
        PlaybackState s = current == null ? null : current.getPlaybackState();
        return s != null && (s.getActions() & action) != 0;
    }

    /** Il player seguito, o nullo. */
    MediaController controller() {
        return current;
    }

    Output output() {
        if (output == null) output = Output.now(context, current);
        return output;
    }

    // ---- Comandi

    void toggle() {
        if (current == null && Prefs.player(context).isEmpty()) {
            // Nessun player aperto: il tasto play di Android riapre l'ultimo usato.
            for (int a : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                audio.dispatchMediaKeyEvent(new KeyEvent(a, KeyEvent.KEYCODE_MEDIA_PLAY));
            }
        } else if (current == null) {
            return;
        } else if (playing()) current.getTransportControls().pause();
        else current.getTransportControls().play();
    }

    void next() {
        if (current != null) current.getTransportControls().skipToNext();
    }

    void previous() {
        if (current != null) current.getTransportControls().skipToPrevious();
    }

    /** Salta a un punto del brano, da 0 a 1. */
    void seek(float fraction) {
        if (canSeek()) current.getTransportControls().seekTo((long) (Math.max(0, Math.min(1, fraction)) * duration()));
    }

    /** L'intent che apre il player sul brano, o null. */
    PendingIntent opener() {
        PendingIntent p = current == null ? null : current.getSessionActivity();
        if (p != null) return p;
        String pkg = current == null ? Prefs.player(context) : current.getPackageName();
        Intent i = pkg.isEmpty() ? null : context.getPackageManager().getLaunchIntentForPackage(pkg);
        return i == null ? null : PendingIntent.getActivity(context, 1, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    // ---- Preferito

    private PlaybackState.CustomAction likeAction() {
        PlaybackState s = current == null ? null : current.getPlaybackState();
        if (s == null) return null;
        for (PlaybackState.CustomAction a : s.getCustomActions()) if (SessionRules.isLike(a.getAction(), a.getName())) return a;
        return null;
    }

    private Rating rating() {
        MediaMetadata m = current == null ? null : current.getMetadata();
        return m == null ? null : m.getRating(MediaMetadata.METADATA_KEY_USER_RATING);
    }

    /** Il nome dell'icona di un pulsante: non dipende dalla lingua di Metrolist, il testo sì. */
    private static String iconName(Context c, String pkg, int icon) {
        try {
            return c.getPackageManager().getResourcesForApplication(pkg).getResourceEntryName(icon);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return "";
        }
    }

    private int likeState(PlaybackState.CustomAction a) {
        if (a == null) return -1;
        String pkg = packageName();
        return SessionRules.isMetrolist(pkg)
                ? SessionRules.metrolistLike(iconName(context, pkg, a.getIcon()), a.getAction(), a.getName())
                : SessionRules.likeState(a.getAction(), a.getName());
    }

    /** Se il player dice com'è il brano vale quello che dice lui, altrimenti quello che ricorda Wavely. */
    boolean liked() {
        PlaybackState.CustomAction a = likeAction();
        int known = likeState(a);
        if (known >= 0) return known == 1;
        Rating r = rating();
        if (r != null && r.isRated()) {
            if (r.getRatingStyle() == Rating.RATING_HEART) return r.hasHeart();
            if (r.getRatingStyle() == Rating.RATING_THUMB_UP_DOWN) return r.isThumbUp();
        }
        return Favorites.has(context, title(), artist());
    }

    void like() {
        if (!active()) return;
        boolean on = !liked();
        PlaybackState.CustomAction a = likeAction();
        int style = current.getRatingType();
        boolean metrolist = SessionRules.isMetrolist(packageName());
        if (a != null && (metrolist || likeState(a) >= 0)) {
            current.getTransportControls().sendCustomAction(a, a.getExtras());
        } else if (has(PlaybackState.ACTION_SET_RATING) && style == Rating.RATING_HEART) {
            current.getTransportControls().setRating(Rating.newHeartRating(on));
        } else if (has(PlaybackState.ACTION_SET_RATING) && style == Rating.RATING_THUMB_UP_DOWN) {
            current.getTransportControls().setRating(on ? Rating.newThumbRating(true) : Rating.newUnratedRating(style));
        } else if (a != null) {
            current.getTransportControls().sendCustomAction(a, a.getExtras());
        }
        Favorites.set(context, title(), artist(), packageName(), on);
        changed();
    }

    // ---- Ripetizione

    private PlaybackState.CustomAction repeatAction() {
        PlaybackState s = current == null ? null : current.getPlaybackState();
        if (s == null) return null;
        for (PlaybackState.CustomAction a : s.getCustomActions()) if (SessionRules.isRepeat(a.getAction(), a.getName())) return a;
        return null;
    }

    /** 0 spenta, 1 un brano, 2 tutti, 3 gruppo; -1 se il player non lo dice. */
    int repeatMode() {
        PlaybackState.CustomAction a = SessionRules.isMetrolist(packageName()) ? repeatAction() : null;
        int label = a == null ? -1 : SessionRules.metrolistRepeat(iconName(context, packageName(), a.getIcon()), a.getName());
        if (label >= 0) return label;
        try {
            return compat != null && compat.isSessionReady() ? compat.getRepeatMode() : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private boolean repeatNative() {
        // In Metrolist si usa il suo pulsante: segue il suo ordine e i suoi blocchi (ascolto insieme).
        if (SessionRules.isMetrolist(packageName()) && repeatAction() != null) return false;
        return repeatMode() >= 0 && has(PlaybackStateCompat.ACTION_SET_REPEAT_MODE);
    }

    boolean canRepeat() {
        return repeatNative() || repeatAction() != null;
    }

    void repeat() {
        if (repeatNative()) compat.getTransportControls().setRepeatMode(SessionRules.nextRepeat(repeatMode()));
        else {
            PlaybackState.CustomAction a = repeatAction();
            if (a != null) current.getTransportControls().sendCustomAction(a, a.getExtras());
        }
    }
}

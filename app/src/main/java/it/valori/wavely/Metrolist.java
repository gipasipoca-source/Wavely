package it.valori.wavely;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * I "mi piace" di Metrolist. Metrolist offre la sua libreria alle app a cui Android ha dato l'accesso alle notifiche (come fa con
 * Android Auto): da lì si legge l'elenco dei brani piaciuti, che resta collegato finché l'app è aperta e poi in un file.
 * In senso inverso si può cambiare solo il brano in riproduzione: Metrolist non accetta "mi piace" da fuori per gli altri.
 */
final class Metrolist {
    static final class Song {
        final String title, artist, id;

        Song(String title, String artist, String id) {
            this.title = title;
            this.artist = artist;
            this.id = id;
        }
    }

    /** Cartella dei brani piaciuti: prima quella delle versioni attuali, poi quella delle versioni precedenti. */
    private static final String[] FOLDERS = {"auto:liked", "playlist/LP_LIKED"};
    private static final int PAGE = 100, MAX_PAGES = 200;

    private static Metrolist instance;

    static synchronized Metrolist get(Context c) {
        if (instance == null) instance = new Metrolist(c.getApplicationContext());
        return instance;
    }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final File file;
    private List<Song> songs = new ArrayList<>();
    private Set<String> keys = new HashSet<>();
    private boolean synced;
    private MediaBrowser browser;
    private int folder;
    /** Aumenta a ogni nuova lettura: le risposte di quelle vecchie si ignorano. */
    private int round;

    private Metrolist(Context c) {
        context = c;
        file = new File(c.getFilesDir(), "metrolist.json");
        try {
            JSONArray a = new JSONArray(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            List<Song> l = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new Song(o.getString("t"), o.getString("a"), o.optString("id")));
            }
            set(l);
            synced = true;
        } catch (Exception e) {
            // Mai sincronizzato, o file rovinato: si rilegge da Metrolist.
        }
    }

    private static String key(String title, String artist) {
        return title + "\n" + artist;
    }

    private void set(List<Song> l) {
        songs = l;
        keys = new HashSet<>();
        for (Song s : l) keys.add(key(s.title, s.artist));
    }

    /** Vero se l'elenco è stato letto da Metrolist almeno una volta. */
    boolean synced() {
        return synced;
    }

    boolean has(String title, String artist) {
        return keys.contains(key(title, artist));
    }

    List<Song> songs() {
        return songs;
    }

    // ---- Collegamento

    /** Il Metrolist da seguire: quello scelto o, in automatico, quello installato. Null se si segue un altro player. */
    private ComponentName service() {
        String chosen = Prefs.player(context);
        if (!chosen.isEmpty() && !SessionRules.isMetrolist(chosen)) return null;
        ComponentName found = null;
        for (ResolveInfo r : context.getPackageManager().queryIntentServices(new Intent("android.media.browse.MediaBrowserService"), 0)) {
            String p = r.serviceInfo.packageName;
            if (!SessionRules.isMetrolist(p) || !chosen.isEmpty() && !chosen.equals(p)) continue;
            if (found == null || p.equals(Player.get(context).packageName())) found = new ComponentName(p, r.serviceInfo.name);
        }
        return found;
    }

    /** Si collega e tiene l'elenco aggiornato. Si chiama quando l'app si apre. */
    void open() {
        close();
        ComponentName s = MusicListener.allowed(context) ? service() : null;
        if (s == null) return;
        try {
            browser = new MediaBrowser(context, s, new Connection(), null);
            browser.connect();
        } catch (RuntimeException e) {
            browser = null;
        }
    }

    /** Si scollega, così Metrolist può chiudersi quando vuole. L'elenco letto resta. */
    void close() {
        round++;
        main.removeCallbacks(reload);
        MediaBrowser b = browser;
        browser = null;
        if (b == null) return;
        try {
            b.disconnect();
        } catch (RuntimeException e) {
            // già scollegato
        }
    }

    private boolean connected() {
        return browser != null && browser.isConnected();
    }

    private final class Connection extends MediaBrowser.ConnectionCallback {
        @Override
        public void onConnected() {
            folder = 0;
            read();
        }
    }

    private final Runnable reload = this::read;

    /** Rilegge fra poco: serve se Metrolist non avvisa da solo del cambio. */
    void refreshSoon() {
        if (!connected()) return;
        main.removeCallbacks(reload);
        main.postDelayed(reload, 1500);
    }

    // ---- Lettura a pagine

    private void read() {
        if (!connected()) return;
        browser.unsubscribe(FOLDERS[folder]);
        page(++round, 0, new ArrayList<>(), new HashSet<>());
    }

    private void page(int id, int index, List<Song> into, Set<String> seen) {
        Bundle options = new Bundle();
        options.putInt(MediaBrowser.EXTRA_PAGE, index);
        options.putInt(MediaBrowser.EXTRA_PAGE_SIZE, PAGE);
        String parent = FOLDERS[folder];
        browser.subscribe(parent, options, new MediaBrowser.SubscriptionCallback() {
            private boolean answered;

            @Override
            public void onChildrenLoaded(String p, List<MediaBrowser.MediaItem> items, Bundle o) {
                if (id != round || !connected()) return;
                if (answered) {
                    // Metrolist avvisa che l'elenco è cambiato.
                    main.removeCallbacks(reload);
                    main.postDelayed(reload, 300);
                    return;
                }
                answered = true;
                boolean fresh = false;
                for (MediaBrowser.MediaItem i : items) {
                    String m = i.getMediaId();
                    if (m == null || !seen.add(m)) continue;
                    fresh = true;
                    CharSequence t = i.getDescription().getTitle(), a = i.getDescription().getSubtitle();
                    // La prima voce può essere "Riproduzione casuale".
                    if (!i.isPlayable() || t == null || m.endsWith("shuffle__")) continue;
                    into.add(new Song(t.toString().trim(), a == null ? "" : a.toString().trim(), m));
                }
                if (fresh && items.size() >= PAGE && index + 1 < MAX_PAGES) page(id, index + 1, into, seen);
                else done(into);
            }

            @Override
            public void onError(String p, Bundle o) {
                if (id != round || answered) return;
                answered = true;
                // Lettura interrotta a metà: si tiene l'elenco di prima, non uno incompleto.
                if (index == 0) nextFolder();
            }
        });
    }

    /** Vero se c'è un'altra cartella da provare (versioni precedenti di Metrolist). */
    private boolean nextFolder() {
        if (folder + 1 >= FOLDERS.length) return false;
        browser.unsubscribe(FOLDERS[folder]);
        folder++;
        read();
        return true;
    }

    private void done(List<Song> l) {
        if (l.isEmpty() && !synced && nextFolder()) return;
        set(l);
        synced = true;
        save();
        Player.get(context).changed();
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (Song s : songs) a.put(new JSONObject().put("t", s.title).put("a", s.artist).put("id", s.id));
            File tmp = new File(file.getPath() + ".tmp");
            try (FileOutputStream o = new FileOutputStream(tmp)) {
                o.write(a.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(file)) tmp.delete();
        } catch (Exception e) {
            // Al prossimo avvio si rilegge da Metrolist.
        }
    }

    // ---- Cambi fatti da Wavely

    /** Il cuore del brano in riproduzione è stato toccato: l'elenco cambia subito, poi vale quello che dice Metrolist. */
    void toggled(String title, String artist, boolean on) {
        if (synced && on != has(title, artist)) {
            List<Song> l = new ArrayList<>();
            if (on) l.add(new Song(title, artist, ""));
            for (Song s : songs) if (!s.title.equals(title) || !s.artist.equals(artist)) l.add(s);
            set(l);
            save();
        }
        refreshSoon();
    }

    /** Avvia proprio quel brano dentro i "mi piace" di Metrolist. Falso se non è collegato. */
    boolean play(String id) {
        if (!connected() || id == null || id.isEmpty()) return false;
        new MediaController(context, browser.getSessionToken()).getTransportControls().playFromMediaId(id, null);
        return true;
    }

    /** Il nome dell'icona di un pulsante: non dipende dalla lingua di Metrolist, il testo sì. */
    static String iconName(Context c, String pkg, int icon) {
        try {
            return c.getPackageManager().getResourcesForApplication(pkg).getResourceEntryName(icon);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return "";
        }
    }
}

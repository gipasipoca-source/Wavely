package it.valori.wavely;

import android.Manifest;
import android.content.pm.PackageManager;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Base64;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** La schermata: come in Voltly è una pagina inclusa nell'app, con un ponte verso Java. Nessuna pagina esterna viene mai aperta qui. */
public class MainActivity extends Activity implements Player.Listener {
    private static final Pattern COLOR = Pattern.compile("#[0-9a-f]{6}");
    private static final String PAGE = "file:///android_asset/index.html";
    private static final int HEAR = 1, NOTIFY = 2;
    private static long lastCrash = -60000;
    private WebView web;
    private boolean visible;
    /** La copertina di cui le barre di sistema hanno già il colore (tema "Copertina"). */
    private int shownArt = -1;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Elenco dei «mi piace» delle versioni fino alla 1.2.2: non serve più.
        deleteFile("metrolist.json");
        Installer.cleanup(this);
        Installer.setListener(download);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            /** Se Android chiude il motore della pagina (poca memoria) si riapre la schermata invece di chiudere l'app. */
            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                long now = SystemClock.elapsedRealtime();
                // Se succede due volte di fila non si insiste: il widget continua comunque a funzionare.
                if (visible && now - lastCrash > 30000) recreate();
                else finish();
                lastCrash = now;
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "app");
        web.loadUrl(PAGE);
        FrameLayout root = new FrameLayout(this);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (Build.VERSION.SDK_INT >= 35) {
            // Da Android 15 la finestra va sotto le barre di sistema: qui si lascia loro lo spazio.
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            });
            getWindow().setNavigationBarContrastEnforced(false);
        }
        setContentView(root);
        applyChrome();
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        web.onResume();
        Player p = Player.get(this);
        p.setListener(this);
        MusicListener.wake(this);
        p.start();
        Visual.get(this).update();
        onPlayer();
        js("window.visualChanged && visualChanged()");
        Installer.onResume(this);
        Updates.check(this, false, this::pushUpdates);
    }

    @Override
    protected void onPause() {
        visible = false;
        Player.get(this).setListener(null);
        web.onPause();
        super.onPause();
    }

    /** Indietro chiude prima la finestra aperta nella pagina. */
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("!!(window.onBack && onBack())", r -> {
            if (!"true".equals(r)) finish();
        });
    }

    @Override
    protected void onDestroy() {
        Installer.clearListener(download);
        web.destroy();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        applyChrome();
        js("window.themeChanged && themeChanged()");
    }

    private void js(String code) {
        web.evaluateJavascript(code, null);
    }

    // ---- Aggiornamenti

    /** Manda alla pagina lo stato degli aggiornamenti. Si può chiamare da qualsiasi thread. */
    private void pushUpdates() {
        runOnUiThread(() -> {
            if (!isDestroyed()) js("window.updateChanged && updateChanged(" + Updates.json(this) + ")");
        });
    }

    private final Installer.Listener download = new Installer.Listener() {
        @Override
        public void changed(boolean full) {
            pushUpdates();
        }

        /** Scaricato: l'installazione parte da sola solo se Wavely è ancora davanti. */
        @Override
        public void launch() {
            runOnUiThread(() -> {
                if (visible) Installer.install(MainActivity.this);
            });
        }
    };

    @Override
    public void onPlayer() {
        int art = Player.get(this).artVersion();
        if (visible && art != shownArt && "cover".equals(Theme.get(this))) {
            shownArt = art;
            applyChrome();
        }
        if (visible) js("window.update && update(" + state().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029") + ")");
    }

    // ---- Dati per la pagina

    private static JSONArray waves(int accent) {
        JSONArray a = new JSONArray();
        for (int c : Vivid.waves(accent)) a.put(String.format("#%06x%02x", c & 0xFFFFFF, c >>> 24));
        return a;
    }

    private String state() {
        Player p = Player.get(this);
        JSONObject o = new JSONObject();
        try {
            o.put("allowed", MusicListener.allowed(this)).put("active", p.active()).put("playing", p.playing())
                    .put("title", p.title()).put("artist", p.artist()).put("app", p.appName())
                    .put("pos", p.position()).put("dur", p.duration()).put("canSeek", p.canSeek())
                    .put("liked", p.active() && p.liked()).put("canRepeat", p.canRepeat()).put("repeat", p.repeatMode())
                    .put("output", p.output().name).put("outKind", p.output().kind)
                    .put("accent", String.format("#%06x", p.accent() & 0xFFFFFF)).put("art", p.artVersion())
                    .put("waves", waves(p.accent()))
                    .put("chosen", Prefs.player(this)).put("chosenName", label(Prefs.player(this)))
                    .put("visual", Visual.get(this).state()).put("sleep", SleepTimer.left(this)).put("widgets", MusicWidget.any(this));
        } catch (JSONException e) {
            return "{}";
        }
        return o.toString();
    }

    /** Le funzioni che la pagina può chiamare. Girano su un altro thread: tutto passa da quello principale. */
    private final class Bridge {
        @JavascriptInterface
        public void ready() {
            runOnUiThread(MainActivity.this::onPlayer);
        }

        /** La copertina come immagine incorporata; vuoto se non c'è. */
        @JavascriptInterface
        public String getArt() {
            Bitmap b = Player.get(MainActivity.this).art();
            if (b == null) return "";
            b = Artwork.software(b);
            float k = Math.min(1f, 720f / Math.max(b.getWidth(), b.getHeight()));
            if (k < 1f) b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
            ByteArrayOutputStream s = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 88, s);
            return "data:image/jpeg;base64," + Base64.encodeToString(s.toByteArray(), Base64.NO_WRAP);
        }

        @JavascriptInterface
        public void command(String what) {
            runOnUiThread(() -> {
                Player p = Player.get(MainActivity.this);
                switch (what) {
                    case "play": p.toggle(); break;
                    case "next": p.next(); break;
                    case "previous": p.previous(); break;
                    case "like": p.like(); break;
                    case "repeat": p.repeat(); break;
                    case "output": startActivity(new Intent(MainActivity.this, OutputActivity.class)); break;
                    case "open": openPlayer(); break;
                    case "access": openAccess(); break;
                    case "info": openInfo(); break;
                    case "notify": askNotify(); break;
                    case "battery": openBattery(); break;
                    case "widget": pinWidget(); break;
                    case "hear": askHear(); break;
                    case "draw": openDraw(); break;
                    case "lock": launch(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); break;
                    default: break;
                }
            });
        }

        @JavascriptInterface
        public void seek(float fraction) {
            runOnUiThread(() -> Player.get(MainActivity.this).seek(fraction));
        }

        @JavascriptInterface
        public String getTheme() {
            return Theme.get(MainActivity.this);
        }

        @JavascriptInterface
        public void setTheme(String theme) {
            Theme.set(MainActivity.this, theme);
            runOnUiThread(MainActivity.this::applyChrome);
        }

        @JavascriptInterface
        public String getUpdates() {
            return Updates.json(MainActivity.this);
        }

        @JavascriptInterface
        public void setAutoUpdates(boolean on) {
            Updates.setAuto(MainActivity.this, on);
        }

        /** L'avviso per questa versione è stato visto: per un giorno non si ripete. */
        @JavascriptInterface
        public void updateSeen() {
            Updates.seen(MainActivity.this);
        }

        /** "check", "start", "cancel", "install", "settings" o "page". */
        @JavascriptInterface
        public void updateDo(String what) {
            runOnUiThread(() -> {
                MainActivity a = MainActivity.this;
                switch (what) {
                    case "check": Updates.check(a, true, a::pushUpdates); break;
                    case "start": Updates.download(a); break;
                    case "cancel": Installer.cancel(a); break;
                    case "install": Installer.install(a); break;
                    case "settings": Installer.openSettings(a); break;
                    case "page": launch(new Intent(Intent.ACTION_VIEW, Uri.parse(Updates.page(a)))); break;
                    default: break;
                }
            });
        }

        /** La lingua in uso, per esempio "it". */
        @JavascriptInterface
        public String getLang() {
            return Lang.get(MainActivity.this);
        }

        /** La scelta salvata: "auto" o una lingua. */
        @JavascriptInterface
        public String getLangPref() {
            return Lang.pref(MainActivity.this);
        }

        /** Cambia lingua: aggiorna il widget e ricarica la pagina, riaprendo Dettagli. */
        @JavascriptInterface
        public void setLang(String lang) {
            if (!Lang.valid(lang)) return;
            Lang.set(MainActivity.this, lang);
            runOnUiThread(() -> {
                KeepAlive.refresh();
                Player p = Player.get(MainActivity.this);
                p.refresh();
                p.changed();
                // L'indirizzo deve cambiare, altrimenti la pagina non si ricarica.
                web.loadUrl(PAGE + "?lang=" + lang + "#dettagli");
            });
        }

        @JavascriptInterface
        public boolean isNight() {
            return Theme.systemNight(MainActivity.this);
        }

        @JavascriptInterface
        public String getDynamicColors() {
            DynamicColors.Result r = dynamicColors(MainActivity.this);
            return r == null ? "" : r.json();
        }

        /** Le variabili CSS del tema "Copertina". */
        @JavascriptInterface
        public String getCoverColors() {
            return onMain(() -> Player.get(MainActivity.this).coverColors().json(), "");
        }

        @JavascriptInterface
        public String getSettings() {
            try {
                return new JSONObject().put("dim", Prefs.dim(MainActivity.this)).put("blur", Prefs.blur(MainActivity.this))
                        .put("clear", Prefs.clear(MainActivity.this)).put("accent", Prefs.accent(MainActivity.this))
                        .put("version", BuildConfig.VERSION_NAME).toString();
            } catch (JSONException e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public void setDim(int v) {
            save(Prefs.of(MainActivity.this).edit().putInt("dim", Math.max(0, Math.min(100, v))));
        }

        @JavascriptInterface
        public void setBlur(boolean on) {
            save(Prefs.of(MainActivity.this).edit().putBoolean("blur", on));
        }

        @JavascriptInterface
        public void setClear(boolean on) {
            save(Prefs.of(MainActivity.this).edit().putBoolean("clear", on));
        }

        @JavascriptInterface
        public void setAccent(String a) {
            if ("cover".equals(a) || a != null && COLOR.matcher(a).matches()) save(Prefs.of(MainActivity.this).edit().putString("accent", a));
        }

        /** Come si presenta il visualizer (vedi VisualStyle), con i permessi già dati. */
        @JavascriptInterface
        public String getVisual() {
            try {
                return new JSONObject(onMain(() -> Visual.get(MainActivity.this).style().json(), "{}"))
                        .put("hear", Visual.canHear(MainActivity.this)).put("draw", Visual.canDraw(MainActivity.this))
                        .put("lockOk", LockScreen.allowed(MainActivity.this)).put("notify", KeepAlive.canNotify(MainActivity.this))
                        .put("battery", KeepAlive.unlimited(MainActivity.this)).toString();
            } catch (JSONException e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public String getVisualState() {
            return onMain(() -> Visual.get(MainActivity.this).state(), "");
        }

        @JavascriptInterface
        public void setVisual(String json) {
            VisualStyle s = VisualStyle.parse(json == null ? "" : json);
            runOnUiThread(() -> Visual.get(MainActivity.this).style(s));
        }

        /** Minuti di attesa prima della pausa; 0 per la fine del brano, -1 per spegnere il timer. */
        @JavascriptInterface
        public void setSleep(int minutes) {
            runOnUiThread(() -> {
                if (minutes < 0) SleepTimer.cancel(MainActivity.this);
                else if (minutes == 0) SleepTimer.endOfSong(MainActivity.this);
                else SleepTimer.minutes(MainActivity.this, minutes);
                onPlayer();
            });
        }

        /** Gli ascolti della settimana o del mese, "back" periodi fa. */
        @JavascriptInterface
        public String getListens(boolean month, int back) {
            return Listens.get(MainActivity.this).json(month, Math.max(0, back), Lang.locale(MainActivity.this));
        }

        @JavascriptInterface
        public void clearListens() {
            runOnUiThread(() -> Player.get(MainActivity.this).forgetListens());
        }

        /** I player installati, con nome e icona: [{"p":pacchetto,"n":nome,"i":immagine}]. */
        @JavascriptInterface
        public String getPlayers() {
            return Players.json(MainActivity.this, onMain(() -> Player.get(MainActivity.this).open(), new ArrayList<>()));
        }

        @JavascriptInterface
        public void setPlayer(String pkg) {
            runOnUiThread(() -> {
                Prefs.of(MainActivity.this).edit().putString("player", pkg == null ? "" : pkg).apply();
                Player.get(MainActivity.this).refresh();
            });
        }

        @JavascriptInterface
        public void sliderHaptic(int v, int min, int max, boolean percent) {
            runOnUiThread(() -> SliderHaptics.perform(web, v, min, max, percent));
        }
    }

    /** Legge sul thread principale (dove cambiano i dati) e aspetta la risposta. */
    private <T> T onMain(Callable<T> what, T otherwise) {
        FutureTask<T> t = new FutureTask<>(what);
        runOnUiThread(t);
        try {
            return t.get(2, TimeUnit.SECONDS);
        } catch (Exception e) {
            return otherwise;
        }
    }

    private String label(String pkg) {
        return pkg.isEmpty() ? "" : Players.label(this, pkg);
    }

    private void save(SharedPreferences.Editor e) {
        e.apply();
        runOnUiThread(() -> Player.get(this).changed());
    }

    // ---- Aperture

    private boolean launch(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void toast(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show();
    }

    private void openPlayer() {
        String pkg = Player.get(this).packageName();
        if (pkg == null && !Prefs.player(this).isEmpty()) pkg = Prefs.player(this);
        Intent i = pkg == null ? null : getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) launch(i);
    }

    /** La pagina di Android con l'interruttore di Wavely; se manca, l'elenco completo. */
    private void openAccess() {
        Intent one = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, new ComponentName(this, MusicListener.class).flattenToString());
        if (!launch(one)) launch(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }

    private void openInfo() {
        launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
    }

    /** Android chiama "Microfono" anche il permesso di leggere il suono riprodotto. Se non lo chiede più, si apre la sua pagina. */
    private void askHear() {
        if (!Visual.canHear(this)) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, HEAR);
    }

    private void askNotify() {
        if (KeepAlive.canNotify(this)) return;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY);
        } else openNotify();
    }

    private void openNotify() {
        launch(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    /** Android chiede conferma con una sua finestra; se manca, si apre l'elenco. */
    @SuppressLint("BatteryLife")
    private void openBattery() {
        if (!launch(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", getPackageName(), null))))
            launch(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (results.length == 0) return;
        if (code == NOTIFY) {
            if (KeepAlive.canNotify(this)) KeepAlive.refresh();
            else if (!shouldShowRequestPermissionRationale(names[0])) openNotify();
            js("window.visualChanged && visualChanged()");
            return;
        }
        if (code != HEAR) return;
        if (!Visual.canHear(this) && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            toast(Lang.s(this, R.string.open_permissions));
            openInfo();
        }
        Visual.get(this).update();
        js("window.visualChanged && visualChanged()");
    }

    private void openDraw() {
        if (!launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", getPackageName(), null))))
            launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
    }

    private void pinWidget() {
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        boolean ok = m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(new ComponentName(this, MusicWidget.class), null, null);
        if (!ok) toast(Lang.s(this, R.string.pin_by_hand));
    }

    // ---- Colori

    /** Colori di finestra e barre di sistema secondo il tema scelto. */
    private void applyChrome() {
        boolean night = Theme.night(this);
        int bg = night ? Theme.BG_DARK : Theme.BG_LIGHT;
        String t = Theme.get(this);
        if ("dynamic".equals(t)) {
            DynamicColors.Result r = dynamicColors(this);
            if (r != null) bg = r.bg;
        }
        Window w = getWindow();
        if ("cover".equals(t)) {
            // Dietro le barre di sistema continuano i due estremi del gradiente della pagina.
            CoverColors k = Player.get(this).coverColors();
            GradientDrawable g = new GradientDrawable();
            g.setColors(new int[]{k.top, k.top, k.end, k.end}, new float[]{0, .5f, .5f, 1});
            w.setBackgroundDrawable(g);
            w.setStatusBarColor(k.top);
            w.setNavigationBarColor(k.end);
            web.setBackgroundColor(k.end);
        } else {
            w.setBackgroundDrawable(new ColorDrawable(bg));
            w.setStatusBarColor(bg);
            w.setNavigationBarColor(bg);
            web.setBackgroundColor(bg);
        }
        WindowInsetsController c = w.getInsetsController();
        if (c != null) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance(night ? 0 : light, light);
        }
    }

    static DynamicColors.Result dynamicColors(Context c) {
        return DynamicColors.forDevice(Build.VERSION.SDK_INT, (group, tone) -> c.getColor(SYSTEM_COLORS[group][tone]), Theme.systemNight(c));
    }

    // Toni 0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000 di ogni gruppo (stesso ordine di DynamicColors).
    private static final int[][] SYSTEM_COLORS = {
            {android.R.color.system_accent1_0, android.R.color.system_accent1_10, android.R.color.system_accent1_50,
                    android.R.color.system_accent1_100, android.R.color.system_accent1_200, android.R.color.system_accent1_300,
                    android.R.color.system_accent1_400, android.R.color.system_accent1_500, android.R.color.system_accent1_600,
                    android.R.color.system_accent1_700, android.R.color.system_accent1_800, android.R.color.system_accent1_900,
                    android.R.color.system_accent1_1000},
            {android.R.color.system_accent2_0, android.R.color.system_accent2_10, android.R.color.system_accent2_50,
                    android.R.color.system_accent2_100, android.R.color.system_accent2_200, android.R.color.system_accent2_300,
                    android.R.color.system_accent2_400, android.R.color.system_accent2_500, android.R.color.system_accent2_600,
                    android.R.color.system_accent2_700, android.R.color.system_accent2_800, android.R.color.system_accent2_900,
                    android.R.color.system_accent2_1000},
            {android.R.color.system_neutral1_0, android.R.color.system_neutral1_10, android.R.color.system_neutral1_50,
                    android.R.color.system_neutral1_100, android.R.color.system_neutral1_200, android.R.color.system_neutral1_300,
                    android.R.color.system_neutral1_400, android.R.color.system_neutral1_500, android.R.color.system_neutral1_600,
                    android.R.color.system_neutral1_700, android.R.color.system_neutral1_800, android.R.color.system_neutral1_900,
                    android.R.color.system_neutral1_1000},
            {android.R.color.system_neutral2_0, android.R.color.system_neutral2_10, android.R.color.system_neutral2_50,
                    android.R.color.system_neutral2_100, android.R.color.system_neutral2_200, android.R.color.system_neutral2_300,
                    android.R.color.system_neutral2_400, android.R.color.system_neutral2_500, android.R.color.system_neutral2_600,
                    android.R.color.system_neutral2_700, android.R.color.system_neutral2_800, android.R.color.system_neutral2_900,
                    android.R.color.system_neutral2_1000},
    };
}

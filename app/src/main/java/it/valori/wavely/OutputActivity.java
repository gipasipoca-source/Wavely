package it.valori.wavely;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Il pannello dell'uscita audio: volume con il cursore di Voltly e dispositivi collegati, da toccare per passarci la musica.
 * Se in Dettagli è scelta un'altra voce apre quella finestra di Android e si chiude subito.
 */
public class OutputActivity extends Activity {
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT, FILL = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final long SWITCH_TIMEOUT = 6000, SWITCH_AGAIN = 2000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private Palette colors;
    private LinearLayout devices;
    private ImageView cover;
    private TextView title, artist, note, percent;
    private PillSlider slider;
    private OutputSwitch router;
    /** Il dispositivo toccato, finché Android non ci passa davvero la musica. */
    private Output wanted;
    /** Il dispositivo toccato mentre Android chiede il permesso: l'attesa comincia solo dopo la risposta. */
    private Output asked;
    private long wantedAt, sentAt;
    private String shown = "";
    private int shownArt = -1;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String mode = Prefs.output(this);
        if (!"panel".equals(mode)) {
            open(this, mode);
            finish();
            return;
        }
        audio = getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        colors = Palette.of(this);
        setTitle(R.string.output);
        setContentView(build());
        getWindow().setGravity(Gravity.BOTTOM);
        getWindow().setLayout(FILL, WRAP);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (devices == null) return;
        MusicListener.wake(this);
        Player.get(this).start();
        if (OutputSwitch.supported() && OutputSwitch.allowed(this)) router = new OutputSwitch(this);
        poll.run();
    }

    @Override
    protected void onStop() {
        main.removeCallbacks(poll);
        if (router != null) router.close();
        router = null;
        wanted = null;
        super.onStop();
    }

    /** Android non avvisa di ogni cambio di uscita e di volume: finché il pannello è aperto si guarda due volte al secondo. */
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            main.removeCallbacks(this);
            refresh();
            main.postDelayed(this, 500);
        }
    };

    // ---- Aspetto

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private View build() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(colors.card);
        bg.setCornerRadius(dp(colors.radius));
        bg.setStroke(dp(1), colors.edge);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22), dp(24), dp(22), dp(20));

        LinearLayout head = row();
        cover = new ImageView(this);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int corner = dp(Math.min(14, colors.radius));
        cover.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), corner);
            }
        });
        cover.setClipToOutline(true);
        head.addView(cover, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(14), 0, 0, 0);
        title = text(18, colors.text, true);
        artist = text(14, colors.muted, false);
        names.addView(title);
        names.addView(artist);
        head.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1));
        card.addView(head);

        devices = new LinearLayout(this);
        devices.setOrientation(LinearLayout.VERTICAL);
        devices.setPadding(0, dp(12), 0, 0);
        card.addView(devices);

        percent = text(16, colors.accent, true);
        slider = new PillSlider(this, colors.accent, colors.track, colors.thumb);
        slider.setContentDescription(getString(R.string.volume));
        slider.setOnValue(this::setVolume);

        note = text(14, colors.muted, false);
        note.setSingleLine(false);
        note.setLineSpacing(0, 1.2f);
        note.setPadding(0, dp(10), 0, 0);
        note.setVisibility(View.GONE);
        note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(note);

        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(FILL, WRAP);
        bp.topMargin = dp(18);
        card.addView(button(R.string.connect, "bluetooth"), bp);
        bp = new LinearLayout.LayoutParams(FILL, WRAP);
        bp.topMargin = dp(10);
        card.addView(button(R.string.android_switcher, "system"), bp);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(bg);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(card);
        FrameLayout root = new FrameLayout(this);
        root.setPadding(dp(12), 0, dp(12), dp(12));
        root.addView(scroll);
        return root;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private TextView text(int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private RippleDrawable touchable(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(radius));
        return new RippleDrawable(ColorStateList.valueOf(colors.muted & 0xFFFFFF | 0x33000000), shape, mask);
    }

    private View button(int label, String mode) {
        TextView b = text(16, colors.text, true);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setBackground(touchable(colors.track, 24));
        b.setAccessibilityDelegate(asButton());
        b.setOnClickListener(v -> {
            open(this, mode);
            finish();
        });
        return b;
    }

    private static View.AccessibilityDelegate asButton() {
        return new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo i) {
                super.onInitializeAccessibilityNodeInfo(v, i);
                i.setClassName("android.widget.Button");
            }
        };
    }

    // ---- Contenuto

    private void refresh() {
        Player p = Player.get(this);
        boolean active = MusicListener.allowed(this) && p.active();
        title.setText(active ? p.title() : getString(R.string.output));
        artist.setText(active ? p.artist() : getString(R.string.nothing_playing));
        artist.setVisibility(artist.length() == 0 ? View.GONE : View.VISIBLE);
        if (shownArt != p.artVersion() || cover.getDrawable() == null) {
            shownArt = p.artVersion();
            Bitmap b = p.art();
            if (b != null) cover.setImageBitmap(b);
            else cover.setImageResource(R.drawable.no_cover);
        }

        Output now = Output.now(this, p.controller());
        if (wanted != null) {
            if (now.same(wanted)) {
                wanted = null;
                p.changed();
            } else if (SystemClock.elapsedRealtime() - wantedAt > SWITCH_TIMEOUT) {
                wanted = null;
                if (router != null) router.forget();
                say(R.string.switch_failed);
            } else if (router != null && SystemClock.elapsedRealtime() - sentAt > SWITCH_AGAIN) {
                // Il primo passaggio dopo l'accensione può essere annullato da Android stesso, mentre rilegge i dispositivi.
                send(wanted);
            }
        }
        List<Output> list = new ArrayList<>(Output.all(this));
        if (list.stream().noneMatch(now::same)) list.add(0, now);
        // Le righe si rifanno solo se cambia qualcosa: altrimenti si perderebbe il dito sul cursore.
        StringBuilder key = new StringBuilder();
        for (Output o : list) key.append(o.kind).append(o.name).append(o.same(now)).append(o.same(wanted)).append('\n');
        if (!key.toString().equals(shown)) {
            shown = key.toString();
            devices.removeAllViews();
            for (Output o : list) devices.addView(device(o, o.same(now)), margins());
        }
        showVolume();
    }

    private LinearLayout.LayoutParams margins() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(FILL, WRAP);
        lp.topMargin = dp(8);
        return lp;
    }

    /** Una riga: quella in uso ha il cursore del volume, le altre si toccano per passarci la musica. */
    private View device(Output o, boolean inUse) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout line = row();
        line.setMinimumHeight(dp(56));
        ImageView icon = new ImageView(this);
        icon.setImageResource(o.icon);
        icon.setImageTintList(ColorStateList.valueOf(inUse ? colors.accent : colors.muted));
        line.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(14), 0, dp(10), 0);
        TextView name = text(17, colors.text, inUse);
        name.setText(o.name);
        TextView what = text(14, colors.muted, false);
        what.setText(inUse ? R.string.in_use : o.same(wanted) ? R.string.switching : R.string.tap_to_use);
        names.addView(name);
        names.addView(what);
        line.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1));
        box.addView(line);
        if (inUse) {
            detach(percent);
            detach(slider);
            line.addView(percent);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(FILL, dp(32));
            sp.topMargin = dp(6);
            sp.bottomMargin = dp(8);
            box.addView(slider, sp);
        } else {
            line.setPadding(dp(14), dp(6), dp(14), dp(6));
            line.setBackground(touchable(0, Math.min(20, colors.radius)));
            line.setAccessibilityDelegate(asButton());
            line.setOnClickListener(v -> use(o));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(FILL, WRAP);
            // Il bordo della zona sensibile sporge, così icone e nomi restano in colonna.
            lp.leftMargin = lp.rightMargin = -dp(14);
            line.setLayoutParams(lp);
            box.setClipToPadding(false);
            box.setClipChildren(false);
            devices.setClipChildren(false);
        }
        return box;
    }

    private static void detach(View v) {
        if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v);
    }

    private void say(int message) {
        note.setText(message);
        note.setOnClickListener(null);
        note.setClickable(false);
        note.setVisibility(View.VISIBLE);
    }

    // ---- Passaggio a un altro dispositivo

    private void use(Output o) {
        note.setVisibility(View.GONE);
        if (!OutputSwitch.supported()) {
            // Prima di Android 14 le app normali non possono: ci pensa il selettore di sistema.
            open(this, "system");
            finish();
            return;
        }
        if (!OutputSwitch.allowed(this)) {
            asked = o;
            requestPermissions(OutputSwitch.PERMISSIONS, 1);
            return;
        }
        wanted = o;
        wantedAt = SystemClock.elapsedRealtime();
        if (router == null) router = new OutputSwitch(this);
        send(o);
        poll.run();
    }

    private void send(Output o) {
        sentAt = SystemClock.elapsedRealtime();
        router.to(o);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        Output o = asked;
        asked = null;
        if (OutputSwitch.allowed(this)) {
            if (o != null) use(o);
        } else {
            say(R.string.switch_permission);
            // Dopo due rifiuti Android non mostra più la domanda: resta la pagina dell'app nelle Impostazioni.
            note.setOnClickListener(v -> launch(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null))));
            refresh();
        }
    }

    // ---- Volume

    /** La musica trasmessa a un altro apparecchio ha un volume suo, che passa dal player. */
    private MediaController remote() {
        MediaController c = Player.get(this).controller();
        return c != null && c.getPlaybackInfo() != null
                && c.getPlaybackInfo().getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE ? c : null;
    }

    private void showVolume() {
        MediaController far = remote();
        int v = far != null ? far.getPlaybackInfo().getCurrentVolume() : audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = far != null ? far.getPlaybackInfo().getMaxVolume() : audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        boolean fixed = max <= 0 || far == null && audio.isVolumeFixed();
        slider.setVisibility(fixed ? View.GONE : View.VISIBLE);
        percent.setVisibility(fixed ? View.GONE : View.VISIBLE);
        if (fixed) {
            if (note.getVisibility() != View.VISIBLE) say(R.string.fixed_volume);
            return;
        }
        slider.show(v, max);
        percent.setText(Math.round(100f * slider.value() / Math.max(1, max)) + "%");
    }

    private void setVolume(int v) {
        try {
            MediaController far = remote();
            if (far != null) far.setVolumeTo(v, 0);
            else audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
        } catch (SecurityException e) {
            // Android può rifiutarlo (per esempio su un telefono gestito): il cursore torna al volume vero.
        }
        percent.setText(Math.round(100f * v / slider.max()) + "%");
    }

    // ---- Le finestre di Android

    static void open(Activity a, String mode) {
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

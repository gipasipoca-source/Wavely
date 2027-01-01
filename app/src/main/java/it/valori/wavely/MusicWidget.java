package it.valori.wavely;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.TextView;

/** Il widget: copertina di sfondo, uscita audio, brano, barra con l'onda e comandi. */
public class MusicWidget extends AppWidgetProvider {
    private static final String ACTION = "it.valori.wavely.DO";
    /** Fette toccabili della barra: Android non permette di trascinare dentro un widget. */
    static final int ZONES = 30;
    /** Margine laterale (dp) e misura della zona del pallino, come in res/layout e res/drawable/seek_*. */
    private static final int SIDE = 22, HANDLE = 32, MAX = 10000;

    /** Titolo che scorre: misura del testo, spazio tra una copia e l'altra (dp) e velocità (dp al secondo). */
    private static final int TITLE_SIZE = 17, GAP = 48, SPEED = 35;
    /** Quanto toglie alla riga del titolo il resto (margini e nota) nel widget normale e in quello basso, come in res/layout. */
    private static final int TITLE = 2 * (SIDE + 6) + 19, LOW_TITLE = 2 * (SIDE + 36) + 19;
    /** Secondi di un giro e il suo layout. */
    static final int[][] LAPS = {{8, R.layout.widget_scroll_8}, {11, R.layout.widget_scroll_11}, {15, R.layout.widget_scroll_15},
            {20, R.layout.widget_scroll_20}, {27, R.layout.widget_scroll_27}, {37, R.layout.widget_scroll_37}};

    // ---- Eventi

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        MusicListener.wake(c);
        Player.get(c).start();
        updateAll(c);
        // Se l'app è aperta, il tasto "Aggiungi il widget" sparisce subito.
        Player.get(c).changed();
    }

    /** Tolto l'ultimo widget, il tasto per aggiungerlo torna nella schermata Player. */
    @Override
    public void onDeleted(Context c, int[] ids) {
        Player.get(c).changed();
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, m, id);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (!ACTION.equals(i.getAction()) || i.getData() == null) {
            super.onReceive(c, i);
            return;
        }
        Player p = Player.get(c);
        MusicListener.wake(c);
        // Se il processo è appena ripartito il player va ritrovato prima di dargli il comando.
        p.start();
        String what = i.getData().getSchemeSpecificPart();
        switch (what) {
            case "play":
                p.toggle();
                break;
            case "next":
                p.next();
                break;
            case "previous":
                p.previous();
                break;
            case "like":
                p.like();
                break;
            case "repeat":
                p.repeat();
                break;
            case "sleep":
                SleepTimer.check(c);
                break;
            default:
                if (what.startsWith("seek")) p.seek((Integer.parseInt(what.substring(4)) + .5f) / ZONES);
                break;
        }
    }

    // ---- Aggiornamento

    private static int[] ids(Context c) {
        return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, MusicWidget.class));
    }

    static boolean any(Context c) {
        return ids(c).length > 0;
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : ids(c)) update(c, m, id);
    }

    private static void update(Context c, AppWidgetManager m, int id) {
        int[] size = size(c, m, id);
        m.updateAppWidget(id, build(c, size[0], size[1]));
    }

    /** Quante volte al secondo al massimo si sposta il pallino. */
    private static final int FASTEST = 8;
    /** Ultimo secondo scritto nel widget. */
    private static long shown = -1;

    /**
     * Passi al secondo perché il pallino avanzi di circa un pixel alla volta: con un passo solo, in un brano breve
     * salterebbe di 7 pixel e si porterebbe dietro l'onda.
     */
    static int steps(long durationMs, float barPx) {
        if (durationMs <= 0) return 1;
        return (int) Math.max(1, Math.min(FASTEST, Math.ceil(barPx * 1000 / durationMs)));
    }

    /** Millisecondi tra un passo e l'altro, contando il widget più largo. */
    static int pace(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int w = 0;
        for (int id : ids(c)) w = Math.max(w, size(c, m, id)[0]);
        return 1000 / steps(Player.get(c).duration(), (w - 2 * SIDE - HANDLE) * c.getResources().getDisplayMetrics().density);
    }

    /** Solo tempo e barra: un aggiornamento leggero. Il tempo si riscrive solo quando cambia il secondo. */
    static void updateProgress(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        long now = Player.get(c).position() / 1000;
        boolean text = now != shown;
        shown = now;
        for (int id : ids(c)) {
            int[] size = size(c, m, id);
            RemoteViews v = new RemoteViews(c.getPackageName(), layout(size[1]));
            progress(c, v, size[0], text);
            m.partiallyUpdateAppWidget(id, v);
        }
    }

    /** Larghezza e altezza in dp: in verticale il launcher dà larghezza minima e altezza massima, in orizzontale il contrario. */
    private static int[] size(Context c, AppWidgetManager m, int id) {
        Bundle o = m.getAppWidgetOptions(id);
        boolean land = c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int w = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
        int h = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        return new int[]{w > 0 ? w : 340, h > 0 ? h : 160};
    }

    static int layout(int heightDp) {
        return heightDp < 148 ? R.layout.widget_low : R.layout.widget;
    }

    // ---- Disegno

    private static Bitmap cached;
    private static String cachedKey = "";

    private static Bitmap background(Context c, int w, int h) {
        Player p = Player.get(c);
        float d = c.getResources().getDisplayMetrics().density;
        String key = p.artVersion() + "/" + w + "x" + h + "/" + Prefs.dim(c) + "/" + Prefs.blur(c);
        if (cached == null || !key.equals(cachedKey)) {
            cached = Artwork.background(c, p.art(), Math.round(w * d), Math.round(h * d));
            cachedKey = key;
        }
        return cached;
    }

    /** Copertina, oppure niente sfondo e scritte tutte bianche. Si imposta sempre tutto: la Home riusa le viste già disegnate. */
    private static void backdrop(Context c, RemoteViews v, int w, int h) {
        boolean clear = Prefs.clear(c);
        v.setInt(android.R.id.background, "setBackgroundResource", clear ? android.R.color.transparent : R.drawable.widget_shape);
        v.setViewVisibility(R.id.cover, clear ? View.GONE : View.VISIBLE);
        if (!clear) v.setImageViewBitmap(R.id.cover, background(c, w, h));
        v.setTextColor(R.id.output_name, clear ? 0xFFFFFFFF : 0xE6FFFFFF);
        v.setTextColor(R.id.elapsed, clear ? 0xFFFFFFFF : 0xA6FFFFFF);
        v.setTextColor(R.id.total, clear ? 0xFFFFFFFF : 0xA6FFFFFF);
    }

    static RemoteViews build(Context c, int w, int h) {
        Player p = Player.get(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), layout(h));
        boolean allowed = MusicListener.allowed(c), active = allowed && p.active();
        backdrop(c, v, w, h);

        Output out = p.output();
        v.setTextViewText(R.id.output_name, out.name);
        v.setImageViewResource(R.id.output_icon, out.icon);
        v.setOnClickPendingIntent(R.id.output, PendingIntent.getActivity(c, 2,
                new Intent(c, OutputActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));

        String title = !allowed ? Lang.s(c, R.string.needs_access) : !active ? Lang.s(c, R.string.nothing_playing)
                : p.artist().isEmpty() ? p.title() : p.title() + "  •  " + p.artist();
        v.setTextViewText(R.id.title, title);
        scroll(c, v, title, w - (layout(h) == R.layout.widget_low ? LOW_TITLE : TITLE), active);

        v.setImageViewResource(R.id.play, p.playing() ? R.drawable.ic_pause : R.drawable.ic_play);
        // Il player scelto non è aperto: il tasto play lo apre.
        PendingIntent opener = p.opener();
        if (allowed && p.packageName() == null && opener != null) v.setOnClickPendingIntent(R.id.play, opener);
        else click(c, v, R.id.play, "play");
        click(c, v, R.id.previous, "previous");
        click(c, v, R.id.next, "next");

        boolean liked = active && p.liked();
        v.setImageViewResource(R.id.like, liked ? R.drawable.ic_heart : R.drawable.ic_heart_line);
        v.setFloat(R.id.like, "setAlpha", active ? 1f : .35f);
        click(c, v, R.id.like, "like");

        int mode = p.repeatMode();
        boolean can = active && p.canRepeat();
        v.setImageViewResource(R.id.repeat, mode == 1 ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
        v.setFloat(R.id.repeat, "setAlpha", mode > 0 && can ? 1f : (can ? .5f : .25f) + (Prefs.clear(c) ? .15f : 0));
        click(c, v, R.id.repeat, "repeat");

        ColorStateList accent = ColorStateList.valueOf(p.accent());
        v.setColorStateList(R.id.line, "setProgressTintList", accent);
        v.setColorStateList(R.id.dot, "setProgressTintList", accent);
        int[] waves = Vivid.waves(p.accent()), layers = {R.id.wave, R.id.wave_second, R.id.wave_light};
        for (int i = 0; i < 3; i++) v.setColorStateList(layers[i], "setIndeterminateTintList", ColorStateList.valueOf(waves[i]));

        v.removeAllViews(R.id.seek_zones);
        if (active && p.canSeek()) {
            for (int i = 0; i < ZONES; i++) {
                RemoteViews z = new RemoteViews(c.getPackageName(), R.layout.widget_zone);
                click(c, z, R.id.zone, "seek" + i);
                v.addView(R.id.seek_zones, z);
            }
        }

        // Il resto del widget apre il player; senza permesso o senza musica apre Wavely.
        PendingIntent open = allowed ? opener : null;
        if (open == null) open = PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(android.R.id.background, open);
        // Il layout lo legge il launcher, nella lingua del telefono: qui si mette quella scelta nell'app.
        int[][] says = {{R.id.output, R.string.output}, {R.id.like, R.string.like}, {R.id.previous, R.string.previous},
                {R.id.play, R.string.play_pause}, {R.id.next, R.string.next}, {R.id.repeat, R.string.repeat}};
        for (int[] s : says) v.setContentDescription(s[0], Lang.s(c, s[1]));
        progress(c, v, w, true);
        return v;
    }

    /**
     * Un titolo che non ci sta scorre di continuo, anche in pausa. Il "marquee" di Android nei widget non parte (vuole il focus),
     * quindi si muove una riga con il testo scritto due volte, con un'animazione che la Home ripete da sola.
     */
    private static void scroll(Context c, RemoteViews v, String title, int roomDp, boolean song) {
        float d = c.getResources().getDisplayMetrics().density;
        TextView ruler = new TextView(c);
        ruler.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        ruler.setTextSize(TypedValue.COMPLEX_UNIT_PX, TITLE_SIZE * d);
        float text = ruler.getPaint().measureText(title);
        boolean on = song && text > roomDp * d;
        v.setViewVisibility(R.id.title, on ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.title_scroll, on ? View.VISIBLE : View.GONE);
        v.removeAllViews(R.id.title_scroll);
        if (!on) return;
        int step = (int) Math.ceil(text + GAP * d), lap = lap(step / d);
        RemoteViews row = new RemoteViews(c.getPackageName(), LAPS[lap][1]);
        row.setViewLayoutWidth(R.id.scroll_row, 2 * step, TypedValue.COMPLEX_UNIT_PX);
        for (int id : new int[]{R.id.scroll_first, R.id.scroll_second}) {
            row.setTextViewText(id, title);
            row.setViewLayoutWidth(id, step, TypedValue.COMPLEX_UNIT_PX);
        }
        // Stesso brano, stesso numero: la Home tiene la riga com'è e il titolo non riparte da capo a ogni aggiornamento.
        v.addStableView(R.id.title_scroll, row, (title + "/" + step).hashCode() & 0x3FFFFFFF);
    }

    /** La durata del giro che porta più vicino alla velocità voluta: in un widget la durata si sceglie solo tra quelle nelle risorse. */
    static int lap(float stepDp) {
        int best = 0;
        for (int i = 1; i < LAPS.length; i++)
            if (Math.abs(stepDp / LAPS[i][0] - SPEED) < Math.abs(stepDp / LAPS[best][0] - SPEED)) best = i;
        return best;
    }

    private static void progress(Context c, RemoteViews v, int widthDp, boolean text) {
        Player p = Player.get(c);
        long dur = p.duration(), pos = p.position();
        boolean active = p.active();
        float f = active && dur > 0 ? pos / (float) dur : 0;
        // A livello zero Android non disegna la barra: si parte da 1 su 10000.
        int at = Math.max(1, Math.round(f * MAX));
        v.setProgressBar(R.id.line, MAX, at, false);
        v.setProgressBar(R.id.ring, MAX, at, false);
        v.setProgressBar(R.id.dot, MAX, at, false);
        v.setProgressBar(R.id.rest, MAX, MAX - at, false);
        if (text) {
            v.setTextViewText(R.id.elapsed, active ? SessionRules.time(pos) : "");
            v.setTextViewText(R.id.total, active && dur > 0 ? SessionRules.time(dur) : "");
        }
        // L'onda va dall'inizio della barra al centro del pallino, e solo mentre la musica suona.
        float wave = HANDLE / 2f - 5 + (widthDp - 2 * SIDE - HANDLE) * f;
        boolean show = p.playing() && wave > 26;
        for (int id : new int[]{R.id.wave, R.id.wave_second, R.id.wave_light}) {
            v.setViewVisibility(id, show ? View.VISIBLE : View.INVISIBLE);
            if (show) v.setViewLayoutWidth(id, wave, TypedValue.COMPLEX_UNIT_DIP);
        }
    }

    static PendingIntent command(Context c, String what) {
        Intent i = new Intent(c, MusicWidget.class).setAction(ACTION).setData(Uri.fromParts("wavely", what, null));
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void click(Context c, RemoteViews v, int id, String what) {
        v.setOnClickPendingIntent(id, command(c, what));
    }
}

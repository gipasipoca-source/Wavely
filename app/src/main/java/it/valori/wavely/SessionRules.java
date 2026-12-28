package it.valori.wavely;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Regole pure (senza Android): riconoscono, tra i pulsanti che ogni player offre a modo suo, quelli del preferito e della
 * ripetizione, e calcolano la posizione nel brano.
 */
final class SessionRules {
    private static final Pattern DISLIKE = Pattern.compile("dislike|thumbs?[ _-]?down|non mi piace|hate");
    private static final Pattern LIKE = Pattern.compile("like|favou?rite|heart|\\blove|_love|thumbs?[ _-]?up|collection|preferit|mi piace|save[ _-]?(track|song)|rate_up");
    private static final Pattern UNDO = Pattern.compile("unlike|unfavou?rite|unheart|unlove|unsave|un_|remove|rimuovi|togli|undo|delete|elimina");
    private static final Pattern ADD = Pattern.compile("\\badd|aggiungi|\\bsave|salva");
    private static final Pattern REPEAT = Pattern.compile("repeat|ripet|\\bloop");

    private SessionRules() {
    }

    private static String text(String action, CharSequence name) {
        return ((action == null ? "" : action) + " " + (name == null ? "" : name)).toLowerCase(Locale.ROOT);
    }

    static boolean isLike(String action, CharSequence name) {
        String t = text(action, name);
        return LIKE.matcher(t).find() && !DISLIKE.matcher(t).find();
    }

    /** Vero se quel pulsante toglie il preferito: vuol dire che il brano è già tra i preferiti. */
    static boolean isUndoLike(String action, CharSequence name) {
        return isLike(action, name) && UNDO.matcher(text(action, name)).find();
    }

    /** 1 se il player dice che il brano è tra i preferiti, 0 se dice di no, -1 se dal pulsante non si capisce. */
    static int likeState(String action, CharSequence name) {
        if (!isLike(action, name)) return -1;
        if (isUndoLike(action, name)) return 1;
        return ADD.matcher(text(action, name)).find() ? 0 : -1;
    }

    /**
     * Il cuore di Metrolist: 1 acceso, 0 spento, -1 sconosciuto. Prima l'icona del pulsante (uguale in ogni lingua),
     * poi il testo, che nelle versioni precedenti è solo "Mi piace" quando il brano non è tra i preferiti.
     */
    static int metrolistLike(String icon, String action, CharSequence name) {
        if (icon.contains("heart") || icon.contains("favorite")) {
            return icon.contains("outline") || icon.contains("border") ? 0 : 1;
        }
        int s = likeState(action, name);
        return s >= 0 ? s : text(null, name).matches("\\s*(like|mi piace)\\s*") ? 0 : -1;
    }

    /** La ripetizione di Metrolist dall'icona, poi dal testo: 0 spenta, 1 un brano, 2 tutti, -1 sconosciuta. */
    static int metrolistRepeat(String icon, CharSequence name) {
        if (icon.contains("repeat")) {
            if (icon.contains("off")) return 0;
            if (icon.contains("one")) return 1;
            // "repeat" da solo era l'icona di ripetizione spenta nelle versioni precedenti.
            return icon.equals("repeat") ? 0 : 2;
        }
        return repeatFromLabel(name);
    }

    /** Metrolist scrive sul pulsante lo stato attuale (com.metrolist.music, anche nelle versioni di prova). */
    static boolean isMetrolist(String pkg) {
        return pkg != null && pkg.startsWith("com.metrolist.");
    }

    /**
     * Ripetizione letta dal nome del pulsante di Metrolist ("Ripetizione disattivata", "Ripeti brano", "Ripeti coda" e in inglese):
     * 0 spenta, 1 un brano, 2 tutti, -1 se il nome non si riconosce (altre lingue).
     */
    static int repeatFromLabel(CharSequence name) {
        String t = text(null, name);
        if (Pattern.compile("\\boff\\b|disattiv").matcher(t).find()) return 0;
        if (Pattern.compile("current|\\bone\\b|\\bsong\\b|brano|\\buno\\b|singol").matcher(t).find()) return 1;
        if (Pattern.compile("queue|\\ball\\b|coda|tutt").matcher(t).find()) return 2;
        return -1;
    }

    static boolean isRepeat(String action, CharSequence name) {
        return REPEAT.matcher(text(action, name)).find();
    }

    /** Posizione adesso, in millisecondi: quella dichiarata dal player più il tempo passato da allora. */
    static long position(long declared, long at, long now, float speed, boolean moving, long duration) {
        long p = Math.max(0, declared);
        if (moving && at > 0 && now > at) p += (long) ((now - at) * (speed == 0 ? 1f : speed));
        return duration > 0 ? Math.max(0, Math.min(p, duration)) : Math.max(0, p);
    }

    /** 01:01, oppure 1:02:03 oltre l'ora. */
    static String time(long ms) {
        long s = Math.max(0, ms) / 1000;
        if (s >= 3600) return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
        return String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    /** Ordine dei modi di ripetizione: spenta, tutti, uno (valori di PlaybackStateCompat: 0 spenta, 1 uno, 2 tutti, 3 gruppo). */
    static int nextRepeat(int mode) {
        return mode == 0 ? 2 : mode == 1 ? 0 : 1;
    }
}

package it.valori.wavely;

import android.content.Context;

/** I colori delle schede nel tema scelto, per le finestre fuori dalla pagina: gli stessi valori delle variabili CSS di index.html. */
final class Palette {
    final int card, text, muted, track, accent, thumb, edge;
    /** Angoli della scheda in dp. */
    final int radius;

    private Palette(int card, int text, int muted, int track, int accent, int thumb, int edge, int radius) {
        this.card = card;
        this.text = text;
        this.muted = muted;
        this.track = track;
        this.accent = accent;
        this.thumb = thumb;
        this.edge = edge;
        this.radius = radius;
    }

    static Palette of(Context c) {
        boolean night = Theme.night(c);
        switch (Theme.get(c)) {
            case "newspaper":
                return night ? new Palette(0xFF171410, 0xFFE8DCC0, 0xFFB8AB8E, 0xFF2B251D, 0xFFC9A227, 0xFF171410, 0xFFE8DCC0, 4)
                        : new Palette(0xFFFBF6E9, 0xFF1A1712, 0xFF5C5344, 0xFFE4D9BE, 0xFF8A6D2F, 0xFFFBF6E9, 0xFF1A1712, 4);
            case "futuristic":
                return new Palette(0xFF070A1A, 0xFFEAF7FF, 0xFF9BB6C8, 0xFF20232F, 0xFF5CE1FF, 0xFFEAF7FF, 0x8C7FE7FF, 28);
            case "amoled":
                return new Palette(0xFF000000, 0xFFFAFAFF, 0xFF9B9BA4, 0xFF26262C, 0xFF3E91FF, 0xFFFFFFFF, 0x26FFFFFF, 36);
            case "dynamic":
                DynamicColors.Result r = MainActivity.dynamicColors(c);
                if (r != null) return new Palette(r.card, r.text, r.muted, r.track, r.accent, 0xFFFFFFFF, r.edge, 36);
                break;
            default:
                break;
        }
        return night ? new Palette(0xFF17171A, 0xFFFAFAFF, 0xFF9B9BA4, 0xFF2D2D33, 0xFF3E91FF, 0xFFFFFFFF, 0x0FFFFFFF, 36)
                : new Palette(0xFFFCFCFE, 0xFF0B0B0D, 0xFF6B6B74, 0xFFE3E3E8, 0xFF0A6CFF, 0xFFFFFFFF, 0xE6FFFFFF, 36);
    }
}

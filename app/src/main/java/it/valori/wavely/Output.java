package it.valori.wavely;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.os.Build;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Dove suona la musica: nome e icona del dispositivo (cuffie Bluetooth, cavo, telefono, trasmissione). */
final class Output {
    final String name;
    final int icon;
    /** Per la pagina: "bt", "wired", "phone" o "cast". */
    final String kind;

    private Output(String name, int icon, String kind) {
        this.name = name;
        this.icon = icon;
        this.kind = kind;
    }

    static Output now(Context c, MediaController controller) {
        if (controller != null && controller.getPlaybackInfo() != null
                && controller.getPlaybackInfo().getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE) {
            return new Output(c.getString(R.string.cast), R.drawable.ic_cast, "cast");
        }
        AudioManager am = c.getSystemService(AudioManager.class);
        List<AudioDeviceInfo> list = null;
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                list = am.getAudioDevicesForAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            } catch (RuntimeException e) {
                list = null;
            }
        }
        if (list == null || list.isEmpty()) list = Arrays.asList(am.getDevices(AudioManager.GET_DEVICES_OUTPUTS));
        Output wired = null;
        for (AudioDeviceInfo d : list) {
            Output o = of(c, d);
            if (o != null && "bt".equals(o.kind)) return o;
            if (o != null && "wired".equals(o.kind)) wired = o;
        }
        return wired != null ? wired : phone(c);
    }

    /** Tutti i dispositivi collegati che possono suonare la musica: prima il telefono. */
    static List<Output> all(Context c) {
        List<Output> r = new ArrayList<>();
        r.add(phone(c));
        for (AudioDeviceInfo d : c.getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            Output o = of(c, d);
            // Le stesse cuffie possono comparire due volte (Bluetooth classico e LE).
            if (o != null && r.stream().noneMatch(o::same)) r.add(o);
        }
        return r;
    }

    private static Output phone(Context c) {
        return new Output(c.getString(R.string.this_phone), R.drawable.ic_phone, "phone");
    }

    /** Nullo se non è un dispositivo da scegliere (altoparlante del telefono, cornetta, chiamate...). */
    private static Output of(Context c, AudioDeviceInfo d) {
        String n = d.getProductName() == null ? "" : d.getProductName().toString().trim();
        String kind = kind(d.getType());
        if ("bt".equals(kind)) return new Output(n.isEmpty() ? "Bluetooth" : n, R.drawable.ic_buds, kind);
        // Per il jack Android dà il modello del telefono, non il nome delle cuffie.
        if ("wired".equals(kind)) return new Output(n.isEmpty() || n.equals(Build.MODEL) ? c.getString(R.string.headphones) : n, R.drawable.ic_headphones, kind);
        return null;
    }

    /** I numeri dei tipi sono gli stessi per AudioDeviceInfo e per MediaRoute2Info. */
    static String kind(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_BLE_HEADSET:
            case AudioDeviceInfo.TYPE_BLE_SPEAKER:
            case AudioDeviceInfo.TYPE_BLE_BROADCAST:
            case AudioDeviceInfo.TYPE_HEARING_AID:
                return "bt";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_USB_HEADSET:
            case AudioDeviceInfo.TYPE_USB_DEVICE:
                return "wired";
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:
                return "phone";
            default:
                return "";
        }
    }

    boolean same(Output o) {
        return o != null && name.equals(o.name) && icon == o.icon;
    }
}

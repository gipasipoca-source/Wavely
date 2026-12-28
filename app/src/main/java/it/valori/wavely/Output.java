package it.valori.wavely;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.os.Build;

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
            String n = d.getProductName() == null ? "" : d.getProductName().toString().trim();
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case AudioDeviceInfo.TYPE_BLE_HEADSET:
                case AudioDeviceInfo.TYPE_BLE_SPEAKER:
                case AudioDeviceInfo.TYPE_BLE_BROADCAST:
                case AudioDeviceInfo.TYPE_HEARING_AID:
                    return new Output(n.isEmpty() ? "Bluetooth" : n, R.drawable.ic_buds, "bt");
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_USB_HEADSET:
                case AudioDeviceInfo.TYPE_USB_DEVICE:
                    // Per il jack Android dà il modello del telefono, non il nome delle cuffie.
                    wired = new Output(n.isEmpty() || n.equals(Build.MODEL) ? c.getString(R.string.headphones) : n, R.drawable.ic_headphones, "wired");
                    break;
                default:
                    break;
            }
        }
        return wired != null ? wired : new Output(c.getString(R.string.this_phone), R.drawable.ic_phone, "phone");
    }

    boolean same(Output o) {
        return o != null && name.equals(o.name) && icon == o.icon;
    }
}

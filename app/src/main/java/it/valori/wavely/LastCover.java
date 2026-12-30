package it.valori.wavely;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.AtomicFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** L'ultima copertina, in un file che resta sul telefono (fuori dal backup, come gli ascolti): c'è anche dopo un riavvio. */
final class LastCover {
    private static final int SIDE = 1080;

    /** Il brano a cui appartiene, come lo riconosce Player. */
    final String key;
    final Bitmap art;

    private LastCover(String key, Bitmap art) {
        this.key = key;
        this.art = art;
    }

    private static AtomicFile file(Context c) {
        return new AtomicFile(new File(c.getNoBackupFilesDir(), "copertina"));
    }

    /** Quella salvata, o null. */
    static LastCover read(Context c) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(file(c).readFully()));
            String key = in.readUTF();
            Bitmap b = BitmapFactory.decodeStream(in);
            return b == null ? null : new LastCover(key, b);
        } catch (IOException e) {
            return null;
        }
    }

    /** Senza copertina si toglie quella salvata. Da chiamare fuori dal thread principale. */
    static void save(Context c, String key, Bitmap art) {
        AtomicFile f = file(c);
        if (art == null) {
            f.delete();
            return;
        }
        FileOutputStream o = null;
        try {
            Bitmap b = Artwork.software(art);
            float k = Math.min(1f, SIDE / (float) Math.max(b.getWidth(), b.getHeight()));
            if (k < 1f) b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream d = new DataOutputStream(bytes);
            d.writeUTF(key);
            b.compress(Bitmap.CompressFormat.JPEG, 92, d);
            o = f.startWrite();
            o.write(bytes.toByteArray());
            f.finishWrite(o);
        } catch (IOException | RuntimeException e) {
            // Memoria piena o simili: resta quella di prima.
            if (o != null) f.failWrite(o);
        }
    }
}

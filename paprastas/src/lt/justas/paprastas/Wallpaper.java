package lt.justas.paprastas;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Home screen background photo, kept as files/wallpaper.jpg (chosen in the helper screen). */
final class Wallpaper {
    private static final int MAX_SIDE = 1600;

    private Wallpaper() {}

    static File file(Context c) {
        return new File(c.getFilesDir(), "wallpaper.jpg");
    }

    /** Changes whenever the picture or the on/off switch changes (Home rebuilds itself then). */
    static long stamp(Context c) {
        File f = file(c);
        return Prefs.wallpaper && f.exists() ? f.lastModified() : 0;
    }

    /** Decoded for a screen of w×h pixels, or null if off / missing. */
    static Bitmap load(Context c, int w, int h) {
        if (!Prefs.wallpaper) return null;
        File f = file(c);
        if (!f.exists()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            o.inSampleSize = sample(o.outWidth, o.outHeight, Math.max(w, 1), Math.max(h, 1));
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeFile(f.getPath(), o);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Copies a picked photo in, upright and scaled down. Background thread. */
    static boolean importFrom(Context c, Uri uri) {
        File tmp = new File(c.getCacheDir(), "wallpaper-in.jpg");
        try {
            InputStream in = c.getContentResolver().openInputStream(uri);
            if (in == null) return false;
            OutputStream out = new FileOutputStream(tmp);
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            in.close();
            out.close();

            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(tmp.getPath(), o);
            if (o.outWidth <= 0) return false;
            o.inSampleSize = sample(o.outWidth, o.outHeight, MAX_SIDE, MAX_SIDE);
            o.inJustDecodeBounds = false;
            Bitmap bm = BitmapFactory.decodeFile(tmp.getPath(), o);
            if (bm == null) return false;

            int rot = 0;
            try {
                int ori = new ExifInterface(tmp.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL);
                if (ori == ExifInterface.ORIENTATION_ROTATE_90) rot = 90;
                else if (ori == ExifInterface.ORIENTATION_ROTATE_180) rot = 180;
                else if (ori == ExifInterface.ORIENTATION_ROTATE_270) rot = 270;
            } catch (Throwable ignored) {
            }
            float scale = Math.min(1f, (float) MAX_SIDE / Math.max(bm.getWidth(), bm.getHeight()));
            if (rot != 0 || scale < 1f) {
                Matrix m = new Matrix();
                m.postScale(scale, scale);
                m.postRotate(rot);
                Bitmap r = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
                if (r != bm) bm.recycle();
                bm = r;
            }
            File dst = file(c);
            File part = new File(c.getFilesDir(), "wallpaper.part");
            OutputStream fo = new FileOutputStream(part);
            bm.compress(Bitmap.CompressFormat.JPEG, 90, fo);
            fo.close();
            bm.recycle();
            return part.renameTo(dst);
        } catch (Throwable t) {
            return false;
        } finally {
            tmp.delete();
        }
    }

    static void remove(Context c) {
        file(c).delete();
    }

    private static int sample(int w, int h, int maxW, int maxH) {
        int s = 1;
        while (w / (s * 2) >= maxW && h / (s * 2) >= maxH) s *= 2;
        return s;
    }
}

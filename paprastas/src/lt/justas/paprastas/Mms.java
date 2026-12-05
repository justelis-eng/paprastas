package lt.justas.paprastas;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Received MMS (picture messages): sender, text and pictures, read with READ_SMS. */
final class Mms {
    private static final Uri INBOX = Uri.parse("content://mms/inbox");
    private static final Uri PARTS = Uri.parse("content://mms/part");
    private static final int FROM = 137; // PduHeaders.FROM

    static final class Message {
        long id, date;      // date in ms
        boolean read;
        String address, text = "";
        final List<Uri> images = new ArrayList<Uri>();
        final List<String> imageTypes = new ArrayList<String>();
    }

    private Mms() {}

    /** Newest first. Background thread. */
    static List<Message> inbox(Context c, int max) {
        List<Message> out = new ArrayList<Message>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(INBOX, new String[]{"_id", "date", "read"}, null, null, "date DESC");
            while (cur != null && cur.moveToNext() && out.size() < max) {
                Message m = new Message();
                m.id = cur.getLong(0);
                m.date = cur.getLong(1) * 1000L; // MMS dates are in seconds
                m.read = cur.getInt(2) != 0;
                m.address = sender(c, m.id);
                readParts(c, m);
                out.add(m);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    /** Unread picture messages newer than the last look (for the badge). */
    static int unreadSince(Context c, long seenMs) {
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(INBOX, new String[]{"_id"}, "read=0 AND date>?",
                    new String[]{String.valueOf(seenMs / 1000L)}, null);
            return cur == null ? 0 : cur.getCount();
        } catch (Throwable e) {
            return 0;
        } finally {
            if (cur != null) cur.close();
        }
    }

    private static String sender(Context c, long id) {
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(Uri.parse("content://mms/" + id + "/addr"),
                    new String[]{"address"}, "type=" + FROM, null, null);
            if (cur != null && cur.moveToFirst()) {
                String a = cur.getString(0);
                if (a != null && !a.contains("insert-address-token")) return a;
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return "";
    }

    private static void readParts(Context c, Message m) {
        Cursor cur = null;
        StringBuilder text = new StringBuilder();
        try {
            cur = c.getContentResolver().query(PARTS, new String[]{"_id", "ct", "text", "_data"},
                    "mid=" + m.id, null, null);
            while (cur != null && cur.moveToNext()) {
                long partId = cur.getLong(0);
                String ct = cur.getString(1) == null ? "" : cur.getString(1).toLowerCase();
                Uri part = Uri.parse("content://mms/part/" + partId);
                if (ct.equals("text/plain")) {
                    String t = cur.getString(3) != null ? readText(c, part) : cur.getString(2);
                    if (t != null && !t.trim().isEmpty()) {
                        if (text.length() > 0) text.append('\n');
                        text.append(t.trim());
                    }
                } else if (ct.startsWith("image/")) {
                    m.images.add(part);
                    m.imageTypes.add(ct);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        m.text = text.toString();
    }

    private static String readText(Context c, Uri part) {
        try {
            InputStream in = c.getContentResolver().openInputStream(part);
            if (in == null) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            in.close();
            return bo.toString("UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }

    /** Copies one picture into the phone's photos (Pictures/Paprastas). Background thread. */
    static boolean saveImage(Context c, Uri part, String mime, long date, int n) {
        Uri dst = null;
        try {
            String ext = mime.contains("png") ? ".png" : mime.contains("gif") ? ".gif" : ".jpg";
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, "MMS_" + date + "_" + n + ext);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put("relative_path", "Pictures/Paprastas");            // MediaColumns.RELATIVE_PATH (API 29)
            v.put("datetaken", date);                                 // ImageColumns.DATE_TAKEN
            dst = c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (dst == null) return false;
            InputStream in = c.getContentResolver().openInputStream(part);
            OutputStream out = c.getContentResolver().openOutputStream(dst);
            if (in == null || out == null) throw new java.io.IOException("no stream");
            byte[] b = new byte[16384];
            int k;
            while ((k = in.read(b)) > 0) out.write(b, 0, k);
            in.close();
            out.close();
            return true;
        } catch (Throwable t) {
            if (dst != null) {
                try {
                    c.getContentResolver().delete(dst, null, null);
                } catch (Throwable ignored) {
                }
            }
            return false;
        }
    }
}

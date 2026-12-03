package lt.justas.paprastas;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;

/** All launcher settings ↔ one JSON file, for moving to another phone or after a reinstall. */
final class Backup {
    private static final String APP = "Paprastas";

    private Backup() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    /** "seen" timestamps belong to this phone's call log / inbox, so they are never copied. */
    private static boolean deviceOnly(String key) {
        return key.startsWith("seen");
    }

    static String export(Context c) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", APP);
        root.put("format", 1);
        root.put("exported", System.currentTimeMillis());
        JSONArray entries = new JSONArray();
        for (Map.Entry<String, ?> e : sp(c).getAll().entrySet()) {
            if (deviceOnly(e.getKey())) continue;
            Object v = e.getValue();
            String t;
            if (v instanceof Boolean) t = "b";
            else if (v instanceof Integer) t = "i";
            else if (v instanceof Long) t = "l";
            else if (v instanceof Float) t = "f";
            else if (v instanceof String) t = "s";
            else continue;
            JSONObject o = new JSONObject();
            o.put("k", e.getKey());
            o.put("t", t);
            o.put("v", v instanceof Float ? ((Float) v).doubleValue() : v);
            entries.put(o);
        }
        root.put("settings", entries);
        return root.toString(2);
    }

    /** Replaces all settings with the file's. Returns how many were restored. */
    static int restore(Context c, String json) throws Exception {
        JSONObject root = new JSONObject(json);
        if (!APP.equals(root.optString("app"))) throw new Exception("This is not a Paprastas settings file.");
        JSONArray entries = root.getJSONArray("settings");

        SharedPreferences p = sp(c);
        SharedPreferences.Editor ed = p.edit();
        Map<String, ?> old = p.getAll();
        ed.clear();
        for (Map.Entry<String, ?> e : old.entrySet()) {
            if (deviceOnly(e.getKey()) && e.getValue() instanceof Long) ed.putLong(e.getKey(), (Long) e.getValue());
        }
        int n = 0;
        for (int i = 0; i < entries.length(); i++) {
            JSONObject o = entries.getJSONObject(i);
            String k = o.getString("k");
            if (deviceOnly(k)) continue;
            String t = o.getString("t");
            if ("b".equals(t)) ed.putBoolean(k, o.getBoolean("v"));
            else if ("i".equals(t)) ed.putInt(k, o.getInt("v"));
            else if ("l".equals(t)) ed.putLong(k, o.getLong("v"));
            else if ("f".equals(t)) ed.putFloat(k, (float) o.getDouble("v"));
            else if ("s".equals(t)) ed.putString(k, o.getString("v"));
            else continue;
            n++;
        }
        ed.commit();

        Prefs.load(c);
        relinkPhotos(c, Prefs.PEOPLE_HOME);
        relinkPhotos(c, Prefs.PEOPLE_QUICK);
        Ui.clearPhotoCache();
        Weather.clear(c);
        return n;
    }

    /** Contact photo links differ between phones: look each person up again by number. */
    private static void relinkPhotos(Context c, String key) {
        if (!Ui.has(c, Manifest.permission.READ_CONTACTS)) return;
        List<Prefs.Person> list = Prefs.people(c, key);
        for (Prefs.Person per : list) per.photo = photoFor(c, per.number);
        Prefs.savePeople(c, key, list);
    }

    private static String photoFor(Context c, String number) {
        if (number == null || number.isEmpty()) return "";
        Cursor cur = null;
        try {
            Uri u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
            cur = c.getContentResolver().query(u, new String[]{ContactsContract.PhoneLookup.PHOTO_URI},
                    null, null, null);
            if (cur != null && cur.moveToFirst() && cur.getString(0) != null) return cur.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return "";
    }
}

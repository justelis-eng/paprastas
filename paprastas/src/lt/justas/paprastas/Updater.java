package lt.justas.paprastas;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * Over-the-air updates from GitHub Releases (or any https folder).
 * The release must contain: paprastas.json, Paprastas.apk, Paprastas_be_SMS.apk.
 * On Android 12+ the app updates itself without anyone tapping anything.
 */
final class Updater {

    static final class Info {
        int versionCode;
        String versionName;
        String apk;
        String sha256;
    }

    private Updater() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("updater", Context.MODE_PRIVATE);
    }

    static boolean configured() {
        return Prefs.updateSource != null && !Prefs.updateSource.trim().isEmpty();
    }

    /** "user/repo" → GitHub latest-release asset; a full https URL to paprastas.json also works. */
    static String assetUrl(String name) {
        String src = Prefs.updateSource.trim();
        if (src.startsWith("https://")) {
            String base = src.endsWith(".json") ? src.substring(0, src.lastIndexOf('/') + 1)
                    : (src.endsWith("/") ? src : src + "/");
            return base + name;
        }
        if (src.startsWith("github.com/")) src = src.substring("github.com/".length());
        while (src.endsWith("/")) src = src.substring(0, src.length() - 1);
        return "https://github.com/" + src + "/releases/latest/download/" + name;
    }

    static int currentVersion(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static String currentVersionName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    static boolean isScreenOn(Context c) {
        try {
            return ((android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE)).isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean canInstall(Context c) {
        if (Build.VERSION.SDK_INT < 26) return true;
        try {
            return (Boolean) PackageManager.class.getMethod("canRequestPackageInstalls").invoke(c.getPackageManager());
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean dueForAutoCheck(Context c) {
        return configured() && Prefs.autoUpdate
                && System.currentTimeMillis() - sp(c).getLong("lastCheck", 0) > Math.max(15, Prefs.updateEveryMin) * 60_000L;
    }

    /** How the last install was started (for the alert), e.g. "started from the helper screen". */
    static String installHow(Context c) {
        return sp(c).getString("installHow", "");
    }

    static String lastStatus(Context c) {
        return sp(c).getString("status", "");
    }

    static void setStatus(Context c, String s) {
        sp(c).edit().putString("status", Ui.when(System.currentTimeMillis()) + ": " + s).apply();
    }

    static Info fetchInfo(Context c) throws Exception {
        JSONObject o = new JSONObject(new String(get(assetUrl("paprastas.json"), 1_000_000), "UTF-8"));
        boolean full = Ui.smsReaderAvailable(c);
        Info i = new Info();
        i.versionCode = o.getInt("versionCode");
        i.versionName = o.optString("versionName", String.valueOf(i.versionCode));
        i.apk = full ? o.optString("apkFull", "Paprastas.apk") : o.optString("apk", "Paprastas_be_SMS.apk");
        i.sha256 = full ? o.optString("sha256Full", "") : o.optString("sha256", "");
        return i;
    }

    /**
     * Checks for a newer version and installs it. Background thread only.
     * manual = started from the helper screen (may show Android's confirm screen if needed).
     * Returns a short status text.
     */
    static String checkAndInstall(Context c, boolean manual) {
        return checkAndInstall(c, manual, false);
    }

    /** force = asked for remotely (ntfy "update"): install now even if the screen is on. */
    static String checkAndInstall(Context c, boolean manual, boolean force) {
        sp(c).edit().putLong("lastCheck", System.currentTimeMillis()).apply();
        if (!configured()) return "No update source set.";
        try {
            Info info = fetchInfo(c);
            int cur = currentVersion(c);
            if (info.versionCode <= cur) {
                String s = "Up to date (" + currentVersionName(c) + ").";
                setStatus(c, s);
                return s;
            }
            if (!manual && !force && isScreenOn(c)) {
                // Never swap the app while she is using the phone: retry at the next check.
                sp(c).edit().putLong("lastCheck", 0).apply();
                String s = "Version " + info.versionName + " is ready; it will install when the screen is off.";
                setStatus(c, s);
                return s;
            }
            if (!canInstall(c)) {
                String s = "Version " + info.versionName + " is available, but 'Install unknown apps' is not allowed for Paprastas.";
                setStatus(c, s);
                return s;
            }
            byte[] apk = get(assetUrl(info.apk), 100_000_000);
            if (!info.sha256.isEmpty() && !info.sha256.equalsIgnoreCase(sha256(apk))) {
                String s = "Downloaded file is damaged (checksum mismatch). Not installed.";
                setStatus(c, s);
                return s;
            }
            File f = new File(c.getCacheDir(), "update.apk");
            FileOutputStream fo = new FileOutputStream(f);
            try {
                fo.write(apk);
            } finally {
                fo.close();
            }
            // remembered for the "updated" alert: how this install was started
            sp(c).edit().putString("installHow", manual ? "started from the helper screen"
                    : force ? "started by your \"update\" command" : "automatic (screen off)").commit();
            install(c, f, manual, info.versionName);
            String s = "Installing " + info.versionName + "…";
            setStatus(c, s);
            return s;
        } catch (Exception e) {
            String s = "Update check failed: " + e.getMessage();
            setStatus(c, s);
            return s;
        }
    }

    private static void install(Context c, File apk, boolean manual, String versionName) throws Exception {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                PackageInstaller.SessionParams.class.getMethod("setRequireUserAction", int.class)
                        .invoke(params, 2 /* USER_ACTION_NOT_REQUIRED */);
            } catch (Throwable ignored) {
            }
        }
        int id = pi.createSession(params);
        PackageInstaller.Session session = pi.openSession(id);
        try {
            OutputStream out = session.openWrite("base.apk", 0, apk.length());
            InputStream in = new FileInputStream(apk);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            session.fsync(out);
            out.close();
            Intent done = new Intent(c, UpdateReceiver.class);
            done.putExtra("manual", manual);
            done.putExtra("versionName", versionName);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 /* MUTABLE */ : 0);
            PendingIntent p = PendingIntent.getBroadcast(c, id, done, flags);
            session.commit(p.getIntentSender());
        } finally {
            session.close();
        }
    }

    private static byte[] get(String url, int max) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        con.setInstanceFollowRedirects(true);
        try {
            int code = con.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code + " for " + url);
            InputStream in = con.getInputStream();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) {
                buf.write(b, 0, n);
                if (buf.size() > max) throw new Exception("file too large");
            }
            in.close();
            return buf.toByteArray();
        } finally {
            con.disconnect();
        }
    }

    private static String sha256(byte[] data) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte x : d) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }
}

package lt.justas.paprastas;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.util.Base64;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.SecureRandom;

/**
 * Push alerts to the helper's phone through ntfy (https://ntfy.sh): low battery, phone not used,
 * phone silent (off / dead / no signal), updates. No SMS permission needed.
 */
final class Alerts {
    private static final String SILENT_SEQ = "paprastas-silent";

    private Alerts() {}

    /** Device-only state (never backed up). */
    private static SharedPreferences st(Context c) {
        return c.getSharedPreferences("state", Context.MODE_PRIVATE);
    }

    static boolean enabled() {
        return Prefs.alertsOn && Prefs.ntfyTopic != null && !Prefs.ntfyTopic.trim().isEmpty();
    }

    static String randomTopic() {
        String chars = "abcdefghijkmnpqrstuvwxyz23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder("paprastas-");
        for (int i = 0; i < 12; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }

    /** She used the phone (home screen shown). */
    static void markUsed(Context c) {
        st(c).edit().putLong("lastUsed", System.currentTimeMillis()).putBoolean("idleAlerted", false).apply();
    }

    static String lastStatus(Context c) {
        return st(c).getString("alertStatus", "");
    }

    private static void setStatus(Context c, String s) {
        st(c).edit().putString("alertStatus", Ui.when(System.currentTimeMillis()) + ": " + s).apply();
    }

    static String server() {
        String s = Prefs.ntfyServer == null || Prefs.ntfyServer.trim().isEmpty() ? "https://ntfy.sh" : Prefs.ntfyServer.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    /** Background thread only. seqId + delay = scheduled message that a later send can replace. */
    static boolean send(Context c, String title, String message, int priority, String tags, String seqId, String delay) {
        return send(c, title, message, priority, tags, seqId, delay, false);
    }

    /** force = only needs a topic (forwarded texts, command replies), not the alerts switch. */
    static boolean send(Context c, String title, String message, int priority, String tags, String seqId, String delay,
                        boolean force) {
        if (force ? Prefs.ntfyTopic == null || Prefs.ntfyTopic.trim().isEmpty() : !enabled()) return false;
        HttpURLConnection con = null;
        try {
            String url = server() + "/" + URLEncoder.encode(Prefs.ntfyTopic.trim(), "UTF-8")
                    + (seqId != null ? "/" + seqId : "");
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setRequestMethod("POST");
            con.setDoOutput(true);
            con.setConnectTimeout(15000);
            con.setReadTimeout(15000);
            con.setRequestProperty("Title", utf8Header(phoneName() + ": " + title));
            con.setRequestProperty("Priority", String.valueOf(priority));
            if (tags != null) con.setRequestProperty("Tags", tags);
            if (delay != null) con.setRequestProperty("X-Delay", delay);
            byte[] body = message.getBytes("UTF-8");
            con.setFixedLengthStreamingMode(body.length);
            OutputStream os = con.getOutputStream();
            os.write(body);
            os.close();
            int code = con.getResponseCode();
            boolean ok = code >= 200 && code < 300;
            if (seqId == null) setStatus(c, (ok ? "sent \"" : "failed (HTTP " + code + ") \"") + title + "\"");
            return ok;
        } catch (Exception e) {
            if (seqId == null) setStatus(c, "failed: " + e.getMessage());
            return false;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** Removes the scheduled "phone silent" alert (alerts turned off / topic changed). Background thread. */
    static void cancelSilent(String topic) {
        if (topic == null || topic.trim().isEmpty()) return;
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(server() + "/" + URLEncoder.encode(topic.trim(), "UTF-8")
                    + "/" + SILENT_SEQ).openConnection();
            con.setRequestMethod("DELETE");
            con.setConnectTimeout(15000);
            con.setReadTimeout(15000);
            con.getResponseCode();
        } catch (Exception ignored) {
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String phoneName() {
        return Prefs.phoneName == null || Prefs.phoneName.trim().isEmpty() ? "Paprastas" : Prefs.phoneName.trim();
    }

    private static String utf8Header(String s) throws Exception {
        return "=?UTF-8?B?" + Base64.encodeToString(s.getBytes("UTF-8"), Base64.NO_WRAP) + "?=";
    }

    /**
     * Backup for the "updated" alert: on the first start of a new version, send it if the
     * install-result path didn't already. Call from the main thread.
     */
    static void announceIfUpdated(final Context c) {
        final SharedPreferences s = st(c);
        final int cur = Updater.currentVersion(c);
        int last = s.getInt("lastRunVersion", 0);
        if (last == cur) return;
        s.edit().putInt("lastRunVersion", cur).commit();
        if (last == 0 || cur < last) return; // first run ever, or a downgrade
        if (!Prefs.alertUpdates || !enabled()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (claimUpdateAlert(c, cur)) {
                    Alerts.send(c, "updated to " + Updater.currentVersionName(c),
                            "Paprastas updated itself to version " + Updater.currentVersionName(c)
                                    + (Updater.installHow(c).isEmpty() ? "." : " — " + Updater.installHow(c) + "."),
                            3, "package", null, null);
                }
            }
        }).start();
    }

    /** True for the first caller per version, so the "updated" alert is sent once. */
    static synchronized boolean claimUpdateAlert(Context c, int version) {
        SharedPreferences s = st(c);
        if (s.getInt("alertedVersion", 0) >= version) return false;
        s.edit().putInt("alertedVersion", version).commit();
        return true;
    }

    /** Runs about hourly from AlertJob (background thread). */
    static void runChecks(Context c) {
        Prefs.load(c);
        long now = System.currentTimeMillis();
        SharedPreferences s = st(c);
        if (enabled()) {
            // 1. Heartbeat: re-schedule the "phone silent" alert; if it already fired, say we're back.
            if (Prefs.alertSilentHours > 0) {
                long lastBeat = s.getLong("lastHeartbeat", 0);
                long silentMs = Prefs.alertSilentHours * 3600_000L;
                if (lastBeat > 0 && now - lastBeat > silentMs) {
                    long h = (now - lastBeat) / 3600_000L;
                    send(c, "back online", "The phone is working again (no sign for about " + h + " h).",
                            3, "white_check_mark", null, null);
                }
                boolean ok = send(c, "phone silent", "No sign from the phone for " + Prefs.alertSilentHours
                                + " hours: switched off, battery dead, or no mobile signal.",
                        4, "warning", SILENT_SEQ, Prefs.alertSilentHours + "h");
                if (ok) s.edit().putLong("lastHeartbeat", now).apply();
            }

            // 2. Battery
            Intent b = c.getApplicationContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null && Prefs.alertBatteryPct > 0) {
                int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL;
                if (level >= 0 && scale > 0) {
                    int pct = level * 100 / scale;
                    boolean alerted = s.getBoolean("batteryAlerted", false);
                    if (!charging && pct <= Prefs.alertBatteryPct && !alerted) {
                        if (send(c, "battery " + pct + "%", "Battery " + pct + " % and not charging.", 4, "battery", null, null)) {
                            s.edit().putBoolean("batteryAlerted", true).apply();
                        }
                    } else if (alerted && (charging || pct > Prefs.alertBatteryPct + 5)) {
                        s.edit().putBoolean("batteryAlerted", false).apply();
                    }
                }
            }

            // 3. Not used
            if (Prefs.alertIdleHours > 0) {
                if (!s.contains("lastUsed")) s.edit().putLong("lastUsed", now).apply();
                long lastUsed = s.getLong("lastUsed", now);
                if (now - lastUsed > Prefs.alertIdleHours * 3600_000L && !s.getBoolean("idleAlerted", false)) {
                    if (send(c, "not used", "The phone hasn't been used for " + Prefs.alertIdleHours
                            + " hours (last use: " + Ui.when(lastUsed) + ").", 3, "hourglass", null, null)) {
                        s.edit().putBoolean("idleAlerted", true).apply();
                    }
                }
            }
        }

        // 4. Updates (also when the phone sits unused)
        if (Updater.dueForAutoCheck(c)) Updater.checkAndInstall(c, false);
    }
}

package lt.justas.paprastas;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.SystemClock;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Commands from the helper's phone through ntfy: publish to the topic "<alert topic>-cmd".
 *   update  — check GitHub now and install a newer version right away (even if the screen is on)
 *   status  — reply with version, battery, permissions and update state
 * Replies arrive on the normal alert topic. Checked when Home opens and every 15 minutes.
 */
final class Remote {
    private static long lastPoll;

    private Remote() {}

    static String topic() {
        String t = Prefs.ntfyTopic == null ? "" : Prefs.ntfyTopic.trim();
        return t.isEmpty() ? "" : t + "-cmd";
    }

    /** From the UI thread; at most every 30 s. */
    static void pollSoon(Context ctx) {
        long now = SystemClock.elapsedRealtime();
        if (now - lastPoll < 30000) return;
        lastPoll = now;
        final Context c = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                poll(c);
            }
        }).start();
    }

    /** Background thread only. */
    static synchronized void poll(Context c) {
        Prefs.load(c);
        String topic = topic();
        if (topic.isEmpty()) return;
        SharedPreferences sp = c.getSharedPreferences("remote", Context.MODE_PRIVATE);
        String since = sp.getString("since2", null);
        if (since == null) {
            // First time: commands sent since this version was installed (and 10 min before),
            // so a command sent right after updating is not skipped.
            long from = System.currentTimeMillis();
            try {
                from = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
            } catch (Throwable ignored) {
            }
            since = String.valueOf(from / 1000L - 600);
            sp.edit().putString("since2", since).apply();
        }
        HttpURLConnection con = null;
        try {
            URL u = new URL(Alerts.server() + "/" + URLEncoder.encode(topic, "UTF-8")
                    + "/json?poll=1&since=" + URLEncoder.encode(since, "UTF-8"));
            con = (HttpURLConnection) u.openConnection();
            con.setConnectTimeout(15000);
            con.setReadTimeout(15000);
            BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                JSONObject o = new JSONObject(line);
                if (!"message".equals(o.optString("event"))) continue;
                // remember first: an update restarts the app and must not run twice
                String cmd = o.optString("message", "").trim().toLowerCase(java.util.Locale.ROOT);
                sp.edit().putString("since2", o.optString("id", since))
                        .putString("lastCmd", Ui.when(System.currentTimeMillis()) + " \"" + cmd + "\"").commit();
                handle(c, cmd);
            }
            r.close();
            sp.edit().putString("lastPoll", Ui.when(System.currentTimeMillis()) + " OK").apply();
        } catch (Throwable t) {
            sp.edit().putString("lastPoll", Ui.when(System.currentTimeMillis()) + " failed: " + t).apply();
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static void handle(Context c, String cmd) {
        if (cmd.startsWith("update") || cmd.startsWith("atnaujin")) {
            Alerts.send(c, "command: update", "Checking for a new version (now " + Updater.currentVersionName(c) + ")…",
                    3, "arrows_counterclockwise", null, null);
            String r = Updater.checkAndInstall(c, false, true);
            Alerts.send(c, "command: update", r, 3, "arrows_counterclockwise", null, null);
        } else if (cmd.startsWith("status") || cmd.startsWith("ping") || cmd.startsWith("busena")) {
            Alerts.send(c, "status", status(c), 3, "information_source", null, null);
        } else {
            Alerts.send(c, "unknown command", "\"" + cmd + "\" — commands: update, status", 2, "question", null, null);
        }
    }

    /** For the helper screen: when commands were last checked, and the last command. */
    static String info(Context c) {
        SharedPreferences sp = c.getSharedPreferences("remote", Context.MODE_PRIVATE);
        return "Commands last checked: " + sp.getString("lastPoll", "not yet")
                + "\nLast command: " + sp.getString("lastCmd", "none");
    }

    private static String status(Context c) {
        StringBuilder s = new StringBuilder();
        s.append("Paprastas ").append(Updater.currentVersionName(c));
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int st = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
            if (level >= 0) s.append("\nBattery ").append(level * 100 / Math.max(1, scale)).append(" %")
                    .append(charging ? " (charging)" : "");
        }
        s.append("\nScreen ").append(Updater.isScreenOn(c) ? "on" : "off");
        s.append("\nCall buttons ").append(CallOverlay.permitted(c) ? "OK" : "missing permission");
        s.append("\nUpdates: ").append(Updater.lastStatus(c));
        return s.toString();
    }
}

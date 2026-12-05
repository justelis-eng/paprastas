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
        String since = sp.getString("since", null);
        if (since == null) {
            // first time: only commands sent from now on
            since = String.valueOf(System.currentTimeMillis() / 1000L);
            sp.edit().putString("since", since).apply();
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
                sp.edit().putString("since", o.optString("id", since)).commit();
                handle(c, o.optString("message", "").trim().toLowerCase(java.util.Locale.ROOT));
            }
            r.close();
        } catch (Throwable ignored) {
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

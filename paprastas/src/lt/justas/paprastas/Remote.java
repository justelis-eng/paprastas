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
 * Commands from the helper's phone through ntfy: just type them in the alert topic (or "<alert topic>-cmd").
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

    /**
     * Background thread only. Reads commands from the alert topic itself (only messages without a
     * title: everything the phone posts there, forwarded texts included, has a title) and from
     * the separate "<topic>-cmd" topic (any message).
     */
    static synchronized void poll(Context c) {
        Prefs.load(c);
        String alert = Prefs.ntfyTopic == null ? "" : Prefs.ntfyTopic.trim();
        if (alert.isEmpty()) return;
        SharedPreferences sp = c.getSharedPreferences("remote", Context.MODE_PRIVATE);
        String a = pollTopic(c, sp, alert, "sinceAlert", true);
        String b = pollTopic(c, sp, topic(), "since2", false);
        sp.edit().putString("lastPoll", Ui.when(System.currentTimeMillis()) + " — alert topic " + a
                + ", -cmd topic " + b).apply();
    }

    private static String pollTopic(Context c, SharedPreferences sp, String topic, String key, boolean untitledOnly) {
        String since = sp.getString(key, null);
        if (since == null) {
            // First time: commands sent since this version was installed (and 10 min before),
            // so a command sent right after updating is not skipped, but old ones are not replayed.
            long from = System.currentTimeMillis();
            try {
                from = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
            } catch (Throwable ignored) {
            }
            since = String.valueOf(from / 1000L - 600);
            sp.edit().putString(key, since).apply();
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
            int cmds = 0;
            while ((line = r.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                JSONObject o = new JSONObject(line);
                if (!"message".equals(o.optString("event"))) continue;
                String id = o.optString("id", since);
                // remember first: an update restarts the app and must not run twice
                sp.edit().putString(key, id).commit();
                if (process(c, o, untitledOnly)) cmds++;
            }
            r.close();
            return "OK (" + cmds + " command" + (cmds == 1 ? "" : "s") + ")";
        } catch (Throwable t) {
            return "failed: " + t;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** Runs one ntfy message as a command if it is one and was not run before. */
    private static boolean process(Context c, JSONObject o, boolean untitledOnly) {
        if (!"message".equals(o.optString("event"))) return false;
        if (untitledOnly && !o.optString("title", "").isEmpty()) return false; // the phone's own posts
        String raw = o.optString("message", "").trim();
        if (raw.isEmpty() || !firstTime(c, o.optString("id", ""))) return false;
        c.getSharedPreferences("remote", Context.MODE_PRIVATE).edit()
                .putString("lastCmd", Ui.when(System.currentTimeMillis()) + " \"" + raw + "\"").commit();
        handle(c, raw);
        return true;
    }

    /** Remembers the last 50 message ids, so the live stream and the polling never run one twice. */
    private static synchronized boolean firstTime(Context c, String id) {
        if (id.isEmpty()) return true;
        SharedPreferences sp = c.getSharedPreferences("remote", Context.MODE_PRIVATE);
        String ids = sp.getString("handled", "");
        if (("," + ids + ",").contains("," + id + ",")) return false;
        java.util.List<String> list = new java.util.ArrayList<String>();
        for (String x : ids.split(",")) if (!x.isEmpty()) list.add(x);
        list.add(id);
        while (list.size() > 50) list.remove(0);
        sp.edit().putString("handled", android.text.TextUtils.join(",", list)).commit();
        return true;
    }

    private static boolean streaming;

    /**
     * Keeps a live connection to ntfy while the app runs, so commands are answered within seconds.
     * Reconnects with a growing pause when there is no internet; polling (Home, every 15 min) stays as backup.
     */
    static void ensureStream(Context ctx) {
        synchronized (Remote.class) {
            if (streaming) return;
            streaming = true;
        }
        final Context c = ctx.getApplicationContext();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                long pause = 5000;
                while (true) {
                    HttpURLConnection con = null;
                    try {
                        Prefs.load(c);
                        String alert = Prefs.ntfyTopic == null ? "" : Prefs.ntfyTopic.trim();
                        if (alert.isEmpty()) {
                            Thread.sleep(60000);
                            continue;
                        }
                        poll(c); // catch up on anything sent while not connected
                        URL u = new URL(Alerts.server() + "/" + URLEncoder.encode(alert, "UTF-8") + ","
                                + URLEncoder.encode(alert + "-cmd", "UTF-8") + "/json");
                        con = (HttpURLConnection) u.openConnection();
                        con.setConnectTimeout(15000);
                        con.setReadTimeout(120000); // ntfy sends a keepalive about every 45 s
                        BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
                        c.getSharedPreferences("remote", Context.MODE_PRIVATE).edit()
                                .putString("live", Ui.when(System.currentTimeMillis()) + " connected").apply();
                        pause = 5000;
                        String line;
                        while ((line = r.readLine()) != null) {
                            if (line.trim().isEmpty()) continue;
                            JSONObject o = new JSONObject(line);
                            process(c, o, alert.equals(o.optString("topic")));
                        }
                    } catch (Throwable e) {
                        c.getSharedPreferences("remote", Context.MODE_PRIVATE).edit()
                                .putString("live", Ui.when(System.currentTimeMillis()) + " disconnected: " + e).apply();
                    } finally {
                        if (con != null) con.disconnect();
                    }
                    try {
                        Thread.sleep(pause);
                    } catch (InterruptedException ignored) {
                    }
                    pause = Math.min(pause * 2, 5 * 60000);
                }
            }
        }, "ntfy-commands");
        t.setDaemon(true);
        t.start();
    }

    private static void handle(Context c, String raw) {
        String cmd = raw.toLowerCase(java.util.Locale.ROOT);
        if (cmd.startsWith("update") || cmd.startsWith("atnaujin")) {
            Alerts.send(c, "command: update", "Checking for a new version (now " + Updater.currentVersionName(c) + ")…",
                    3, "arrows_counterclockwise", null, null, true);
            String r = Updater.checkAndInstall(c, false, true);
            Alerts.send(c, "command: update", r, 3, "arrows_counterclockwise", null, null, true);
        } else if (cmd.startsWith("status") || cmd.startsWith("ping") || cmd.startsWith("busena")) {
            Alerts.send(c, "status", status(c), 3, "information_source", null, null, true);
        } else if (cmd.startsWith("sms ") || cmd.startsWith("zinute ") || cmd.startsWith("žinutė ")) {
            sendSms(c, raw.substring(raw.indexOf(' ') + 1).trim());
        } else {
            Alerts.send(c, "unknown command",
                    "\"" + raw + "\" — commands: update, status, sms <number> <text>", 2, "question", null, null, true);
        }
    }

    /** "sms <number> <text>" (or "<number> | <text>"): send a text from her phone. */
    private static void sendSms(Context c, String rest) {
        int cut = rest.indexOf('|');
        if (cut < 0) cut = rest.indexOf(' ');
        if (cut <= 0) {
            Alerts.send(c, "sms", "Usage: sms <number> <text>", 2, "question", null, null, true);
            return;
        }
        String number = rest.substring(0, cut).trim();
        String text = rest.substring(cut + 1).trim();
        if (number.isEmpty() || text.isEmpty()) {
            Alerts.send(c, "sms", "Usage: sms <number> <text>", 2, "question", null, null, true);
            return;
        }
        if (!Ui.has(c, "android.permission.SEND_SMS")) {
            Alerts.send(c, "sms", "Not allowed to send texts (SMS permission off, or the no-SMS build).",
                    3, "warning", null, null, true);
            return;
        }
        try {
            android.telephony.SmsManager sm = android.telephony.SmsManager.getDefault();
            java.util.ArrayList<String> partsList = sm.divideMessage(text);
            if (partsList.size() > 1) sm.sendMultipartTextMessage(number, null, partsList, null, null);
            else sm.sendTextMessage(number, null, text, null, null);
            String[] lk = Ui.isPhoneNumber(number) ? Ui.lookup(c, number) : new String[]{null, null};
            String who = lk[0] != null ? lk[0] : number;
            Alerts.send(c, "sms sent", "To " + who + ":\n" + text, 3, "email", null, null, true);
        } catch (Throwable t) {
            Alerts.send(c, "sms failed", String.valueOf(t), 4, "warning", null, null, true);
        }
    }

    /** For the helper screen: when commands were last checked, and the last command. */
    static String info(Context c) {
        SharedPreferences sp = c.getSharedPreferences("remote", Context.MODE_PRIVATE);
        return "Live connection: " + sp.getString("live", "not started")
                + "\nCommands last checked: " + sp.getString("lastPoll", "not yet")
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
        s.append("\nSMS read ").append(Ui.has(c, "android.permission.READ_SMS") ? "OK" : "no")
                .append(", send ").append(Ui.has(c, "android.permission.SEND_SMS") ? "OK" : "no")
                .append(", forward ").append(Ui.has(c, "android.permission.RECEIVE_SMS") && Prefs.forwardSms ? "on" : "off");
        s.append("\nUpdates: ").append(Updater.lastStatus(c));
        return s.toString();
    }
}

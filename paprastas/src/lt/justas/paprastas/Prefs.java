package lt.justas.paprastas;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** All launcher settings, stored on the phone. Changed from the helper screen. */
final class Prefs {
    static final int MAX_PEOPLE = 6;
    static final int MAX_QUICK = 10;
    static final String PEOPLE_HOME = "people";
    static final String PEOPLE_QUICK = "quickPeople";

    static int maxTapMs;      // touches held longer than this are ignored (resting grip)
    static int debounceMs;    // after a tap, ignore further taps for this long
    static int edgeDp;        // dead zone at the sides and bottom of the screen
    static int torchMinutes;  // flashlight turns itself off after this (0 = never)
    static int textScale;     // tile text size, percent
    static int lowBatteryPct; // show "Įkraukite telefoną" at or below this (0 = off)
    static boolean confirmCalls;
    static boolean callButtons;   // big answer / end buttons over the call screen
    static boolean callMaxVolume; // call volume to maximum when a call starts
    static boolean maxVolume;     // every sound always at maximum (Volumes)
    static boolean forwardSms;    // send each text she receives to the helper's ntfy topic
    static int endBarPct;         // height of the Baigti panel during a call, % of the screen
    static boolean showWeather;
    static String wxPlace;    // "" = weather not set up
    static double wxLat, wxLon;
    static boolean showCall, showSms, showCamera, showPhotos, showTorch, showPeople, showDate, showBattery;
    static final String[] TILE_KEYS = {"call", "sms", "camera", "photos", "torch", "people"};
    static String tileOrder;  // comma-separated TILE_KEYS and "app:<package>/<activity>"
    static String homeApps;   // comma-separated "<package>/<activity>" of app tiles on Home
    static final int MAX_APPS = 8;
    static final String BUILTIN = "builtin";
    static String callApp;    // BUILTIN, "package/class", or "" = auto (True Phone, else dialer)
    static String smsApp;     // BUILTIN, "package/class", or "" = auto (default SMS app)
    static String theme;         // "dark" or "light"
    static boolean wallpaper;    // home screen photo (files/wallpaper.jpg)
    static String updateSource; // GitHub "user/repo" (or https URL to paprastas.json); "" = no updates
    static boolean autoUpdate;
    static int updateEveryMin;  // auto update check interval
    // alerts (ntfy)
    static boolean alertsOn, alertUpdates;
    static String ntfyTopic, ntfyServer, phoneName;
    static int alertBatteryPct, alertIdleHours, alertSilentHours;

    static final class Person {
        String name = "";
        String number = "";
        String photo = "";
    }

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static void load(Context c) {
        SharedPreferences p = sp(c);
        maxTapMs = p.getInt("maxTapMs", 3000);
        debounceMs = p.getInt("debounceMs", 700);
        edgeDp = p.getInt("edgeDp", 48);
        torchMinutes = p.getInt("torchMinutes", 10);
        textScale = p.getInt("textScale", 100);
        lowBatteryPct = p.getInt("lowBatteryPct", 15);
        confirmCalls = p.getBoolean("confirmCalls", true);
        callButtons = p.getBoolean("callButtons", true);
        callMaxVolume = p.getBoolean("callMaxVolume", true);
        maxVolume = p.getBoolean("maxVolume", true);
        forwardSms = p.getBoolean("forwardSms", true);
        endBarPct = p.getInt("endBarPct", 46);
        showWeather = p.getBoolean("showWeather", true);
        wxPlace = p.getString("wxPlace", "");
        wxLat = p.getFloat("wxLat", 0f);
        wxLon = p.getFloat("wxLon", 0f);
        showCall = p.getBoolean("showCall", true);
        showSms = p.getBoolean("showSms", true);
        showCamera = p.getBoolean("showCamera", true);
        showPhotos = p.getBoolean("showPhotos", true);
        showTorch = p.getBoolean("showTorch", true);
        showPeople = p.getBoolean("showPeople", true);
        tileOrder = p.getString("tileOrder", "call,sms,camera,photos,torch,people");
        homeApps = p.getString("homeApps", "");
        showDate = p.getBoolean("showDate", true);
        showBattery = p.getBoolean("showBattery", true);
        callApp = p.getString("callTarget", BUILTIN);
        smsApp = p.getString("smsTarget", BUILTIN);
        theme = p.getString("theme", "dark");
        wallpaper = p.getBoolean("wallpaper", false);
        Theme.apply(theme);
        updateSource = p.getString("updateSource", "");
        autoUpdate = p.getBoolean("autoUpdate", true);
        updateEveryMin = p.getInt("updateEveryMin", 180);
        alertsOn = p.getBoolean("alertsOn", false);
        alertUpdates = p.getBoolean("alertUpdates", true);
        ntfyTopic = p.getString("ntfyTopic", "");
        ntfyServer = p.getString("ntfyServer", "https://ntfy.sh");
        phoneName = p.getString("phoneName", "Paprastas");
        alertBatteryPct = p.getInt("alertBatteryPct", 15);
        alertIdleHours = p.getInt("alertIdleHours", 24);
        alertSilentHours = p.getInt("alertSilentHours", 24);
    }

    static void save(Context c) {
        sp(c).edit()
                .putInt("maxTapMs", maxTapMs)
                .putInt("debounceMs", debounceMs)
                .putInt("edgeDp", edgeDp)
                .putInt("torchMinutes", torchMinutes)
                .putInt("textScale", textScale)
                .putInt("lowBatteryPct", lowBatteryPct)
                .putBoolean("confirmCalls", confirmCalls)
                .putBoolean("callButtons", callButtons)
                .putBoolean("callMaxVolume", callMaxVolume)
                .putBoolean("maxVolume", maxVolume)
                .putBoolean("forwardSms", forwardSms)
                .putInt("endBarPct", endBarPct)
                .putBoolean("showWeather", showWeather)
                .putString("wxPlace", wxPlace == null ? "" : wxPlace)
                .putFloat("wxLat", (float) wxLat)
                .putFloat("wxLon", (float) wxLon)
                .putBoolean("showCall", showCall)
                .putBoolean("showSms", showSms)
                .putBoolean("showCamera", showCamera)
                .putBoolean("showPhotos", showPhotos)
                .putBoolean("showTorch", showTorch)
                .putBoolean("showPeople", showPeople)
                .putString("tileOrder", tileOrder == null ? "" : tileOrder)
                .putString("homeApps", homeApps == null ? "" : homeApps)
                .putBoolean("showDate", showDate)
                .putBoolean("showBattery", showBattery)
                .putString("callTarget", callApp == null ? "" : callApp)
                .putString("smsTarget", smsApp == null ? "" : smsApp)
                .putString("theme", theme == null ? "dark" : theme)
                .putBoolean("wallpaper", wallpaper)
                .putString("updateSource", updateSource == null ? "" : updateSource)
                .putBoolean("autoUpdate", autoUpdate)
                .putInt("updateEveryMin", updateEveryMin)
                .putBoolean("alertsOn", alertsOn)
                .putBoolean("alertUpdates", alertUpdates)
                .putString("ntfyTopic", ntfyTopic == null ? "" : ntfyTopic)
                .putString("ntfyServer", ntfyServer == null ? "" : ntfyServer)
                .putString("phoneName", phoneName == null ? "" : phoneName)
                .putInt("alertBatteryPct", alertBatteryPct)
                .putInt("alertIdleHours", alertIdleHours)
                .putInt("alertSilentHours", alertSilentHours)
                .apply();
    }

    /** Home tile order; unknown keys dropped, missing ones appended (so new tiles appear). */
    static List<String> tileOrderList() {
        List<String> out = new ArrayList<String>();
        List<String> apps = homeAppList();
        if (tileOrder != null) {
            for (String k : tileOrder.split(",")) {
                k = k.trim();
                boolean known = java.util.Arrays.asList(TILE_KEYS).contains(k)
                        || (k.startsWith("app:") && apps.contains(k.substring(4)));
                if (known && !out.contains(k)) out.add(k);
            }
        }
        for (String k : TILE_KEYS) if (!out.contains(k)) out.add(k);
        for (String a : apps) if (!out.contains("app:" + a)) out.add("app:" + a);
        return out;
    }

    static List<String> homeAppList() {
        List<String> out = new ArrayList<String>();
        if (homeApps == null) return out;
        for (String a : homeApps.split(",")) {
            a = a.trim();
            if (a.indexOf('/') > 0 && !out.contains(a)) out.add(a);
        }
        return out;
    }

    /** "package/activity" of an app tile; added at the end of the tile order. */
    static void addHomeApp(String comp) {
        List<String> apps = homeAppList();
        if (apps.contains(comp)) return;
        apps.add(comp);
        homeApps = android.text.TextUtils.join(",", apps);
    }

    static void removeHomeApp(String comp) {
        List<String> apps = homeAppList();
        apps.remove(comp);
        homeApps = android.text.TextUtils.join(",", apps);
        List<String> order = tileOrderList();
        order.remove("app:" + comp);
        setTileOrder(order);
    }

    static void setTileOrder(List<String> order) {
        StringBuilder sb = new StringBuilder();
        for (String k : order) {
            if (sb.length() > 0) sb.append(',');
            sb.append(k);
        }
        tileOrder = sb.toString();
    }

    static boolean isShown(String key) {
        if ("call".equals(key)) return showCall;
        if ("sms".equals(key)) return showSms;
        if ("camera".equals(key)) return showCamera;
        if ("photos".equals(key)) return showPhotos;
        if ("torch".equals(key)) return showTorch;
        if ("people".equals(key)) return showPeople;
        return key != null && key.startsWith("app:");
    }

    static void setShown(String key, boolean v) {
        if ("call".equals(key)) showCall = v;
        else if ("sms".equals(key)) showSms = v;
        else if ("camera".equals(key)) showCamera = v;
        else if ("photos".equals(key)) showPhotos = v;
        else if ("torch".equals(key)) showTorch = v;
        else if ("people".equals(key)) showPeople = v;
    }

    /** Clears every setting except the people list. */
    static void resetSettings(Context c) {
        String people = sp(c).getString(PEOPLE_HOME, "[]");
        String quick = sp(c).getString(PEOPLE_QUICK, "[]");
        sp(c).edit().clear().putString(PEOPLE_HOME, people).putString(PEOPLE_QUICK, quick).apply();
        load(c);
    }

    /** Time the missed calls / messages were last looked at. First use: now (no old badges). */
    static long seen(Context c, String key) {
        SharedPreferences p = sp(c);
        if (!p.contains(key)) {
            long now = System.currentTimeMillis();
            p.edit().putLong(key, now).apply();
            return now;
        }
        return p.getLong(key, 0);
    }

    static void markSeen(Context c, String key) {
        sp(c).edit().putLong(key, System.currentTimeMillis()).apply();
    }

    static final String SEEN_CALLS = "seenCallsAt";
    static final String SEEN_SMS = "seenSmsAt";

    static List<Person> people(Context c) {
        return people(c, PEOPLE_HOME);
    }

    static List<Person> people(Context c, String key) {
        List<Person> out = new ArrayList<Person>();
        try {
            JSONArray a = new JSONArray(sp(c).getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Person p = new Person();
                p.name = o.optString("name", "");
                p.number = o.optString("number", "");
                p.photo = o.optString("photo", "");
                out.add(p);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static void savePeople(Context c, List<Person> list) {
        savePeople(c, PEOPLE_HOME, list);
    }

    static void savePeople(Context c, String key, List<Person> list) {
        JSONArray a = new JSONArray();
        try {
            for (Person p : list) {
                JSONObject o = new JSONObject();
                o.put("name", p.name);
                o.put("number", p.number);
                o.put("photo", p.photo);
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        sp(c).edit().putString(key, a.toString()).apply();
    }
}

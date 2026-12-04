package lt.justas.paprastas;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Weather from Open-Meteo (free, no key) for a fixed place chosen in the helper screen. */
final class Weather {
    private static final long MAX_AGE_MS = 6 * 3600_000L;   // older than this: don't show

    static final class Place {
        String label;
        double lat, lon;
    }

    static final class Report {
        String now;    // "<rain icon> 3 °C · Lietus"
        String days;   // "Šiandien −1…5°   Rytoj <snow icon> 0…4°"
    }

    private Weather() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("weather", Context.MODE_PRIVATE);
    }

    private static String placeKey() {
        return String.format(Locale.US, "%.4f,%.4f", Prefs.wxLat, Prefs.wxLon);
    }

    static boolean needsFetch(Context c, long maxAgeMs) {
        SharedPreferences p = sp(c);
        if (!placeKey().equals(p.getString("for", ""))) return true;
        return System.currentTimeMillis() - p.getLong("time", 0) > maxAgeMs;
    }

    static void clear(Context c) {
        sp(c).edit().clear().apply();
    }

    /** Downloads and caches the forecast. Background thread only. Returns true on success. */
    static boolean fetch(Context c) {
        if (Prefs.wxPlace == null || Prefs.wxPlace.isEmpty()) return false;
        String url = String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                + "&current=temperature_2m,weather_code,is_day"
                + "&daily=temperature_2m_max,temperature_2m_min,weather_code"
                + "&timezone=auto&forecast_days=3", Prefs.wxLat, Prefs.wxLon);
        try {
            String json = get(url);
            new JSONObject(json).getJSONObject("current"); // validate
            sp(c).edit().putString("json", json).putString("for", placeKey())
                    .putLong("time", System.currentTimeMillis()).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Cached report for the current place, or null if none / too old. */
    static Report cached(Context c) {
        SharedPreferences p = sp(c);
        if (!placeKey().equals(p.getString("for", ""))) return null;
        if (System.currentTimeMillis() - p.getLong("time", 0) > MAX_AGE_MS) return null;
        try {
            JSONObject o = new JSONObject(p.getString("json", ""));
            JSONObject cur = o.getJSONObject("current");
            int code = cur.getInt("weather_code");
            boolean day = cur.optInt("is_day", 1) == 1;
            Report r = new Report();
            r.now = icon(code, day) + " " + deg(cur.getDouble("temperature_2m")) + " °C · " + desc(code);

            JSONObject d = o.getJSONObject("daily");
            JSONArray time = d.getJSONArray("time");
            JSONArray max = d.getJSONArray("temperature_2m_max");
            JSONArray min = d.getJSONArray("temperature_2m_min");
            JSONArray codes = d.getJSONArray("weather_code");
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            int i = 0;
            for (int k = 0; k < time.length(); k++) {
                if (today.equals(time.getString(k))) {
                    i = k;
                    break;
                }
            }
            StringBuilder sb = new StringBuilder();
            sb.append("Šiandien ").append(deg(min.getDouble(i))).append("…").append(deg(max.getDouble(i))).append("°");
            if (i + 1 < time.length()) {
                sb.append("     Rytoj ").append(icon(codes.getInt(i + 1), true)).append(' ')
                        .append(deg(min.getDouble(i + 1))).append("…").append(deg(max.getDouble(i + 1))).append("°");
            }
            r.days = sb.toString();
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    /** City search for the helper screen. Background thread only. */
    static List<Place> geocode(String name) {
        List<Place> out = new ArrayList<Place>();
        try {
            String url = "https://geocoding-api.open-meteo.com/v1/search?count=8&language=lt&format=json&name="
                    + URLEncoder.encode(name.trim(), "UTF-8");
            JSONObject o = new JSONObject(get(url));
            JSONArray res = o.optJSONArray("results");
            if (res == null) return out;
            for (int i = 0; i < res.length(); i++) {
                JSONObject r = res.getJSONObject(i);
                Place p = new Place();
                StringBuilder label = new StringBuilder(r.optString("name", "?"));
                String admin = r.optString("admin1", "");
                String country = r.optString("country", "");
                if (!admin.isEmpty() && !admin.equals(r.optString("name"))) label.append(", ").append(admin);
                if (!country.isEmpty()) label.append(", ").append(country);
                p.label = label.toString();
                p.lat = r.getDouble("latitude");
                p.lon = r.getDouble("longitude");
                out.add(p);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static String get(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(10000);
        con.setReadTimeout(10000);
        try {
            if (con.getResponseCode() != 200) throw new Exception("HTTP " + con.getResponseCode());
            InputStream in = con.getInputStream();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            in.close();
            return buf.toString("UTF-8");
        } finally {
            con.disconnect();
        }
    }

    private static String deg(double t) {
        long v = Math.round(t);
        return v < 0 ? "−" + (-v) : String.valueOf(v);
    }

    /** WMO weather code → Material Symbols icon (see Icons). */
    static String icon(int code, boolean day) {
        if (code == 0) return day ? Icons.SUNNY : Icons.CLEAR_NIGHT;
        if (code == 1 || code == 2) return day ? Icons.PARTLY_CLOUDY_DAY : Icons.PARTLY_CLOUDY_NIGHT;
        if (code == 3) return Icons.CLOUD;
        if (code == 45 || code == 48) return Icons.FOGGY;
        if (code >= 51 && code <= 57) return Icons.RAINY_LIGHT;
        if (code == 65 || code == 82) return Icons.RAINY_HEAVY;
        if (code >= 61 && code <= 67) return Icons.RAINY;
        if (code >= 71 && code <= 77) return Icons.WEATHER_SNOWY;
        if (code >= 80 && code <= 82) return Icons.RAINY;
        if (code == 85 || code == 86) return Icons.WEATHER_SNOWY;
        if (code >= 95) return Icons.THUNDERSTORM;
        return Icons.CLOUD;
    }

    /** WMO weather code → Lithuanian. */
    static String desc(int code) {
        switch (code) {
            case 0: return "Giedra";
            case 1: return "Daugiausia giedra";
            case 2: return "Debesuota su pragiedruliais";
            case 3: return "Debesuota";
            case 45: case 48: return "Rūkas";
            case 51: case 53: case 55: return "Dulksna";
            case 56: case 57: case 66: case 67: return "Lijundra";
            case 61: return "Silpnas lietus";
            case 63: return "Lietus";
            case 65: return "Smarkus lietus";
            case 71: return "Silpnas sniegas";
            case 73: return "Sniegas";
            case 75: return "Smarkus sniegas";
            case 77: return "Sniego kruopos";
            case 80: case 81: return "Trumpas lietus";
            case 82: return "Liūtis";
            case 85: case 86: return "Trumpas snygis";
            case 95: return "Perkūnija";
            case 96: case 99: return "Perkūnija su kruša";
            default: return "";
        }
    }
}

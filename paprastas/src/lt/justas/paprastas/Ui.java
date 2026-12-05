package lt.justas.paprastas;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.Build;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

final class Ui {
    static final String[] TRUE_PHONE = {"com.hb.dialer.free", "com.hb.dialer.pro"};

    // Tile colours (vivid, white text on all of them except YELLOW)
    static final int GREEN = 0xFF1FA855;
    static final int BLUE = 0xFF2F6FED;
    static final int INDIGO = 0xFF5B5BD6;
    static final int PINK = 0xFFDB4C7E;
    static final int PURPLE = 0xFF8E4EC6;
    static final int TEAL = 0xFF12998C;
    static final int RED = 0xFFE5484D;
    static final int ORANGE = 0xFFEC7A1C;
    static final int YELLOW = 0xFFFFC53D;
    /** Neutral tile / secondary button colour; follows the theme (set by Theme.apply). */
    static int GREY = 0xFF2E3647;

    private static final int[] AVATAR = {0xFF2F6FED, 0xFF12998C, 0xFF8E4EC6, 0xFFDB4C7E, 0xFFEC7A1C, 0xFF1FA855, 0xFF5B5BD6};
    private static android.graphics.Typeface medium;

    static android.graphics.Typeface medium() {
        if (medium == null) medium = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL);
        return medium;
    }

    /** "Jonas Petraitis" -> "JP", "Mano" -> "M". */
    static String initials(String name) {
        if (name == null) return "?";
        StringBuilder sb = new StringBuilder();
        for (String part : name.trim().split("\\s+")) {
            if (part.isEmpty()) continue;
            int cp = part.codePointAt(0);
            if (Character.isLetterOrDigit(cp)) sb.appendCodePoint(Character.toUpperCase(cp));
            if (sb.length() >= 2) break;
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }

    static int avatarColor(String name) {
        int h = name == null ? 0 : name.hashCode();
        return AVATAR[Math.abs(h % AVATAR.length)];
    }

    /** Round avatar picture: photo if given, otherwise initials on a coloured circle. */
    static Bitmap avatar(Context c, Bitmap photo, String name, int size) {
        if (photo != null) return circle(photo, size);
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(avatarColor(name));
        cv.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        String t = initials(name);
        boolean letters = !"?".equals(t) && Character.isLetter(t.codePointAt(0));
        if (letters) {
            p.setTypeface(medium());
            p.setTextSize(size * 0.38f);
        } else {
            t = Icons.PERSON;
            p.setTypeface(Icons.typeface(c));
            p.setTextSize(size * 0.6f);
        }
        android.graphics.Rect b = new android.graphics.Rect();
        p.getTextBounds(t, 0, t.length(), b);
        cv.drawText(t, size / 2f, size / 2f - b.exactCenterY(), p);
        return out;
    }

    private static final String[] DAYS = {"Sekmadienis", "Pirmadienis", "Antradienis",
            "Trečiadienis", "Ketvirtadienis", "Penktadienis", "Šeštadienis"};
    private static final String[] MONTHS = {"sausio", "vasario", "kovo", "balandžio", "gegužės",
            "birželio", "liepos", "rugpjūčio", "rugsėjo", "spalio", "lapkričio", "gruodžio"};

    private static final Map<String, Bitmap> photoCache = new HashMap<String, Bitmap>();

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String s, float sizeDp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp);
        t.setTextColor(color);
        t.setGravity(android.view.Gravity.CENTER);
        if (bold) t.setTypeface(medium());
        return t;
    }

    /**
     * Black full-screen root. Its bottom layer swallows touches that land outside the big
     * buttons (edges, gaps), so a resting palm never blocks a real tap on a button.
     */
    static FrameLayout root(Context c) {
        FrameLayout root = new FrameLayout(c);
        root.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Theme.bgTop, Theme.bgBottom}));
        View catcher = new View(c) {
            @Override
            public boolean onTouchEvent(MotionEvent e) {
                return true;
            }
        };
        root.addView(catcher, new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    /** Launch intent for an app tile ("package/activity"). */
    static Intent appIntent(String comp) {
        int s = comp.indexOf('/');
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        i.setClassName(comp.substring(0, s), comp.substring(s + 1));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return i;
    }

    /** App name for an app tile, or null if the app is no longer installed. */
    static String appLabel(Context c, String comp) {
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            return String.valueOf(pm.getActivityInfo(componentOf(comp), 0).loadLabel(pm));
        } catch (Throwable t) {
            return null;
        }
    }

    /** The app's own launcher icon as a square bitmap (null if not installed). */
    static Bitmap appIcon(Context c, String comp, int px) {
        try {
            android.graphics.drawable.Drawable d = c.getPackageManager().getActivityIcon(componentOf(comp));
            Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            d.setBounds(0, 0, px, px);
            d.draw(cv);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private static android.content.ComponentName componentOf(String comp) {
        int s = comp.indexOf('/');
        return new android.content.ComponentName(comp.substring(0, s), comp.substring(s + 1));
    }

    /** Rounded pill background (chips, overlays). */
    static android.graphics.drawable.GradientDrawable pill(Context c, int color) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, 999));
        return g;
    }

    /** Rounded card background in the theme's surface colour. */
    static android.graphics.drawable.GradientDrawable card(Context c, int color, float radiusDp) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    /** Hide status and navigation bars; a swipe from the edge only shows them briefly. */
    @SuppressWarnings("deprecation")
    static void immersive(Activity a) {
        Window w = a.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Object ctrl = Window.class.getMethod("getInsetsController").invoke(w);
                Class<?> type = Class.forName("android.view.WindowInsets$Type");
                int bars = (Integer) type.getMethod("systemBars").invoke(null);
                Class<?> ic = Class.forName("android.view.WindowInsetsController");
                ic.getMethod("setSystemBarsBehavior", int.class).invoke(ctrl, 2);
                ic.getMethod("hide", int.class).invoke(ctrl, bars);
                return;
            } catch (Throwable ignored) {
            }
        }
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    static String dayName(Calendar c) {
        return DAYS[c.get(Calendar.DAY_OF_WEEK) - 1];
    }

    static String dayMonth(Calendar c) {
        return MONTHS[c.get(Calendar.MONTH)] + " " + c.get(Calendar.DAY_OF_MONTH) + " d.";
    }

    static String date(Calendar c) {
        return DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + ", "
                + MONTHS[c.get(Calendar.MONTH)] + " " + c.get(Calendar.DAY_OF_MONTH) + " d.";
    }

    static boolean start(Context c, Intent i) {
        try {
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static void call(Activity a, String number) {
        Uri u = Uri.fromParts("tel", number, null);
        CallOverlay.noteDialed(number);
        if (a.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            if (start(a, new Intent(Intent.ACTION_CALL, u))) return;
        }
        start(a, new Intent(Intent.ACTION_DIAL, u));
    }

    /** What the "Skambinti" tile opens: the chosen app, else True Phone, else the dialer. */
    static Intent callAppIntent(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent chosen = chosenApp(pm, Prefs.callApp);
        if (chosen != null) return chosen;
        for (String pkg : TRUE_PHONE) {
            Intent i = pm.getLaunchIntentForPackage(pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                return i;
            }
        }
        Intent dial = new Intent(Intent.ACTION_DIAL);
        dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return dial;
    }

    static String callAppName(Context c) {
        if (Prefs.BUILTIN.equals(Prefs.callApp)) return "built-in simple phone";
        return appName(c, callAppIntent(c), Prefs.callApp, "phone dialer");
    }

    /** What the home "Skambinti" tile opens. */
    static Intent callTileIntent(Context c) {
        if (Prefs.BUILTIN.equals(Prefs.callApp)) return new Intent(c, PhoneMenuActivity.class);
        return callAppIntent(c);
    }

    /** What the home "Žinutės" tile opens. */
    static Intent smsTileIntent(Context c) {
        if (Prefs.BUILTIN.equals(Prefs.smsApp) && smsReaderAvailable(c)) return new Intent(c, MessagesActivity.class);
        return smsAppIntent(c);
    }

    /** The "no SMS" build leaves READ_SMS out of the manifest (Play Protect blocks it when sideloaded). */
    static boolean smsReaderAvailable(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager()
                    .getPackageInfo(c.getPackageName(), PackageManager.GET_PERMISSIONS);
            if (pi.requestedPermissions != null) {
                for (String p : pi.requestedPermissions) {
                    if (Manifest.permission.READ_SMS.equals(p)) return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /** Call someone: TAIP/NE screen first if that setting is on, else call straight away. */
    static void dial(Activity a, String name, String number, String photo) {
        dial(a, name, number, photo, false);
    }

    /** markMissedSeen: calling back from the missed-call banner clears it once the call is placed. */
    static void dial(Activity a, String name, String number, String photo, boolean markMissedSeen) {
        if (number == null || number.trim().isEmpty()) return;
        if (Prefs.confirmCalls) {
            Intent i = new Intent(a, ConfirmCallActivity.class);
            i.putExtra("name", name == null || name.isEmpty() ? number : name);
            i.putExtra("number", number);
            i.putExtra("photo", photo == null ? "" : photo);
            i.putExtra("markMissed", markMissedSeen);
            a.startActivity(i);
        } else {
            if (markMissedSeen) Prefs.markSeen(a, Prefs.SEEN_CALLS);
            call(a, number);
        }
    }

    static boolean has(Context c, String perm) {
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    static String photosPermission() {
        return Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES"
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private static final Map<String, String[]> lookupCache = new HashMap<String, String[]>();

    /** {name, photoUri} of the contact with this number, or {null, null}. Needs contacts permission. */
    static String[] lookup(Context c, String number) {
        String[] none = {null, null};
        if (number == null || number.isEmpty()) return none;
        synchronized (lookupCache) {
            if (lookupCache.containsKey(number)) return lookupCache.get(number);
        }
        String[] out = none;
        if (has(c, Manifest.permission.READ_CONTACTS)) {
            android.database.Cursor cur = null;
            try {
                Uri u = Uri.withAppendedPath(android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                        Uri.encode(number));
                cur = c.getContentResolver().query(u, new String[]{
                        android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME,
                        android.provider.ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI}, null, null, null);
                if (cur != null && cur.moveToFirst()) out = new String[]{cur.getString(0), cur.getString(1)};
            } catch (Exception ignored) {
            } finally {
                if (cur != null) cur.close();
            }
        }
        synchronized (lookupCache) {
            lookupCache.put(number, out);
        }
        return out;
    }

    static boolean isPhoneNumber(String s) {
        if (s == null) return false;
        int digits = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isDigit(ch)) digits++;
            else if (Character.isLetter(ch)) return false;
        }
        return digits >= 3;
    }

    /** "Šiandien 14:05", "Vakar 09:12", "gruodžio 1 d. 18:30", "2025 m. gruodžio 1 d. 18:30" */
    static String when(long ms) {
        Calendar now = Calendar.getInstance();
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(ms);
        String hm = String.format(java.util.Locale.US, "%02d:%02d", t.get(Calendar.HOUR_OF_DAY), t.get(Calendar.MINUTE));
        if (sameDay(now, t)) return "Šiandien " + hm;
        Calendar y = Calendar.getInstance();
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(y, t)) return "Vakar " + hm;
        String day = MONTHS[t.get(Calendar.MONTH)] + " " + t.get(Calendar.DAY_OF_MONTH) + " d. " + hm;
        if (t.get(Calendar.YEAR) != now.get(Calendar.YEAR)) return t.get(Calendar.YEAR) + " m. " + day;
        return day;
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    /** Lithuanian number agreement: 1 praleistas, 2 praleisti, 10 praleistų, 21 praleistas. */
    static String lt(int n, String one, String few, String many) {
        int m10 = n % 10, m100 = n % 100;
        if (m10 == 1 && m100 != 11) return n + " " + one;
        if (m10 >= 2 && (m100 < 11 || m100 > 19)) return n + " " + few;
        return n + " " + many;
    }

    /** Explicit app chosen in the helper screen ("package/class"), or null if none / not installed. */
    private static Intent chosenApp(PackageManager pm, String app) {
        if (app == null || app.indexOf('/') <= 0) return null;
        int s = app.indexOf('/');
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        i.setClassName(app.substring(0, s), app.substring(s + 1));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return i.resolveActivity(pm) != null ? i : null;
    }

    /** What the "Žinutės" tile opens: the chosen app, else the phone's default SMS app. */
    static Intent smsAppIntent(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent chosen = chosenApp(pm, Prefs.smsApp);
        if (chosen != null) return chosen;
        try {
            String pkg = android.provider.Telephony.Sms.getDefaultSmsPackage(c);
            if (pkg != null) {
                Intent i = pm.getLaunchIntentForPackage(pkg);
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    return i;
                }
            }
        } catch (Exception ignored) {
        }
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_APP_MESSAGING);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    static String smsAppName(Context c) {
        if (Prefs.BUILTIN.equals(Prefs.smsApp)) {
            if (smsReaderAvailable(c)) return "built-in message reader";
            return appName(c, smsAppIntent(c), "", "messages app") + " — reader not in this build";
        }
        return appName(c, smsAppIntent(c), Prefs.smsApp, "messages app");
    }

    private static String appName(Context c, Intent i, String pref, String fallback) {
        PackageManager pm = c.getPackageManager();
        ResolveInfo ri = pm.resolveActivity(i, 0);
        String name = ri != null ? String.valueOf(ri.loadLabel(pm)) : fallback;
        boolean auto = pref == null || pref.isEmpty();
        return auto ? name + " (auto)" : name;
    }

    static String findFlash(CameraManager cm) {
        try {
            String fallback = null;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics c = cm.getCameraCharacteristics(id);
                Boolean flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash == null || !flash) continue;
                Integer facing = c.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) return id;
                if (fallback == null) fallback = id;
            }
            return fallback;
        } catch (Exception e) {
            return null;
        }
    }

    /** Contact photo (needs contacts permission), cached. Returns null if not available. */
    static Bitmap contactPhoto(Context c, String uri) {
        if (uri == null || uri.isEmpty()) return null;
        synchronized (photoCache) {
            if (photoCache.containsKey(uri)) return photoCache.get(uri);
        }
        Bitmap b = null;
        try {
            ContentResolver cr = c.getContentResolver();
            Uri u = Uri.parse(uri);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = cr.openInputStream(u);
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            int sample = 1;
            while (o.outWidth / (sample * 2) >= 300 && o.outHeight / (sample * 2) >= 300) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            in = cr.openInputStream(u);
            b = BitmapFactory.decodeStream(in, null, o2);
            in.close();
        } catch (Exception e) {
            b = null;
        }
        if (b != null) {
            synchronized (photoCache) {
                photoCache.put(uri, b);
            }
        }
        return b;
    }

    static void clearPhotoCache() {
        synchronized (photoCache) {
            photoCache.clear();
        }
        synchronized (lookupCache) {
            lookupCache.clear();
        }
    }

    static Bitmap circle(Bitmap src, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader sh = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float s = (float) size / Math.min(src.getWidth(), src.getHeight());
        Matrix m = new Matrix();
        m.setScale(s, s);
        m.postTranslate((size - src.getWidth() * s) / 2f, (size - src.getHeight() * s) / 2f);
        sh.setLocalMatrix(m);
        p.setShader(sh);
        cv.drawCircle(size / 2f, size / 2f, size / 2f, p);
        return out;
    }
}

package lt.justas.paprastas;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.hardware.camera2.CameraManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.CallLog;
import android.provider.Telephony;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class HomeActivity extends Activity {

    private TextView clock, dayName, date, battery, weatherNow, weatherDays;
    private LinearLayout dateBox, missedRow;
    private BigButton missedTile, chargeBanner;
    /** Theme + wallpaper this screen was built with; Home rebuilds itself when they change. */
    private String look;
    private boolean onWallpaper;
    private int headText, headText2, chipBg;

    private static final String[] BATTERY_BARS = {Icons.BATTERY_0_BAR, Icons.BATTERY_1_BAR, Icons.BATTERY_2_BAR,
            Icons.BATTERY_3_BAR, Icons.BATTERY_4_BAR, Icons.BATTERY_5_BAR, Icons.BATTERY_6_BAR};
    private boolean fetchingWeather;

    private final Runnable weatherTick = new Runnable() {
        @Override
        public void run() {
            updateWeather(true);
            handler.postDelayed(this, 30 * 60000L);
        }
    };
    private LinearLayout column, grid;
    private BigButton torchTile, callTile, smsTile;
    private int badgeGeneration;

    private final Runnable badgeRefresh = new Runnable() {
        @Override
        public void run() {
            refreshBadges();
        }
    };

    /** Call log / SMS changed while the home screen is showing: update badges (debounced). */
    private final ContentObserver changes = new ContentObserver(new Handler()) {
        @Override
        public void onChange(boolean selfChange) {
            handler.removeCallbacks(badgeRefresh);
            handler.postDelayed(badgeRefresh, 800);
        }
    };

    private CameraManager cameraManager;
    private String torchId;
    private boolean torchOn;

    private final Handler handler = new Handler();
    private int adminTaps;
    private long firstAdminTap;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            handler.postDelayed(this, 1000);
        }
    };

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            updateBattery(i);
        }
    };

    private final CameraManager.TorchCallback torchCallback = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeChanged(String id, boolean enabled) {
            if (!id.equals(torchId)) return;
            torchOn = enabled;
            if (!enabled) cancelTorchAlarm();
            updateTorchTile();
        }

        @Override
        public void onTorchModeUnavailable(String id) {
            if (!id.equals(torchId)) return;
            torchOn = false;
            updateTorchTile();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.load(this);
        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
        torchId = Ui.findFlash(cameraManager);

        FrameLayout root = Ui.root(this);
        look = lookKey();
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        Bitmap wall = Wallpaper.load(this, dm.widthPixels, dm.heightPixels);
        onWallpaper = wall != null;
        if (onWallpaper) {
            android.widget.ImageView wv = new android.widget.ImageView(this);
            wv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            wv.setImageBitmap(wall);
            root.addView(wv, 0, new FrameLayout.LayoutParams(-1, -1));
            View scrim = new View(this);
            scrim.setBackground(new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xA6000000, 0x40000000, 0x59000000}));
            root.addView(scrim, 1, new FrameLayout.LayoutParams(-1, -1));
        }
        headText = onWallpaper ? Color.WHITE : Theme.text;
        headText2 = onWallpaper ? 0xE6FFFFFF : Theme.text2;
        chipBg = onWallpaper ? 0x4D000000 : Theme.chip;

        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        // Header (compact): [clock | weekday / date], [battery chip  weather chip], [forecast].
        // Tapping it 7 times opens the helper screen.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        int hp = Ui.dp(this, 14);
        header.setPadding(hp, 0, hp, Ui.dp(this, 12));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER);
        clock = Ui.text(this, "", 68, headText, true);
        clock.setIncludeFontPadding(false);
        clock.setLetterSpacing(-0.02f);
        row1.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        dateBox = new LinearLayout(this);
        dateBox.setOrientation(LinearLayout.VERTICAL);
        dayName = new FitText(this, 24, 14, headText, true);
        date = new FitText(this, 22, 13, headText2, false);
        dateBox.addView(dayName, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams dtl = new LinearLayout.LayoutParams(-2, -2);
        dtl.topMargin = Ui.dp(this, 2);
        dateBox.addView(date, dtl);
        LinearLayout.LayoutParams dbl = new LinearLayout.LayoutParams(-2, -2);
        dbl.leftMargin = Ui.dp(this, 16);
        row1.addView(dateBox, dbl);
        header.addView(row1, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER);
        battery = chip(new FitText(this, 22, 13, headText, true));
        weatherNow = chip(new FitText(this, 22, 13, headText, false));
        row2.addView(battery, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
        wl.leftMargin = Ui.dp(this, 10);
        row2.addView(weatherNow, wl);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(-1, -2);
        r2.topMargin = Ui.dp(this, 10);
        header.addView(row2, r2);

        weatherDays = new FitText(this, 18, 11, headText2, false);
        weatherDays.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams r3 = new LinearLayout.LayoutParams(-1, -2);
        r3.topMargin = Ui.dp(this, 8);
        header.addView(weatherDays, r3);
        if (onWallpaper) {
            float sh = Ui.dp(this, 6);
            for (TextView t : new TextView[]{clock, dayName, date, weatherDays}) {
                t.setShadowLayer(sh, 0, Ui.dp(this, 1), 0x99000000);
            }
        }
        header.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) countAdminTap();
                return true;
            }
        });
        column.addView(header, new LinearLayout.LayoutParams(-1, -2));

        // Low battery: red banner above the tiles (not a button, taps do nothing)
        chargeBanner = new BigButton(this).set(Icons.BATTERY_ALERT, "Įkraukite telefoną!", Ui.RED, Color.WHITE)
                .row(true).filled(true).sizes(36, 28);
        chargeBanner.setVisibility(View.GONE);
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(-1, Ui.dp(this, 80));
        cbl.bottomMargin = Ui.dp(this, 12);
        column.addView(chargeBanner, cbl);

        // Missed call: red strip, tap = call back, ✕ = dismiss
        missedRow = new LinearLayout(this);
        missedRow.setOrientation(LinearLayout.HORIZONTAL);
        missedTile = new BigButton(this).row(true).filled(true).sizes(40, 28);
        BigButton dismiss = new BigButton(this).set(Icons.CLOSE, null, Ui.GREY, Color.WHITE).sizes(40, 0).inline(true);
        dismiss.onTap(new BigButton.Action() {
            @Override
            public void run() {
                Prefs.markSeen(HomeActivity.this, Prefs.SEEN_CALLS);
                refreshBadges();
            }
        });
        missedRow.addView(missedTile, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(this, 64), -1);
        dl.leftMargin = Ui.dp(this, 10);
        missedRow.addView(dismiss, dl);
        missedRow.setVisibility(View.GONE);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, Ui.dp(this, 96));
        ml.bottomMargin = Ui.dp(this, 12);
        column.addView(missedRow, ml);

        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        column.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(root);

        if (torchId != null) cameraManager.registerTorchCallback(torchCallback, handler);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Prefs.load(this);
        if (!lookKey().equals(look)) {
            // Theme or wallpaper changed in the helper screen
            recreate();
            return;
        }
        Ui.immersive(this);
        grantCallButtonPermissions();
        Volumes.watch(this);
        Volumes.maxAll(this);
        Remote.pollSoon(this);
        Remote.ensureStream(this);
        int edge = Ui.dp(this, Prefs.edgeDp);
        // Dead zone only around the tiles; the header can use the full width.
        column.setPadding(0, Ui.dp(this, 22), 0, 0);
        grid.setPadding(edge, 0, edge, edge);
        LinearLayout.LayoutParams cbp = (LinearLayout.LayoutParams) chargeBanner.getLayoutParams();
        cbp.leftMargin = edge;
        cbp.rightMargin = edge;
        chargeBanner.setLayoutParams(cbp);
        LinearLayout.LayoutParams mrp = (LinearLayout.LayoutParams) missedRow.getLayoutParams();
        mrp.leftMargin = edge;
        mrp.rightMargin = edge;
        missedRow.setLayoutParams(mrp);
        Alerts.markUsed(this);
        AlertJob.ensureScheduled(this);
        Alerts.announceIfUpdated(this);
        dateBox.setVisibility(Prefs.showDate ? View.VISIBLE : View.GONE);
        battery.setVisibility(Prefs.showBattery ? View.VISIBLE : View.GONE);
        buildGrid();
        Intent sticky = registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        updateBattery(sticky);
        handler.removeCallbacks(tick);
        handler.post(tick);
        refreshBadges();
        registerObservers();
        handler.removeCallbacks(weatherTick);
        handler.post(weatherTick);
        if (Updater.dueForAutoCheck(this)) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    Updater.checkAndInstall(getApplicationContext(), false);
                }
            }).start();
        }
    }

    @Override
    protected void onPause() {
        try {
            unregisterReceiver(batteryReceiver);
        } catch (Exception ignored) {
        }
        handler.removeCallbacks(tick);
        handler.removeCallbacks(badgeRefresh);
        handler.removeCallbacks(weatherTick);
        try {
            getContentResolver().unregisterContentObserver(changes);
        } catch (Exception ignored) {
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (torchId != null) cameraManager.unregisterTorchCallback(torchCallback);
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.immersive(this);
    }

    @Override
    public void onBackPressed() {
        // Home screen: Back does nothing.
    }

    // ---------------------------------------------------------------- tiles

    private void buildGrid() {
        grid.removeAllViews();
        List<BigButton> tiles = new ArrayList<BigButton>();

        callTile = null;
        smsTile = null;
        torchTile = null;
        for (String key : Prefs.tileOrderList()) {
            if (!Prefs.isShown(key)) continue;
            if ("call".equals(key)) {
                callTile = tile(Icons.CALL, "Skambinti", Ui.GREEN, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        Ui.start(HomeActivity.this, Ui.callTileIntent(HomeActivity.this));
                    }
                });
                tiles.add(callTile);
            } else if ("sms".equals(key)) {
                smsTile = tile(Icons.CHAT, "Žinutės", Ui.ORANGE, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        Ui.start(HomeActivity.this, Ui.smsTileIntent(HomeActivity.this));
                    }
                });
                tiles.add(smsTile);
            } else if ("camera".equals(key)) {
                tiles.add(tile(Icons.PHOTO_CAMERA, "Fotografuoti", Ui.BLUE, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        if (torchOn) setTorch(false);
                        startActivity(new Intent(HomeActivity.this, CameraActivity.class));
                    }
                }));
            } else if ("photos".equals(key)) {
                tiles.add(tile(Icons.PHOTO_LIBRARY, "Nuotraukos", Ui.PURPLE, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        startActivity(new Intent(HomeActivity.this, PhotosActivity.class));
                    }
                }));
            } else if ("torch".equals(key) && torchId != null) {
                torchTile = tile(Icons.FLASHLIGHT_OFF, "", Ui.GREY, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        setTorch(!torchOn);
                    }
                });
                tiles.add(torchTile);
                updateTorchTile();
            } else if ("people".equals(key)) {
                for (final Prefs.Person p : Prefs.people(this)) {
                    Bitmap photo = Ui.contactPhoto(this, p.photo);
                    BigButton b = tile(null, p.name, Ui.GREY, Color.WHITE, new BigButton.Action() {
                        @Override
                        public void run() {
                            Ui.dial(HomeActivity.this, p.name, p.number, p.photo);
                        }
                    });
                    b.photo(photo).initials(photo == null ? Ui.initials(p.name) : null);
                    b.setTag("person");
                    tiles.add(b);
                }
            } else if (key.startsWith("app:")) {
                final String comp = key.substring(4);
                String name = Ui.appLabel(this, comp);
                if (name == null) continue; // app was uninstalled
                BigButton b = tile(null, name, Ui.GREY, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        Ui.start(HomeActivity.this, Ui.appIntent(comp));
                    }
                });
                b.appIcon(Ui.appIcon(this, comp, Ui.dp(this, 96)));
                b.setTag("app"); // own label size, so a long app name doesn't shrink the others
                tiles.add(b);
            }
        }

        // Main tiles (not people) share one label size once laid out
        final List<BigButton> mainTiles = new ArrayList<BigButton>();
        for (BigButton b : tiles) {
            if (b == callTile || b == smsTile || b == torchTile || !isPersonTile(b)) mainTiles.add(b);
        }
        grid.post(new Runnable() {
            @Override
            public void run() {
                if (torchTile != null) torchTile.set(Icons.FLASHLIGHT_OFF, "Žibintuvėlis", Ui.GREY, Color.WHITE);
                BigButton.sameLabelSize(mainTiles);
                updateTorchTile();
            }
        });

        int gap = Ui.dp(this, 12);
        for (int i = 0; i < tiles.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1f);
            if (i > 0) rp.topMargin = gap;
            grid.addView(row, rp);
            row.addView(tiles.get(i), new LinearLayout.LayoutParams(0, -1, 1f));
            if (i + 1 < tiles.size()) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
                lp.leftMargin = gap;
                row.addView(tiles.get(i + 1), lp);
            }
        }
    }

    private static boolean isPersonTile(BigButton b) {
        return "person".equals(b.getTag()) || "app".equals(b.getTag());
    }

    private BigButton tile(String icon, String label, int color, int textColor, BigButton.Action a) {
        return new BigButton(this).set(icon, label, color, textColor).onTap(a);
    }

    // ---------------------------------------------------------------- weather

    /** Shows the cached forecast; if it's older than 20 min, downloads a new one in the background. */
    private void updateWeather(boolean allowFetch) {
        boolean on = Prefs.showWeather && Prefs.wxPlace != null && !Prefs.wxPlace.isEmpty();
        Weather.Report r = on ? Weather.cached(this) : null;
        weatherNow.setVisibility(r != null ? View.VISIBLE : View.GONE);
        weatherDays.setVisibility(r != null ? View.VISIBLE : View.GONE);
        if (r != null) {
            weatherNow.setText(Icons.styled(this, r.now));
            weatherDays.setText(Icons.styled(this, r.days));
        }
        if (!on || !allowFetch || fetchingWeather || !Weather.needsFetch(this, 20 * 60000L)) return;
        fetchingWeather = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                Weather.fetch(HomeActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        fetchingWeather = false;
                        if (!isDestroyed()) updateWeather(false);
                    }
                });
            }
        }).start();
    }

    // ---------------------------------------------------------------- badges

    private void refreshBadges() {
        final int gen = ++badgeGeneration;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String missed = Badges.missedText(Badges.missedCalls(HomeActivity.this));
                final String fresh = Badges.newText(Badges.newMessages(HomeActivity.this));
                final Badges.Missed last = Badges.latestMissed(HomeActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != badgeGeneration) return;
                        if (callTile != null) callTile.badge(missed);
                        if (smsTile != null) smsTile.badge(fresh);
                        showMissed(last);
                    }
                });
            }
        }).start();
    }

    private void showMissed(final Badges.Missed m) {
        if (m == null) {
            missedRow.setVisibility(View.GONE);
            return;
        }
        final boolean callable = Ui.isPhoneNumber(m.number);
        String who = m.name != null && !m.name.isEmpty() ? m.name : (callable ? m.number : "Nežinomas numeris");
        String sub = (m.count > 1 ? Ui.lt(m.count, "praleistas", "praleisti", "praleistų") : "Praleistas")
                + " · " + Ui.when(m.date);
        final String name = who;
        // text only (no photo or icon circle): the strip is narrow and the name must stay big
        missedTile.set(null, who, Ui.RED, Color.WHITE).sub(sub).photo(null);
        missedTile.onTap(callable ? new BigButton.Action() {
            @Override
            public void run() {
                Ui.dial(HomeActivity.this, name, m.number, m.photo, true);
            }
        } : null);
        missedRow.setVisibility(View.VISIBLE);
    }

    private void registerObservers() {
        try {
            if (Ui.has(this, Manifest.permission.READ_CALL_LOG)) {
                getContentResolver().registerContentObserver(CallLog.Calls.CONTENT_URI, true, changes);
            }
        } catch (Exception ignored) {
        }
        try {
            if (Ui.has(this, Manifest.permission.READ_SMS)) {
                getContentResolver().registerContentObserver(Telephony.Sms.CONTENT_URI, true, changes);
                getContentResolver().registerContentObserver(Telephony.Mms.CONTENT_URI, true, changes);
            }
        } catch (Exception ignored) {
        }
    }

    // ---------------------------------------------------------------- flashlight

    private void setTorch(boolean on) {
        if (torchId == null) return;
        try {
            cameraManager.setTorchMode(torchId, on);
            torchOn = on;
        } catch (Exception e) {
            torchOn = false;
        }
        if (torchOn && Prefs.torchMinutes > 0) scheduleTorchAlarm();
        else cancelTorchAlarm();
        updateTorchTile();
    }

    private PendingIntent torchOffIntent() {
        return PendingIntent.getBroadcast(this, 0, new Intent(this, TorchOffReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void scheduleTorchAlarm() {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + Prefs.torchMinutes * 60000L, torchOffIntent());
    }

    private void cancelTorchAlarm() {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        am.cancel(torchOffIntent());
    }

    private void updateTorchTile() {
        if (torchTile == null) return;
        if (torchOn) torchTile.set(Icons.FLASHLIGHT_ON, "Įjungtas", Ui.YELLOW, 0xFF1A1400);
        else torchTile.set(Icons.FLASHLIGHT_OFF, "Žibintuvėlis", Ui.GREY, Color.WHITE);
    }

    // ---------------------------------------------------------------- header

    private void updateClock() {
        Calendar c = Calendar.getInstance();
        clock.setText(String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)));
        dayName.setText(Ui.dayName(c));
        date.setText(Ui.dayMonth(c));
    }

    private void updateBattery(Intent i) {
        if (i == null) return;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level < 0 || scale <= 0) return;
        int pct = level * 100 / scale;
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        boolean warn = pct <= 20 && !charging;
        String icon = charging ? Icons.BATTERY_CHARGING_FULL : warn ? Icons.BATTERY_ALERT
                : pct >= 95 ? Icons.BATTERY_FULL : BATTERY_BARS[Math.min(6, Math.max(0, pct * 7 / 100))];
        battery.setText(Icons.styled(this, icon + " " + pct + " %"));
        battery.setTextColor(warn ? (Theme.dark || onWallpaper ? 0xFFFF6B6B : Ui.RED) : headText);
        boolean low = Prefs.lowBatteryPct > 0 && pct <= Prefs.lowBatteryPct && !charging;
        chargeBanner.setVisibility(low ? View.VISIBLE : View.GONE);
    }

    private static boolean askedCallPerms;

    /**
     * The big call buttons need READ_PHONE_STATE and ANSWER_PHONE_CALLS. They are in the same group
     * as CALL_PHONE, so once that is allowed Android grants them without showing anything.
     * Never asks otherwise: no pop-ups on her screens.
     */
    private void grantCallButtonPermissions() {
        if (askedCallPerms || !Prefs.callButtons || !Ui.has(this, Manifest.permission.CALL_PHONE)) return;
        List<String> need = new ArrayList<String>();
        if (!Ui.has(this, Manifest.permission.READ_PHONE_STATE)) need.add(Manifest.permission.READ_PHONE_STATE);
        if (!Ui.has(this, "android.permission.ANSWER_PHONE_CALLS")) need.add("android.permission.ANSWER_PHONE_CALLS");
        if (need.isEmpty()) return;
        askedCallPerms = true;
        requestPermissions(need.toArray(new String[0]), 41);
    }

    private String lookKey() {
        return Prefs.theme + "|" + Wallpaper.stamp(this);
    }

    /** Rounded translucent pill around a header text. */
    private TextView chip(TextView t) {
        t.setBackground(Ui.pill(this, chipBg));
        int px = Ui.dp(this, 14), py = Ui.dp(this, 7);
        t.setPadding(px, py, px + Ui.dp(this, 2), py);
        return t;
    }

    private void countAdminTap() {
        long now = SystemClock.uptimeMillis();
        if (now - firstAdminTap > 5000) {
            firstAdminTap = now;
            adminTaps = 0;
        }
        if (++adminTaps >= 7) {
            adminTaps = 0;
            firstAdminTap = 0;
            startActivity(new Intent(this, AdminActivity.class));
        }
    }
}

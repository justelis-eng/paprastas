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

    private TextView clock, dayName, date, battery, weatherNow, weatherDays, chargeBanner;
    private LinearLayout dateBox, missedRow;
    private BigButton missedTile;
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
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        // Header (compact): [clock | weekday / date], [battery  weather], [forecast].
        // Tapping it 7 times opens the helper screen.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        int hp = Ui.dp(this, 14);
        header.setPadding(hp, 0, hp, Ui.dp(this, 10));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER);
        clock = Ui.text(this, "", 64, Color.WHITE, true);
        clock.setIncludeFontPadding(false);
        row1.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        dateBox = new LinearLayout(this);
        dateBox.setOrientation(LinearLayout.VERTICAL);
        dayName = new FitText(this, 24, 14, 0xFFDDDDDD, false);
        date = new FitText(this, 24, 14, 0xFFDDDDDD, false);
        dateBox.addView(dayName, new LinearLayout.LayoutParams(-2, -2));
        dateBox.addView(date, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams dbl = new LinearLayout.LayoutParams(-2, -2);
        dbl.leftMargin = Ui.dp(this, 16);
        row1.addView(dateBox, dbl);
        header.addView(row1, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER);
        battery = new FitText(this, 24, 14, Color.WHITE, true);
        weatherNow = new FitText(this, 24, 14, Color.WHITE, false);
        row2.addView(battery, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
        wl.leftMargin = Ui.dp(this, 18);
        row2.addView(weatherNow, wl);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(-1, -2);
        r2.topMargin = Ui.dp(this, 6);
        header.addView(row2, r2);

        weatherDays = new FitText(this, 18, 11, 0xFFBBBBBB, false);
        weatherDays.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams r3 = new LinearLayout.LayoutParams(-1, -2);
        r3.topMargin = Ui.dp(this, 4);
        header.addView(weatherDays, r3);
        header.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) countAdminTap();
                return true;
            }
        });
        column.addView(header, new LinearLayout.LayoutParams(-1, -2));

        // Low battery: big red banner above the tiles
        chargeBanner = Ui.text(this, "🔌 Įkraukite telefoną!", 30, Color.WHITE, true);
        android.graphics.drawable.GradientDrawable cb = new android.graphics.drawable.GradientDrawable();
        cb.setColor(0xFFC62828);
        cb.setCornerRadius(Ui.dp(this, 18));
        chargeBanner.setBackground(cb);
        int bp = Ui.dp(this, 14);
        chargeBanner.setPadding(bp, bp, bp, bp);
        chargeBanner.setVisibility(View.GONE);
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(-1, -2);
        cbl.bottomMargin = Ui.dp(this, 12);
        column.addView(chargeBanner, cbl);

        // Missed call: big strip, tap = call back, ✕ = dismiss
        missedRow = new LinearLayout(this);
        missedRow.setOrientation(LinearLayout.HORIZONTAL);
        missedTile = new BigButton(this).row(true).sizes(44, 28);
        BigButton dismiss = new BigButton(this).set(null, "✕", Ui.GREY, Color.WHITE).sizes(0, 36);
        dismiss.onTap(new BigButton.Action() {
            @Override
            public void run() {
                Prefs.markSeen(HomeActivity.this, Prefs.SEEN_CALLS);
                refreshBadges();
            }
        });
        missedRow.addView(missedTile, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(this, 84), -1);
        dl.leftMargin = Ui.dp(this, 12);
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
        Ui.immersive(this);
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
                callTile = tile("📞", "Skambinti", Ui.GREEN, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        Ui.start(HomeActivity.this, Ui.callTileIntent(HomeActivity.this));
                    }
                });
                tiles.add(callTile);
            } else if ("sms".equals(key)) {
                smsTile = tile("💬", "Žinutės", Ui.ORANGE, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        Ui.start(HomeActivity.this, Ui.smsTileIntent(HomeActivity.this));
                    }
                });
                tiles.add(smsTile);
            } else if ("camera".equals(key)) {
                tiles.add(tile("📷", "Fotografuoti", Ui.BLUE, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        if (torchOn) setTorch(false);
                        startActivity(new Intent(HomeActivity.this, CameraActivity.class));
                    }
                }));
            } else if ("photos".equals(key)) {
                tiles.add(tile("🖼️", "Nuotraukos", Ui.PURPLE, Color.WHITE, new BigButton.Action() {
                    @Override
                    public void run() {
                        startActivity(new Intent(HomeActivity.this, PhotosActivity.class));
                    }
                }));
            } else if ("torch".equals(key) && torchId != null) {
                torchTile = tile("🔦", "", Ui.GREY, Color.WHITE, new BigButton.Action() {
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
                    BigButton b = tile(photo == null ? "👤" : null, p.name, Ui.TEAL, Color.WHITE, new BigButton.Action() {
                        @Override
                        public void run() {
                            Ui.dial(HomeActivity.this, p.name, p.number, p.photo);
                        }
                    });
                    b.photo(photo);
                    b.setTag("person");
                    tiles.add(b);
                }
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
                if (torchTile != null) torchTile.set("🔦", "Žibintuvėlis", Ui.GREY, Color.WHITE);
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
        return "person".equals(b.getTag());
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
            weatherNow.setText(r.now);
            weatherDays.setText(r.days);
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
        String sub = "Praleistas skambutis · " + Ui.when(m.date) + (m.count > 1 ? " · iš viso " + m.count : "");
        android.graphics.Bitmap photo = Ui.contactPhoto(this, m.photo);
        final String name = who;
        missedTile.set(photo == null ? "📞" : null, who, Ui.RED, Color.WHITE).sub(sub).photo(photo);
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
        if (torchOn) torchTile.set("🔦", "Įjungtas", Ui.YELLOW, Color.BLACK);
        else torchTile.set("🔦", "Žibintuvėlis", Ui.GREY, Color.WHITE);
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
        battery.setText("🔋 " + pct + " %" + (charging ? " ⚡" : ""));
        battery.setTextColor(pct <= 20 && !charging ? 0xFFFF5252 : Color.WHITE);
        boolean low = Prefs.lowBatteryPct > 0 && pct <= Prefs.lowBatteryPct && !charging;
        chargeBanner.setVisibility(low ? View.VISIBLE : View.GONE);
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

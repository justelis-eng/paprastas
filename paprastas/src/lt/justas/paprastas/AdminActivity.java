package lt.justas.paprastas;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Helper screen (tap the clock 7 times). Normal Android UI, status bar visible. */
public class AdminActivity extends Activity {

    private static final int REQ_PICK = 10;
    private static final int REQ_PICK_QUICK = 12;
    private static final int REQ_EXPORT = 20;
    private static final int REQ_IMPORT = 21;
    private static final int REQ_PERMS = 11;

    private LinearLayout body;
    private LinearLayout appsBox;
    private TextView permStatus;
    private Button callAppButton;
    private Button smsAppButton;
    private Button weatherButton;
    private LinearLayout orderBox;
    private TextView updateLabel;
    private Button updateSourceButton;
    private Button alertTopicButton, phoneNameButton;
    private TextView alertStatusLabel;
    private PeopleEditor homePeople, quickPeople;
    private EditText search;
    private ScrollView scroll;
    private String query = "";
    private boolean appsFilledBySearch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.load(this);
        homePeople = new PeopleEditor(Prefs.PEOPLE_HOME, Prefs.MAX_PEOPLE, REQ_PICK);
        quickPeople = new PeopleEditor(Prefs.PEOPLE_QUICK, Prefs.MAX_QUICK, REQ_PICK_QUICK);
        // dark status/nav bar icons on the white background
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x00000010 /* LIGHT_NAVIGATION_BAR */);

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setFitsSystemWindows(true);
        outer.setBackgroundColor(Color.WHITE);

        // Search box stays on top while the settings scroll underneath
        search = new EditText(this);
        search.setHint("🔍  Search settings");
        search.setSingleLine(true);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) {
                query = e.toString().trim().toLowerCase(Locale.ROOT);
                applyFilter();
                scroll.scrollTo(0, 0);
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(dp(12), dp(8), dp(12), 0);
        outer.addView(search, sp);

        scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        body.setPadding(p, dp(4), p, dp(48));
        scroll.addView(body);
        outer.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(outer);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateUpdateViews();
        updateAlertViews();
        updatePermStatus();
        updateAppButtons();
    }

    private void updateAppButtons() {
        if (callAppButton != null) callAppButton.setText("Call tile opens: " + Ui.callAppName(this));
        if (smsAppButton != null) smsAppButton.setText("Messages tile opens: " + Ui.smsAppName(this));
    }

    @Override
    protected void onPause() {
        Prefs.save(this);
        homePeople.save();
        quickPeople.save();
        super.onPause();
    }

    private void build() {
        body.removeAllViews();
        TextView title = label("Paprastas – helper settings", 24, true);
        body.addView(title);
        body.addView(label("Opened by tapping the clock 7 times. Changes are saved immediately.", 14, false));

        // ---------------- phone access
        section("Phone");
        permStatus = label("", 14, false);
        body.addView(permStatus);
        button("Permissions → open App info", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", getPackageName(), null));
                Ui.start(AdminActivity.this, i);
            }
        });
        button("Remote help: TeamViewer Host (open / install)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String pkg = "com.teamviewer.host.market";
                Intent open = getPackageManager().getLaunchIntentForPackage(pkg);
                if (open != null && Ui.start(AdminActivity.this, open)) return;
                if (!Ui.start(AdminActivity.this, new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("market://details?id=" + pkg)))) {
                    Ui.start(AdminActivity.this, new Intent(Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://play.google.com/store/apps/details?id=" + pkg)));
                }
            }
        });
        button("All apps…", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleApps();
            }
        });
        appsBox = new LinearLayout(this);
        appsBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(appsBox);
        button("Android settings", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.start(AdminActivity.this, new Intent(Settings.ACTION_SETTINGS));
            }
        });
        button("Default apps: Phone app, SMS app (system settings)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Ui.start(AdminActivity.this, new Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"))) {
                    Ui.start(AdminActivity.this, new Intent(Settings.ACTION_SETTINGS));
                }
            }
        });
        button("Choose Home app (switch back to Samsung)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!Ui.start(AdminActivity.this, new Intent(Settings.ACTION_HOME_SETTINGS))) {
                    Ui.start(AdminActivity.this, new Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"));
                }
            }
        });

        // ---------------- tiles
        section("Home screen");
        callAppButton = button("", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseApp(false);
            }
        });
        smsAppButton = button("", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseApp(true);
            }
        });
        updateAppButtons();
        body.addView(label("Tiles: tick to show, ▲ ▼ to change the order.", 14, false));
        orderBox = new LinearLayout(this);
        orderBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(orderBox);
        buildOrder();
        check("Show date", Prefs.showDate, new Setter() {
            public void set(boolean v) { Prefs.showDate = v; }
        });
        check("Show battery", Prefs.showBattery, new Setter() {
            public void set(boolean v) { Prefs.showBattery = v; }
        });
        check("Show weather", Prefs.showWeather, new Setter() {
            public void set(boolean v) { Prefs.showWeather = v; }
        });
        weatherButton = button("", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseWeatherPlace();
            }
        });
        updateWeatherButton();
        slider("\"Įkraukite telefoną\" banner at", 0, 50, 5, Prefs.lowBatteryPct, new Fmt() {
            public String f(int v) { return v == 0 ? "off" : v + " % or less"; }
        }, new IntSetter() {
            public void set(int v) { Prefs.lowBatteryPct = v; }
        });
        slider("Flashlight turns off after", 0, 60, 1, Prefs.torchMinutes, new Fmt() {
            public String f(int v) { return v == 0 ? "never" : v + " min"; }
        }, new IntSetter() {
            public void set(int v) { Prefs.torchMinutes = v; }
        });
        slider("Tile text size", 60, 150, 5, Prefs.textScale, new Fmt() {
            public String f(int v) { return v + " %"; }
        }, new IntSetter() {
            public void set(int v) { Prefs.textScale = v; }
        });

        // ---------------- people
        section("People on the home screen (up to " + Prefs.MAX_PEOPLE + ")");
        check("Ask TAIP / NE before calling", Prefs.confirmCalls, new Setter() {
            public void set(boolean v) { Prefs.confirmCalls = v; }
        });
        body.addView(homePeople.box);
        homePeople.build();

        section("Skambinti: quick call (up to " + Prefs.MAX_QUICK + ")");
        body.addView(label("Big tiles at the top of the Skambinti screen, above Kontaktai / Skambučiai / Numeris.", 14, false));
        body.addView(quickPeople.box);
        quickPeople.build();

        // ---------------- touch
        section("Touch filtering");
        body.addView(label("A touch counts as a tap when the finger lifts, even if it slid. "
                + "Touches that start in the dead zone, or are held too long, do nothing.", 14, false));
        slider("Ignore touches held longer than", 500, 10000, 250, Prefs.maxTapMs, new Fmt() {
            public String f(int v) { return String.format(Locale.US, "%.2f s", v / 1000f); }
        }, new IntSetter() {
            public void set(int v) { Prefs.maxTapMs = v; }
        });
        slider("After a tap, ignore taps for", 0, 2000, 100, Prefs.debounceMs, new Fmt() {
            public String f(int v) { return v + " ms"; }
        }, new IntSetter() {
            public void set(int v) { Prefs.debounceMs = v; }
        });
        slider("Dead zone at sides and bottom", 0, 120, 4, Prefs.edgeDp, new Fmt() {
            public String f(int v) { return v + " dp (≈ " + String.format(Locale.US, "%.1f", v * 0.16f) + " mm)"; }
        }, new IntSetter() {
            public void set(int v) { Prefs.edgeDp = v; }
        });

        section("Alerts to your phone (ntfy)");
        body.addView(label("Install the free \"ntfy\" app on your own phone and subscribe to the topic below "
                + "(server ntfy.sh). Anyone who knows the topic name can read the alerts, so keep it secret.", 14, false));
        if (Prefs.ntfyTopic == null || Prefs.ntfyTopic.trim().isEmpty()) {
            Prefs.ntfyTopic = Alerts.randomTopic();
            Prefs.save(this);
        }
        alertTopicButton = button("", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseTopic();
            }
        });
        check("Send alerts", Prefs.alertsOn, new Setter() {
            public void set(boolean v) {
                Prefs.alertsOn = v;
                Prefs.save(AdminActivity.this);
                if (v) {
                    AlertJob.ensureScheduled(AdminActivity.this);
                } else {
                    final String t = Prefs.ntfyTopic;
                    new Thread(new Runnable() {
                        public void run() { Alerts.cancelSilent(t); }
                    }).start();
                }
            }
        });
        phoneNameButton = button("", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                choosePhoneName();
            }
        });
        slider("Battery alert at", 0, 50, 5, Prefs.alertBatteryPct, new Fmt() {
            public String f(int v) { return v == 0 ? "off" : v + " % or less (not charging)"; }
        }, new IntSetter() {
            public void set(int v) { Prefs.alertBatteryPct = v; }
        });
        slider("Alert if not used for", 0, 72, 6, Prefs.alertIdleHours, new Fmt() {
            public String f(int v) { return v == 0 ? "off" : v + " hours"; }
        }, new IntSetter() {
            public void set(int v) { Prefs.alertIdleHours = v; }
        });
        slider("Alert if the phone is silent (off / dead battery / no signal) for", 0, 72, 6, Prefs.alertSilentHours, new Fmt() {
            public String f(int v) { return v == 0 ? "off" : v + " hours"; }
        }, new IntSetter() {
            public void set(int v) { Prefs.alertSilentHours = v; }
        });
        check("Alert when an update installs or needs confirmation", Prefs.alertUpdates, new Setter() {
            public void set(boolean v) { Prefs.alertUpdates = v; }
        });
        button("Send test alert", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.save(AdminActivity.this);
                if (!Alerts.enabled()) {
                    message("Tick \"Send alerts\" first.");
                    return;
                }
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final boolean ok = Alerts.send(getApplicationContext(), "test",
                                "Test alert from Paprastas. If you see this, alerts work.", 3, "bell", null, null);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isDestroyed()) return;
                                updateAlertViews();
                                message(ok ? "Test alert sent. Check the ntfy app on your phone."
                                        : "Sending failed: " + Alerts.lastStatus(AdminActivity.this));
                            }
                        });
                    }
                }).start();
            }
        });
        alertStatusLabel = label("", 13, false);
        body.addView(alertStatusLabel);
        updateAlertViews();

        section("Updates");
        updateLabel = label("", 14, false);
        body.addView(updateLabel);
        updateSourceButton = button("", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseUpdateSource();
            }
        });
        check("Install updates automatically", Prefs.autoUpdate, new Setter() {
            public void set(boolean v) { Prefs.autoUpdate = v; }
        });
        choiceSlider("Check for updates every", new int[]{15, 30, 60, 180, 360, 720, 1440}, Prefs.updateEveryMin,
                new Fmt() {
                    public String f(int v) { return v < 60 ? v + " min" : (v / 60) + " h"; }
                }, new IntSetter() {
                    public void set(int v) { Prefs.updateEveryMin = v; }
                });
        button("Allow Paprastas to install updates (one-time)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES",
                        android.net.Uri.parse("package:" + getPackageName()));
                if (!Ui.start(AdminActivity.this, i)) Ui.start(AdminActivity.this, new Intent(Settings.ACTION_SETTINGS));
            }
        });
        button("Allow Paprastas to reopen itself after updates (one-time)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName()));
                if (!Ui.start(AdminActivity.this, i)) Ui.start(AdminActivity.this, new Intent(Settings.ACTION_SETTINGS));
            }
        });
        button("Check for updates now", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.save(AdminActivity.this);
                updateLabel.setText("Checking…");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final String r = Updater.checkAndInstall(getApplicationContext(), true);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isDestroyed()) return;
                                updateUpdateViews();
                                message(r);
                            }
                        });
                    }
                }).start();
            }
        });
        updateUpdateViews();

        section("Backup / restore");
        body.addView(label("Saves all settings, people and quick-call lists to one file (Downloads, Google Drive, "
                + "or send it to yourself). Load it on another phone or after reinstalling.", 14, false));
        button("Save settings to a file…", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.save(AdminActivity.this);
                homePeople.save();
                quickPeople.save();
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                String day = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date());
                i.putExtra(Intent.EXTRA_TITLE, "Paprastas_nustatymai_" + day + ".json");
                if (!startForResult(i, REQ_EXPORT)) message("No file picker found on this phone.");
            }
        });
        button("Load settings from a file…", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                if (!startForResult(i, REQ_IMPORT)) message("No file picker found on this phone.");
            }
        });

        section("Reset");
        button("Reset settings to defaults (keeps people)", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(AdminActivity.this)
                        .setMessage("Reset all settings except the people list?")
                        .setPositiveButton("Reset", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                Prefs.resetSettings(AdminActivity.this);
                                build();
                                updatePermStatus();
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });
        updatePermStatus();
        applyFilter();
    }

    // ---------------------------------------------------------------- tile order

    private String tileName(String key) {
        if ("call".equals(key)) return "📞 Skambinti (Call)";
        if ("sms".equals(key)) return "💬 Žinutės (Messages)";
        if ("camera".equals(key)) return "📷 Fotografuoti (Camera)";
        if ("photos".equals(key)) return "🖼️ Nuotraukos (Photos)";
        if ("torch".equals(key)) return "🔦 Žibintuvėlis (Flashlight)";
        if ("people".equals(key)) return "👤 People tiles (" + homePeople.list.size() + ")";
        return key;
    }

    private void buildOrder() {
        orderBox.removeAllViews();
        final List<String> order = Prefs.tileOrderList();
        for (int i = 0; i < order.size(); i++) {
            final int idx = i;
            final String key = order.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            CheckBox cb = new CheckBox(this);
            cb.setText(tileName(key));
            cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            cb.setChecked(Prefs.isShown(key));
            cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton b, boolean v) {
                    Prefs.setShown(key, v);
                    Prefs.save(AdminActivity.this);
                }
            });
            row.addView(cb, new LinearLayout.LayoutParams(0, -2, 1f));
            Button up = small("▲");
            up.setEnabled(idx > 0);
            up.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Collections.swap(order, idx, idx - 1);
                    Prefs.setTileOrder(order);
                    Prefs.save(AdminActivity.this);
                    buildOrder();
                }
            });
            Button down = small("▼");
            down.setEnabled(idx < order.size() - 1);
            down.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Collections.swap(order, idx, idx + 1);
                    Prefs.setTileOrder(order);
                    Prefs.save(AdminActivity.this);
                    buildOrder();
                }
            });
            row.addView(up);
            row.addView(down);
            orderBox.addView(row);
        }
    }

    // ---------------------------------------------------------------- search

    /** Shows only settings whose text contains the search words (plus their section headings). */
    private void applyFilter() {
        if (body == null) return;
        List<View> group = new ArrayList<View>();
        View header = null;
        for (int i = 0; i < body.getChildCount(); i++) {
            View v = body.getChildAt(i);
            if ("section".equals(v.getTag())) {
                filterGroup(header, group);
                header = v;
                group = new ArrayList<View>();
            } else {
                group.add(v);
            }
        }
        filterGroup(header, group);
        filterApps();
    }

    private void filterGroup(View header, List<View> group) {
        if (header == null) {
            // title and intro: only while not searching
            for (View v : group) v.setVisibility(query.isEmpty() ? View.VISIBLE : View.GONE);
            return;
        }
        boolean headerHit = query.isEmpty() || textOf(header).contains(query);
        boolean any = false;
        for (int i = 0; i < group.size(); i++) {
            View v = group.get(i);
            boolean show;
            if (v instanceof SeekBar) show = i > 0 && group.get(i - 1).getVisibility() == View.VISIBLE;
            else show = headerHit || textOf(v).contains(query);
            v.setVisibility(show ? View.VISIBLE : View.GONE);
            any |= show;
        }
        header.setVisibility(any || headerHit ? View.VISIBLE : View.GONE);
    }

    /** Inside the open "All apps" list, show only matching app names. */
    private void filterApps() {
        if (appsBox == null) return;
        if (query.isEmpty() && appsFilledBySearch) {
            appsBox.removeAllViews();
            appsFilledBySearch = false;
            return;
        }
        if (appsBox.getChildCount() == 0) {
            if (query.length() < 2) return;
            fillApps(); // searching also finds apps by name
            appsFilledBySearch = true;
        }
        boolean any = false;
        for (int i = 0; i < appsBox.getChildCount(); i++) {
            View v = appsBox.getChildAt(i);
            boolean show = query.isEmpty() || textOf(v).contains(query);
            v.setVisibility(show ? View.VISIBLE : View.GONE);
            any |= show;
        }
        if (!query.isEmpty() && any) {
            appsBox.setVisibility(View.VISIBLE);
            View sectionHeader = null;
            for (int i = 0; i < body.getChildCount(); i++) {
                View v = body.getChildAt(i);
                if ("section".equals(v.getTag())) sectionHeader = v;
                if (v == appsBox && sectionHeader != null) sectionHeader.setVisibility(View.VISIBLE);
            }
        }
    }

    private static String textOf(View v) {
        StringBuilder sb = new StringBuilder();
        collectText(v, sb);
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private static void collectText(View v, StringBuilder sb) {
        if (v instanceof TextView) {
            sb.append(((TextView) v).getText()).append(' ');
            CharSequence hint = ((TextView) v).getHint();
            if (hint != null) sb.append(hint).append(' ');
        } else if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectText(g.getChildAt(i), sb);
        }
    }

    // ---------------------------------------------------------------- people

    /** Editable list of people: home-screen tiles or Skambinti quick-call tiles. */
    private final class PeopleEditor {
        final String key;
        final int max, req;
        final List<Prefs.Person> list;
        final LinearLayout box;

        PeopleEditor(String key, int max, int req) {
            this.key = key;
            this.max = max;
            this.req = req;
            list = Prefs.people(AdminActivity.this, key);
            box = new LinearLayout(AdminActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);
        }

        void save() {
            Prefs.savePeople(AdminActivity.this, key, list);
        }

        void add(Prefs.Person p) {
            if (list.size() < max) {
                list.add(p);
                save();
                Ui.clearPhotoCache();
            }
            build();
        }

        void build() {
            if (Prefs.PEOPLE_HOME.equals(key) && orderBox != null && homePeople == this) buildOrder(); // people count
            box.removeAllViews();
            for (int i = 0; i < list.size(); i++) {
                final int idx = i;
                final Prefs.Person person = list.get(i);
                LinearLayout row = new LinearLayout(AdminActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);

                LinearLayout texts = new LinearLayout(AdminActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                EditText name = new EditText(AdminActivity.this);
                name.setText(person.name);
                name.setSingleLine(true);
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
                name.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                    public void onTextChanged(CharSequence s, int a, int b, int c) {}
                    public void afterTextChanged(Editable s) {
                        person.name = s.toString();
                        save();
                    }
                });
                texts.addView(name);
                texts.addView(label(person.number, 13, false));
                row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

                Button up = small("▲");
                up.setEnabled(idx > 0);
                up.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Collections.swap(list, idx, idx - 1);
                        save();
                        build();
                    }
                });
                row.addView(up);
                Button del = small("✕");
                del.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        list.remove(idx);
                        save();
                        build();
                    }
                });
                row.addView(del);
                box.addView(row);
            }
            if (list.size() < max) {
                Button add = new Button(AdminActivity.this);
                add.setText("+ Add person from contacts");
                add.setAllCaps(false);
                add.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Intent pick = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
                        if (!startForResult(pick, req)) box.addView(label("No contacts app found.", 14, false));
                    }
                });
                box.addView(add);
            } else {
                box.addView(label("Maximum " + max + " people.", 13, false));
            }
            box.addView(label("Names can be edited above (e.g. \"Sūnus\"). "
                    + "Photos show if the contact has one.", 13, false));
        }
    }

    private boolean startForResult(Intent i, int req) {
        try {
            startActivityForResult(i, req);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_EXPORT || req == REQ_IMPORT) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                if (req == REQ_EXPORT) exportTo(data.getData());
                else confirmImport(data.getData());
            }
            return;
        }
        PeopleEditor target = req == REQ_PICK ? homePeople : req == REQ_PICK_QUICK ? quickPeople : null;
        if (target == null || res != RESULT_OK || data == null || data.getData() == null) return;
        Cursor c = null;
        try {
            c = getContentResolver().query(data.getData(), new String[]{
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_URI}, null, null, null);
            if (c != null && c.moveToFirst()) {
                Prefs.Person p = new Prefs.Person();
                p.name = c.getString(0) == null ? "" : c.getString(0);
                p.number = c.getString(1) == null ? "" : c.getString(1);
                p.photo = c.getString(2) == null ? "" : c.getString(2);
                if (!p.number.isEmpty()) {
                    target.add(p);
                    return;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        target.build();
    }

    // ---------------------------------------------------------------- alerts

    private void updateAlertViews() {
        if (alertTopicButton == null) return;
        alertTopicButton.setText("Topic: " + Prefs.ntfyTopic + "  (tap to copy / change)");
        phoneNameButton.setText("Name in alerts: " + (Prefs.phoneName == null || Prefs.phoneName.isEmpty() ? "Paprastas" : Prefs.phoneName));
        String st = Alerts.lastStatus(this);
        alertStatusLabel.setText(st.isEmpty() ? "No alerts sent yet." : "Last alert: " + st);
    }

    private void chooseTopic() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(Prefs.ntfyTopic);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
                .setTitle("ntfy topic")
                .setMessage("Subscribe to exactly this name in the ntfy app on your phone.")
                .setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        final String old = Prefs.ntfyTopic;
                        String t = input.getText().toString().trim();
                        if (t.isEmpty() || t.equals(old)) return;
                        Prefs.ntfyTopic = t;
                        Prefs.save(AdminActivity.this);
                        new Thread(new Runnable() {
                            public void run() { Alerts.cancelSilent(old); }
                        }).start();
                        updateAlertViews();
                    }
                })
                .setNeutralButton("Copy", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        android.content.ClipboardManager cm =
                                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("ntfy topic", Prefs.ntfyTopic));
                        message("Copied: " + Prefs.ntfyTopic);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void choosePhoneName() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(Prefs.phoneName);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
                .setTitle("Name shown in alerts")
                .setMessage("For example \"Mamos telefonas\".")
                .setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Prefs.phoneName = input.getText().toString().trim();
                        Prefs.save(AdminActivity.this);
                        updateAlertViews();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------------------------------------------------------------- updates

    private void updateUpdateViews() {
        if (updateLabel == null) return;
        String last = Updater.lastStatus(this);
        updateLabel.setText("This phone: version " + Updater.currentVersionName(this)
                + (Ui.smsReaderAvailable(this) ? " (full)" : " (no SMS reader)")
                + "\nInstalling updates allowed: " + (Updater.canInstall(this) ? "✓" : "✗ (tap the button below once)")
                + "\nReopens itself after updates: " + (UpdatedReceiver.canReopen(this) ? "✓" : "✗ (tap the button below once)")
                + "\nAutomatic updates install only while the screen is off."
                + (last.isEmpty() ? "" : "\nLast check: " + last));
        updateSourceButton.setText(Updater.configured()
                ? "Update source: " + Prefs.updateSource : "Update source: not set (tap to set)");
    }

    private void chooseUpdateSource() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("GitHub user/repo, e.g. justas/paprastas");
        input.setText(Prefs.updateSource);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
                .setTitle("Update source")
                .setMessage("GitHub repository whose latest release has paprastas.json and the APKs.")
                .setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Prefs.updateSource = input.getText().toString().trim();
                        Prefs.save(AdminActivity.this);
                        updateUpdateViews();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------------------------------------------------------------- backup

    private void exportTo(android.net.Uri uri) {
        try {
            byte[] bytes = Backup.export(this).getBytes("UTF-8");
            java.io.OutputStream os = getContentResolver().openOutputStream(uri, "wt");
            try {
                os.write(bytes);
            } finally {
                os.close();
            }
            message("Settings saved.");
        } catch (Exception e) {
            message("Could not save: " + e.getMessage());
        }
    }

    private void confirmImport(final android.net.Uri uri) {
        final String json;
        try {
            java.io.InputStream in = getContentResolver().openInputStream(uri);
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0 && buf.size() < 2_000_000) buf.write(b, 0, n);
            in.close();
            json = buf.toString("UTF-8");
        } catch (Exception e) {
            message("Could not read the file: " + e.getMessage());
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage("Replace ALL current settings, people and quick-call lists with the ones from this file?")
                .setPositiveButton("Replace", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            int count = Backup.restore(AdminActivity.this, json);
                            // reload editors from the restored settings so onPause doesn't overwrite them
                            homePeople = new PeopleEditor(Prefs.PEOPLE_HOME, Prefs.MAX_PEOPLE, REQ_PICK);
                            quickPeople = new PeopleEditor(Prefs.PEOPLE_QUICK, Prefs.MAX_QUICK, REQ_PICK_QUICK);
                            build();
                            updateAppButtons();
                            message("Restored " + count + " settings.");
                        } catch (Exception e) {
                            message("Could not restore: " + e.getMessage());
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void message(String text) {
        new AlertDialog.Builder(this).setMessage(text).setPositiveButton("OK", null).show();
    }

    // ---------------------------------------------------------------- apps

    private List<ResolveInfo> launchableApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> all = pm.queryIntentActivities(main, 0);
        final java.util.Map<ResolveInfo, String> labels = new java.util.HashMap<ResolveInfo, String>();
        List<ResolveInfo> out = new ArrayList<ResolveInfo>();
        for (ResolveInfo ri : all) {
            if (getPackageName().equals(ri.activityInfo.packageName)) continue;
            labels.put(ri, String.valueOf(ri.loadLabel(pm)));
            out.add(ri);
        }
        final Collator col = Collator.getInstance(new Locale("lt"));
        Collections.sort(out, new Comparator<ResolveInfo>() {
            @Override
            public int compare(ResolveInfo a, ResolveInfo b) {
                return col.compare(labels.get(a), labels.get(b));
            }
        });
        return out;
    }

    private Intent launchIntent(ResolveInfo ri) {
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        i.setClassName(ri.activityInfo.packageName, ri.activityInfo.name);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return i;
    }

    private void toggleApps() {
        appsFilledBySearch = false;
        if (appsBox.getChildCount() > 0) {
            appsBox.removeAllViews();
            return;
        }
        fillApps();
        applyFilter();
    }

    private void fillApps() {
        PackageManager pm = getPackageManager();
        for (final ResolveInfo ri : launchableApps()) {
            Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
            b.setText(ri.loadLabel(pm));
            b.setAllCaps(false);
            b.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Ui.start(AdminActivity.this, launchIntent(ri));
                }
            });
            appsBox.addView(b);
        }
    }

    /** sms = false: Call tile, sms = true: Messages tile. */
    private void chooseApp(final boolean sms) {
        final PackageManager pm = getPackageManager();
        final List<ResolveInfo> apps = launchableApps();
        String[] names = new String[apps.size() + 2];
        names[0] = sms ? "Built-in message reader (big text, read only)" : "Built-in simple phone (contacts, recent calls, keypad)";
        names[1] = sms ? "Auto: default SMS app" : "Auto: True Phone, else phone dialer";
        for (int i = 0; i < apps.size(); i++) names[i + 2] = String.valueOf(apps.get(i).loadLabel(pm));
        new AlertDialog.Builder(this)
                .setTitle(sms ? "Messages tile opens" : "Call tile opens")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String value;
                        if (which == 0) value = Prefs.BUILTIN;
                        else if (which == 1) value = "";
                        else {
                            ResolveInfo ri = apps.get(which - 2);
                            value = ri.activityInfo.packageName + "/" + ri.activityInfo.name;
                        }
                        if (sms) Prefs.smsApp = value;
                        else Prefs.callApp = value;
                        Prefs.save(AdminActivity.this);
                        updateAppButtons();
                    }
                })
                .show();
    }

    // ---------------------------------------------------------------- permissions

    private String photosPermission() {
        return Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES"
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private void requestAllPermissions() {
        requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS, photosPermission(), Manifest.permission.READ_CALL_LOG,
                Manifest.permission.READ_SMS}, REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        Ui.clearPhotoCache();
        updatePermStatus();
        homePeople.build();
        quickPeople.build();
    }

    private boolean has(String perm) {
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private void updatePermStatus() {
        if (permStatus == null) return;
        permStatus.setText("Permissions — camera " + mark(Manifest.permission.CAMERA)
                + "   calls " + mark(Manifest.permission.CALL_PHONE)
                + "   contacts " + mark(Manifest.permission.READ_CONTACTS)
                + "   photos " + mark(photosPermission())
                + "\ncall history " + mark(Manifest.permission.READ_CALL_LOG)
                + (Ui.smsReaderAvailable(this) ? "   SMS " + mark(Manifest.permission.READ_SMS) : "")
                + "\nTap the button below, then Permissions, and allow each one. If one is greyed out "
                + "(Call logs / SMS): go back, tap ⋮ (top right) → Allow restricted settings, then try again. "
                + "Her screens never show permission pop-ups; they just say 'Trūksta leidimo'.");
    }

    private String mark(String perm) {
        return has(perm) ? "✓" : "✗";
    }

    // ---------------------------------------------------------------- small UI helpers

    private interface Setter {
        void set(boolean v);
    }

    private interface IntSetter {
        void set(int v);
    }

    private interface Fmt {
        String f(int v);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private TextView label(String s, float sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(0xFF222222);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private void section(String s) {
        TextView t = label(s, 19, true);
        t.setTextColor(0xFF1565C0);
        t.setPadding(0, dp(22), 0, dp(4));
        t.setTag("section");
        body.addView(t);
    }

    private Button button(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        body.addView(b);
        return b;
    }

    private Button small(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setMinWidth(dp(48));
        b.setMinimumWidth(dp(48));
        return b;
    }

    private void check(String text, boolean value, final Setter s) {
        CheckBox cb = new CheckBox(this);
        cb.setText(text);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        cb.setChecked(value);
        cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean v) {
                s.set(v);
                Prefs.save(AdminActivity.this);
            }
        });
        body.addView(cb);
    }

    private void choiceSlider(final String text, final int[] values, int value, final Fmt fmt, final IntSetter s) {
        int idx = 0;
        for (int i = 0; i < values.length; i++) if (values[i] <= value) idx = i;
        final TextView t = label(text + ": " + fmt.f(values[idx]), 16, false);
        body.addView(t);
        SeekBar sb = new SeekBar(this);
        sb.setMax(values.length - 1);
        sb.setProgress(idx);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int p, boolean fromUser) {
                t.setText(text + ": " + fmt.f(values[p]));
                s.set(values[p]);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                Prefs.save(AdminActivity.this);
            }
        });
        body.addView(sb);
    }

    private void slider(final String text, final int min, int max, final int step, int value,
                        final Fmt fmt, final IntSetter s) {
        final TextView t = label(text + ": " + fmt.f(value), 16, false);
        body.addView(t);
        SeekBar sb = new SeekBar(this);
        sb.setMax((max - min) / step);
        sb.setProgress(Math.max(0, Math.min((max - min) / step, (value - min) / step)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int p, boolean fromUser) {
                int v = min + p * step;
                t.setText(text + ": " + fmt.f(v));
                s.set(v);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                Prefs.save(AdminActivity.this);
            }
        });
        body.addView(sb);
    }

    // ---------------------------------------------------------------- weather place

    private void updateWeatherButton() {
        if (weatherButton == null) return;
        boolean set = Prefs.wxPlace != null && !Prefs.wxPlace.isEmpty();
        weatherButton.setText(set ? "Weather place: " + Prefs.wxPlace : "Weather place: not set (tap to choose)");
    }

    private void chooseWeatherPlace() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("City or village, e.g. Kaunas");
        int p = dp(20);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(p, dp(8), p, 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
                .setTitle("Weather place")
                .setView(box)
                .setPositiveButton("Search", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        searchPlaces(input.getText().toString());
                    }
                })
                .setNeutralButton("Remove", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Prefs.wxPlace = "";
                        Prefs.save(AdminActivity.this);
                        Weather.clear(AdminActivity.this);
                        updateWeatherButton();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void searchPlaces(final String query) {
        if (query.trim().isEmpty()) return;
        weatherButton.setText("Searching…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Weather.Place> found = Weather.geocode(query);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        updateWeatherButton();
                        showPlaces(found);
                    }
                });
            }
        }).start();
    }

    private void showPlaces(final List<Weather.Place> found) {
        if (found.isEmpty()) {
            new AlertDialog.Builder(this).setMessage("Nothing found, or no internet connection.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        String[] names = new String[found.size()];
        for (int i = 0; i < names.length; i++) names[i] = found.get(i).label;
        new AlertDialog.Builder(this)
                .setTitle("Choose the place")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Weather.Place pl = found.get(which);
                        Prefs.wxPlace = pl.label;
                        Prefs.wxLat = pl.lat;
                        Prefs.wxLon = pl.lon;
                        Prefs.save(AdminActivity.this);
                        Weather.clear(AdminActivity.this);
                        updateWeatherButton();
                    }
                })
                .show();
    }

}

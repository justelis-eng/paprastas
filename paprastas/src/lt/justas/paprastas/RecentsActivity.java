package lt.justas.paprastas;

import android.Manifest;
import android.database.Cursor;
import android.provider.CallLog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Recent calls, one row per person (their latest call), newest first. Tap a row to call back. */
public class RecentsActivity extends ListScreen {

    private static final int MAX = 60;     // people shown
    private static final int SCAN = 1000;  // calls read from the log
    private static final int REJECTED_TYPE = 5;   // CallLog.Calls.REJECTED_TYPE (API 24)

    private boolean asked;

    @Override
    String screenTitle() {
        return "Skambučiai";
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        if (!Ui.has(this, Manifest.permission.READ_CALL_LOG)) {
            showMessage("Trūksta leidimo.\nPaprašykite pagalbos.");
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Item> list = query();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        showItems(list);
                        if (list.isEmpty()) showMessage("Skambučių nėra");
                        Prefs.markSeen(RecentsActivity.this, Prefs.SEEN_CALLS);
                    }
                });
            }
        }).start();
    }

    /** All calls with one person, shown as one row at the time of the latest call. */
    private static final class Group {
        String label, number, photo;
        int type;          // latest call
        long date;         // latest call
        int missedRun;     // missed calls since the last answered / made call with this person
        boolean runOpen = true;
        boolean callable;
    }

    private List<Item> query() {
        List<Group> groups = new ArrayList<Group>();
        Map<String, Group> byKey = new HashMap<String, Group>();
        Map<String, String[]> lookups = new HashMap<String, String[]>();
        Cursor c = null;
        try {
            c = getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[]{CallLog.Calls.NUMBER,
                            CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.CACHED_NAME},
                    null, null, CallLog.Calls.DATE + " DESC");
            int scanned = 0;
            while (c != null && c.moveToNext() && scanned++ < SCAN && groups.size() <= MAX) {
                String number = c.getString(0);
                int type = c.getInt(1);
                long date = c.getLong(2);
                String cached = c.getString(3);
                if (type != CallLog.Calls.MISSED_TYPE && type != CallLog.Calls.INCOMING_TYPE
                        && type != CallLog.Calls.OUTGOING_TYPE && type != REJECTED_TYPE) {
                    continue; // voicemail, blocked, etc.
                }

                boolean callable = Ui.isPhoneNumber(number);
                String[] lk = null;
                if (callable) {
                    lk = lookups.get(number);
                    if (lk == null) {
                        lk = Ui.lookup(this, number);
                        lookups.put(number, lk);
                    }
                }
                String name = lk != null && lk[0] != null ? lk[0] : (cached != null && !cached.isEmpty() ? cached : null);
                String key = name != null ? "n:" + name : callable ? "d:" + lastDigits(number) : "unknown";

                Group g = byKey.get(key);
                if (g == null) {
                    if (groups.size() >= MAX) continue;
                    g = new Group();
                    g.label = name != null ? name : (callable ? number : "Nežinomas numeris");
                    g.number = number;
                    g.photo = lk != null ? lk[1] : null;
                    g.callable = callable;
                    g.type = type;
                    g.date = date;
                    byKey.put(key, g);
                    groups.add(g);
                }
                if (g.runOpen) {
                    if (type == CallLog.Calls.MISSED_TYPE) g.missedRun++;
                    else g.runOpen = false;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }

        List<Item> out = new ArrayList<Item>();
        for (final Group g : groups) {
            String icon, what;
            int color;
            if (g.type == CallLog.Calls.MISSED_TYPE) {
                icon = Icons.CALL_MISSED;
                what = g.missedRun > 1 ? Ui.lt(g.missedRun, "praleistas", "praleisti", "praleistų") : "Praleistas";
                color = Ui.RED;
            } else if (g.type == CallLog.Calls.INCOMING_TYPE) {
                icon = Icons.CALL_RECEIVED;
                what = "Skambino jums";
                color = Ui.TEAL;
            } else if (g.type == CallLog.Calls.OUTGOING_TYPE) {
                icon = Icons.CALL_MADE;
                what = "Skambinote jūs";
                color = Ui.BLUE;
            } else {
                icon = Icons.BLOCK;
                what = "Atmestas";
                color = 0xFF6B7385;
            }
            BigButton.Action action = null;
            if (g.callable) {
                action = new BigButton.Action() {
                    @Override
                    public void run() {
                        Ui.dial(RecentsActivity.this, g.label, g.number, g.photo);
                    }
                };
            }
            // the circle shows the call type (missed / received / made), not the contact photo
            out.add(new Item(icon, g.label, what + " · " + Ui.when(g.date), color, action));
        }
        return out;
    }

    /** Same number written as +370 6… or 86…: compare the last 8 digits. */
    private static String lastDigits(String number) {
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < number.length(); i++) {
            char ch = number.charAt(i);
            if (ch >= '0' && ch <= '9') d.append(ch);
        }
        return d.length() > 8 ? d.substring(d.length() - 8) : d.toString();
    }
}

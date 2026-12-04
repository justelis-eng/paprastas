package lt.justas.paprastas;

import android.Manifest;
import android.database.Cursor;
import android.provider.CallLog;

import java.util.ArrayList;
import java.util.List;

/** Recent and missed calls, newest first. Tap a row to call back. */
public class RecentsActivity extends ListScreen {

    private static final int MAX = 60;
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

    private List<Item> query() {
        List<Item> out = new ArrayList<Item>();
        Cursor c = null;
        try {
            c = getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[]{CallLog.Calls.NUMBER,
                            CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.CACHED_NAME},
                    null, null, CallLog.Calls.DATE + " DESC");
            while (c != null && c.moveToNext() && out.size() < MAX) {
                final String number = c.getString(0);
                int type = c.getInt(1);
                long date = c.getLong(2);
                String cached = c.getString(3);

                String icon, what;
                int color;
                if (type == CallLog.Calls.MISSED_TYPE) {
                    icon = Icons.CALL_MISSED;
                    what = "Praleistas";
                    color = Ui.RED;
                } else if (type == CallLog.Calls.INCOMING_TYPE) {
                    icon = Icons.CALL_RECEIVED;
                    what = "Skambino jums";
                    color = Ui.TEAL;
                } else if (type == CallLog.Calls.OUTGOING_TYPE) {
                    icon = Icons.CALL_MADE;
                    what = "Skambinote jūs";
                    color = Ui.BLUE;
                } else if (type == REJECTED_TYPE) {
                    icon = Icons.BLOCK;
                    what = "Atmestas";
                    color = 0xFF6B7385;
                } else {
                    continue; // voicemail, blocked, etc.
                }

                boolean callable = Ui.isPhoneNumber(number);
                String[] lk = callable ? Ui.lookup(this, number) : new String[]{null, null};
                String name = lk[0] != null ? lk[0] : (cached != null && !cached.isEmpty() ? cached : null);
                final String label = name != null ? name : (callable ? number : "Nežinomas numeris");
                final String photo = lk[1];
                BigButton.Action action = null;
                if (callable) {
                    action = new BigButton.Action() {
                        @Override
                        public void run() {
                            Ui.dial(RecentsActivity.this, label, number, photo);
                        }
                    };
                }
                Item it = new Item(icon, label, what + " · " + Ui.when(date), color, action);
                it.photo = photo;
                out.add(it);
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return out;
    }
}

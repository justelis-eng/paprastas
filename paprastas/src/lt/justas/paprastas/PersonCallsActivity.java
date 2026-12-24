package lt.justas.paprastas;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.provider.CallLog;

import java.util.ArrayList;
import java.util.List;

/** All calls with one person (from Skambučiai), newest first, with a big Skambinti button. */
public class PersonCallsActivity extends ListScreen {

    private static final int MAX = 50;     // calls shown
    private static final int SCAN = 1000;  // calls read from the log (same as RecentsActivity)

    /** number = null when it can't be called back (hidden number). */
    static void open(Activity a, String key, String name, String number, String photo) {
        Intent i = new Intent(a, PersonCallsActivity.class);
        i.putExtra("key", key);
        i.putExtra("name", name);
        i.putExtra("number", number);
        i.putExtra("photo", photo);
        a.startActivity(i);
    }

    private String extra(String key) {
        return getIntent().getStringExtra(key);
    }

    @Override
    String screenTitle() {
        return extra("name");
    }

    @Override
    String middleIcon() {
        return Icons.CALL;
    }

    @Override
    String middleLabel() {
        return extra("number") == null ? null : "Skambinti";
    }

    @Override
    int middleColor() {
        return Ui.GREEN;
    }

    @Override
    boolean middleWide() {
        return true;
    }

    @Override
    void onMiddle() {
        Ui.dial(this, extra("name"), extra("number"), extra("photo"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!Ui.has(this, Manifest.permission.READ_CALL_LOG)) {
            showMessage("Trūksta leidimo.\nPaprašykite pagalbos.");
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Item> list = query(extra("key"));
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        showItems(list);
                        if (list.isEmpty()) showMessage("Skambučių nėra");
                    }
                });
            }
        }).start();
    }

    private List<Item> query(String key) {
        List<Item> out = new ArrayList<Item>();
        Cursor c = null;
        try {
            c = getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[]{CallLog.Calls.NUMBER,
                            CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.CACHED_NAME},
                    null, null, CallLog.Calls.DATE + " DESC");
            int scanned = 0;
            while (c != null && c.moveToNext() && scanned++ < SCAN && out.size() < MAX) {
                CallKind kind = CallKind.of(c.getInt(1));
                if (kind == null) continue;
                String number = c.getString(0);
                String cached = c.getString(3);
                String name = Ui.isPhoneNumber(number) ? Ui.lookup(this, number)[0] : null;   // cached lookups
                if (name == null && cached != null && !cached.isEmpty()) name = cached;
                if (!key.equals(CallKind.personKey(name, number))) continue;
                out.add(new Item(kind.icon, kind.what, Ui.when(c.getLong(2)), kind.color, null));
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return out;
    }
}

package lt.justas.paprastas;

import android.Manifest;
import android.content.Context;
import android.database.Cursor;
import android.provider.CallLog;
import android.provider.Telephony;

/** Counts for the home tile badges. Call from a background thread. */
final class Badges {
    private Badges() {}

    /** Missed calls not yet seen (in this app) and still marked new by the phone app. */
    static int missedCalls(Context c) {
        if (!Ui.has(c, Manifest.permission.READ_CALL_LOG)) return 0;
        long seen = Prefs.seen(c, Prefs.SEEN_CALLS);
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[]{CallLog.Calls._ID},
                    CallLog.Calls.TYPE + "=? AND " + CallLog.Calls.NEW + "=1 AND " + CallLog.Calls.DATE + ">?",
                    new String[]{String.valueOf(CallLog.Calls.MISSED_TYPE), String.valueOf(seen)}, null);
            return cur == null ? 0 : cur.getCount();
        } catch (Exception e) {
            return 0;
        } finally {
            if (cur != null) cur.close();
        }
    }

    /** Received texts that are unread and newer than the last look in this app. */
    static int newMessages(Context c) {
        if (!Ui.has(c, Manifest.permission.READ_SMS)) return 0;
        long seen = Prefs.seen(c, Prefs.SEEN_SMS);
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI, new String[]{Telephony.Sms._ID},
                    Telephony.Sms.READ + "=0 AND " + Telephony.Sms.DATE + ">?",
                    new String[]{String.valueOf(seen)}, null);
            return cur == null ? 0 : cur.getCount();
        } catch (Exception e) {
            return 0;
        } finally {
            if (cur != null) cur.close();
        }
    }

    static String missedText(int n) {
        return n <= 0 ? null : Ui.lt(n, "praleistas", "praleisti", "praleistų");
    }

    static String newText(int n) {
        return n <= 0 ? null : Ui.lt(n, "nauja", "naujos", "naujų");
    }
}

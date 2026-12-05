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
            return (cur == null ? 0 : cur.getCount()) + Mms.unreadSince(c, seen);
        } catch (Exception e) {
            return 0;
        } finally {
            if (cur != null) cur.close();
        }
    }

    static final class Missed {
        String number, name, photo;
        long date;
        int count;
    }

    /** Most recent missed call not yet seen, or null. Background thread. */
    static Missed latestMissed(Context c) {
        if (!Ui.has(c, Manifest.permission.READ_CALL_LOG)) return null;
        long seen = Prefs.seen(c, Prefs.SEEN_CALLS);
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.CACHED_NAME},
                    CallLog.Calls.TYPE + "=? AND " + CallLog.Calls.NEW + "=1 AND " + CallLog.Calls.DATE + ">?",
                    new String[]{String.valueOf(CallLog.Calls.MISSED_TYPE), String.valueOf(seen)},
                    CallLog.Calls.DATE + " DESC");
            if (cur == null || !cur.moveToFirst()) return null;
            Missed m = new Missed();
            m.count = cur.getCount();
            m.number = cur.getString(0);
            m.date = cur.getLong(1);
            String cached = cur.getString(2);
            if (Ui.isPhoneNumber(m.number)) {
                String[] lk = Ui.lookup(c, m.number);
                m.name = lk[0];
                m.photo = lk[1];
            }
            if (m.name == null || m.name.isEmpty()) m.name = cached;
            return m;
        } catch (Exception e) {
            return null;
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

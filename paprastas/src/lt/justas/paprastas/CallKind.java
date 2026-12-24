package lt.justas.paprastas;

import android.provider.CallLog;

/** How a call-log entry looks (icon, text, colour), and which person it belongs to. */
final class CallKind {
    private static final int REJECTED_TYPE = 5;   // CallLog.Calls.REJECTED_TYPE (API 24)

    final String icon, what;
    final int color;

    private CallKind(String icon, String what, int color) {
        this.icon = icon;
        this.what = what;
        this.color = color;
    }

    /** null for entries that are not shown (voicemail, blocked, etc.). */
    static CallKind of(int type) {
        switch (type) {
            case CallLog.Calls.MISSED_TYPE:
                return new CallKind(Icons.CALL_MISSED, "Praleistas", Ui.RED);
            case CallLog.Calls.INCOMING_TYPE:
                return new CallKind(Icons.CALL_RECEIVED, "Skambino jums", Ui.TEAL);
            case CallLog.Calls.OUTGOING_TYPE:
                return new CallKind(Icons.CALL_MADE, "Skambinote jūs", Ui.BLUE);
            case REJECTED_TYPE:
                return new CallKind(Icons.BLOCK, "Atmestas", 0xFF6B7385);
            default:
                return null;
        }
    }

    /** Calls with the same key are shown as one person. */
    static String personKey(String name, String number) {
        if (name != null) return "n:" + name;
        return Ui.isPhoneNumber(number) ? "d:" + lastDigits(number) : "unknown";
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

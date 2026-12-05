package lt.justas.paprastas;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Forwards every text she receives to the helper's phone through ntfy (Prefs.forwardSms).
 * Read-only: it does not stop the message reaching her normal messages app.
 */
public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context ctx, Intent i) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(i.getAction())) return;
        Prefs.load(ctx);
        if (!Prefs.forwardSms) return;

        SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(i);
        if (parts == null || parts.length == 0) return;

        // A long text arrives split into parts; join them per sender, in order.
        Map<String, StringBuilder> bySender = new LinkedHashMap<String, StringBuilder>();
        for (SmsMessage p : parts) {
            if (p == null) continue;
            String from = p.getOriginatingAddress();
            if (from == null) from = "";
            StringBuilder b = bySender.get(from);
            if (b == null) {
                b = new StringBuilder();
                bySender.put(from, b);
            }
            String body = p.getMessageBody();
            if (body != null) b.append(body);
        }
        if (bySender.isEmpty()) return;

        final Context c = ctx.getApplicationContext();
        final java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        for (Map.Entry<String, StringBuilder> e : bySender.entrySet()) {
            String from = e.getKey();
            String[] lk = Ui.isPhoneNumber(from) ? Ui.lookup(c, from) : new String[]{null, null};
            String who = lk[0] != null ? lk[0] : (from.isEmpty() ? "?" : from);
            out.add(new String[]{who, e.getValue().toString()});
        }

        final PendingResult pr = goAsync(); // keep the receiver alive during the network call
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    for (String[] m : out) {
                        Alerts.send(c, "SMS from " + m[0], m[1], 4, "email", null, null, true);
                    }
                } catch (Throwable ignored) {
                } finally {
                    pr.finish();
                }
            }
        }).start();
    }
}

package lt.justas.paprastas;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.TelephonyManager;

/** Phone rings / call starts / call ends → show or hide the big call buttons (CallOverlay). */
public class CallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(i.getAction())) return;
        CallOverlay.onState(c, i.getStringExtra(TelephonyManager.EXTRA_STATE),
                i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER));
    }
}

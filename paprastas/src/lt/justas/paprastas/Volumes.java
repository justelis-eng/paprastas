package lt.justas.paprastas;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;

/**
 * Keeps every sound at maximum (helper > Calls switch "Always maximum volume"): ringtone,
 * notifications, media, alarm, calls, system; and the ringer back to normal from vibrate/silent.
 * Run when Home opens, when the screen turns on, hourly (AlertJob), when a call starts,
 * and right after any volume change (e.g. a volume key pressed by the grip).
 */
final class Volumes {
    private static final int[] STREAMS = {AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION,
            AudioManager.STREAM_MUSIC, AudioManager.STREAM_ALARM, AudioManager.STREAM_VOICE_CALL,
            AudioManager.STREAM_SYSTEM};
    private static boolean watching;

    private Volumes() {}

    static void maxAll(Context c) {
        if (!Prefs.maxVolume) return;
        AudioManager am = (AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        try {
            if (am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
                am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
            }
        } catch (Throwable ignored) {
            // silent via Do Not Disturb needs extra access: leave it (the silent alert reports it)
        }
        for (int s : STREAMS) {
            try {
                int max = am.getStreamMaxVolume(s);
                if (am.getStreamVolume(s) < max) am.setStreamVolume(s, max, 0);
            } catch (Throwable ignored) {
            }
        }
    }

    /** Puts the volume back to maximum whenever it changes or the screen turns on (once per process). */
    static void watch(Context ctx) {
        if (watching) return;
        watching = true;
        final Context c = ctx.getApplicationContext();
        IntentFilter f = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");
        f.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
        f.addAction(Intent.ACTION_SCREEN_ON);
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final Runnable restore = new Runnable() {
            @Override
            public void run() {
                Prefs.load(c);
                maxAll(c);
            }
        };
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context x, Intent i) {
                // a moment after the last change (our own changes fire this too, harmlessly)
                h.removeCallbacks(restore);
                h.postDelayed(restore, 400);
            }
        };
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                // registerReceiver(receiver, filter, RECEIVER_EXPORTED): system broadcasts
                Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, int.class)
                        .invoke(c, r, f, 2);
            } else {
                c.registerReceiver(r, f);
            }
        } catch (Throwable t) {
            watching = false;
        }
    }
}

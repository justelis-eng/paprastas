package lt.justas.paprastas;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;

/**
 * Big call buttons drawn on top of True Phone's call screen (True Phone stays the phone app):
 * while it rings  — Atsiliepti / Atmesti;
 * during a call   — Baigti (and the call volume goes to maximum).
 * True Phone's own screen above still shows who is calling.
 * Driven by CallReceiver (phone state). Needs "Appear on top", READ_PHONE_STATE and ANSWER_PHONE_CALLS.
 */
final class CallOverlay {
    private static final int TYPE_APPLICATION_OVERLAY = 2038; // API 26

    private static View panel;
    private static String shown;          // "ring|<number>" or "call|<number>"
    private static String ringingNumber;  // the call that rang, so its name stays during the call
    private static String dialedNumber;   // set when Paprastas starts a call
    private static long dialedAt;
    private static long answeredAt;       // when Atsiliepti was tapped

    private CallOverlay() {}

    /** Paprastas started a call to this number (the phone state broadcast may not say). */
    static void noteDialed(String number) {
        dialedNumber = number;
        dialedAt = SystemClock.elapsedRealtime();
    }

    static boolean permitted(Context c) {
        return Settings.canDrawOverlays(c)
                && Ui.has(c, android.Manifest.permission.READ_PHONE_STATE)
                && Ui.has(c, "android.permission.ANSWER_PHONE_CALLS");
    }

    static void onState(Context ctx, String state, String number) {
        Context c = ctx.getApplicationContext();
        if (state == null) return;
        if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            hide(c);
            ringingNumber = null;
            handler.removeCallbacksAndMessages(null);
            maxVolumeFor = 0;
            return;
        }
        Prefs.load(c);
        if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state) && Prefs.callMaxVolume) maxVolumeSoon(c);
        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) Volumes.maxAll(c); // ring loud
        Volumes.watch(c);
        if (!Prefs.callButtons || !Settings.canDrawOverlays(c)) return;
        if (number != null && number.isEmpty()) number = null;
        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            if (number != null) ringingNumber = number;
            show(c, true, ringingNumber);
        } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
            String n = number;
            if (n == null) n = ringingNumber;
            if (n == null && dialedNumber != null && SystemClock.elapsedRealtime() - dialedAt < 60000) n = dialedNumber;
            show(c, false, n);
        }
    }

    private static void show(final Context c, boolean ringing, String number) {
        // Only the kind of panel matters: the phone sends the state twice (without and with the
        // number), and rebuilding the panel the second time could swallow her first tap.
        String key = ringing ? "ring" : "call";
        if (panel != null && key.equals(shown)) return;
        hide(c);

        int edge = Ui.dp(c, Math.max(16, Prefs.edgeDp));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF20B0E14);
        float r = Ui.dp(c, 30);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        col.setBackground(bg);
        if (ringing) {
            col.setPadding(edge, Ui.dp(c, 18), edge, edge);
        } else {
            // During a call the panel covers True Phone's buttons (Sulaikyti, Nutildyti,
            // Garsiakalbis, Klaviatūra, its end-call button): only Baigti is left to press.
            // Height is set in the helper (Calls) to match True Phone's layout on this phone.
            col.setPadding(edge, Ui.dp(c, 16), edge, Ui.dp(c, 8));
        }

        if (ringing) {
            // Full-width buttons, one above the other: Atmesti, then the biggest one, Atsiliepti,
            // at the bottom where the thumb is.
            BigButton reject = new BigButton(c).set(Icons.CALL_END, "Atmesti", Ui.RED, Color.WHITE)
                    .sizes(40, 30).inline(true);
            reject.onTap(new BigButton.Action() {
                @Override
                public void run() {
                    telecom(c, "endCall");
                }
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, Ui.dp(c, 90));
            col.addView(reject, rl);

            BigButton answer = new BigButton(c).set(Icons.CALL, "Atsiliepti", Ui.GREEN, Color.WHITE).sizes(60, 36);
            answer.onTap(new BigButton.Action() {
                @Override
                public void run() {
                    answeredAt = SystemClock.elapsedRealtime();
                    telecom(c, "acceptRingingCall");
                }
            });
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, Ui.dp(c, 150));
            al.topMargin = Ui.dp(c, 24);
            col.addView(answer, al);
        } else {
            BigButton end = new BigButton(c).set(Icons.CALL_END, "Baigti", Ui.RED, Color.WHITE).sizes(100, 60);
            end.onTap(new BigButton.Action() {
                @Override
                public void run() {
                    // Baigti sits where Atsiliepti was: a second tap meant for Atsiliepti must not hang up
                    if (SystemClock.elapsedRealtime() - answeredAt < 2000) return;
                    telecom(c, "endCall");
                }
            });
            LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, 0, 1f); // fills the panel
            col.addView(end, el);
        }

        WindowManager.LayoutParams wp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        wp.gravity = Gravity.BOTTOM;
        if (!ringing) {
            // About half the screen: from the bottom up to the caller's photo (helper > Calls)
            android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
            ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
            wp.height = Math.max(Ui.dp(c, 120), dm.heightPixels * Math.max(10, Math.min(80, Prefs.endBarPct)) / 100);
        }
        try {
            ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).addView(col, wp);
            panel = col;
            shown = key;
        } catch (Throwable t) {
            panel = null;
            shown = null;
        }
    }

    static void hide(Context c) {
        if (panel == null) return;
        try {
            ((WindowManager) c.getApplicationContext().getSystemService(Context.WINDOW_SERVICE)).removeView(panel);
        } catch (Throwable ignored) {
        }
        panel = null;
        shown = null;
    }

    /**
     * TelecomManager.acceptRingingCall() / endCall() (API 26 / 28, called by name).
     * If the phone ignored it (endCall says false, or it is still ringing after answering),
     * try again shortly, so one tap is always enough.
     */
    private static void telecom(final Context c, final String method) {
        telecom(c, method, 2);
    }

    private static void telecom(final Context c, final String method, final int retries) {
        boolean done;
        try {
            Object tm = c.getSystemService(Context.TELECOM_SERVICE);
            Object r = tm.getClass().getMethod(method).invoke(tm);
            done = !(r instanceof Boolean) || (Boolean) r;
        } catch (Throwable t) {
            android.widget.Toast.makeText(c, "Nepavyko. Paprašykite pagalbos.", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        if (retries <= 0) return;
        final boolean answering = "acceptRingingCall".equals(method);
        if (!done || answering) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (answering && !stillRinging(c)) return; // answered: nothing to repeat
                    telecom(c, method, retries - 1);
                }
            }, 600);
        }
    }

    private static boolean stillRinging(Context c) {
        try {
            TelephonyManager t = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
            return t.getCallState() == TelephonyManager.CALL_STATE_RINGING;
        } catch (Throwable e) {
            return false;
        }
    }

    private static final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private static long maxVolumeFor;   // call (OFFHOOK time) the volume was raised for

    /**
     * Call volume to maximum. Set again a little later too: True Phone switches to the
     * loudspeaker after the call starts, and the speaker has its own volume.
     */
    private static void maxVolumeSoon(final Context c) {
        long now = SystemClock.elapsedRealtime();
        if (now - maxVolumeFor < 10000) return; // same call (the state is often sent twice)
        maxVolumeFor = now;
        for (long delay : new long[]{0, 1500, 4000, 9000}) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                        int max = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL);
                        if (am.getStreamVolume(AudioManager.STREAM_VOICE_CALL) < max) {
                            am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, max, 0);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }, delay);
        }
    }
}

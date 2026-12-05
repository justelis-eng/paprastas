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
import android.widget.TextView;

/**
 * Big call buttons drawn on top of True Phone's call screen (True Phone stays the phone app):
 * while it rings  — who is calling, Atsiliepti / Atmesti;
 * during a call   — who you talk to, Tyliau / Garsiau, Baigti.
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
            return;
        }
        Prefs.load(c);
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
        String key = (ringing ? "ring|" : "call|") + (number == null ? "" : number);
        if (panel != null && key.equals(shown)) return;
        hide(c);

        String who = null;
        String photo = null;
        if (number != null) {
            String[] lk = Ui.lookup(c, number);
            who = lk[0] != null ? lk[0] : number;
            photo = lk[1];
        }

        int edge = Ui.dp(c, Math.max(16, Prefs.edgeDp));
        int gap = Ui.dp(c, 14);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(edge, Ui.dp(c, 18), edge, edge);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF20B0E14);
        float r = Ui.dp(c, 30);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        col.setBackground(bg);

        // Who
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        if (who != null) {
            int size = Ui.dp(c, 56);
            android.widget.ImageView iv = new android.widget.ImageView(c);
            iv.setImageBitmap(Ui.avatar(c, Ui.contactPhoto(c, photo), who, size));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(size, size);
            ip.rightMargin = Ui.dp(c, 14);
            head.addView(iv, ip);
        }
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView what = Ui.text(c, ringing ? "Skambina" : "Pokalbis", 20, 0xFFAAB3C2, false);
        what.setGravity(Gravity.START);
        texts.addView(what);
        if (who != null) {
            FitText name = new FitText(c, 32, 18, Color.WHITE, true);
            name.setGravity(Gravity.START);
            name.setText(who);
            texts.addView(name);
        }
        head.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(head, new LinearLayout.LayoutParams(-1, -2));

        if (ringing) {
            // Full-width buttons, one above the other: Atmesti, then the biggest one, Atsiliepti,
            // at the bottom where the thumb is.
            BigButton reject = new BigButton(c).set(Icons.CALL_END, "Atmesti", Ui.RED, Color.WHITE)
                    .sizes(44, 32).inline(true);
            reject.onTap(new BigButton.Action() {
                @Override
                public void run() {
                    telecom(c, "endCall");
                }
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, Ui.dp(c, 110));
            rl.topMargin = gap;
            col.addView(reject, rl);

            BigButton answer = new BigButton(c).set(Icons.CALL, "Atsiliepti", Ui.GREEN, Color.WHITE).sizes(72, 46);
            answer.onTap(new BigButton.Action() {
                @Override
                public void run() {
                    answeredAt = SystemClock.elapsedRealtime();
                    telecom(c, "acceptRingingCall");
                }
            });
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, Ui.dp(c, 210));
            al.topMargin = Ui.dp(c, 28);
            col.addView(answer, al);
        } else {
            LinearLayout vol = new LinearLayout(c);
            vol.setOrientation(LinearLayout.HORIZONTAL);
            BigButton quieter = new BigButton(c).set(Icons.REMOVE, "Tyliau", 0xFF2E3647, Color.WHITE)
                    .sizes(34, 26).inline(true);
            quieter.onTap(new BigButton.Action() {
                @Override
                public void run() {
                    volume(c, AudioManager.ADJUST_LOWER);
                }
            });
            BigButton louder = new BigButton(c).set(Icons.ADD, "Garsiau", 0xFF2E3647, Color.WHITE)
                    .sizes(34, 26).inline(true);
            louder.onTap(new BigButton.Action() {
                @Override
                public void run() {
                    volume(c, AudioManager.ADJUST_RAISE);
                }
            });
            vol.addView(quieter, new LinearLayout.LayoutParams(0, -1, 1f));
            LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, -1, 1f);
            vp.leftMargin = Ui.dp(c, 12);
            vol.addView(louder, vp);
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-1, Ui.dp(c, 80));
            vl.topMargin = gap;
            col.addView(vol, vl);
            BigButton.matchLabels(quieter, louder);

            // Biggest button at the bottom
            BigButton end = new BigButton(c).set(Icons.CALL_END, "Baigti", Ui.RED, Color.WHITE).sizes(80, 50);
            end.onTap(new BigButton.Action() {
                @Override
                public void run() {
                    // Baigti sits where Atsiliepti was: a second tap meant for Atsiliepti must not hang up
                    if (SystemClock.elapsedRealtime() - answeredAt < 2000) return;
                    telecom(c, "endCall");
                }
            });
            LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, Ui.dp(c, 220));
            el.topMargin = Ui.dp(c, 28); // room between Garsiau and Baigti
            col.addView(end, el);
        }

        WindowManager.LayoutParams wp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        wp.gravity = Gravity.BOTTOM;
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

    /** TelecomManager.acceptRingingCall() / endCall() (API 26 / 28, called by name). */
    private static void telecom(Context c, String method) {
        try {
            Object tm = c.getSystemService(Context.TELECOM_SERVICE);
            tm.getClass().getMethod(method).invoke(tm);
        } catch (Throwable t) {
            android.widget.Toast.makeText(c, "Nepavyko. Paprašykite pagalbos.", android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private static void volume(Context c, int direction) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            am.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, direction, AudioManager.FLAG_SHOW_UI);
        } catch (Throwable ignored) {
        }
    }
}

package lt.justas.paprastas;

import android.Manifest;
import android.app.Activity;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Telephony;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Read-only text messages: one at a time, newest first, big text that shrinks only as much as
 * needed to fit. Messages stay in the phone's normal messages app; nothing is changed or deleted.
 */
public class MessagesActivity extends Activity {

    private static final int MAX = 300;

    private static final class Msg {
        String address, body;
        long date;
        boolean isNew;
    }

    private List<Msg> msgs = new ArrayList<Msg>();
    private int index;
    private boolean asked, loaded;

    private TextView sender, meta, body, message;
    private FrameLayout bodyBox;
    private android.widget.ScrollView bodyScroll;
    private BigButton newer, older, callBack;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.load(this);

        FrameLayout root = Ui.root(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int edge = Ui.dp(this, Prefs.edgeDp);
        int gap = Ui.dp(this, 10);
        col.setPadding(edge, Ui.dp(this, 24), edge, edge);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        sender = new FitText(this, 30, 18, Theme.text, true);
        sender.setGravity(android.view.Gravity.CENTER);
        sender.setSingleLine(true);
        sender.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(sender, new LinearLayout.LayoutParams(-1, -2));
        // one line always, so the message box below never changes height
        meta = new FitText(this, 19, 12, Theme.text2, false);
        meta.setGravity(android.view.Gravity.CENTER);
        col.addView(meta, new LinearLayout.LayoutParams(-1, -2));

        bodyBox = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Theme.surface);
        bg.setCornerRadius(Ui.dp(this, 22));
        if (!Theme.dark) bg.setStroke(Ui.dp(this, 1), Theme.border);
        bodyBox.setBackground(bg);
        int bp = Ui.dp(this, 16);
        bodyBox.setPadding(bp, bp, bp, bp);
        body = new TextView(this);
        body.setTextColor(Theme.text);
        body.setGravity(Gravity.TOP | Gravity.START);
        body.setIncludeFontPadding(false);
        body.setLineSpacing(0, 1.1f);
        // Text is sized to fit the box (fitBody); scrolling is only a last resort for very long ones
        bodyScroll = new android.widget.ScrollView(this);
        bodyScroll.setVerticalScrollBarEnabled(true);
        bodyScroll.addView(body, new FrameLayout.LayoutParams(-1, -2));
        bodyBox.addView(bodyScroll, new FrameLayout.LayoutParams(-1, -1));
        bodyBox.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (r - l != or - ol || b - t != ob - ot) {
                    v.post(new Runnable() {
                        @Override
                        public void run() {
                            fitBody();
                        }
                    });
                }
            }
        });
        message = Ui.text(this, "", 28, Theme.text, true);
        message.setVisibility(View.GONE);
        bodyBox.addView(message, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, 0, 1f);
        blp.topMargin = gap;
        col.addView(bodyBox, blp);

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        newer = new BigButton(this).set(Icons.CHEVRON_LEFT, "Naujesnė", Ui.GREY, Color.WHITE).sizes(44, 24);
        newer.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (index > 0) {
                    index--;
                    show();
                }
            }
        });
        older = new BigButton(this).set(Icons.CHEVRON_RIGHT, "Senesnė", Ui.GREY, Color.WHITE).sizes(44, 24);
        older.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (index < msgs.size() - 1) {
                    index++;
                    show();
                }
            }
        });
        nav.addView(newer, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(0, -1, 1f);
        op.leftMargin = gap;
        nav.addView(older, op);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, Ui.dp(this, 110));
        np.topMargin = Ui.dp(this, 14);
        col.addView(nav, np);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        callBack = new BigButton(this).set(Icons.CALL, "Skambinti", Ui.GREEN, Color.WHITE).sizes(36, 24).inline(true);
        callBack.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (index >= msgs.size()) return;
                Msg m = msgs.get(index);
                String[] lk = Ui.lookup(MessagesActivity.this, m.address);
                Ui.dial(MessagesActivity.this, lk[0], m.address, lk[1]);
            }
        });
        BigButton back = new BigButton(this).set(Icons.ARROW_BACK, "Grįžti", Ui.GREY, Color.WHITE).sizes(30, 24).inline(true);
        back.onTap(new BigButton.Action() {
            @Override
            public void run() {
                finish();
            }
        });
        bottom.addView(callBack, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(0, -1, 1f);
        kp.leftMargin = gap;
        bottom.addView(back, kp);
        LinearLayout.LayoutParams bottomP = new LinearLayout.LayoutParams(-1, Ui.dp(this, 90));
        bottomP.topMargin = gap;
        col.addView(bottom, bottomP);

        BigButton.matchLabels(newer, older);
        BigButton.matchLabels(callBack, back);

        setContentView(root);
        newer.setEnabled(false);
        older.setEnabled(false);
        callBack.setEnabled(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.immersive(this);
        if (!loaded) load();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.immersive(this);
    }

    private void load() {
        if (!Ui.has(this, Manifest.permission.READ_SMS)) {
            showMessage("Trūksta leidimo.\nPaprašykite pagalbos.");
            return;
        }
        loaded = true;
        showMessage("…");
        final long seenBefore = Prefs.seen(this, Prefs.SEEN_SMS);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Msg> list = new ArrayList<Msg>();
                Cursor c = null;
                try {
                    c = getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI, new String[]{
                                    Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.READ},
                            null, null, Telephony.Sms.DATE + " DESC");
                    while (c != null && c.moveToNext() && list.size() < MAX) {
                        Msg m = new Msg();
                        m.address = c.getString(0);
                        m.body = c.getString(1) == null ? "" : c.getString(1);
                        m.date = c.getLong(2);
                        m.isNew = c.getInt(3) == 0 && m.date > seenBefore;
                        list.add(m);
                    }
                } catch (Exception ignored) {
                } finally {
                    if (c != null) c.close();
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        msgs = list;
                        index = 0;
                        show();
                        Prefs.markSeen(MessagesActivity.this, Prefs.SEEN_SMS);
                    }
                });
            }
        }).start();
    }

    private void show() {
        if (msgs.isEmpty()) {
            sender.setText("");
            meta.setText("");
            body.setText("");
            newer.setEnabled(false);
            older.setEnabled(false);
            callBack.setEnabled(false);
            showMessage("Žinučių nėra");
            return;
        }
        message.setVisibility(View.GONE);
        Msg m = msgs.get(index);
        String[] lk = Ui.isPhoneNumber(m.address) ? Ui.lookup(this, m.address) : new String[]{null, null};
        sender.setText(lk[0] != null ? lk[0] : (m.address == null ? "" : m.address));
        String info = Ui.when(m.date) + "  ·  " + (index + 1) + " iš " + msgs.size();
        if (m.isNew) {
            meta.setText(Icons.styled(this, Icons.NOTIFICATIONS + " NAUJA  ·  " + info));
            meta.setTextColor(Theme.dark ? Ui.YELLOW : Ui.ORANGE);
        } else {
            meta.setText(info);
            meta.setTextColor(Theme.text2);
        }
        body.setText(m.body);
        fitBody();
        newer.setEnabled(index > 0);
        older.setEnabled(index < msgs.size() - 1);
        callBack.setEnabled(Ui.isPhoneNumber(m.address));
    }

    /** Biggest text size (34 → 14) at which the whole message fits without scrolling. */
    private void fitBody() {
        final int w = bodyBox.getWidth() - bodyBox.getPaddingLeft() - bodyBox.getPaddingRight();
        final int h = bodyBox.getHeight() - bodyBox.getPaddingTop() - bodyBox.getPaddingBottom();
        if (w <= 0 || h <= 0) return; // the layout listener calls again once the box has a size
        float d = getResources().getDisplayMetrics().density;
        float scale = Prefs.textScale / 100f;
        TextPaint tp = new TextPaint(body.getPaint());
        CharSequence text = body.getText();
        float size = 34 * scale;
        while (size > 14) {
            tp.setTextSize(size * d);
            // same line breaking as the TextView itself, and a little spare room
            StaticLayout sl = StaticLayout.Builder.obtain(text, 0, text.length(), tp, w)
                    .setLineSpacing(0f, 1.1f)
                    .setIncludePad(false)
                    .setBreakStrategy(body.getBreakStrategy())
                    .setHyphenationFrequency(body.getHyphenationFrequency())
                    .build();
            if (sl.getHeight() <= h * 0.96f) break;
            size -= 1;
        }
        body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.max(size, 14));
        bodyScroll.scrollTo(0, 0);
    }

    private void showMessage(String s) {
        message.setText(s);
        message.setVisibility(View.VISIBLE);
    }
}

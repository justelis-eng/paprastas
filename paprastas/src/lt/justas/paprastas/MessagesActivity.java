package lt.justas.paprastas;

import android.Manifest;
import android.app.Activity;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.content.Intent;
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
        // picture message (MMS)
        List<android.net.Uri> images = new ArrayList<android.net.Uri>();
        List<String> imageTypes = new ArrayList<String>();
        boolean saved;
    }

    private List<Msg> msgs = new ArrayList<Msg>();
    private int index;
    private boolean asked, loaded;

    private TextView sender, meta, body, message;
    private FrameLayout bodyBox;
    private android.widget.ScrollView bodyScroll;
    private LinearLayout bodyContent, imageBox;
    private BigButton save;
    private BigButton newer, older, callBack, reply;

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
        bodyContent = new LinearLayout(this);
        bodyContent.setOrientation(LinearLayout.VERTICAL);
        imageBox = new LinearLayout(this);
        imageBox.setOrientation(LinearLayout.VERTICAL);
        bodyContent.addView(imageBox, new LinearLayout.LayoutParams(-1, -2));
        bodyContent.addView(body, new LinearLayout.LayoutParams(-1, -2));
        bodyScroll.addView(bodyContent, new FrameLayout.LayoutParams(-1, -2));
        bodyBox.addView(bodyScroll, new FrameLayout.LayoutParams(-1, -1));
        // Picture messages: save the pictures to her photos
        save = new BigButton(this).set(Icons.PHOTO_LIBRARY, "Išsaugoti nuotrauką", Ui.PURPLE, Color.WHITE)
                .sizes(30, 24).inline(true);
        save.onTap(new BigButton.Action() {
            @Override
            public void run() {
                saveImages();
            }
        });
        save.setVisibility(View.GONE);
        bodyBox.addView(save, new FrameLayout.LayoutParams(-1, Ui.dp(this, 64), Gravity.BOTTOM));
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
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, Ui.dp(this, 96));
        np.topMargin = Ui.dp(this, 14);
        col.addView(nav, np);

        // Atsakyti | Skambinti
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        reply = new BigButton(this).set(Icons.CHAT, "Atsakyti", Ui.ORANGE, Color.WHITE).sizes(36, 26).inline(true);
        reply.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (index >= msgs.size()) return;
                replyTo(msgs.get(index).address);
            }
        });
        callBack = new BigButton(this).set(Icons.CALL, "Skambinti", Ui.GREEN, Color.WHITE).sizes(36, 26).inline(true);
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
        actions.addView(reply, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(0, -1, 1f);
        kp.leftMargin = gap;
        actions.addView(callBack, kp);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, Ui.dp(this, 80));
        ap.topMargin = gap;
        col.addView(actions, ap);
        LinearLayout.LayoutParams backP = new LinearLayout.LayoutParams(-1, Ui.dp(this, 66));
        backP.topMargin = gap;
        col.addView(back, backP);

        BigButton.matchLabels(newer, older);
        BigButton.matchLabels(reply, callBack);

        setContentView(root);
        newer.setEnabled(false);
        older.setEnabled(false);
        callBack.setEnabled(false);
        reply.setEnabled(false);
    }

    private android.graphics.Bitmap decode(android.net.Uri u, int maxW) {
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            java.io.InputStream in = getContentResolver().openInputStream(u);
            android.graphics.BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            int sample = 1;
            while (o.outWidth / (sample * 2) >= maxW) sample *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            in = getContentResolver().openInputStream(u);
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private void showSaved(boolean saved) {
        if (saved) save.set(Icons.CHECK, "Išsaugota", 0xFF6B7385, Color.WHITE);
        else save.set(Icons.PHOTO_LIBRARY, "Išsaugoti nuotrauką", Ui.PURPLE, Color.WHITE);
    }

    /** Copies the pictures of the shown message into her photos (Nuotraukos). */
    private void saveImages() {
        if (index >= msgs.size()) return;
        final Msg m = msgs.get(index);
        if (m.images.isEmpty() || m.saved) return;
        save.set(Icons.PHOTO_LIBRARY, "Saugoma…", Ui.PURPLE, Color.WHITE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = true;
                for (int i = 0; i < m.images.size(); i++) {
                    ok &= Mms.saveImage(getApplicationContext(), m.images.get(i), m.imageTypes.get(i), m.date, i + 1);
                }
                final boolean done = ok;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        m.saved = done;
                        if (isDestroyed() || index >= msgs.size() || msgs.get(index) != m) return;
                        if (done) showSaved(true);
                        else save.set(Icons.WARNING, "Nepavyko", Ui.RED, Color.WHITE);
                    }
                });
            }
        }).start();
    }

    /** Opens the phone's messages app on a new message to this number (she types and sends there). */
    private void replyTo(String number) {
        Intent i = new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + android.net.Uri.encode(number)));
        String pkg = android.provider.Telephony.Sms.getDefaultSmsPackage(this);
        if (pkg != null) i.setPackage(pkg);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!Ui.start(this, i)) {
            i.setPackage(null);
            Ui.start(this, i);
        }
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
                // picture messages (MMS), merged in by date
                for (Mms.Message mm : Mms.inbox(MessagesActivity.this, 60)) {
                    Msg m = new Msg();
                    m.address = mm.address;
                    m.body = mm.text;
                    m.date = mm.date;
                    m.isNew = !mm.read && m.date > seenBefore;
                    m.images.addAll(mm.images);
                    m.imageTypes.addAll(mm.imageTypes);
                    list.add(m);
                }
                java.util.Collections.sort(list, new java.util.Comparator<Msg>() {
                    @Override
                    public int compare(Msg a, Msg b) {
                        return a.date == b.date ? 0 : a.date > b.date ? -1 : 1;
                    }
                });
                while (list.size() > MAX) list.remove(list.size() - 1);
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
            reply.setEnabled(false);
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
        body.setVisibility(m.body.isEmpty() && !m.images.isEmpty() ? View.GONE : View.VISIBLE);
        imageBox.removeAllViews();
        int boxW = Math.max(Ui.dp(this, 200), bodyBox.getWidth());
        for (android.net.Uri u : m.images) {
            android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            iv.setImageBitmap(decode(u, boxW));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, Ui.dp(this, 200));
            ip.bottomMargin = Ui.dp(this, 10);
            imageBox.addView(iv, ip);
        }
        save.setVisibility(m.images.isEmpty() ? View.GONE : View.VISIBLE);
        showSaved(m.saved);
        fitBody();
        newer.setEnabled(index > 0);
        older.setEnabled(index < msgs.size() - 1);
        callBack.setEnabled(Ui.isPhoneNumber(m.address));
        reply.setEnabled(Ui.isPhoneNumber(m.address));
    }

    /** Biggest text size (34 → 14) at which the whole message fits without scrolling. */
    private void fitBody() {
        final int w = bodyBox.getWidth() - bodyBox.getPaddingLeft() - bodyBox.getPaddingRight();
        final int boxH = bodyBox.getHeight() - bodyBox.getPaddingTop() - bodyBox.getPaddingBottom();
        if (w <= 0 || boxH <= 0) return; // the layout listener calls again once the box has a size
        int h = boxH;
        if (imageBox.getChildCount() > 0) {
            // pictures on top (60 % of the box, or all of it without text), "Išsaugoti" at the bottom
            int saveH = Ui.dp(this, 64 + 10);
            bodyContent.setPadding(0, 0, 0, saveH);
            int avail = boxH - saveH;
            boolean noText = body.getVisibility() != View.VISIBLE;
            int imgH = noText ? avail - Ui.dp(this, 10) : avail * 6 / 10;
            for (int i = 0; i < imageBox.getChildCount(); i++) {
                imageBox.getChildAt(i).getLayoutParams().height = Math.max(Ui.dp(this, 80), imgH);
            }
            imageBox.requestLayout();
            h = Math.max(Ui.dp(this, 60), avail - imgH - Ui.dp(this, 10));
        } else {
            bodyContent.setPadding(0, 0, 0, 0);
        }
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

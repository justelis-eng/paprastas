package lt.justas.paprastas;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** "Skambinti <name>?" with huge TAIP / NE buttons. Closes by itself after 20 s. */
public class ConfirmCallActivity extends Activity {

    private final Handler handler = new Handler();
    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.load(this);
        final String name = getIntent().getStringExtra("name");
        final String number = getIntent().getStringExtra("number");
        String photoUri = getIntent().getStringExtra("photo");

        FrameLayout root = Ui.root(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int edge = Ui.dp(this, Prefs.edgeDp);
        col.setPadding(edge, Ui.dp(this, 36), edge, edge);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        col.addView(Ui.text(this, "Skambinti?", 34, 0xFFDDDDDD, false));

        Bitmap photo = Ui.contactPhoto(this, photoUri);
        if (photo != null) {
            int size = Ui.dp(this, 130);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(Ui.circle(photo, size));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.topMargin = Ui.dp(this, 12);
            col.addView(iv, lp);
        }

        TextView nameView = Ui.text(this, name == null ? "" : name, 44, Color.WHITE, true);
        nameView.setMaxLines(2);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = Ui.dp(this, 8);
        np.bottomMargin = Ui.dp(this, 20);
        col.addView(nameView, np);

        BigButton yes = new BigButton(this).set("📞", "TAIP", Ui.GREEN, Color.WHITE).sizes(64, 56);
        yes.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (getIntent().getBooleanExtra("markMissed", false)) {
                    Prefs.markSeen(ConfirmCallActivity.this, Prefs.SEEN_CALLS);
                }
                if (number != null && !number.isEmpty()) Ui.call(ConfirmCallActivity.this, number);
                finish();
            }
        });
        col.addView(yes, new LinearLayout.LayoutParams(-1, 0, 1f));

        BigButton no = new BigButton(this).set("❌", "NE", Ui.RED, Color.WHITE).sizes(56, 56);
        no.onTap(new BigButton.Action() {
            @Override
            public void run() {
                finish();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
        lp.topMargin = Ui.dp(this, 20);
        col.addView(no, lp);

        setContentView(root);
        handler.postDelayed(timeout, 20000);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.immersive(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.immersive(this);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(timeout);
        super.onDestroy();
    }
}

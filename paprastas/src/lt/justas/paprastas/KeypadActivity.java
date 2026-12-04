package lt.justas.paprastas;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Big number keypad. The call itself goes through the phone app (True Phone). */
public class KeypadActivity extends Activity {

    private static final String[][] KEYS = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"+", "0", "⌫"}};

    private final StringBuilder digits = new StringBuilder();
    private TextView display;
    private BigButton callButton;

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

        display = new FitText(this, 40, 22, Theme.text, true);
        display.setGravity(android.view.Gravity.CENTER);
        display.setSingleLine(true);
        display.setEllipsize(TextUtils.TruncateAt.START);
        col.addView(display, new LinearLayout.LayoutParams(-1, Ui.dp(this, 72)));

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (String[] keyRow : KEYS) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1f);
            rp.topMargin = gap;
            grid.addView(row, rp);
            for (int i = 0; i < keyRow.length; i++) {
                final String k = keyRow[i];
                boolean del = "⌫".equals(k);
                BigButton b = new BigButton(this).set(del ? Icons.BACKSPACE : null, del ? null : k, Ui.GREY, Color.WHITE)
                        .sizes(40, 46).inline(true);
                b.onTap(new BigButton.Action() {
                    @Override
                    public void run() {
                        press(k);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
                if (i > 0) lp.leftMargin = gap;
                row.addView(b, lp);
            }
        }
        col.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));

        callButton = new BigButton(this).set(Icons.CALL, "Skambinti", Ui.GREEN, Color.WHITE).sizes(40, 30).inline(true);
        callButton.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (digits.length() >= 3) Ui.dial(KeypadActivity.this, null, digits.toString(), null);
            }
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 96));
        cp.topMargin = Ui.dp(this, 14);
        col.addView(callButton, cp);

        BigButton back = new BigButton(this).set(Icons.ARROW_BACK, "Grįžti", Ui.GREY, Color.WHITE).inline(true);
        back.onTap(new BigButton.Action() {
            @Override
            public void run() {
                finish();
            }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 76));
        bp.topMargin = gap;
        col.addView(back, bp);

        setContentView(root);
        update();
    }

    private void press(String k) {
        if ("⌫".equals(k)) {
            if (digits.length() > 0) digits.deleteCharAt(digits.length() - 1);
        } else if ("+".equals(k)) {
            if (digits.length() == 0) digits.append('+');
        } else if (digits.length() < 20) {
            digits.append(k);
        }
        update();
    }

    private void update() {
        if (digits.length() == 0) {
            display.setText("Įveskite numerį");
            display.setTextColor(Theme.text2);
        } else {
            display.setText(digits);
            display.setTextColor(Theme.text);
        }
        callButton.setEnabled(digits.length() >= 3);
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
}

package lt.justas.paprastas;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Big letter grid: jump the contact list to names starting with that letter. */
public class LetterActivity extends Activity {

    private static final int COLS = 4;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.load(this);
        String[] letters = getIntent().getStringArrayExtra("letters");
        if (letters == null) letters = new String[0];

        FrameLayout root = Ui.root(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int edge = Ui.dp(this, Prefs.edgeDp);
        int gap = Ui.dp(this, 10);
        col.setPadding(edge, Ui.dp(this, 24), edge, edge);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        col.addView(Ui.text(this, "Pasirinkite raidę", 28, Theme.text, true), new LinearLayout.LayoutParams(-1, -2));

        int rows = Math.max(1, (letters.length + COLS - 1) / COLS);
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1f);
            rp.topMargin = gap;
            col.addView(row, rp);
            for (int c = 0; c < COLS; c++) {
                int i = r * COLS + c;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
                if (c > 0) lp.leftMargin = gap;
                if (i < letters.length) {
                    final String l = letters[i];
                    BigButton b = new BigButton(this).set(null, l, Ui.GREY, Color.WHITE).sizes(0, 40).inline(true);
                    b.onTap(new BigButton.Action() {
                        @Override
                        public void run() {
                            setResult(RESULT_OK, new Intent().putExtra("letter", l));
                            finish();
                        }
                    });
                    row.addView(b, lp);
                } else {
                    row.addView(new View(this), lp);
                }
            }
        }

        BigButton back = new BigButton(this).set(Icons.ARROW_BACK, "Grįžti", Ui.GREY, Color.WHITE).inline(true);
        back.onTap(new BigButton.Action() {
            @Override
            public void run() {
                finish();
            }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 76));
        bp.topMargin = Ui.dp(this, 14);
        col.addView(back, bp);
        setContentView(root);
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

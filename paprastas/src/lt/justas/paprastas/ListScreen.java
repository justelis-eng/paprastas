package lt.justas.paprastas;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * A page of up to 5 big rows with ▲ / ▼ page buttons and Grįžti. No scrolling anywhere.
 * Subclasses fill the rows by calling showItems().
 */
abstract class ListScreen extends Activity {
    static final int ROWS = 5;

    static final class Item {
        String icon;
        String photo;
        String label;
        String sub;
        /** Letters for a coloured circle when there is no photo (contacts). */
        String initials;
        int color = Ui.TEAL;
        BigButton.Action action;

        Item(String icon, String label, String sub, int color, BigButton.Action action) {
            this.icon = icon;
            this.label = label;
            this.sub = sub;
            this.color = color;
            this.action = action;
        }
    }

    protected List<Item> items = new ArrayList<Item>();
    protected int page;

    private TextView title;
    private TextView message;
    private BigButton up, down, middle;
    private final BigButton[] rows = new BigButton[ROWS];

    abstract String screenTitle();

    /** Label of an optional middle button between ▲ and ▼ (null = none). */
    String middleIcon() {
        return null;
    }

    String middleLabel() {
        return null;
    }

    int middleColor() {
        return Ui.BLUE;
    }

    /** true = the middle button gets its own full-width row above Grįžti instead of sharing it. */
    boolean middleWide() {
        return false;
    }

    void onMiddle() {
    }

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

        title = new FitText(this, 30, 18, Theme.text, true);
        title.setText(screenTitle());
        title.setGravity(Gravity.CENTER);
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout listBox = new FrameLayout(this);
        LinearLayout rowsBox = new LinearLayout(this);
        rowsBox.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < ROWS; i++) {
            rows[i] = new BigButton(this).row(true).sizes(52, 30);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
            lp.topMargin = gap;
            rowsBox.addView(rows[i], lp);
            rows[i].setVisibility(View.INVISIBLE);
        }
        listBox.addView(rowsBox, new FrameLayout.LayoutParams(-1, -1));
        message = Ui.text(this, "", 28, Theme.text, true);
        message.setVisibility(View.GONE);
        listBox.addView(message, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        col.addView(listBox, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        up = new BigButton(this).set(Icons.KEYBOARD_ARROW_UP, "Ankstesni", Ui.GREY, Color.WHITE).sizes(40, 26);
        up.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (page > 0) {
                    page--;
                    render();
                }
            }
        });
        down = new BigButton(this).set(Icons.KEYBOARD_ARROW_DOWN, "Kiti", Ui.GREY, Color.WHITE).sizes(40, 26);
        down.onTap(new BigButton.Action() {
            @Override
            public void run() {
                if (page < pages() - 1) {
                    page++;
                    render();
                }
            }
        });
        controls.addView(up, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0, -1, 1f);
        dp.leftMargin = gap;
        controls.addView(down, dp);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 100));
        cp.topMargin = Ui.dp(this, 14);
        col.addView(controls, cp);

        BigButton back = new BigButton(this).set(Icons.ARROW_BACK, "Grįžti", Ui.GREY, Color.WHITE).inline(true);
        back.onTap(new BigButton.Action() {
            @Override
            public void run() {
                finish();
            }
        });
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        if (middleLabel() != null) {
            // e.g. "Raidė": next to Grįžti, so the arrows above keep room for big text
            middle = new BigButton(this).set(middleIcon(), middleLabel(), middleColor(), Color.WHITE).sizes(36, 28).inline(true);
            middle.onTap(new BigButton.Action() {
                @Override
                public void run() {
                    onMiddle();
                }
            });
        }
        if (middle != null && middleWide()) {
            LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 76));
            wp.topMargin = gap;
            col.addView(middle, wp);
            bottom.addView(back, new LinearLayout.LayoutParams(0, -1, 1f));
            back.sizes(36, 28);
        } else if (middle != null) {
            bottom.addView(middle, new LinearLayout.LayoutParams(0, -1, 1f));
            LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(0, -1, 1f);
            kp.leftMargin = gap;
            bottom.addView(back, kp);
            back.sizes(36, 28);
        } else {
            bottom.addView(back, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 76));
        bp.topMargin = gap;
        col.addView(bottom, bp);

        BigButton.matchLabels(up, down);
        BigButton.matchLabels(middle, back);

        setContentView(root);
        render();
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

    int pages() {
        return Math.max(1, (items.size() + ROWS - 1) / ROWS);
    }

    void showItems(List<Item> list) {
        items = list;
        if (page >= pages()) page = pages() - 1;
        if (page < 0) page = 0;
        message.setVisibility(View.GONE);
        render();
    }

    void goToIndex(int index) {
        page = Math.max(0, index / ROWS);
        render();
    }

    void showMessage(String text) {
        message.setText(text);
        message.setVisibility(View.VISIBLE);
        for (BigButton b : rows) b.setVisibility(View.INVISIBLE);
    }

    void render() {
        int n = pages();
        if (n > 1) {
            android.text.SpannableString t = new android.text.SpannableString(screenTitle() + "   " + (page + 1) + "/" + n);
            t.setSpan(new android.text.style.ForegroundColorSpan(Theme.text2), screenTitle().length(), t.length(), 0);
            t.setSpan(new android.text.style.RelativeSizeSpan(0.75f), screenTitle().length(), t.length(), 0);
            title.setText(t);
        } else {
            title.setText(screenTitle());
        }
        for (int i = 0; i < ROWS; i++) {
            int idx = page * ROWS + i;
            BigButton b = rows[i];
            if (idx < items.size()) {
                Item it = items.get(idx);
                android.graphics.Bitmap photo = Ui.contactPhoto(this, it.photo);
                boolean letters = photo == null && it.initials != null;
                b.set(photo == null && !letters ? it.icon : null, it.label, it.color, Color.WHITE)
                        .initials(letters ? it.initials : null).sub(it.sub).photo(photo).onTap(it.action);
                b.setVisibility(View.VISIBLE);
            } else {
                b.setVisibility(View.INVISIBLE);
            }
        }
        up.setEnabled(page > 0);
        down.setEnabled(page < n - 1);
    }
}

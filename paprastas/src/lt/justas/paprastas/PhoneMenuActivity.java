package lt.justas.paprastas;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.List;

/**
 * "Skambinti": quick-call people (up to 10, set in the helper screen) as big tiles on top,
 * then Kontaktai / Skambučiai / Numeris. With no quick-call people, those three fill the screen.
 * Calls themselves run in the phone app.
 */
public class PhoneMenuActivity extends Activity {

    private BigButton recents;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.load(this);
        List<Prefs.Person> quick = Prefs.people(this, Prefs.PEOPLE_QUICK);

        FrameLayout root = Ui.root(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int edge = Ui.dp(this, Prefs.edgeDp);
        int gap = Ui.dp(this, 10);
        col.setPadding(edge, Ui.dp(this, 22), edge, edge);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        col.addView(Ui.text(this, "Skambinti", 30, Theme.text, true), new LinearLayout.LayoutParams(-1, -2));

        BigButton contacts = new BigButton(this).set(Icons.CONTACTS, "Kontaktai", Ui.TEAL, Color.WHITE).onTap(open(ContactsActivity.class));
        recents = new BigButton(this).set(Icons.HISTORY, "Skambučiai", Ui.BLUE, Color.WHITE).onTap(open(RecentsActivity.class));
        BigButton keypad = new BigButton(this).set(Icons.DIALPAD, quick.isEmpty() ? "Rinkti numerį" : "Numeris",
                Ui.INDIGO, Color.WHITE).onTap(open(KeypadActivity.class));

        if (quick.isEmpty()) {
            add(col, gap, contacts);
            add(col, gap, recents);
            add(col, gap, keypad);
        } else {
            // Quick-call tiles, 2 per row
            LinearLayout grid = new LinearLayout(this);
            grid.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < quick.size(); i += 2) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, 0, 1f);
                rp.topMargin = gap;
                grid.addView(row, rp);
                row.addView(person(quick.get(i)), new LinearLayout.LayoutParams(0, -1, 1f));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
                lp.leftMargin = gap;
                if (i + 1 < quick.size()) row.addView(person(quick.get(i + 1)), lp);
                else row.addView(new View(this), lp);
            }
            col.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));

            // Kontaktai | Skambučiai in one row (two wide tiles keep the text big)
            LinearLayout menu = new LinearLayout(this);
            menu.setOrientation(LinearLayout.HORIZONTAL);
            contacts.sizes(40, 26);
            recents.sizes(40, 26);
            menu.addView(contacts, new LinearLayout.LayoutParams(0, -1, 1f));
            LinearLayout.LayoutParams m2 = new LinearLayout.LayoutParams(0, -1, 1f);
            m2.leftMargin = gap;
            menu.addView(recents, m2);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 100));
            mp.topMargin = Ui.dp(this, 14);
            col.addView(menu, mp);
        }

        BigButton back = new BigButton(this).set(Icons.ARROW_BACK, "Grįžti", Ui.GREY, Color.WHITE).inline(true).onTap(new BigButton.Action() {
            @Override
            public void run() {
                finish();
            }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 72));
        bp.topMargin = gap;
        if (quick.isEmpty()) {
            col.addView(back, bp);
            BigButton.matchLabels(contacts, recents, keypad);
        } else {
            // Numeris | Grįžti at the bottom
            LinearLayout bottom = new LinearLayout(this);
            bottom.setOrientation(LinearLayout.HORIZONTAL);
            keypad.sizes(36, 28).inline(true);
            back.sizes(36, 28);
            bottom.addView(keypad, new LinearLayout.LayoutParams(0, -1, 1f));
            LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(0, -1, 1f);
            kp.leftMargin = gap;
            bottom.addView(back, kp);
            col.addView(bottom, bp);
            BigButton.matchLabels(contacts, recents);
            BigButton.matchLabels(keypad, back);
        }

        setContentView(root);
    }

    private BigButton person(final Prefs.Person p) {
        Bitmap photo = Ui.contactPhoto(this, p.photo);
        BigButton b = new BigButton(this).set(null, p.name, Ui.GREY, Color.WHITE)
                .sizes(48, 26).initials(photo == null ? Ui.initials(p.name) : null);
        b.photo(photo);
        b.onTap(new BigButton.Action() {
            @Override
            public void run() {
                Ui.dial(PhoneMenuActivity.this, p.name, p.number, p.photo);
            }
        });
        return b;
    }

    private void add(LinearLayout col, int gap, BigButton b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
        lp.topMargin = gap;
        col.addView(b, lp);
    }

    private BigButton.Action open(final Class<?> cls) {
        return new BigButton.Action() {
            @Override
            public void run() {
                startActivity(new Intent(PhoneMenuActivity.this, cls));
            }
        };
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.immersive(this);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String b = Badges.missedText(Badges.missedCalls(PhoneMenuActivity.this));
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        recents.badge(b);
                    }
                });
            }
        }).start();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.immersive(this);
    }
}

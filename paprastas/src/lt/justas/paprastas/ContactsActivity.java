package lt.justas.paprastas;

import android.Manifest;
import android.content.Intent;
import android.database.Cursor;
import android.provider.ContactsContract.CommonDataKinds.Phone;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** All phone contacts with a number, A–Ž, 5 per page, with a jump-to-letter button. */
public class ContactsActivity extends ListScreen {

    private static final int REQ_LETTER = 5;
    private static final Locale LT = new Locale("lt");

    private boolean asked, loaded;
    private final List<String> letters = new ArrayList<String>();
    private final List<String> firstLetters = new ArrayList<String>();

    private static final class Contact {
        String name;
        String photo;
        final List<String> numbers = new ArrayList<String>();
        final List<String> types = new ArrayList<String>();
        final Set<String> seen = new HashSet<String>();
    }

    @Override
    String screenTitle() {
        return "Kontaktai";
    }

    @Override
    String middleIcon() {
        return Icons.SORT_BY_ALPHA;
    }

    @Override
    String middleLabel() {
        return "Raidė";
    }

    @Override
    void onMiddle() {
        if (letters.isEmpty()) return;
        Intent i = new Intent(this, LetterActivity.class);
        i.putExtra("letters", letters.toArray(new String[0]));
        startActivityForResult(i, REQ_LETTER);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!loaded) load();
    }

    private void load() {
        if (!Ui.has(this, Manifest.permission.READ_CONTACTS)) {
            showMessage("Trūksta leidimo.\nPaprašykite pagalbos.");
            return;
        }
        loaded = true;
        showMessage("…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Contact> list = query();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        build(list);
                    }
                });
            }
        }).start();
    }

    private List<Contact> query() {
        Map<Long, Contact> map = new LinkedHashMap<Long, Contact>();
        Cursor c = null;
        try {
            c = getContentResolver().query(Phone.CONTENT_URI, new String[]{Phone.CONTACT_ID, Phone.DISPLAY_NAME,
                    Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.PHOTO_THUMBNAIL_URI}, null, null, null);
            while (c != null && c.moveToNext()) {
                long id = c.getLong(0);
                String number = c.getString(2);
                if (number == null || number.trim().isEmpty()) continue;
                Contact ct = map.get(id);
                if (ct == null) {
                    ct = new Contact();
                    ct.name = c.getString(1);
                    ct.photo = c.getString(5);
                    if (ct.name == null || ct.name.trim().isEmpty()) ct.name = number;
                    map.put(id, ct);
                }
                String key = number.replaceAll("[^0-9+]", "");
                if (ct.seen.add(key)) {
                    ct.numbers.add(number);
                    ct.types.add(typeName(c.isNull(3) ? 0 : c.getInt(3), c.getString(4)));
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        List<Contact> list = new ArrayList<Contact>(map.values());
        final Collator col = Collator.getInstance(LT);
        Collections.sort(list, new Comparator<Contact>() {
            @Override
            public int compare(Contact a, Contact b) {
                return col.compare(a.name, b.name);
            }
        });
        return list;
    }

    static String typeName(int type, String label) {
        switch (type) {
            case Phone.TYPE_MOBILE:
                return "Mobilusis";
            case Phone.TYPE_HOME:
                return "Namų";
            case Phone.TYPE_WORK:
            case Phone.TYPE_WORK_MOBILE:
                return "Darbo";
            case Phone.TYPE_MAIN:
                return "Pagrindinis";
            default:
                return label != null && !label.isEmpty() ? label : "Kitas";
        }
    }

    private static String firstLetter(String name) {
        if (name == null || name.isEmpty()) return "#";
        int cp = name.trim().isEmpty() ? '#' : name.trim().codePointAt(0);
        if (!Character.isLetter(cp)) return "#";
        return new String(Character.toChars(cp)).toUpperCase(LT);
    }

    private void build(List<Contact> list) {
        List<Item> out = new ArrayList<Item>();
        letters.clear();
        firstLetters.clear();
        for (final Contact ct : list) {
            String sub = ct.numbers.size() == 1 ? ct.numbers.get(0)
                    : Ui.lt(ct.numbers.size(), "numeris", "numeriai", "numerių");
            Item it = new Item(Icons.PERSON, ct.name, sub, Ui.avatarColor(ct.name), new BigButton.Action() {
                @Override
                public void run() {
                    pick(ct);
                }
            });
            it.photo = ct.photo;
            if (!"#".equals(firstLetter(ct.name))) it.initials = Ui.initials(ct.name);
            out.add(it);
            String l = firstLetter(ct.name);
            firstLetters.add(l);
            if (!letters.contains(l)) letters.add(l);
        }
        showItems(out);
        if (out.isEmpty()) showMessage("Kontaktų nėra");
    }

    private void pick(Contact ct) {
        if (ct.numbers.size() == 1) {
            Ui.dial(this, ct.name, ct.numbers.get(0), ct.photo);
            return;
        }
        Intent i = new Intent(this, NumberChoiceActivity.class);
        i.putExtra("name", ct.name);
        i.putExtra("photo", ct.photo == null ? "" : ct.photo);
        i.putExtra("numbers", ct.numbers.toArray(new String[0]));
        i.putExtra("types", ct.types.toArray(new String[0]));
        startActivity(i);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_LETTER || res != RESULT_OK || data == null) return;
        String l = data.getStringExtra("letter");
        int idx = firstLetters.indexOf(l);
        if (idx >= 0) goToIndex(idx);
    }
}

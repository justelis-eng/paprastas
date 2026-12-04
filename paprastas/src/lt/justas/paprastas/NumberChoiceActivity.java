package lt.justas.paprastas;

import android.os.Bundle;

import java.util.ArrayList;
import java.util.List;

/** Contact with several numbers: pick which one to call. */
public class NumberChoiceActivity extends ListScreen {

    @Override
    String screenTitle() {
        String n = getIntent().getStringExtra("name");
        return n == null ? "Kuriuo numeriu?" : n;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final String name = getIntent().getStringExtra("name");
        final String photo = getIntent().getStringExtra("photo");
        String[] numbers = getIntent().getStringArrayExtra("numbers");
        String[] types = getIntent().getStringArrayExtra("types");
        List<Item> list = new ArrayList<Item>();
        if (numbers != null) {
            for (int i = 0; i < numbers.length; i++) {
                final String number = numbers[i];
                String type = types != null && i < types.length ? types[i] : "";
                list.add(new Item(Icons.CALL, type, number, Ui.GREEN, new BigButton.Action() {
                    @Override
                    public void run() {
                        Ui.dial(NumberChoiceActivity.this, name, number, photo);
                        finish();
                    }
                }));
            }
        }
        showItems(list);
    }
}

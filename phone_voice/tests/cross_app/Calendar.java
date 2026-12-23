package local.pfit.calendar;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.*;

public final class Calendar extends Activity {
    private LinearLayout page;

    private EditText field(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setSingleLine(true);
        page.addView(field);
        return field;
    }

    public void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences db = getSharedPreferences("events", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(40, 40, 40, 40);
        scroll.addView(page);
        TextView list = new TextView(this);
        list.setTextSize(20);
        list.setText("Test Calendar · Saved events\n" + db.getString("rows", ""));
        page.addView(list);
        EditText title = field("Event title");
        EditText date = field("Date YYYY-MM-DD");
        EditText start = field("Start HH:MM");
        EditText end = field("End HH:MM");
        Button save = new Button(this);
        save.setText("Save");
        page.addView(save);
        save.setOnClickListener(v -> {
            StringBuilder row = new StringBuilder();
            for (EditText field : new EditText[]{title, date, start, end}) {
                String value = field.getText().toString().trim();
                if (value.isEmpty()) { field.setError("Required"); return; }
                if (row.length() > 0) row.append('|');
                row.append(value);
            }
            // Intentionally append every save so duplicate submissions remain visible.
            db.edit().putString("rows", db.getString("rows", "") + row + "\n").apply();
            recreate();
        });
        setContentView(scroll);
    }
}

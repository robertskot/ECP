package pl.robertskot.ewidencjaczasupracy;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class WidgetTimeEditActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setFinishOnTouchOutside(true);

        EcpTodayWidgetProvider.ensureCurrentDayRollover(this);

        String targetField = getIntent() != null ? getIntent().getStringExtra("target_field") : "in";
        final boolean isOut = "out".equals(targetField);

        SharedPreferences prefs = getSharedPreferences(EcpTodayWidgetProvider.PREFS_NAME, MODE_PRIVATE);
        final String currentIn = prefs.getString(EcpTodayWidgetProvider.KEY_IN_TIME, "");
        final String currentOut = prefs.getString(EcpTodayWidgetProvider.KEY_OUT_TIME, "");
        String initialVal = isOut ? currentOut : currentIn;

        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (18 * density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(16 * density);
        root.setBackground(bg);

        TextView title = new TextView(this);
        title.setText(isOut ? "Godzina wyjścia (HH:MM)" : "Godzina wejścia (HH:MM)");
        title.setTextColor(Color.parseColor("#041E49"));
        title.setTextSize(16f);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(title);

        final EditText input = new EditText(this);
        input.setHint("np. 08:00");
        input.setText(initialVal);
        input.setSelection(input.getText().length());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_NORMAL);
        input.setTextColor(Color.parseColor("#1F1F1F"));
        input.setTextSize(18f);
        input.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        inputLp.topMargin = (int) (12 * density);
        inputLp.bottomMargin = (int) (14 * density);
        root.addView(input, inputLp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);

        Button btnCancel = new Button(this);
        btnCancel.setText("Anuluj");
        btnCancel.setAllCaps(false);
        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        Button btnSave = new Button(this);
        btnSave.setText("Zapisz");
        btnSave.setAllCaps(false);
        btnSave.setTextColor(Color.parseColor("#0B57D0"));
        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String entered = input.getText() != null ? input.getText().toString().trim() : "";
                if (entered.isEmpty() || EcpTodayWidgetProvider.parseTimeToMins(entered) >= 0) {
                    if (isOut) {
                        EcpTodayWidgetProvider.recalculateAndSaveTimes(WidgetTimeEditActivity.this, currentIn, entered);
                    } else {
                        EcpTodayWidgetProvider.recalculateAndSaveTimes(WidgetTimeEditActivity.this, entered, currentOut);
                    }
                    finish();
                } else {
                    input.setError("Podaj godzinę w formacie HH:MM (np. 08:15)");
                }
            }
        });

        btnRow.addView(btnCancel);
        btnRow.addView(btnSave);
        root.addView(btnRow);

        setContentView(root);
    }
}

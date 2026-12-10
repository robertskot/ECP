package pl.robertskot.ewidencjaczasupracy;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.TimePicker;

import java.util.Calendar;
import java.util.Locale;

public class WidgetTimeEditActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EcpTodayWidgetProvider.ensureCurrentDayRollover(this);

        String targetField = getIntent() != null ? getIntent().getStringExtra("target_field") : "in";
        final boolean isOut = "out".equals(targetField);

        SharedPreferences prefs = getSharedPreferences(EcpTodayWidgetProvider.PREFS_NAME, MODE_PRIVATE);
        final String currentIn = prefs.getString(EcpTodayWidgetProvider.KEY_IN_TIME, "");
        final String currentOut = prefs.getString(EcpTodayWidgetProvider.KEY_OUT_TIME, "");
        String initialVal = isOut ? currentOut : currentIn;

        int parsedMins = EcpTodayWidgetProvider.parseTimeToMins(initialVal);
        int initHour;
        int initMinute;
        if (parsedMins >= 0) {
            initHour = parsedMins / 60;
            initMinute = parsedMins % 60;
        } else {
            Calendar cal = Calendar.getInstance();
            initHour = isOut ? 16 : prefs.getInt(EcpTodayWidgetProvider.KEY_START_HOUR, 8);
            initMinute = (parsedMins < 0 && !isOut) ? 0 : cal.get(Calendar.MINUTE);
        }

        TimePickerDialog picker = new TimePickerDialog(
            this,
            android.R.style.Theme_DeviceDefault_Light_Dialog_Alert,
            new TimePickerDialog.OnTimeSetListener() {
                @Override
                public void onTimeSet(TimePicker view, int hourOfDay, int minute) {
                    String formatted = String.format(Locale.US, "%02d:%02d", hourOfDay, minute);
                    if (isOut) {
                        EcpTodayWidgetProvider.recalculateAndSaveTimes(WidgetTimeEditActivity.this, currentIn, formatted);
                    } else {
                        EcpTodayWidgetProvider.recalculateAndSaveTimes(WidgetTimeEditActivity.this, formatted, currentOut);
                    }
                    finish();
                }
            },
            initHour,
            initMinute,
            true
        );

        picker.setTitle(isOut ? "Godzina wyjścia" : "Godzina wejścia");
        picker.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface dialog) {
                finish();
            }
        });
        picker.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                if (!isFinishing()) {
                    finish();
                }
            }
        });
        picker.show();
    }
}

package pl.robertskot.ewidencjaczasupracy;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class EcpCalendarWidgetProvider extends AppWidgetProvider {

    public static final String PREFS_NAME = "ecp_today_widget_prefs";
    public static final String KEY_CAL_DAYS_JSON = "calendar_days_json";
    public static final String KEY_CAL_YEAR = "cal_view_year";
    public static final String KEY_CAL_MONTH = "cal_view_month"; // 0-11

    public static final String ACTION_CAL_PREV = "pl.robertskot.ewidencjaczasupracy.ACTION_CAL_PREV_MONTH";
    public static final String ACTION_CAL_NEXT = "pl.robertskot.ewidencjaczasupracy.ACTION_CAL_NEXT_MONTH";
    public static final String ACTION_CAL_TODAY = "pl.robertskot.ewidencjaczasupracy.ACTION_CAL_RESET_TODAY";
    public static final String ACTION_CAL_OPEN_DAY = "pl.robertskot.ewidencjaczasupracy.ACTION_CAL_OPEN_DAY";

    private static final String[] MONTHS_PL = {
        "Styczeń", "Luty", "Marzec", "Kwiecień", "Maj", "Czerwiec",
        "Lipiec", "Sierpień", "Wrzesień", "Październik", "Listopad", "Grudzień"
    };

    // Kolory statusów dopasowane do ciemnego stylu widżetu (#CC1C1F26)
    private static final int COLOR_NORM_MET   = Color.parseColor("#CC16A34A"); // Zielony - zrobiona norma
    private static final int COLOR_NORM_MISS  = Color.parseColor("#CCDC2626"); // Czerwony - brak normy
    private static final int COLOR_ABSENCE    = Color.parseColor("#CCEAB308"); // Żółty - nieobecności
    private static final int COLOR_WEEKEND    = Color.parseColor("#CC2563EB"); // Niebieski - weekendy
    private static final int COLOR_HOLIDAY    = Color.parseColor("#CCEC4899"); // Różowy - święta
    private static final int COLOR_DEFAULT    = Color.parseColor("#2BFFFFFF"); // Neutralny roboczy bez wpisu
    private static final int COLOR_EMPTY      = Color.parseColor("#00000000"); // Pusta komórka spoza miesiąca

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        try { NativeFileSAFPlugin.EcpReminderAlarmReceiver.runReminderCheck(context); } catch (Throwable ignored) {}
        super.onReceive(context, intent);
        if (context == null || intent == null) return;
        String action = intent.getAction();
        if (ACTION_CAL_PREV.equals(action)) {
            shiftDisplayedMonth(context, -1);
            return;
        }
        if (ACTION_CAL_NEXT.equals(action)) {
            shiftDisplayedMonth(context, 1);
            return;
        }
        if (ACTION_CAL_TODAY.equals(action)) {
            resetDisplayedMonthToToday(context);
            return;
        }
        if (ACTION_CAL_OPEN_DAY.equals(action)) {
            String dateStr = intent.getStringExtra("ecp_target_date");
            if (dateStr != null && !dateStr.isEmpty()) {
                openAppAtDate(context, dateStr);
            }
            return;
        }
        if (Intent.ACTION_DATE_CHANGED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            refreshAllWidgets(context);
        }
    }

    private static void shiftDisplayedMonth(Context context, int deltaMonths) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            Calendar now = Calendar.getInstance();
            int currentYear = now.get(Calendar.YEAR);
            int currentMonth = now.get(Calendar.MONTH);

            int y = prefs.getInt(KEY_CAL_YEAR, currentYear);
            int m = prefs.getInt(KEY_CAL_MONTH, currentMonth);
            if (y != currentYear) {
                y = currentYear;
                m = currentMonth;
            }
            if (m < 0 || m > 11) {
                m = currentMonth;
            }

            int targetMonth = m + deltaMonths;
            // Blokada wyjścia poza bieżący rok kalendarzowy (styczeń = 0, grudzień = 11)
            if (targetMonth < 0 || targetMonth > 11) {
                if (y != prefs.getInt(KEY_CAL_YEAR, currentYear) || m != prefs.getInt(KEY_CAL_MONTH, currentMonth)) {
                    prefs.edit()
                        .putInt(KEY_CAL_YEAR, y)
                        .putInt(KEY_CAL_MONTH, m)
                        .apply();
                    refreshAllWidgets(context);
                }
                return;
            }

            prefs.edit()
                .putInt(KEY_CAL_YEAR, currentYear)
                .putInt(KEY_CAL_MONTH, targetMonth)
                .apply();
            refreshAllWidgets(context);
        } catch (Exception ignored) {
        }
    }

    private static void resetDisplayedMonthToToday(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            Calendar now = Calendar.getInstance();
            prefs.edit()
                .putInt(KEY_CAL_YEAR, now.get(Calendar.YEAR))
                .putInt(KEY_CAL_MONTH, now.get(Calendar.MONTH))
                .apply();
            refreshAllWidgets(context);
        } catch (Exception ignored) {
        }
    }

    private static void openAppAtDate(Context context, String dateStr) {
        try {
            Intent openIntent = new Intent(context, MainActivity.class);
            openIntent.setAction(Intent.ACTION_VIEW);
            openIntent.putExtra("ecp_open_date", dateStr);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            context.startActivity(openIntent);
        } catch (Exception ignored) {
        }
    }

    public static void refreshAllWidgets(Context context) {
        if (context == null) return;
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            if (mgr == null) return;
            ComponentName cn = new ComponentName(context, EcpCalendarWidgetProvider.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids != null && ids.length > 0) {
                for (int id : ids) {
                    updateSingleWidget(context, mgr, id);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static PendingIntent makeActionBroadcast(Context context, String action, int requestCode) {
        Intent intent = new Intent(context, EcpCalendarWidgetProvider.class);
        intent.setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, flags);
    }

    private static PendingIntent makeOpenDayPendingIntent(Context context, String dateStr, int requestCode) {
        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setAction("pl.robertskot.ewidencjaczasupracy.OPEN_DAY_" + dateStr);
        openIntent.putExtra("ecp_open_date", dateStr);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(context, requestCode, openIntent, flags);
    }

    private static Map<String, String> loadDayCategoriesMap(SharedPreferences prefs) {
        Map<String, String> map = new HashMap<>();
        try {
            String raw = prefs.getString(KEY_CAL_DAYS_JSON, "{}");
            JSONObject obj = new JSONObject(raw);
            JSONArray names = obj.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String k = names.optString(i, "");
                    if (!k.isEmpty()) {
                        map.put(k, obj.optString(k, ""));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return map;
    }

    // Zapasowe wyliczenie świąt ustawowych w Polsce wyłącznie jako fallback dla miesięcy jeszcze niezaładowanych z aplikacji
    private static Map<String, Boolean> getFallbackPolishHolidays(int year) {
        Map<String, Boolean> hol = new HashMap<>();
        String[] fixed = {
            String.format(Locale.US, "%04d-01-01", year),
            String.format(Locale.US, "%04d-01-06", year),
            String.format(Locale.US, "%04d-05-01", year),
            String.format(Locale.US, "%04d-05-03", year),
            String.format(Locale.US, "%04d-08-15", year),
            String.format(Locale.US, "%04d-11-01", year),
            String.format(Locale.US, "%04d-11-11", year),
            String.format(Locale.US, "%04d-12-24", year),
            String.format(Locale.US, "%04d-12-25", year),
            String.format(Locale.US, "%04d-12-26", year)
        };
        for (String f : fixed) hol.put(f, true);

        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;

        Calendar easter = Calendar.getInstance();
        easter.set(year, month - 1, day, 12, 0, 0);
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        hol.put(sdf.format(easter.getTime()), true);

        Calendar easterMon = (Calendar) easter.clone();
        easterMon.add(Calendar.DAY_OF_MONTH, 1);
        hol.put(sdf.format(easterMon.getTime()), true);

        Calendar pentecost = (Calendar) easter.clone();
        pentecost.add(Calendar.DAY_OF_MONTH, 49);
        hol.put(sdf.format(pentecost.getTime()), true);

        Calendar corpus = (Calendar) easter.clone();
        corpus.add(Calendar.DAY_OF_MONTH, 60);
        hol.put(sdf.format(corpus.getTime()), true);

        return hol;
    }

    public static void updateSingleWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        if (context == null || appWidgetManager == null) return;
        try {
            int layoutId = context.getResources().getIdentifier("ecp_calendar_widget", "layout", context.getPackageName());
            if (layoutId == 0) return;

            RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

            Calendar now = Calendar.getInstance();
            String todayStr = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

            int currentYear = now.get(Calendar.YEAR);
            int currentMonth = now.get(Calendar.MONTH);
            int viewYear = prefs.getInt(KEY_CAL_YEAR, currentYear);
            int viewMonth = prefs.getInt(KEY_CAL_MONTH, currentMonth);
            if (viewYear != currentYear || viewMonth < 0 || viewMonth > 11) {
                viewYear = currentYear;
                viewMonth = currentMonth;
                prefs.edit()
                    .putInt(KEY_CAL_YEAR, viewYear)
                    .putInt(KEY_CAL_MONTH, viewMonth)
                    .apply();
            }

            int idTitle = context.getResources().getIdentifier("cal_month_title", "id", context.getPackageName());
            int idPrev = context.getResources().getIdentifier("btn_cal_prev", "id", context.getPackageName());
            int idNext = context.getResources().getIdentifier("btn_cal_next", "id", context.getPackageName());

            if (idTitle != 0) {
                views.setTextViewText(idTitle, MONTHS_PL[viewMonth] + " " + viewYear);
                views.setOnClickPendingIntent(idTitle, makeActionBroadcast(context, ACTION_CAL_TODAY, appWidgetId * 100 + 3));
            }
            if (idPrev != 0) {
                views.setOnClickPendingIntent(idPrev, makeActionBroadcast(context, ACTION_CAL_PREV, appWidgetId * 100 + 1));
            }
            if (idNext != 0) {
                views.setOnClickPendingIntent(idNext, makeActionBroadcast(context, ACTION_CAL_NEXT, appWidgetId * 100 + 2));
            }

            Map<String, String> catMap = loadDayCategoriesMap(prefs);
            Map<String, Boolean> fallbackHolidays = getFallbackPolishHolidays(viewYear);

            Calendar firstDay = Calendar.getInstance();
            firstDay.set(viewYear, viewMonth, 1, 12, 0, 0);
            int daysInMonth = firstDay.getActualMaximum(Calendar.DAY_OF_MONTH);
            int firstDow = firstDay.get(Calendar.DAY_OF_WEEK); // Sun=1, Mon=2..Sat=7
            int startOffset = (firstDow == Calendar.SUNDAY) ? 6 : (firstDow - Calendar.MONDAY);

            int totalCellsUsed = startOffset + daysInMonth;
            int neededRows = (totalCellsUsed <= 35) ? 5 : 6;

            for (int r = 0; r < 6; r++) {
                int rowId = context.getResources().getIdentifier("cal_week_row_" + r, "id", context.getPackageName());
                if (rowId != 0) {
                    views.setViewVisibility(rowId, (r < neededRows) ? View.VISIBLE : View.GONE);
                }
            }

            for (int cell = 0; cell < 42; cell++) {
                int cellId = context.getResources().getIdentifier("cal_day_" + cell, "id", context.getPackageName());
                if (cellId == 0) continue;

                int dayNum = cell - startOffset + 1;
                if (dayNum < 1 || dayNum > daysInMonth) {
                    views.setTextViewText(cellId, "");
                    views.setInt(cellId, "setBackgroundColor", COLOR_EMPTY);
                    views.setOnClickPendingIntent(cellId, null);
                    continue;
                }

                String dateStr = String.format(Locale.US, "%04d-%02d-%02d", viewYear, viewMonth + 1, dayNum);
                boolean isToday = dateStr.equals(todayStr);

                Calendar dayCal = Calendar.getInstance();
                dayCal.set(viewYear, viewMonth, dayNum, 12, 0, 0);
                int dow = dayCal.get(Calendar.DAY_OF_WEEK);
                boolean isWeekend = (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY);

                String cat = catMap.get(dateStr);
                if (cat == null || cat.isEmpty()) {
                    if (fallbackHolidays.containsKey(dateStr)) {
                        cat = "holiday";
                    } else if (isWeekend) {
                        cat = "weekend";
                    } else {
                        cat = "none";
                    }
                }

                int bgColor;
                int txtColor = Color.parseColor("#FFFFFF");
                if ("norm_met".equals(cat)) {
                    bgColor = COLOR_NORM_MET;
                } else if ("norm_miss".equals(cat)) {
                    bgColor = COLOR_NORM_MISS;
                } else if ("absence".equals(cat)) {
                    bgColor = COLOR_ABSENCE;
                    txtColor = Color.parseColor("#0F172A");
                } else if ("holiday".equals(cat)) {
                    bgColor = COLOR_HOLIDAY;
                } else if ("weekend".equals(cat)) {
                    bgColor = COLOR_WEEKEND;
                } else {
                    bgColor = COLOR_DEFAULT;
                    txtColor = Color.parseColor("#E2E8F0");
                }

                String label = isToday ? ("[" + dayNum + "]") : String.valueOf(dayNum);
                views.setTextViewText(cellId, label);
                views.setTextColor(cellId, txtColor);
                views.setInt(cellId, "setBackgroundColor", bgColor);
                views.setOnClickPendingIntent(cellId, makeOpenDayPendingIntent(context, dateStr, appWidgetId * 100 + 10 + dayNum));
            }

            appWidgetManager.updateAppWidget(appWidgetId, views);
        } catch (Exception ignored) {
        }
    }
}

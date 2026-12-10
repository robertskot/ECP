package pl.robertskot.ewidencjaczasupracy;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class EcpTodayWidgetProvider extends AppWidgetProvider {

    public static final String PREFS_NAME = "ecp_today_widget_prefs";
    public static final String ACTION_ADJUST = "pl.robertskot.ewidencjaczasupracy.ACTION_WIDGET_ADJUST";
    public static final String EXTRA_FIELD = "field";       // "in" | "out" | "now"
    public static final String EXTRA_DELTA = "delta_mins";  // e.g. -5, +5

    public static final String KEY_DATE = "today_date";
    public static final String KEY_DAY_META = "today_day_meta";
    public static final String KEY_STATUS = "today_status";
    public static final String KEY_IN_TIME = "today_in_time";
    public static final String KEY_OUT_TIME = "today_out_time";
    public static final String KEY_WORK_TIME = "today_work_time";
    public static final String KEY_START_HOUR = "work_start_hour";
    public static final String KEY_EARLY_START = "today_early_start";
    public static final String KEY_ROUND_ENABLED = "round_enabled";
    public static final String KEY_ROUND_STEP = "round_step";
    public static final String KEY_ROUND_MODE = "round_mode";
    public static final String KEY_PENDING_DIRTY = "pending_dirty";
    public static final String KEY_UPDATED_AT = "updated_at";

    public static String getCurrentDateStr() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
    }

    public static String buildDefaultDayMeta(Date d) {
        Calendar cal = Calendar.getInstance();
        cal.setTime(d);
        String[] plDays = {"Ndz", "Pon", "Wt", "Sr", "Czw", "Pt", "Sob"};
        int dow = cal.get(Calendar.DAY_OF_WEEK);
        String dayName = plDays[Math.max(0, Math.min(6, dow - 1))];
        boolean isWeekend = (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY);
        return dayName + " • " + (isWeekend ? "Weekend" : "Roboczy");
    }

    public static void ensureCurrentDayRollover(Context context) {
        if (context == null) return;
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String todayStr = getCurrentDateStr();
            String savedDate = prefs.getString(KEY_DATE, "");
            if (!todayStr.equals(savedDate)) {
                SharedPreferences.Editor ed = prefs.edit();
                ed.putString(KEY_DATE, todayStr);
                ed.putString(KEY_DAY_META, buildDefaultDayMeta(new Date()));
                ed.putString(KEY_STATUS, "Praca");
                ed.putString(KEY_IN_TIME, "");
                ed.putString(KEY_OUT_TIME, "");
                ed.putString(KEY_WORK_TIME, "0:00");
                ed.putString(KEY_EARLY_START, "Nie");
                ed.putBoolean(KEY_PENDING_DIRTY, false);
                ed.putLong(KEY_UPDATED_AT, System.currentTimeMillis());
                ed.apply();
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        ensureCurrentDayRollover(context);
        for (int appWidgetId : appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (context == null || intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_DATE_CHANGED.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            ensureCurrentDayRollover(context);
            refreshAllWidgets(context);
            return;
        }
        if (ACTION_ADJUST.equals(action)) {
            ensureCurrentDayRollover(context);
            String field = intent.getStringExtra(EXTRA_FIELD);
            int delta = intent.getIntExtra(EXTRA_DELTA, 0);
            handleInlineAdjustment(context, field, delta);
        }
    }

    public static int parseTimeToMins(String hhmm) {
        if (hhmm == null) return -1;
        String trimmed = hhmm.trim();
        String[] parts = trimmed.split(":");
        if (parts.length != 2) return -1;
        try {
            int h = Integer.parseInt(parts[0]);
            int m = Integer.parseInt(parts[1]);
            if (h < 0 || h > 23 || m < 0 || m > 59) return -1;
            return h * 60 + m;
        } catch (Exception e) {
            return -1;
        }
    }

    public static String formatMinsToTime(int mins) {
        int clamped = Math.max(0, Math.min(23 * 60 + 59, mins));
        int h = clamped / 60;
        int m = clamped % 60;
        return String.format(Locale.US, "%02d:%02d", h, m);
    }

    public static String formatDurationHHMM(int mins) {
        int safe = Math.max(0, mins);
        int h = safe / 60;
        int m = safe % 60;
        return String.format(Locale.US, "%d:%02d", h, m);
    }

    public static int applyRounding(int mins, boolean isEntry, boolean enabled, int step, String mode) {
        if (!enabled || step <= 1) return mins;
        if ("nearest".equals(mode)) {
            return Math.round((float) mins / (float) step) * step;
        }
        if ("favor".equals(mode)) {
            return isEntry
                ? (int) Math.floor((double) mins / (double) step) * step
                : (int) Math.ceil((double) mins / (double) step) * step;
        }
        return isEntry
            ? (int) Math.ceil((double) mins / (double) step) * step
            : (int) Math.floor((double) mins / (double) step) * step;
    }

    public static void recalculateAndSaveTimes(Context context, String newInTime, String newOutTime) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String todayStr = getCurrentDateStr();
            int startHour = prefs.getInt(KEY_START_HOUR, 8);
            String earlyStart = prefs.getString(KEY_EARLY_START, "Nie");
            boolean roundEnabled = prefs.getBoolean(KEY_ROUND_ENABLED, true);
            int roundStep = prefs.getInt(KEY_ROUND_STEP, 5);
            String roundMode = prefs.getString(KEY_ROUND_MODE, "strict");

            String cleanIn = (newInTime != null) ? newInTime.trim() : "";
            String cleanOut = (newOutTime != null) ? newOutTime.trim() : "";

            int fMins = parseTimeToMins(cleanIn);
            int gMins = parseTimeToMins(cleanOut);
            int workMins = 0;
            if (fMins >= 0 && gMins >= 0) {
                int schedStartMins = startHour * 60;
                int hMins = "Tak".equals(earlyStart) ? fMins : Math.max(fMins, schedStartMins);
                int iMins = applyRounding(hMins, true, roundEnabled, roundStep, roundMode);
                int jMins = applyRounding(gMins, false, roundEnabled, roundStep, roundMode);
                workMins = Math.max(0, jMins - iMins);
            }

            SharedPreferences.Editor ed = prefs.edit();
            ed.putString(KEY_DATE, todayStr);
            ed.putString(KEY_IN_TIME, cleanIn);
            ed.putString(KEY_OUT_TIME, cleanOut);
            ed.putString(KEY_WORK_TIME, formatDurationHHMM(workMins));
            ed.putBoolean(KEY_PENDING_DIRTY, true);
            ed.putLong(KEY_UPDATED_AT, System.currentTimeMillis());
            ed.apply();

            refreshAllWidgets(context);
        } catch (Exception ignored) {
        }
    }

    private static void handleInlineAdjustment(Context context, String field, int deltaMins) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            int startHour = prefs.getInt(KEY_START_HOUR, 8);
            String inStr = prefs.getString(KEY_IN_TIME, "");
            String outStr = prefs.getString(KEY_OUT_TIME, "");

            Calendar cal = Calendar.getInstance();
            int nowMins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);

            if ("now".equals(field)) {
                int inMins = parseTimeToMins(inStr);
                if (inMins < 0) {
                    inStr = formatMinsToTime(nowMins);
                } else {
                    outStr = formatMinsToTime(Math.max(inMins, nowMins));
                }
            } else if ("in".equals(field)) {
                int base = parseTimeToMins(inStr);
                if (base < 0) base = startHour * 60;
                inStr = formatMinsToTime(base + deltaMins);
            } else if ("out".equals(field)) {
                int base = parseTimeToMins(outStr);
                if (base < 0) {
                    int inBase = parseTimeToMins(inStr);
                    base = (inBase >= 0 ? inBase : startHour * 60) + 8 * 60;
                }
                outStr = formatMinsToTime(base + deltaMins);
            }

            recalculateAndSaveTimes(context, inStr, outStr);
        } catch (Exception ignored) {
        }
    }

    public static void refreshAllWidgets(Context context) {
        if (context == null) return;
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            if (mgr == null) return;
            ComponentName cn = new ComponentName(context, EcpTodayWidgetProvider.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids != null && ids.length > 0) {
                for (int id : ids) {
                    updateSingleWidget(context, mgr, id);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static PendingIntent makeAdjustPendingIntent(Context context, int requestCode, String field, int deltaMins) {
        Intent intent = new Intent(context, EcpTodayWidgetProvider.class);
        intent.setAction(ACTION_ADJUST);
        intent.putExtra(EXTRA_FIELD, field);
        intent.putExtra(EXTRA_DELTA, deltaMins);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, flags);
    }

    private static PendingIntent makeManualEditPendingIntent(Context context, int requestCode, String targetField) {
        Intent intent = new Intent(context, WidgetTimeEditActivity.class);
        intent.putExtra("target_field", targetField);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(context, requestCode, intent, flags);
    }

    public static void updateSingleWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        if (context == null || appWidgetManager == null) return;
        try {
            ensureCurrentDayRollover(context);
            int layoutId = context.getResources().getIdentifier("ecp_today_widget", "layout", context.getPackageName());
            if (layoutId == 0) return;

            RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

            String todayDefault = getCurrentDateStr();
            String dateStr = prefs.getString(KEY_DATE, todayDefault);
            String dayMeta = prefs.getString(KEY_DAY_META, "");
            String statusStr = prefs.getString(KEY_STATUS, "Praca");
            String inTime = prefs.getString(KEY_IN_TIME, "");
            String outTime = prefs.getString(KEY_OUT_TIME, "");
            String workTimeStr = prefs.getString(KEY_WORK_TIME, "0:00");

            int idDate = context.getResources().getIdentifier("widget_date", "id", context.getPackageName());
            int idMeta = context.getResources().getIdentifier("widget_day_meta", "id", context.getPackageName());
            int idWork = context.getResources().getIdentifier("widget_work_time", "id", context.getPackageName());
            int idStatus = context.getResources().getIdentifier("widget_status", "id", context.getPackageName());
            int idInVal = context.getResources().getIdentifier("widget_in_val", "id", context.getPackageName());
            int idOutVal = context.getResources().getIdentifier("widget_out_val", "id", context.getPackageName());

            int idInMinus = context.getResources().getIdentifier("btn_in_minus", "id", context.getPackageName());
            int idInPlus = context.getResources().getIdentifier("btn_in_plus", "id", context.getPackageName());
            int idOutMinus = context.getResources().getIdentifier("btn_out_minus", "id", context.getPackageName());
            int idOutPlus = context.getResources().getIdentifier("btn_out_plus", "id", context.getPackageName());
            int idBtnNow = context.getResources().getIdentifier("btn_time_now", "id", context.getPackageName());

            if (idDate != 0) views.setTextViewText(idDate, dateStr);
            if (idMeta != 0) views.setTextViewText(idMeta, dayMeta);
            if (idWork != 0) views.setTextViewText(idWork, workTimeStr);
            if (idStatus != 0) views.setTextViewText(idStatus, statusStr);
            if (idInVal != 0) views.setTextViewText(idInVal, (inTime == null || inTime.isEmpty()) ? "--:--" : inTime);
            if (idOutVal != 0) views.setTextViewText(idOutVal, (outTime == null || outTime.isEmpty()) ? "--:--" : outTime);

            if (idInVal != 0) views.setOnClickPendingIntent(idInVal, makeManualEditPendingIntent(context, appWidgetId * 10 + 6, "in"));
            if (idOutVal != 0) views.setOnClickPendingIntent(idOutVal, makeManualEditPendingIntent(context, appWidgetId * 10 + 7, "out"));

            if (idInMinus != 0) views.setOnClickPendingIntent(idInMinus, makeAdjustPendingIntent(context, appWidgetId * 10 + 1, "in", -5));
            if (idInPlus != 0) views.setOnClickPendingIntent(idInPlus, makeAdjustPendingIntent(context, appWidgetId * 10 + 2, "in", 5));
            if (idOutMinus != 0) views.setOnClickPendingIntent(idOutMinus, makeAdjustPendingIntent(context, appWidgetId * 10 + 3, "out", -5));
            if (idOutPlus != 0) views.setOnClickPendingIntent(idOutPlus, makeAdjustPendingIntent(context, appWidgetId * 10 + 4, "out", 5));
            if (idBtnNow != 0) views.setOnClickPendingIntent(idBtnNow, makeAdjustPendingIntent(context, appWidgetId * 10 + 5, "now", 0));

            appWidgetManager.updateAppWidget(appWidgetId, views);
        } catch (Exception ignored) {
        }
    }
}

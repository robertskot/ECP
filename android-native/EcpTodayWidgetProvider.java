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

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (context == null || intent == null) return;
        if (ACTION_ADJUST.equals(intent.getAction())) {
            String field = intent.getStringExtra(EXTRA_FIELD);
            int delta = intent.getIntExtra(EXTRA_DELTA, 0);
            handleInlineAdjustment(context, field, delta);
        }
    }

    private static int parseTimeToMins(String hhmm) {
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

    private static String formatMinsToTime(int mins) {
        int clamped = Math.max(0, Math.min(23 * 60 + 59, mins));
        int h = clamped / 60;
        int m = clamped % 60;
        return String.format(Locale.US, "%02d:%02d", h, m);
    }

    private static String formatDurationHHMM(int mins) {
        int safe = Math.max(0, mins);
        int h = safe / 60;
        int m = safe % 60;
        return String.format(Locale.US, "%d:%02d", h, m);
    }

    private static int applyRounding(int mins, boolean isEntry, boolean enabled, int step, String mode) {
        if (!enabled || step <= 1) return mins;
        if ("nearest".equals(mode)) {
            return Math.round((float) mins / (float) step) * step;
        }
        if ("favor".equals(mode)) {
            return isEntry
                ? (int) Math.floor((double) mins / (double) step) * step
                : (int) Math.ceil((double) mins / (double) step) * step;
        }
        // 'strict': Wejście w górę (ceil), Wyjście w dół (floor)
        return isEntry
            ? (int) Math.ceil((double) mins / (double) step) * step
            : (int) Math.floor((double) mins / (double) step) * step;
    }

    private static void handleInlineAdjustment(Context context, String field, int deltaMins) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String todayStr = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
            String savedDate = prefs.getString(KEY_DATE, todayStr);
            if (!todayStr.equals(savedDate)) {
                savedDate = todayStr;
            }

            String inStr = prefs.getString(KEY_IN_TIME, "");
            String outStr = prefs.getString(KEY_OUT_TIME, "");
            int startHour = prefs.getInt(KEY_START_HOUR, 8);
            String earlyStart = prefs.getString(KEY_EARLY_START, "Nie");
            boolean roundEnabled = prefs.getBoolean(KEY_ROUND_ENABLED, true);
            int roundStep = prefs.getInt(KEY_ROUND_STEP, 5);
            String roundMode = prefs.getString(KEY_ROUND_MODE, "strict");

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

            int fMins = parseTimeToMins(inStr);
            int gMins = parseTimeToMins(outStr);
            int workMins = 0;
            if (fMins >= 0 && gMins >= 0) {
                int schedStartMins = startHour * 60;
                int hMins = "Tak".equals(earlyStart) ? fMins : Math.max(fMins, schedStartMins);
                int iMins = applyRounding(hMins, true, roundEnabled, roundStep, roundMode);
                int jMins = applyRounding(gMins, false, roundEnabled, roundStep, roundMode);
                workMins = Math.max(0, jMins - iMins);
            }

            long ts = System.currentTimeMillis();
            SharedPreferences.Editor ed = prefs.edit();
            ed.putString(KEY_DATE, savedDate);
            ed.putString(KEY_IN_TIME, inStr);
            ed.putString(KEY_OUT_TIME, outStr);
            ed.putString(KEY_WORK_TIME, formatDurationHHMM(workMins));
            ed.putBoolean(KEY_PENDING_DIRTY, true);
            ed.putLong(KEY_UPDATED_AT, ts);
            ed.apply();

            refreshAllWidgets(context);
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

    public static void updateSingleWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        if (context == null || appWidgetManager == null) return;
        try {
            int layoutId = context.getResources().getIdentifier("ecp_today_widget", "layout", context.getPackageName());
            if (layoutId == 0) return;

            RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

            String todayDefault = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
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

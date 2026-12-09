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
import java.util.Date;
import java.util.Locale;

public class EcpTodayWidgetProvider extends AppWidgetProvider {

    public static final String PREFS_NAME = "ecp_today_widget_prefs";
    public static final String KEY_DATE = "today_date";
    public static final String KEY_DAY_META = "today_day_meta";
    public static final String KEY_STATUS = "today_status";
    public static final String KEY_TIMES = "today_times";
    public static final String KEY_WORK_TIME = "today_work_time";
    public static final String KEY_EXTRA = "today_extra";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId);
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

    public static void updateSingleWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        if (context == null || appWidgetManager == null) return;
        try {
            int layoutId = context.getResources().getIdentifier("ecp_today_widget", "layout", context.getPackageName());
            if (layoutId == 0) return;

            RemoteViews views = new RemoteViews(context.getPackageName(), layoutId);
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

            String todayDefault = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
            String dateStr = prefs.getString(KEY_DATE, todayDefault);
            String dayMeta = prefs.getString(KEY_DAY_META, "Dziś • Otwórz aplikację");
            String statusStr = prefs.getString(KEY_STATUS, "Status: —");
            String timesStr = prefs.getString(KEY_TIMES, "Wej: --:-- | Wyj: --:--");
            String workTimeStr = prefs.getString(KEY_WORK_TIME, "00:00");
            String extraStr = prefs.getString(KEY_EXTRA, "Kliknij, aby zobaczyć dzień „Dziś”");

            int idTitle = context.getResources().getIdentifier("widget_title", "id", context.getPackageName());
            int idDate = context.getResources().getIdentifier("widget_date", "id", context.getPackageName());
            int idMeta = context.getResources().getIdentifier("widget_day_meta", "id", context.getPackageName());
            int idWork = context.getResources().getIdentifier("widget_work_time", "id", context.getPackageName());
            int idStatus = context.getResources().getIdentifier("widget_status", "id", context.getPackageName());
            int idTimes = context.getResources().getIdentifier("widget_times", "id", context.getPackageName());
            int idExtra = context.getResources().getIdentifier("widget_extra", "id", context.getPackageName());
            int idRoot = context.getResources().getIdentifier("widget_root", "id", context.getPackageName());

            if (idTitle != 0) views.setTextViewText(idTitle, "ECP • DZIŚ");
            if (idDate != 0) views.setTextViewText(idDate, dateStr);
            if (idMeta != 0) views.setTextViewText(idMeta, dayMeta);
            if (idWork != 0) views.setTextViewText(idWork, workTimeStr);
            if (idStatus != 0) views.setTextViewText(idStatus, statusStr);
            if (idTimes != 0) views.setTextViewText(idTimes, timesStr);
            if (idExtra != 0) views.setTextViewText(idExtra, extraStr);

            Intent openTodayIntent = new Intent(context, MainActivity.class);
            openTodayIntent.setAction(Intent.ACTION_MAIN);
            openTodayIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            openTodayIntent.putExtra("ecp_open_today", true);
            openTodayIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pendingIntent = PendingIntent.getActivity(context, appWidgetId + 700, openTodayIntent, flags);
            if (idRoot != 0) {
                views.setOnClickPendingIntent(idRoot, pendingIntent);
            }

            appWidgetManager.updateAppWidget(appWidgetId, views);
        } catch (Exception ignored) {
        }
    }
}

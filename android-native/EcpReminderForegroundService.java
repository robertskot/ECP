package pl.robertskot.ewidencjaczasupracy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.core.app.NotificationCompat;

public class EcpReminderForegroundService extends Service {

    public static final String CHANNEL_ID = "ecp_fg_monitor_v1";
    public static final int NOTIFICATION_ID = 1790;
    public static final String ACTION_START = "pl.robertskot.ewidencjaczasupracy.ACTION_FG_START";
    public static final String ACTION_STOP = "pl.robertskot.ewidencjaczasupracy.ACTION_FG_STOP";
    private static final long CHECK_INTERVAL_MS = 60_000L;

    private Handler handler;
    private boolean isForeground = false;

    private final Runnable checkTask = new Runnable() {
        @Override
        public void run() {
            try {
                SharedPreferences prefs = getSharedPreferences(NativeFileSAFPlugin.ECP_REMINDER_PREFS, Context.MODE_PRIVATE);
                boolean enabled = prefs.getBoolean("enabled", true);
                if (!enabled) {
                    stopServiceCleanly();
                    return;
                }
                NativeFileSAFPlugin.EcpReminderAlarmReceiver.runReminderCheck(getApplicationContext());
            } catch (Throwable ignored) {}
            if (handler != null) {
                handler.postDelayed(this, CHECK_INTERVAL_MS);
            }
        }
    };

    private static boolean hasNotificationPermission(Context ctx) {
        if (ctx == null) return false;
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                return ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    private void stopForegroundCompat() {
        if (!isForeground) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(Service.STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
        } catch (Throwable ignored) {}
        isForeground = false;
    }

    private void cancelPersistentNotification() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(NOTIFICATION_ID);
            }
        } catch (Throwable ignored) {}
    }

    private void stopServiceCleanly() {
        if (handler != null) {
            handler.removeCallbacks(checkTask);
        }
        stopForegroundCompat();
        cancelPersistentNotification();
        try {
            stopSelf();
        } catch (Throwable ignored) {}
    }

    public static void startServiceCompat(Context ctx) {
        if (ctx == null) return;
        try {
            Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            ensureChannelStatic(appCtx);
            if (!hasNotificationPermission(appCtx)) {
                return;
            }
            Intent intent = new Intent(appCtx, EcpReminderForegroundService.class);
            intent.setAction(ACTION_START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appCtx.startForegroundService(intent);
            } else {
                appCtx.startService(intent);
            }
        } catch (Throwable ignored) {}
    }

    public static void stopServiceCompat(Context ctx) {
        if (ctx == null) return;
        try {
            Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            // Najpierw usuń powiadomienie z belki i bezpiecznie zatrzymaj usługę
            try {
                NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    nm.cancel(NOTIFICATION_ID);
                }
            } catch (Throwable ignored) {}

            Intent stopIntent = new Intent(appCtx, EcpReminderForegroundService.class);
            appCtx.stopService(stopIntent);
        } catch (Throwable ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ensureChannelStatic(this);
        handler = new Handler(Looper.getMainLooper());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP.equals(action)) {
            stopServiceCleanly();
            return START_NOT_STICKY;
        }

        SharedPreferences prefs = getSharedPreferences(NativeFileSAFPlugin.ECP_REMINDER_PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean("enabled", true)) {
            stopServiceCleanly();
            return START_NOT_STICKY;
        }

        ensureChannelStatic(this);
        Notification notif = buildPersistentNotification();

        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    NOTIFICATION_ID,
                    notif,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                );
            } else {
                startForeground(NOTIFICATION_ID, notif);
            }
            isForeground = true;
        } catch (Throwable e) {
            // Na Androidzie 14+ jeśli brakuje uprawnienia lub start w tle jest zablokowany, nie wywalaj aplikacji
            stopServiceCleanly();
            return START_NOT_STICKY;
        }

        if (handler != null) {
            handler.removeCallbacks(checkTask);
            handler.post(checkTask);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (handler != null) {
            handler.removeCallbacks(checkTask);
        }
        stopForegroundCompat();
        cancelPersistentNotification();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private static void ensureChannelStatic(Context ctx) {
        if (ctx == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID,
                        "Czuwanie przypomnień ECP w tle",
                        NotificationManager.IMPORTANCE_LOW
                    );
                    ch.setDescription("Stałe, ciche powiadomienie utrzymujące sprawdzanie przypomnień o czasie pracy");
                    ch.setShowBadge(false);
                    nm.createNotificationChannel(ch);
                }
            } catch (Throwable ignored) {}
        }
    }

    private Notification buildPersistentNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getActivity(this, NOTIFICATION_ID, openIntent, pendingFlags);

        int smallIcon = getApplicationInfo().icon;
        if (smallIcon == 0) {
            smallIcon = android.R.drawable.ic_dialog_info;
        }

        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setContentTitle("ECP — czuwanie powiadomień")
            .setContentText("Aktywne monitorowanie godzin wejścia i końca pracy")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build();
    }
}

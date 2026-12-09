package pl.robertskot.ewidencjaczasupracy;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NativeFileSAFPlugin.class);
        super.onCreate(savedInstanceState);
        requestHomeScreenShortcutIfSupported(this);
    }

    public static void requestHomeScreenShortcutIfSupported(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            ShortcutManager shortcutManager = ctx.getSystemService(ShortcutManager.class);
            if (shortcutManager == null || !shortcutManager.isRequestPinShortcutSupported()) {
                return;
            }
            String shortcutId = "ecp_home_shortcut";
            boolean alreadyPinned = false;
            for (ShortcutInfo info : shortcutManager.getPinnedShortcuts()) {
                if (shortcutId.equals(info.getId())) {
                    alreadyPinned = true;
                    break;
                }
            }
            if (alreadyPinned) {
                return;
            }

            Intent launchIntent = new Intent(ctx, MainActivity.class);
            launchIntent.setAction(Intent.ACTION_MAIN);
            launchIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

            String label = ctx.getString(ctx.getApplicationInfo().labelRes);
            if (label == null || label.trim().isEmpty()) {
                label = "Ewidencja Czasu Pracy";
            }

            ShortcutInfo pinInfo = new ShortcutInfo.Builder(ctx, shortcutId)
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(Icon.createWithResource(ctx, R.mipmap.ic_launcher))
                .setIntent(launchIntent)
                .build();

            PendingIntent callbackIntent = PendingIntent.getBroadcast(
                ctx,
                1042,
                new Intent(Intent.ACTION_MAIN),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            shortcutManager.requestPinShortcut(pinInfo, callbackIntent.getIntentSender());
        } catch (Exception ignored) {
        }
    }
}

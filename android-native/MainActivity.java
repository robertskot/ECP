package pl.robertskot.ewidencjaczasupracy;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    private static final String SHORTCUT_PREFS = "ecp_home_shortcut_prefs";
    private static final String KEY_SHORTCUT_REQUESTED = "shortcut_requested_v161";
    private static final String SHORTCUT_ID = "ecp_home_screen_shortcut";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NativeFileSAFPlugin.class);
        super.onCreate(savedInstanceState);
        dispatchWidgetDayIntent(getIntent());
        requestHomeScreenShortcutIfNeeded();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        dispatchWidgetDayIntent(intent);
    }

    private void requestHomeScreenShortcutIfNeeded() {
        try {
            SharedPreferences prefs = getSharedPreferences(SHORTCUT_PREFS, MODE_PRIVATE);
            if (prefs.getBoolean(KEY_SHORTCUT_REQUESTED, false)) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ShortcutManager sm = getSystemService(ShortcutManager.class);
                if (sm != null && sm.isRequestPinShortcutSupported()) {
                    boolean alreadyPinned = false;
                    try {
                        for (ShortcutInfo info : sm.getPinnedShortcuts()) {
                            if (info != null && SHORTCUT_ID.equals(info.getId())) {
                                alreadyPinned = true;
                                break;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                    if (!alreadyPinned) {
                        Intent launchIntent = new Intent(this, MainActivity.class);
                        launchIntent.setAction(Intent.ACTION_MAIN);
                        launchIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

                        ShortcutInfo pinInfo = new ShortcutInfo.Builder(this, SHORTCUT_ID)
                            .setShortLabel("ECP")
                            .setLongLabel("Ewidencja Czasu Pracy")
                            .setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
                            .setIntent(launchIntent)
                            .build();

                        sm.requestPinShortcut(pinInfo, null);
                    }
                }
            }
            prefs.edit().putBoolean(KEY_SHORTCUT_REQUESTED, true).apply();
        } catch (Exception ignored) {
        }
    }

    private void dispatchWidgetDayIntent(Intent intent) {
        if (intent == null) return;
        final String targetDate = intent.getStringExtra("ecp_open_date");
        if (targetDate == null || targetDate.trim().isEmpty()) return;
        intent.removeExtra("ecp_open_date");

        final String safeDate = targetDate.trim().replaceAll("[^0-9-]", "");
        if (safeDate.isEmpty()) return;

        getWindow().getDecorView().postDelayed(() -> {
            try {
                if (this.bridge != null && this.bridge.getWebView() != null) {
                    String js = "window.__pendingWidgetOpenDate = '" + safeDate + "';" +
                                "if (typeof window.openDayCardFromWidget === 'function') {" +
                                "  window.openDayCardFromWidget('" + safeDate + "');" +
                                "}";
                    this.bridge.getWebView().evaluateJavascript(js, null);
                }
            } catch (Exception ignored) {
            }
        }, 250);
    }
}

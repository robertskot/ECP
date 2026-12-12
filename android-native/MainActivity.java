package pl.robertskot.ewidencjaczasupracy;

import android.content.Intent;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NativeFileSAFPlugin.class);
        super.onCreate(savedInstanceState);
        ensureHomeScreenShortcutOnce();
        dispatchWidgetDayIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        dispatchWidgetDayIntent(intent);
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

    private void ensureHomeScreenShortcutOnce() {
        try {
            android.content.SharedPreferences prefs = getSharedPreferences("ecp_launcher_shortcut_prefs", MODE_PRIVATE);
            if (prefs.getBoolean("shortcut_requested_v1", false)) {
                return;
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                android.content.pm.ShortcutManager shortcutManager = getSystemService(android.content.pm.ShortcutManager.class);
                if (shortcutManager != null && shortcutManager.isRequestPinShortcutSupported()) {
                    boolean alreadyPinned = false;
                    try {
                        for (android.content.pm.ShortcutInfo info : shortcutManager.getPinnedShortcuts()) {
                            if (info != null && "ecp_app_home_shortcut".equals(info.getId())) {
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

                        android.content.pm.ShortcutInfo pinInfo = new android.content.pm.ShortcutInfo.Builder(this, "ecp_app_home_shortcut")
                            .setShortLabel("ECP")
                            .setLongLabel("Ewidencja Czasu Pracy")
                            .setIcon(android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher))
                            .setIntent(launchIntent)
                            .build();

                        shortcutManager.requestPinShortcut(pinInfo, null);
                    }
                }
            }
            prefs.edit().putBoolean("shortcut_requested_v1", true).apply();
        } catch (Exception ignored) {
        }
    }
}

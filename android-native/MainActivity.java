package pl.robertskot.ewidencjaczasupracy;

import android.content.Intent;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NativeFileSAFPlugin.class);
        super.onCreate(savedInstanceState);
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
}

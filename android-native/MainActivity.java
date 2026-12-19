package pl.robertskot.ewidencjaczasupracy;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NativeFileSAFPlugin.class);
        super.onCreate(savedInstanceState);
        enableFullscreenMode();
        dispatchWidgetDayIntent(getIntent());
    }

    @Override
    public void onResume() {
        super.onResume();
        enableFullscreenMode();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enableFullscreenMode();
        }
    }

    private void enableFullscreenMode() {
        try {
            Window window = getWindow();
            if (window == null) return;
            View decorView = window.getDecorView();
            if (decorView == null) return;

            WindowCompat.setDecorFitsSystemWindows(window, false);
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, decorView);
            if (controller != null) {
                controller.setSystemBarsBehavior(
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                );
                controller.hide(WindowInsetsCompat.Type.systemBars());
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                decorView.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                );
            }
        } catch (Exception ignored) {
        }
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

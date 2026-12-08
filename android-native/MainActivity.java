package pl.robertskot.ewidencjaczasupracy;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NativeFileSAFPlugin.class);
        super.onCreate(savedInstanceState);
    }
}

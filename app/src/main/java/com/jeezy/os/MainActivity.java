package com.jeezy.os;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Compatibility entry point retained for older internal intents.
 * The application UI is implemented in NativeActivity using Jetpack Compose.
 * This class intentionally contains no WebView or HTML loading path.
 */
public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startActivity(new Intent(this, NativeActivity.class));
        finish();
    }
}

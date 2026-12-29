
package com.jeezy.os;

import android.app.Activity;
import android.os.Bundle;
import android.Manifest;
import android.content.pm.PackageManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.PermissionRequest;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.JavascriptInterface;
import android.speech.SpeechRecognizer;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.Bundle;
import android.widget.Toast;
import android.content.SharedPreferences;
import android.util.Base64;

import java.nio.ByteBuffer;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import androidx.webkit.WebViewAssetLoader;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private WebView webView;
    private PermissionRequest pendingRequest;
    private SpeechRecognizer speechRecognizer;
    private static final int SPEECH_PERMISSION_CODE = 1002;

    private static final int MEDIA_PERMISSION_CODE = 1001;
    private static final String APP_HOST =
            "appassets.androidplatform.net";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WebViewAssetLoader assetLoader =
                new WebViewAssetLoader.Builder()
                        .addPathHandler(
                                "/assets/",
                                new WebViewAssetLoader.AssetsPathHandler(this)
                        )
                        .build();

        webView = new WebView(this);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(
                    WebView view,
                    WebResourceRequest request
            ) {
                return assetLoader.shouldInterceptRequest(
                        request.getUrl()
                );
            }
        });

        webView.addJavascriptInterface(new SecureStore(), "JeezySecureStore");
        webView.addJavascriptInterface(new NativeSpeech(), "JeezyNativeSpeech");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> handleMediaPermission(request));
            }

            @Override
            public void onPermissionRequestCanceled(
                    PermissionRequest request
            ) {
                if (pendingRequest == request) {
                    pendingRequest = null;
                }
            }
        });

        setContentView(webView);

        webView.loadUrl(
                "https://appassets.androidplatform.net/assets/index.html"
        );
    }

    private void handleMediaPermission(PermissionRequest request) {

        if (!"https".equals(request.getOrigin().getScheme())
                || !APP_HOST.equals(request.getOrigin().getHost())) {
            request.deny();
            return;
        }

        if (pendingRequest != null) {
            request.deny();
            return;
        }

        List<String> needed = new ArrayList<>();

        for (String resource : request.getResources()) {

            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) {
                    needed.add(Manifest.permission.RECORD_AUDIO);
                }

            } else if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                if (checkSelfPermission(Manifest.permission.CAMERA)
                        != PackageManager.PERMISSION_GRANTED) {
                    needed.add(Manifest.permission.CAMERA);
                }

            } else {
                request.deny();
                return;
            }
        }

        if (needed.isEmpty()) {
            request.grant(request.getResources());
        } else {
            pendingRequest = request;

            requestPermissions(
                    needed.toArray(new String[0]),
                    MEDIA_PERMISSION_CODE
            );
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults
    ) {
        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults
        );

        if (requestCode == SPEECH_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) beginNativeSpeech();
            else sendSpeechError("Android microphone permission was denied. Enable Microphone for JEEZY OS in Android App permissions.");
            return;
        }

        if (requestCode == MEDIA_PERMISSION_CODE
                && pendingRequest != null) {

            boolean granted = true;

            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    granted = false;
                    break;
                }
            }

            if (granted) {
                pendingRequest.grant(
                        pendingRequest.getResources()
                );
            } else {
                pendingRequest.deny();
                Toast.makeText(
                        this,
                        "Microphone or camera permission denied",
                        Toast.LENGTH_LONG
                ).show();
            }

            pendingRequest = null;
        }
    }



    // Native Android speech recognition avoids WebView SpeechRecognition/CORS permission issues.
    public class NativeSpeech {
        @JavascriptInterface
        public boolean startListening() {
            runOnUiThread(() -> beginNativeSpeech());
            return true;
        }
        @JavascriptInterface
        public void stopListening() {
            runOnUiThread(() -> {
                if (speechRecognizer != null) {
                    try { speechRecognizer.cancel(); } catch (Exception ignored) {}
                }
            });
        }
    }

    private void beginNativeSpeech() {
        if (isFinishing()) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, SPEECH_PERMISSION_CODE);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            sendSpeechError("No Android speech recognition service is installed or enabled.");
            return;
        }
        try {
            if (speechRecognizer != null) speechRecognizer.destroy();
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onError(int error) {
                    String message = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                            ? "Microphone permission denied."
                            : "Speech recognition error " + error + ". Check your Android speech service and internet.";
                    sendSpeechError(message);
                }
                @Override public void onResults(Bundle results) {
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String transcript = (matches == null || matches.isEmpty()) ? "" : matches.get(0);
                    String safe = org.json.JSONObject.quote(transcript);
                    runOnUiThread(() -> {
                        if (webView != null) webView.evaluateJavascript("window.jeezyNativeSpeechResult && window.jeezyNativeSpeechResult(" + safe + ")", null);
                    });
                }
                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            speechRecognizer.startListening(intent);
        } catch (Exception e) {
            sendSpeechError("Could not start Android speech recognition: " + e.getMessage());
        }
    }

    private void sendSpeechError(String message) {
        String safe = org.json.JSONObject.quote(message == null ? "Unknown speech error" : message);
        runOnUiThread(() -> {
            if (webView != null) webView.evaluateJavascript("window.jeezyNativeSpeechError && window.jeezyNativeSpeechError(" + safe + ")", null);
        });
    }

    // API credentials are encrypted at rest with a non-exportable Android Keystore key.
    private static final String KEY_ALIAS = "jeezy_os_api_secrets_v1";
    private static final String PREFS_NAME = "jeezy_secure_secrets";

    public class SecureStore {
        @JavascriptInterface
        public String getSecret(String name) {
            if (!validSecretName(name)) return "";
            try {
                SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                String encoded = prefs.getString(name, null);
                if (encoded == null) return "";
                byte[] packed = Base64.decode(encoded, Base64.NO_WRAP);
                ByteBuffer buffer = ByteBuffer.wrap(packed);
                byte[] iv = new byte[12];
                buffer.get(iv);
                byte[] ciphertext = new byte[buffer.remaining()];
                buffer.get(ciphertext);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), new GCMParameterSpec(128, iv));
                return new String(cipher.doFinal(ciphertext), java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public boolean setSecret(String name, String value) {
            if (!validSecretName(name) || value == null) return false;
            try {
                SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                if (value.isEmpty()) return prefs.edit().remove(name).commit();
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey());
                byte[] iv = cipher.getIV();
                byte[] ciphertext = cipher.doFinal(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                ByteBuffer buffer = ByteBuffer.allocate(iv.length + ciphertext.length);
                buffer.put(iv);
                buffer.put(ciphertext);
                String encoded = Base64.encodeToString(buffer.array(), Base64.NO_WRAP);
                return prefs.edit().putString(name, encoded).commit();
            } catch (Exception e) {
                return false;
            }
        }
    }

    private boolean validSecretName(String name) {
        return name != null && (name.equals("elevenlabs")
                || name.matches("ai:(openai|gemini|ollama|lm|custom)"));
    }

    private SecretKey getOrCreateSecretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        java.security.Key existing = keyStore.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (pendingRequest != null) {
            pendingRequest.deny();
            pendingRequest = null;
        }

        if (speechRecognizer != null) { speechRecognizer.destroy(); speechRecognizer = null; }
        if (webView != null) {
            webView.destroy();
        }

        super.onDestroy();
    }
}

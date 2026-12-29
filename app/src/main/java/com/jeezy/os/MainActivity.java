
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
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.media.AudioAttributes;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.Bundle;
import android.widget.Toast;
import android.content.SharedPreferences;
import android.util.Base64;
import org.json.JSONObject;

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
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    private WebView webView;
    private android.webkit.ValueCallback<android.net.Uri[]> fileChooserCallback;
    private static final int FILE_CHOOSER_CODE = 1003;
    private PermissionRequest pendingRequest;
    private SpeechRecognizer speechRecognizer;
    private TextToSpeech textToSpeech;
    private boolean ttsReady = false;
    private final ConcurrentLinkedQueue<String[]> pendingTts = new ConcurrentLinkedQueue<>();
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

        textToSpeech = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS && textToSpeech != null) {
                int language = textToSpeech.setLanguage(Locale.US);
                ttsReady = language != TextToSpeech.LANG_MISSING_DATA
                        && language != TextToSpeech.LANG_NOT_SUPPORTED;
                if (ttsReady) {
                    textToSpeech.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build());
                    textToSpeech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String utteranceId) {}
                        @Override public void onDone(String utteranceId) { sendTtsDone(utteranceId, ""); }
                        @Override public void onError(String utteranceId) { sendTtsDone(utteranceId, "Android text-to-speech playback failed."); }
                    });
                    String[] item;
                    while ((item = pendingTts.poll()) != null) speakNativeNow(item[0], item[1], Float.parseFloat(item[2]), Float.parseFloat(item[3]));
                }
            }
        });
        webView = new WebView(this);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                android.net.Uri uri = request.getUrl();
                boolean trusted = "https".equals(uri.getScheme()) && APP_HOST.equals(uri.getHost());
                return request.isForMainFrame() && !trusted;
            }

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
        webView.addJavascriptInterface(new NativeApi(), "JeezyNativeApi");
        webView.addJavascriptInterface(new NativeSpeech(), "JeezyNativeSpeech");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, android.webkit.ValueCallback<android.net.Uri[]> callback, WebChromeClient.FileChooserParams params) {
                if (fileChooserCallback != null) fileChooserCallback.onReceiveValue(null);
                fileChooserCallback = callback;
                try {
                    Intent intent = params.createIntent();
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(intent, FILE_CHOOSER_CODE);
                } catch (Exception e) {
                    fileChooserCallback = null;
                    callback.onReceiveValue(null);
                    Toast.makeText(MainActivity.this, "No file picker available.", Toast.LENGTH_LONG).show();
                }
                return true;
            }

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

        // Keep the WebView above Android navigation and keyboard insets.
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            android.widget.FrameLayout root = new android.widget.FrameLayout(this);
            root.addView(webView, new android.widget.FrameLayout.LayoutParams(-1, -1));
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout()
                    | android.view.WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
            setContentView(root);
            root.requestApplyInsets();
        } else {
            setContentView(webView);
        }

        webView.loadUrl(
                "https://appassets.androidplatform.net/assets/index.html"
        );
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_CODE && fileChooserCallback != null) {
            android.webkit.ValueCallback<android.net.Uri[]> callback = fileChooserCallback;
            fileChooserCallback = null;
            callback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
        }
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
        public boolean speak(String text, String utteranceId, float rate, float pitch) {
            if (text == null || text.trim().isEmpty() || text.length() > 12000) return false;
            String id = utteranceId == null ? "" : utteranceId.replaceAll("[^A-Za-z0-9_-]", "");
            runOnUiThread(() -> {
                String[] item = new String[]{text, id, String.valueOf(Math.max(0.5f, Math.min(2.0f, rate))), String.valueOf(Math.max(0.5f, Math.min(2.0f, pitch)))};
                if (ttsReady && textToSpeech != null) speakNativeNow(item[0], item[1], Float.parseFloat(item[2]), Float.parseFloat(item[3]));
                else pendingTts.add(item);
            });
            return true;
        }
        @JavascriptInterface
        public void stopSpeaking() {
            runOnUiThread(() -> {
                pendingTts.clear();
                if (textToSpeech != null) textToSpeech.stop();
            });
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

    private void speakNativeNow(String text, String id, float rate, float pitch) {
        if (textToSpeech == null || !ttsReady) return;
        textToSpeech.setSpeechRate(rate);
        textToSpeech.setPitch(pitch);
        textToSpeech.speak(text, TextToSpeech.QUEUE_ADD, null, id);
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
                    String message;
                    switch (error) {
                        case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                            message = "Speech service timed out. Check your connection and try again.";
                            break;
                        case SpeechRecognizer.ERROR_NETWORK:
                            message = "Speech service network error. Check your internet connection.";
                            break;
                        case SpeechRecognizer.ERROR_AUDIO:
                            message = "Android could not capture microphone audio. Check microphone access and try again.";
                            break;
                        case SpeechRecognizer.ERROR_SERVER:
                            message = "Android speech server returned an error. Try again shortly.";
                            break;
                        case SpeechRecognizer.ERROR_CLIENT:
                            message = "Speech recognition was interrupted. Tap the microphone again.";
                            break;
                        case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                            message = "I didn't hear speech. Tap the microphone and start speaking.";
                            break;
                        case SpeechRecognizer.ERROR_NO_MATCH:
                            message = "I couldn't make out any words. Move closer to the microphone and speak clearly.";
                            break;
                        case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                            message = "Android speech service is busy. Wait a moment and try again.";
                            break;
                        case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                            message = "Microphone permission denied. Allow microphone access in Android app settings.";
                            break;
                        case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:
                            message = "Android speech service is receiving too many requests. Wait briefly and retry.";
                            break;
                        case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:
                            message = "Android speech service disconnected. Check that Google's speech services are enabled and updated.";
                            break;
                        default:
                            message = "Android speech recognition error " + error + ". You can still type messages.";
                    }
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
            // Give short pauses more room before ending a spoken message.
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1000L);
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


    // Native HTTPS requests avoid WebView CORS restrictions. Secrets are read
    // directly from encrypted Android storage and are never returned to JavaScript.
    public class NativeApi {
        @JavascriptInterface
        public void requestExtraVoiceAsync(String requestId, String provider, String text) {
            new Thread(() -> {
                HttpURLConnection c = null;
                JSONObject out = new JSONObject();
                try {
                    if (provider == null || !provider.matches("openai|google|azure") || text == null || text.length() > 5000)
                        throw new IllegalArgumentException("Invalid voice request.");
                    String secret = new SecureStore().getSecret("tts:" + provider);
                    if (secret.isEmpty()) throw new IllegalStateException("Add the voice provider key in Settings.");
                    String endpoint = provider.equals("openai") ? "https://api.openai.com/v1/audio/speech" :
                        provider.equals("google") ? "https://texttospeech.googleapis.com/v1/text:synthesize" :
                        "https://eastus.tts.speech.microsoft.com/cognitiveservices/v1";
                    c = (HttpURLConnection) new URL(endpoint).openConnection();
                    c.setRequestMethod("POST"); c.setConnectTimeout(20000); c.setReadTimeout(90000); c.setDoOutput(true);
                    byte[] bytes;
                    if (provider.equals("azure")) {
                        c.setRequestProperty("Ocp-Apim-Subscription-Key", secret);
                        c.setRequestProperty("Content-Type", "application/ssml+xml");
                        c.setRequestProperty("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3");
                        String escaped = text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
                        bytes = ("<speak version='1.0' xml:lang='en-US'><voice name='en-US-GuyNeural'>" + escaped + "</voice></speak>").getBytes(StandardCharsets.UTF_8);
                    } else {
                        JSONObject body = new JSONObject();
                        c.setRequestProperty("Content-Type", "application/json");
                        if (provider.equals("openai")) {
                            c.setRequestProperty("Authorization", "Bearer " + secret);
                            body.put("model", "tts-1"); body.put("voice", "onyx"); body.put("input", text);
                        } else {
                            c.setRequestProperty("X-Goog-Api-Key", secret);
                            body.put("input", new JSONObject().put("text", text));
                            body.put("voice", new JSONObject().put("languageCode", "en-US").put("name", "en-US-Standard-D"));
                            body.put("audioConfig", new JSONObject().put("audioEncoding", "MP3"));
                        }
                        bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                    }
                    c.setFixedLengthStreamingMode(bytes.length);
                    try (java.io.OutputStream os = c.getOutputStream()) { os.write(bytes); }
                    int status = c.getResponseCode();
                    if (status < 200 || status >= 300) throw new IllegalStateException("Voice provider returned HTTP " + status);
                    byte[] audio = readBytesLimited(c.getInputStream(), 8 * 1024 * 1024);
                    if (provider.equals("google")) {
                        JSONObject response = new JSONObject(new String(audio, StandardCharsets.UTF_8));
                        out.put("audio", response.getString("audioContent"));
                    } else out.put("audio", Base64.encodeToString(audio, Base64.NO_WRAP));
                    out.put("ok", true);
                } catch (Exception e) {
                    try { out.put("ok", false); out.put("error", e.getMessage() == null ? "Voice request failed." : e.getMessage()); } catch (Exception ignored) {}
                } finally { if (c != null) c.disconnect(); }
                deliverNativeResult(requestId, out.toString());
            }, "Jeezy-Extra-Voice").start();
        }

        @JavascriptInterface
        public void requestAiAsync(String requestId, String provider, String base, String model, String bodyJson) {
            new Thread(() -> {
                String result = requestAi(provider, base, model, bodyJson);
                deliverNativeResult(requestId, result);
            }, "Jeezy-AI-Network").start();
        }

        @JavascriptInterface
        public void requestElevenLabsAsync(String requestId, String voiceId, String text) {
            new Thread(() -> {
                String result = requestElevenLabs(voiceId, text);
                deliverNativeResult(requestId, result);
            }, "Jeezy-Voice-Network").start();
        }

        public String requestAi(String provider, String base, String model, String bodyJson) {
            HttpURLConnection connection = null;
            try {
                if (provider == null || !provider.matches("gemini|openai|ollama|lm|custom"))
                    throw new IllegalArgumentException("Unsupported AI provider.");
                if (base == null || model == null || bodyJson == null || bodyJson.length() > 1500000)
                    throw new IllegalArgumentException("Invalid or oversized AI request.");
                String root = base.trim().replaceAll("/+$", "");
                String endpoint = "gemini".equals(provider)
                    ? root + "/models/" + URLEncoder.encode(model, "UTF-8").replace("+", "%20") + ":generateContent"
                    : (root.endsWith("/chat/completions") ? root : root + "/chat/completions");
                URL url = new URL(endpoint);
                if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getUserInfo() != null)
                    throw new IllegalArgumentException("AI endpoint must use HTTPS.");
                String secret = new SecureStore().getSecret("ai:" + provider);
                if (("gemini".equals(provider) || "openai".equals(provider)) && secret.isEmpty())
                    throw new IllegalStateException("Enter your " + ("gemini".equals(provider) ? "Gemini" : "OpenAI") + " API key in Settings.");
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(90000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setRequestProperty("Accept", "application/json");
                if ("gemini".equals(provider)) connection.setRequestProperty("x-goog-api-key", secret);
                else if (!secret.isEmpty()) connection.setRequestProperty("Authorization", "Bearer " + secret);
                byte[] payload = bodyJson.getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(payload.length);
                try (java.io.OutputStream os = connection.getOutputStream()) { os.write(payload); }
                int status = connection.getResponseCode();
                InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
                JSONObject result = new JSONObject();
                result.put("ok", status >= 200 && status < 300);
                result.put("status", status);
                result.put("body", readLimited(stream, 2 * 1024 * 1024));
                return result.toString();
            } catch (Exception e) {
                try {
                    JSONObject result = new JSONObject();
                    result.put("ok", false);
                    result.put("status", 0);
                    result.put("error", e.getMessage() == null ? "Native AI request failed." : e.getMessage());
                    return result.toString();
                } catch (Exception ignored) { return "{\"ok\":false,\"status\":0,\"error\":\"Native AI request failed.\"}"; }
            } finally { if (connection != null) connection.disconnect(); }
        }

        public String requestElevenLabs(String voiceId, String text) {
            HttpURLConnection connection = null;
            try {
                if (voiceId == null || !voiceId.matches("[A-Za-z0-9_-]{3,100}") || text == null || text.length() > 5000)
                    throw new IllegalArgumentException("Invalid voice request.");
                String secret = new SecureStore().getSecret("elevenlabs");
                if (secret.isEmpty()) throw new IllegalStateException("Set your ElevenLabs API key in Settings.");
                URL url = new URL("https://api.elevenlabs.io/v1/text-to-speech/" + voiceId);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(90000);
                connection.setDoOutput(true);
                connection.setRequestProperty("xi-api-key", secret);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setRequestProperty("Accept", "audio/mpeg");
                JSONObject payload = new JSONObject();
                payload.put("text", text);
                payload.put("model_id", "eleven_multilingual_v2");
                byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (java.io.OutputStream os = connection.getOutputStream()) { os.write(bytes); }
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) {
                    String error = readLimited(connection.getErrorStream(), 16000);
                    throw new IllegalStateException("ElevenLabs " + status + (error.isEmpty() ? "" : ": " + error));
                }
                byte[] audio = readBytesLimited(connection.getInputStream(), 8 * 1024 * 1024);
                JSONObject result = new JSONObject();
                result.put("ok", true);
                result.put("audio", Base64.encodeToString(audio, Base64.NO_WRAP));
                return result.toString();
            } catch (Exception e) {
                try {
                    JSONObject result = new JSONObject();
                    result.put("ok", false);
                    result.put("error", e.getMessage() == null ? "Voice request failed." : e.getMessage());
                    return result.toString();
                } catch (Exception ignored) { return "{\"ok\":false,\"error\":\"Voice request failed.\"}"; }
            } finally { if (connection != null) connection.disconnect(); }
        }
    }

    private void sendTtsDone(String id, String error) {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,80}")) return;
        String safeId = JSONObject.quote(id), safeError = JSONObject.quote(error == null ? "" : error);
        runOnUiThread(() -> {
            if (webView != null) webView.evaluateJavascript(
                    "window.jeezyNativeTtsDone && window.jeezyNativeTtsDone(" + safeId + "," + safeError + ")", null);
        });
    }

    private void deliverNativeResult(String requestId, String result) {
        if (requestId == null || !requestId.matches("[A-Za-z0-9_-]{1,80}")) return;
        String safeId = JSONObject.quote(requestId);
        String safeResult = JSONObject.quote(result == null ? "{}" : result);
        runOnUiThread(() -> {
            if (webView != null) webView.evaluateJavascript(
                "window.jeezyNativeResponse && window.jeezyNativeResponse(" + safeId + "," + safeResult + ")", null
            );
        });
    }

    private String readLimited(InputStream stream, int maxBytes) throws Exception {
        if (stream == null) return "";
        return new String(readBytesLimited(stream, maxBytes), StandardCharsets.UTF_8);
    }

    private byte[] readBytesLimited(InputStream stream, int maxBytes) throws Exception {
        if (stream == null) return new byte[0];
        try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count, total = 0;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > maxBytes) throw new IllegalStateException("Server response exceeded the size limit.");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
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
                || name.matches("ai:(openai|gemini|ollama|lm|custom)") || name.matches("tts:(openai|google|azure)"));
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
        if (fileChooserCallback != null) { fileChooserCallback.onReceiveValue(null); fileChooserCallback = null; }
        if (pendingRequest != null) {
            pendingRequest.deny();
            pendingRequest = null;
        }

        if (speechRecognizer != null) { speechRecognizer.destroy(); speechRecognizer = null; }
        if (textToSpeech != null) { textToSpeech.stop(); textToSpeech.shutdown(); textToSpeech = null; }
        if (webView != null) {
            webView.destroy();
        }

        super.onDestroy();
    }
}

package uz.muhammadziyo.ovozlijadval;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.util.ArrayList;

public class MainActivity extends Activity {
    private static final int AUDIO_PERMISSION_REQUEST = 1;
    private static final int SPEECH_ACTIVITY_REQUEST = 2;
    private WebView webView;
    private SpeechRecognizer recognizer;
    private String requestedLanguage = "en-US";
    private boolean fallbackRequested = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new SpeechBridge(), "AndroidSpeech");
        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        webView.destroy();
        super.onDestroy();
    }

    private final class SpeechBridge {
        @JavascriptInterface
        public void start(String language) {
            requestedLanguage = language;
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, AUDIO_PERMISSION_REQUEST);
                } else {
                    startRecognition();
                }
            });
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(() -> {
                if (recognizer != null) recognizer.stopListening();
            });
        }

        @JavascriptInterface
        public void cancel() {
            runOnUiThread(() -> {
                if (recognizer != null) recognizer.cancel();
                callJs("__androidSpeechEnd()");
            });
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != AUDIO_PERMISSION_REQUEST) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startRecognition();
        } else {
            callJs("__androidSpeechError('not-allowed');__androidSpeechEnd()");
        }
    }

    private void startRecognition() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            startSpeechActivity();
            return;
        }
        fallbackRequested = false;
        if (recognizer != null) recognizer.destroy();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { callJs("__androidSpeechStart()"); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onError(int error) {
                String mapped = mapError(error);
                if (!fallbackRequested && (mapped.equals("network") || mapped.equals("service-not-allowed") || mapped.equals("no-speech"))) {
                    runOnUiThread(MainActivity.this::startSpeechActivity);
                    return;
                }
                callJs("__androidSpeechError(" + JSONObject.quote(mapped) + ");__androidSpeechEnd()");
            }
            @Override public void onResults(Bundle results) {
                sendResults(results, true);
                callJs("__androidSpeechEnd()");
            }
            @Override public void onPartialResults(Bundle results) { sendResults(results, false); }
            @Override public void onEvent(int eventType, Bundle params) {}
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, requestedLanguage);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        recognizer.startListening(intent);
    }

    private void sendResults(Bundle results, boolean isFinal) {
        ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null || matches.isEmpty()) return;
        callJs("__androidSpeechResult(" + JSONObject.quote(matches.get(0)) + "," + isFinal + ")");
    }

    private String mapError(int error) {
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) return "not-allowed";
        if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) return "network";
        if (error == SpeechRecognizer.ERROR_AUDIO) return "audio-capture";
        if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) return "language-not-supported";
        if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_SERVER) return "service-not-allowed";
        return "no-speech";
    }

    private void startSpeechActivity() {
        if (fallbackRequested) return;
        fallbackRequested = true;
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, requestedLanguage);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Gapiring...");
        try {
            startActivityForResult(intent, SPEECH_ACTIVITY_REQUEST);
        } catch (Exception e) {
            fallbackRequested = false;
            callJs("__androidSpeechError('service-not-allowed');__androidSpeechEnd()");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != SPEECH_ACTIVITY_REQUEST) return;
        fallbackRequested = false;
        if (resultCode != Activity.RESULT_OK || data == null) {
            callJs("__androidSpeechError('dismissed');__androidSpeechEnd()");
            return;
        }
        ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (matches == null || matches.isEmpty()) {
            callJs("__androidSpeechError('no-speech');__androidSpeechEnd()");
            return;
        }
        callJs("__androidSpeechResult(" + JSONObject.quote(matches.get(0)) + ",true);__androidSpeechEnd()");
    }

    private void callJs(String script) {
        runOnUiThread(() -> {
            if (webView != null) webView.evaluateJavascript(script, null);
        });
    }
}

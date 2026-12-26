package com.pratik.mitra;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.ArrayList;
import java.util.Locale;

/** Listening and talking. Every method must be called on the main thread. */
class Voice implements RecognitionListener {
    private static final int CHUNK = 3000; // speech engines refuse very long text

    private final MainActivity host;
    private SpeechRecognizer recognizer;
    private boolean listening;
    private TextToSpeech tts;
    private boolean ttsReady;
    private boolean ttsFailed;
    private Runnable waiting;
    private int round; // makes callbacks from an earlier, stopped speech harmless

    Voice(MainActivity host) {
        this.host = host;
    }

    void listen(String lang) {
        stop();
        if (!SpeechRecognizer.isRecognitionAvailable(host)) {
            host.listenWithSystemScreen(lang);
            return;
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(host);
            recognizer.setRecognitionListener(this);
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, host.getPackageName())
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        if (!lang.isEmpty()) i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        // Without internet, phones can still use languages downloaded in their voice typing settings.
        if (offline()) i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        listening = true;
        recognizer.startListening(i);
    }

    @SuppressWarnings("deprecation") // the newer way needs Android 6
    private boolean offline() {
        ConnectivityManager m = (ConnectivityManager) host.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo n = m == null ? null : m.getActiveNetworkInfo();
        return n == null || !n.isConnected();
    }

    void speak(String text, String lang) {
        stop();
        if (tts == null) {
            tts = new TextToSpeech(host.getApplicationContext(), status -> host.runOnUiThread(() -> {
                ttsReady = status == TextToSpeech.SUCCESS;
                ttsFailed = !ttsReady;
                Runnable w = waiting;
                waiting = null;
                if (w != null) w.run();
            }));
        }
        if (ttsReady || ttsFailed) speakNow(text, lang);
        else waiting = () -> speakNow(text, lang);
    }

    private void speakNow(String text, String lang) {
        if (tts == null) return;
        if (ttsFailed) {
            host.voiceEvent("novoice", "This phone has no text-to-speech engine.");
            return;
        }
        Locale locale = Locale.forLanguageTag(lang);
        if (tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) {
            host.voiceEvent("novoice", "Your phone has no " + locale.getDisplayLanguage(Locale.ENGLISH)
                    + " voice. You can add one in your phone's text-to-speech settings.");
            return;
        }
        int mine = ++round;
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
            }

            @Override
            public void onDone(String id) {
                finished(id);
            }

            @Override
            public void onError(String id) {
                finished(id);
            }

            private void finished(String id) {
                host.runOnUiThread(() -> {
                    if (mine == round && "last".equals(id)) host.voiceEvent("spoken", "");
                });
            }
        });
        for (int at = 0; at < text.length(); ) {
            int end = Math.min(text.length(), at + CHUNK);
            if (end < text.length()) {
                int space = text.lastIndexOf(' ', end);
                if (space > at) end = space;
            }
            boolean last = end >= text.length();
            tts.speak(text.substring(at, end), TextToSpeech.QUEUE_ADD, null, last ? "last" : "part");
            at = end;
        }
    }

    void stop() {
        round++;
        waiting = null;
        listening = false;
        if (recognizer != null) recognizer.cancel();
        if (tts != null && ttsReady) tts.stop();
    }

    void destroy() {
        stop();
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
        recognizer = null;
        tts = null;
    }

    private static String first(Bundle b) {
        ArrayList<String> said = b == null ? null
                : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return said == null || said.isEmpty() ? "" : said.get(0);
    }

    @Override
    public void onResults(Bundle b) {
        if (!listening) return;
        listening = false;
        String text = first(b);
        host.voiceEvent(text.isEmpty() ? "none" : "final", text);
    }

    @Override
    public void onPartialResults(Bundle b) {
        if (listening) host.voiceEvent("partial", first(b));
    }

    @Override
    public void onError(int error) {
        if (!listening) return;
        listening = false;
        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            host.voiceEvent("none", "");
        } else if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
            host.voiceEvent("error", "Voice typing needs internet, unless you download your language in the Google app: Settings, Voice, Offline speech recognition. You can also type the command.");
        } else {
            host.voiceEvent("error", "Voice typing stopped working (code " + error + "). Try again.");
        }
    }

    @Override
    public void onReadyForSpeech(Bundle b) {
    }

    @Override
    public void onBeginningOfSpeech() {
    }

    @Override
    public void onRmsChanged(float v) {
    }

    @Override
    public void onBufferReceived(byte[] b) {
    }

    @Override
    public void onEndOfSpeech() {
    }

    @Override
    public void onEvent(int type, Bundle b) {
    }
}

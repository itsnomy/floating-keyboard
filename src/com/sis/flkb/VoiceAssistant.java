package com.sis.flkb;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Offline-preferring speech recognition wrapper (Android on-device recognizer).
 * Uses EXTRA_PREFER_OFFLINE so speech stays on the device when the offline
 * language pack is installed; no audio leaves the phone in that mode.
 */
public class VoiceAssistant {

    public interface Listener {
        void onStatus(String message);
        void onTranscript(String transcript);
        void onListeningChanged(boolean listening);
    }

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private Intent recognizerIntent;
    private boolean listening = false;
    private boolean continuous = false;
    private boolean destroyed = false;
    private int errorStreak = 0;

    public VoiceAssistant(Context context, Listener listener, boolean onlineFallback) {
        this.context = context;
        this.listener = listener;
        recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !onlineFallback);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200);
    }

    public static boolean available(Context context) {
        return SpeechRecognizer.isRecognitionAvailable(context);
    }

    public void setOnlineFallback(boolean online) {
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !online);
    }

    public boolean isListening() { return listening; }

    public void start(boolean continuousMode) {
        if (destroyed) return;
        continuous = continuousMode;
        errorStreak = 0;
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context);
            recognizer.setRecognitionListener(callback);
        }
        listening = true;
        listener.onListeningChanged(true);
        listener.onStatus(continuous ? "Voice: listening (say 'stop listening')" : "Voice: listening…");
        try {
            recognizer.startListening(recognizerIntent);
        } catch (Throwable t) {
            listening = false;
            listener.onListeningChanged(false);
            listener.onStatus("Voice start failed: " + t.getMessage());
        }
    }

    public void stop() {
        continuous = false;
        errorStreak = 0;
        handler.removeCallbacksAndMessages(null);
        listening = false;
        if (recognizer != null) {
            try { recognizer.stopListening(); } catch (Throwable ignored) {}
            try { recognizer.cancel(); } catch (Throwable ignored) {}
        }
        listener.onListeningChanged(false);
        listener.onStatus("Voice: stopped");
    }

    public void destroy() {
        destroyed = true;
        handler.removeCallbacksAndMessages(null);
        listening = false;
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Throwable ignored) {}
            recognizer = null;
        }
    }

    private void restartIfContinuous() {
        if (!destroyed && continuous) {
            handler.postDelayed(new Runnable() {
                @Override public void run() { if (continuous && !destroyed) start(true); }
            }, 250);
        } else {
            listening = false;
            listener.onListeningChanged(false);
        }
    }

    private final RecognitionListener callback = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle params) {}

        @Override public void onBeginningOfSpeech() {}

        @Override public void onRmsChanged(float rmsdB) {}

        @Override public void onBufferReceived(byte[] buffer) {}

        @Override public void onEndOfSpeech() {
            if (!continuous) {
                listener.onStatus("Voice: processing…");
            }
        }

        @Override public void onPartialResults(Bundle results) {
            ArrayList<String> parts = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (parts != null && parts.size() > 0) {
                listener.onStatus("Voice: " + parts.get(0));
            }
        }

        @Override public void onResults(Bundle results) {
            errorStreak = 0;
            ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (matches != null && matches.size() > 0) {
                String text = matches.get(0);
                listener.onTranscript(text);
                listener.onStatus("Voice: " + text);
            }
            restartIfContinuous();
        }

        @Override public void onError(int error) {
            errorStreak++;
            listening = false;
            listener.onListeningChanged(false);
            String msg;
            switch (error) {
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                    msg = "Voice: grant microphone permission in Settings";
                    errorStreak = 99;
                    break;
                case SpeechRecognizer.ERROR_NO_MATCH:
                    msg = "Voice: didn't catch that";
                    break;
                case SpeechRecognizer.ERROR_NETWORK:
                case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                    msg = "Voice: offline pack missing / no network";
                    errorStreak = 99;
                    break;
                case 11: // ERROR_LANGUAGE_NOT_SUPPORTED (API 29)
                    msg = "Voice: language unsupported";
                    errorStreak = 99;
                    break;
                case 12: // ERROR_LANGUAGE_UNAVAILABLE (API 31) - offline pack not downloaded
                    msg = "Voice error 12: offline pack missing for this language";
                    errorStreak = 99;
                    break;
                case SpeechRecognizer.ERROR_SERVER:
                    msg = "Voice: speech service unavailable";
                    break;
                case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                    msg = "Voice: busy";
                    break;
                default:
                    msg = "Voice error " + error;
                    break;
            }
            listener.onStatus(msg);
            if (continuous && errorStreak < 3 && error != SpeechRecognizer.ERROR_NO_MATCH) {
                handler.postDelayed(new Runnable() {
                    @Override public void run() { if (continuous && !destroyed) start(true); }
                }, 600);
            } else if (continuous && error == SpeechRecognizer.ERROR_NO_MATCH && errorStreak < 5) {
                handler.postDelayed(new Runnable() {
                    @Override public void run() { if (continuous && !destroyed) start(true); }
                }, 300);
            } else {
                continuous = false;
            }
        }

        @Override public void onEvent(int eventType, Bundle params) {}
    };
}

package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "VoiceInputController"

sealed interface VoiceCaptureState {
    data object Idle : VoiceCaptureState
    data class Listening(
        val partialTranscript: String = "",
        val audioLevel: Float = 0f,
    ) : VoiceCaptureState

    data class Error(val message: String) : VoiceCaptureState
}

/**
 * Dedicated voice-capture and speech-to-text module backed by Android SpeechRecognizer.
 * Captures user microphone speech, streams live partial transcripts and RMS amplitude levels,
 * and hands finalized recognized text directly to the Gemini processing callback.
 */
class VoiceInputController(
    context: Context,
    private val onFinalTranscript: (String) -> Unit,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow<VoiceCaptureState>(VoiceCaptureState.Idle)
    val state: StateFlow<VoiceCaptureState> = _state.asStateFlow()

    val isRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening() {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.value = VoiceCaptureState.Error(
                    "Voice recognition service is unavailable on this device. You can type your command below."
                )
                return@post
            }

            try {
                destroyRecognizerInternal()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                recognizer.setRecognitionListener(createRecognitionListener())
                speechRecognizer = recognizer

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                }

                _state.value = VoiceCaptureState.Listening(partialTranscript = "", audioLevel = 0.08f)
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to start SpeechRecognizer", e)
                _state.value = VoiceCaptureState.Error(
                    "Could not start microphone capture: ${e.localizedMessage ?: "Unknown error"}"
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping SpeechRecognizer", e)
            }
        }
    }

    fun cancelListening() {
        mainHandler.post {
            try {
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error cancelling SpeechRecognizer", e)
            }
            _state.value = VoiceCaptureState.Idle
        }
    }

    fun clearError() {
        if (_state.value is VoiceCaptureState.Error) {
            _state.value = VoiceCaptureState.Idle
        }
    }

    fun release() {
        mainHandler.post {
            destroyRecognizerInternal()
            _state.value = VoiceCaptureState.Idle
        }
    }

    private fun destroyRecognizerInternal() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing SpeechRecognizer", e)
        } finally {
            speechRecognizer = null
        }
    }

    private fun createRecognitionListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _state.value = VoiceCaptureState.Listening(partialTranscript = "", audioLevel = 0.12f)
        }

        override fun onBeginningOfSpeech() {
            val current = _state.value as? VoiceCaptureState.Listening
            _state.value = VoiceCaptureState.Listening(
                partialTranscript = current?.partialTranscript.orEmpty(),
                audioLevel = 0.35f,
            )
        }

        override fun onRmsChanged(rmsdB: Float) {
            val current = _state.value as? VoiceCaptureState.Listening ?: return
            // SpeechRecognizer RMS dB typically ranges from -2f to 10f. Normalize cleanly to 0..1.
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
            _state.value = current.copy(audioLevel = normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            val current = _state.value as? VoiceCaptureState.Listening ?: return
            _state.value = current.copy(audioLevel = 0.1f)
        }

        override fun onError(error: Int) {
            val currentPartial = (_state.value as? VoiceCaptureState.Listening)?.partialTranscript.orEmpty()
            // If speech ended with a usable partial transcript before a no-match timeout, deliver it seamlessly.
            if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                currentPartial.isNotBlank()
            ) {
                _state.value = VoiceCaptureState.Idle
                onFinalTranscript(currentPartial.trim())
                return
            }

            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone availability."
                SpeechRecognizer.ERROR_CLIENT -> "Voice capture stopped."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice input."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network issue during speech recognition. Try again or type below."
                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap the orb to speak again or type below."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Wait a moment and try again."
                SpeechRecognizer.ERROR_SERVER -> "Speech recognition service error. Try again shortly."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the orb when ready."
                else -> "Voice capture unavailable (code $error). You can type your command below."
            }
            Log.w(TAG, "SpeechRecognizer error=$error: $message")
            _state.value = if (error == SpeechRecognizer.ERROR_CLIENT) {
                VoiceCaptureState.Idle
            } else {
                VoiceCaptureState.Error(message)
            }
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val recognizedText = matches?.firstOrNull()?.trim().orEmpty()
            _state.value = VoiceCaptureState.Idle
            if (recognizedText.isNotBlank()) {
                onFinalTranscript(recognizedText)
            } else {
                _state.value = VoiceCaptureState.Error("No words recognized. Tap the orb to try again.")
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            if (partial.isNotBlank()) {
                val current = _state.value as? VoiceCaptureState.Listening
                _state.value = VoiceCaptureState.Listening(
                    partialTranscript = partial,
                    audioLevel = current?.audioLevel ?: 0.25f,
                )
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}

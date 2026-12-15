package app.nudge.tutor.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface DictationState {
    data object Idle : DictationState

    /** Listening; [partial] is what was understood so far. */
    data class Listening(val partial: String) : DictationState

    /** Nothing was understood (silence or noise). */
    data object NoSpeech : DictationState
    data object Unavailable : DictationState
    data object Failed : DictationState
}

/**
 * Speech to text with Android's [SpeechRecognizer]: on-device when the tablet supports it
 * (Android 12+), otherwise the default recognition service. Needs RECORD_AUDIO.
 */
object Dictation {
    private var recognizer: SpeechRecognizer? = null
    private var onResult: ((String) -> Unit)? = null

    private val mutableState = MutableStateFlow<DictationState>(DictationState.Idle)
    val state: StateFlow<DictationState> = mutableState.asStateFlow()

    fun isAvailable(context: Context): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    /** Starts listening; [result] gets the final text (not called if nothing was understood). */
    fun start(context: Context, language: String, result: (String) -> Unit) {
        stop()
        if (!isAvailable(context)) {
            mutableState.value = DictationState.Unavailable
            return
        }
        val app = context.applicationContext
        val onDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(app)
        val created = if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(app) else SpeechRecognizer.createSpeechRecognizer(app)
        recognizer = created
        onResult = result
        created.setRecognitionListener(listener)
        val tag = if (language.startsWith("en")) "en-GB" else "it-IT"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_800L)
        mutableState.value = DictationState.Listening("")
        created.startListening(intent)
    }

    /** Stops listening and keeps what was understood so far as the result. */
    fun finish() {
        recognizer?.stopListening()
    }

    /** Stops and discards. */
    fun stop() {
        onResult = null
        recognizer?.destroy()
        recognizer = null
        if (mutableState.value is DictationState.Listening) mutableState.value = DictationState.Idle
    }

    fun reset() {
        if (mutableState.value !is DictationState.Listening) mutableState.value = DictationState.Idle
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
            mutableState.value = DictationState.Listening(text)
        }

        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
            val callback = onResult
            release()
            if (text.isEmpty()) {
                mutableState.value = DictationState.NoSpeech
            } else {
                mutableState.value = DictationState.Idle
                callback?.invoke(text)
            }
        }

        override fun onError(error: Int) {
            release()
            mutableState.value = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> DictationState.NoSpeech
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                -> DictationState.Unavailable
                else -> DictationState.Failed
            }
        }
    }

    private fun release() {
        onResult = null
        recognizer?.destroy()
        recognizer = null
    }
}

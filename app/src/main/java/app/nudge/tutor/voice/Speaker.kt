package app.nudge.tutor.voice

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Reads tutor answers aloud with Android's text-to-speech engine (Samsung or Google, whichever
 * the tablet uses). Formulas are spelled out by [SpeechText].
 */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: (() -> Unit)? = null
    private var onFinished: (() -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())

    private val mutableSpeakingId = MutableStateFlow<Long?>(null)

    /** Id of the message being read, or null. */
    val speakingId: StateFlow<Long?> = mutableSpeakingId.asStateFlow()

    private const val CHUNK = 3_000

    private fun engine(context: Context): TextToSpeech {
        tts?.let { return it }
        val created = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                pending?.invoke()
            } else {
                // No usable speech engine: nothing will be read.
                mutableSpeakingId.value = null
                tts = null
            }
            pending = null
        }
        created.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) = Unit
            override fun onDone(utteranceId: String) {
                if (utteranceId.endsWith(":last")) main.post { finish(utteranceId) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) {
                main.post { finish(utteranceId) }
            }

            override fun onError(utteranceId: String, errorCode: Int) {
                main.post { finish(utteranceId) }
            }
            override fun onStop(utteranceId: String, interrupted: Boolean) = Unit
        })
        tts = created
        return created
    }

    /** Runs on the main thread; ignores callbacks of an earlier reading. */
    private fun finish(utteranceId: String? = null) {
        val current = mutableSpeakingId.value ?: return
        if (utteranceId != null && !utteranceId.startsWith("$current:")) return
        mutableSpeakingId.value = null
        val callback = onFinished
        onFinished = null
        callback?.invoke()
    }

    /**
     * Reads [markdown] aloud in [language] at [rate] (1.0 = normal). Stops anything being read.
     * [onDone] runs when reading ends normally (not when stopped).
     */
    fun speak(context: Context, id: Long, markdown: String, language: String, rate: Float, onDone: (() -> Unit)? = null) {
        val engine = engine(context)
        val start = {
            engine.stop()
            engine.language = if (language.startsWith("en")) Locale.UK else Locale.ITALIAN
            engine.setSpeechRate(rate)
            val text = SpeechText.fromMarkdown(markdown, language)
            val chunks = SpeechText.chunks(text, CHUNK)
            mutableSpeakingId.value = id
            onFinished = onDone
            chunks.forEachIndexed { index, chunk ->
                val utterance = if (index == chunks.lastIndex) "$id:$index:last" else "$id:$index"
                engine.speak(chunk, if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), utterance)
            }
            if (chunks.isEmpty()) finish()
        }
        if (ready) start() else {
            mutableSpeakingId.value = id
            pending = start
        }
    }

    fun stop() {
        onFinished = null
        pending = null
        tts?.stop()
        mutableSpeakingId.value = null
    }
}

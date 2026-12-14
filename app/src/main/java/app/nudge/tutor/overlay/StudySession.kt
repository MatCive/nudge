package app.nudge.tutor.overlay

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SessionState {
    /** No study session: no floating button, no notification. */
    STOPPED,

    /** Study session running and the floating button is on screen. */
    VISIBLE,

    /** Study session running but the student hid the button (long press). */
    HIDDEN,
}

/** Starts and stops the study session, i.e. the [OverlayService], and exposes its state to the UI. */
object StudySession {
    private val mutableState = MutableStateFlow(SessionState.STOPPED)
    val state: StateFlow<SessionState> = mutableState.asStateFlow()

    internal fun update(newState: SessionState) {
        mutableState.value = newState
    }

    /** Starts the session, or shows the button again if it was hidden. Safe to call repeatedly. */
    fun start(context: Context) {
        ContextCompat.startForegroundService(
            context,
            Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_START),
        )
    }

    /** Takes a new screen capture (the preview's "Retake"). */
    fun retake(context: Context) {
        context.startService(Intent(context, OverlayService::class.java).setAction(OverlayService.ACTION_CAPTURE))
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, OverlayService::class.java))
    }
}

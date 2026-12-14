package app.nudge.tutor.capture

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import app.nudge.tutor.overlay.OverlayService
import app.nudge.tutor.overlay.SessionState
import app.nudge.tutor.overlay.StudySession

/**
 * Invisible activity that shows Android's "Start sharing your screen?" dialog. The system only
 * lets an activity show it; the overlay service starts this one and gets the answer back.
 * It runs in its own task, so when it closes the student is back in the app they were using.
 */
class ProjectionConsentActivity : ComponentActivity() {

    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (StudySession.state.value != SessionState.STOPPED) {
            startService(
                Intent(this, OverlayService::class.java)
                    .setAction(OverlayService.ACTION_PROJECTION_RESULT)
                    .putExtra(OverlayService.EXTRA_RESULT_CODE, result.resultCode)
                    .putExtra(OverlayService.EXTRA_RESULT_DATA, result.data)
                    .putExtra(
                        OverlayService.EXTRA_CAPTURE_AFTER,
                        intent.getBooleanExtra(OverlayService.EXTRA_CAPTURE_AFTER, false),
                    ),
            )
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a rotation the dialog is already showing and its answer comes to the new instance.
        if (savedInstanceState != null) return
        val manager = getSystemService(MediaProjectionManager::class.java)
        try {
            consent.launch(manager.createScreenCaptureIntent())
        } catch (e: ActivityNotFoundException) {
            Log.w("ProjectionConsent", "No screen-capture dialog on this device", e)
            finish()
        }
    }
}

package app.nudge.tutor.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** The "Display over other apps" permission (SYSTEM_ALERT_WINDOW), which the floating button needs. */
object OverlayPermission {

    fun isGranted(context: Context): Boolean = Settings.canDrawOverlays(context)

    /**
     * Opens the system page where the user can grant the permission. Since Android 11 this is the
     * list of apps, not Nudge's own page, so the on-screen instructions tell the user to find Nudge.
     */
    fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
}

package app.nudge.tutor.overlay

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.nudge.tutor.MainActivity
import app.nudge.tutor.R
import kotlin.math.hypot

/**
 * Foreground service that runs during a study session and draws Nudge's floating button over
 * other apps. The button can be dragged, snaps to the nearest side, remembers its position and
 * keeps it across rotation. Tap opens a panel (a placeholder until the tutor arrives), long press
 * offers to hide the button until the next study session.
 */
class OverlayService : Service() {

    private lateinit var overlayContext: Context
    private lateinit var windowManager: WindowManager
    private lateinit var prefs: BubblePrefs

    private var bubble: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panel: View? = null
    private var snapAnimator: ValueAnimator? = null

    private val bubbleSize by lazy { resources.getDimensionPixelSize(R.dimen.bubble_size) }
    private val bubbleMargin by lazy { resources.getDimensionPixelSize(R.dimen.bubble_margin) }

    private val configCallbacks = object : ComponentCallbacks {
        override fun onConfigurationChanged(newConfig: Configuration) = scheduleReposition()

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = Unit
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        overlayContext = createOverlayContext()
        windowManager = overlayContext.getSystemService(WindowManager::class.java)
        prefs = BubblePrefs(this)
        if (overlayContext !== this) overlayContext.registerComponentCallbacks(configCallbacks)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopSelf()
            else -> {
                // Always go foreground first: the system requires it after startForegroundService().
                goForeground(hidden = false)
                if (!OverlayPermission.isGranted(this) || !showBubble()) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        scheduleReposition()
    }

    override fun onDestroy() {
        snapAnimator?.cancel()
        removePanel()
        removeBubble()
        if (overlayContext !== this) overlayContext.unregisterComponentCallbacks(configCallbacks)
        StudySession.update(SessionState.STOPPED)
        super.onDestroy()
    }

    // ---------------------------------------------------------------- bubble

    /** Adds the bubble if it is not already on screen. Returns false if the system refused it. */
    private fun showBubble(): Boolean {
        if (bubble != null) {
            StudySession.update(SessionState.VISIBLE)
            return true
        }
        val view = ImageView(overlayContext).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            setBackgroundResource(R.drawable.bubble_background)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = getString(R.string.bubble_description)
            setOnClickListener { showPanel(PanelMode.INFO) }
            setOnTouchListener(BubbleTouchListener())
        }
        val (x, y) = BubbleGeometry.position(usableArea(), bubbleSize, bubbleMargin, prefs.load())
        val params = overlayParams(bubbleSize, bubbleSize, focusable = false).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
        try {
            windowManager.addView(view, params)
        } catch (e: RuntimeException) {
            // Permission revoked or window token rejected.
            Log.w(TAG, "Could not add floating button", e)
            return false
        }
        bubble = view
        bubbleParams = params
        StudySession.update(SessionState.VISIBLE)
        goForeground(hidden = false)
        return true
    }

    private fun removeBubble() {
        bubble?.let { runCatching { windowManager.removeView(it) } }
        bubble = null
        bubbleParams = null
    }

    private fun hideBubble() {
        snapAnimator?.cancel()
        removePanel()
        removeBubble()
        StudySession.update(SessionState.HIDDEN)
        goForeground(hidden = true)
    }

    private fun moveBubble(x: Int, y: Int) {
        val view = bubble ?: return
        val params = bubbleParams ?: return
        params.x = x
        params.y = y
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    /** Slides the bubble to the nearest side and remembers where it ended up. */
    private fun snapToEdge() {
        val params = bubbleParams ?: return
        val area = usableArea()
        val placement = BubbleGeometry.snap(area, bubbleSize, bubbleMargin, params.x, params.y)
        prefs.save(placement)
        val (targetX, targetY) = BubbleGeometry.position(area, bubbleSize, bubbleMargin, placement)
        val startX = params.x
        val startY = params.y
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SNAP_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                moveBubble(
                    (startX + (targetX - startX) * t).toInt(),
                    (startY + (targetY - startY) * t).toInt(),
                )
            }
            start()
        }
    }

    private fun scheduleReposition() {
        // Let the window metrics settle after a rotation before measuring.
        bubble?.post { repositionBubble() }
    }

    /** Puts the bubble back at its remembered place, e.g. after the screen rotated. */
    private fun repositionBubble() {
        if (bubble == null) return
        snapAnimator?.cancel()
        val (x, y) = BubbleGeometry.position(usableArea(), bubbleSize, bubbleMargin, prefs.load())
        moveBubble(x, y)
    }

    private inner class BubbleTouchListener : View.OnTouchListener {
        private val touchSlop = ViewConfiguration.get(overlayContext).scaledTouchSlop
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false
        private var longPressed = false
        private var pressedView: View? = null

        private val longPress = Runnable {
            longPressed = true
            pressedView?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            showPanel(PanelMode.HIDE_MENU)
        }

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            val params = bubbleParams ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    longPressed = false
                    pressedView = v
                    v.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && !longPressed && hypot(dx, dy) > touchSlop) {
                        dragging = true
                        v.removeCallbacks(longPress)
                    }
                    if (dragging) moveBubble(startX + dx.toInt(), startY + dy.toInt())
                }

                MotionEvent.ACTION_UP -> {
                    v.removeCallbacks(longPress)
                    when {
                        dragging -> snapToEdge()
                        !longPressed -> v.performClick()
                    }
                }

                MotionEvent.ACTION_CANCEL -> {
                    v.removeCallbacks(longPress)
                    if (dragging) snapToEdge()
                }
            }
            return true
        }
    }

    // ---------------------------------------------------------------- panel

    private enum class PanelMode { INFO, HIDE_MENU }

    private fun showPanel(mode: PanelMode) {
        removePanel()
        val themed = ContextThemeWrapper(overlayContext, R.style.Theme_Nudge)
        val root = LayoutInflater.from(themed).inflate(R.layout.overlay_panel, null) as PanelRootLayout
        val title = root.findViewById<TextView>(R.id.panel_title)
        val message = root.findViewById<TextView>(R.id.panel_message)
        val primary = root.findViewById<Button>(R.id.panel_primary)
        val secondary = root.findViewById<Button>(R.id.panel_secondary)

        when (mode) {
            PanelMode.INFO -> {
                title.setText(R.string.panel_info_title)
                message.setText(R.string.panel_info_message)
                primary.setText(R.string.panel_close)
                primary.setOnClickListener { removePanel() }
                secondary.visibility = View.GONE
            }

            PanelMode.HIDE_MENU -> {
                title.setText(R.string.panel_hide_title)
                message.setText(R.string.panel_hide_message)
                primary.setText(R.string.panel_hide_confirm)
                primary.setOnClickListener { hideBubble() }
                secondary.setText(R.string.panel_cancel)
                secondary.setOnClickListener { removePanel() }
            }
        }
        // Tapping the dimmed area or pressing Back closes the panel.
        root.setOnClickListener { removePanel() }
        root.findViewById<View>(R.id.panel_card).setOnClickListener { /* swallow taps on the card */ }
        root.onBack = { removePanel() }

        val params = overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            focusable = true,
        )
        try {
            windowManager.addView(root, params)
            panel = root
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not show panel", e)
        }
    }

    private fun removePanel() {
        panel?.let { runCatching { windowManager.removeView(it) } }
        panel = null
    }

    // ---------------------------------------------------------------- windows

    /**
     * On Android 12+ a window context tied to overlay windows gives correct screen metrics and
     * configuration updates (rotation). Older versions use the service itself.
     */
    private fun createOverlayContext(): Context {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            ?: return this
        return createWindowContext(display, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    }

    private fun overlayParams(width: Int, height: Int, focusable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (!focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !focusable) {
                // Coordinates relative to the whole screen; usableArea() keeps us clear of the bars.
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
    }

    /** The part of the screen not covered by status bar, navigation bar/taskbar or camera cutout. */
    private fun usableArea(): Area {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            val b = metrics.bounds
            return Area(b.left + insets.left, b.top + insets.top, b.right - insets.right, b.bottom - insets.bottom)
        }
        val dm = overlayContext.resources.displayMetrics
        return Area(0, 0, dm.widthPixels, dm.heightPixels)
    }

    // ---------------------------------------------------------------- notification

    private fun goForeground(hidden: Boolean) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(hidden), type)
    }

    private fun buildNotification(hidden: Boolean): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = getString(R.string.notification_channel_description) },
        )
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(if (hidden) R.string.notification_text_hidden else R.string.notification_text))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (hidden) {
            val show = PendingIntent.getService(
                this,
                2,
                Intent(this, OverlayService::class.java).setAction(ACTION_START),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(0, getString(R.string.notification_action_show), show)
        }
        builder.addAction(0, getString(R.string.notification_action_stop), stop)
        return builder.build()
    }

    companion object {
        const val ACTION_START = "app.nudge.tutor.action.START"
        const val ACTION_STOP = "app.nudge.tutor.action.STOP"
        private const val TAG = "OverlayService"
        private const val CHANNEL_ID = "study_session"
        private const val NOTIFICATION_ID = 1
        private const val SNAP_DURATION_MS = 220L
    }
}

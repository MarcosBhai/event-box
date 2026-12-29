package com.marcosbhai.eventbox.view

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import com.marcosbhai.eventbox.data.OGEventBoxRepository
import com.marcosbhai.eventbox.data.OGEventBoxScreenTracker
import com.marcosbhai.eventbox.model.OGEventBoxBackgroundMode
import com.marcosbhai.eventbox.viewmodel.OGEventBoxViewModel

/**
 * Keeps exactly one [OGEventBoxView] over whichever Activity is in front, for as long as debug mode
 * is on. With [OGEventBoxBackgroundMode.AUTO] or [OGEventBoxBackgroundMode.OVERLAY_ONLY] and the
 * "Display over other apps" permission granted, it uses a system overlay window instead while the
 * app is in the background.
 *
 * The box gets a window of its own (`TYPE_APPLICATION`) on the Activity's token, allowing it to sit
 * above dialogs without requiring `SYSTEM_ALERT_WINDOW` permission.
 */
@SuppressLint("StaticFieldLeak")
internal object OGEventBoxOverlay : Application.ActivityLifecycleCallbacks {

    val viewModel = OGEventBoxViewModel()

    private var installed = false
    private var currentActivity: Activity? = null
    private var view: OGEventBoxView? = null
    private var windowParams: WindowManager.LayoutParams? = null
    private var watchedDecor: View? = null
    private var hostWindowManager: WindowManager? = null
    private var attachedTarget = Target.NONE
    private var startedCount = 0
    private var appContext: Context? = null

    private val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
        // The Activity also loses focus when the box's own search field takes it; re-adding the
        // window then would throw the keyboard away, so only raise for other windows.
        if (!hasFocus && view?.isSearchInputFocused != true) view?.postDelayed(raiseRunnable, RAISE_DELAY_MS)
    }
    private val raiseRunnable = Runnable { raiseAboveNewWindows() }

    init {
        OGEventBoxRepository.onStateChangedListener = { sync() }
    }

    fun install(application: Application) {
        if (installed) return
        installed = true
        appContext = application
        application.registerActivityLifecycleCallbacks(this)
    }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    fun resetPosition() {
        viewModel.resetSessionState()
    }

    /** Attaches or removes the box so it matches [OGEventBoxRepository.isActive]. Safe from any thread. */
    fun sync() {
        runCatching {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                syncNow()
            } else {
                mainHandler.post { syncNow() }
            }
        }
    }

    private fun syncNow() {
        if (!OGEventBoxRepository.isActive) {
            detach()
            // However the session ended, the next one starts fresh with the panel open.
            viewModel.resetSessionState()
        } else if (viewModel.isHidden) {
            detach()
        } else {
            attach()
        }
        syncHidden()
    }

    // =========================================================================
    // Dismissed box: "SHOW" pill and shake
    // =========================================================================

    private val hiddenPill = OGEventBoxHiddenPill(onShow = ::show)
    private val shakeSensor = OGEventBoxShakeSensor(onShake = ::show)
    private var isPillOffered = false
    private val endPillRunnable = Runnable {
        isPillOffered = false
        hiddenPill.remove()
    }

    /** Dropped on the close target: takes the box away while the session goes on recording. */
    private fun hide() {
        viewModel.hide()
        isPillOffered = true
        mainHandler.removeCallbacks(endPillRunnable)
        mainHandler.postDelayed(endPillRunnable, pillDurationMs())
        sync()
    }

    /** Brings a dismissed box back; does nothing while it is showing. Safe from any thread. */
    fun show() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show() }
            return
        }
        if (!viewModel.isHidden) return
        viewModel.show()
        sync()
    }

    /** Runs the pill and the shake sensor only while the box is dismissed. */
    private fun syncHidden() {
        val hidden = OGEventBoxRepository.isActive && viewModel.isHidden
        if (!hidden && isPillOffered) {
            isPillOffered = false
            mainHandler.removeCallbacks(endPillRunnable)
        }

        val context = appContext
        val canShake = context != null && OGEventBoxRepository.shakeToShowEnabled && shakeSensor.isAvailable(context)
        // No listening in the background: the box could not be seen there and it costs battery.
        if (hidden && canShake && currentActivity != null) shakeSensor.start(context) else shakeSensor.stop()

        // The pill follows the user to the next Activity until its time is up.
        val host = if (!isPillOffered) null else when (desiredTarget()) {
            Target.ACTIVITY -> currentActivity
            Target.OVERLAY -> context
            Target.NONE -> null
        }
        if (host != null) hiddenPill.show(host, shakeHint = canShake) else hiddenPill.remove()
    }

    /** Longer for people who asked the system for more time to act on messages. */
    private fun pillDurationMs(): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return PILL_DURATION_MS
        val manager = appContext?.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        return manager?.getRecommendedTimeoutMillis(
            PILL_DURATION_MS.toInt(),
            AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
        )?.toLong() ?: PILL_DURATION_MS
    }

    /** Updates the resizing controls in the active view, if attached. Safe from any thread. */
    fun updateResizingState() {
        runCatching {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                view?.updateResizingState()
            } else {
                mainHandler.post { view?.updateResizingState() }
            }
        }
    }

    /** Re-applies the panel opacity in the active view, if attached. Safe from any thread. */
    fun updatePanelAlpha() {
        runCatching {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                view?.applyPanelAlpha()
            } else {
                mainHandler.post { view?.applyPanelAlpha() }
            }
        }
    }

    private enum class Target { NONE, ACTIVITY, OVERLAY }

    private fun desiredTarget(): Target {
        val mode = OGEventBoxRepository.backgroundMode
        val overlayOk = mode != OGEventBoxBackgroundMode.OFF && canDrawOverlays(appContext)
        return when {
            mode == OGEventBoxBackgroundMode.OVERLAY_ONLY -> if (overlayOk) Target.OVERLAY else Target.NONE
            currentActivity != null -> Target.ACTIVITY
            overlayOk && startedCount == 0 -> Target.OVERLAY
            else -> Target.NONE
        }
    }

    private fun attach() {
        val target = desiredTarget()
        val activity = currentActivity
        if (target == attachedTarget && (target != Target.ACTIVITY || view?.context === activity)) return
        detach()
        when (target) {
            Target.ACTIVITY -> attachToActivity(activity ?: return)
            Target.OVERLAY -> attachOverlay()
            Target.NONE -> Unit
        }
    }

    private fun attachToActivity(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val box = OGEventBoxView(activity, viewModel, ::hide)
        val params = OGEventBoxView.windowParams(activity)
        val added = runCatching {
            box.bindWindow(activity.windowManager, params)
            activity.windowManager.addView(box, params)
        }.isSuccess
        if (added) {
            windowParams = params
            hostWindowManager = activity.windowManager
        } else {
            val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
            box.bindWindow(null, null)
            content.addView(
                box,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
            windowParams = null
            hostWindowManager = null
        }
        view = box
        attachedTarget = Target.ACTIVITY
        watchWindowFocus(activity)
    }

    private fun attachOverlay() {
        val context = appContext ?: return
        val manager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val box = OGEventBoxView(context, viewModel, ::hide)
        val params = OGEventBoxView.overlayWindowParams()
        val added = runCatching {
            box.bindWindow(manager, params)
            manager.addView(box, params)
        }.isSuccess
        if (!added) return
        view = box
        windowParams = params
        hostWindowManager = manager
        attachedTarget = Target.OVERLAY
    }

    private fun detach() {
        stopWatchingWindowFocus()
        view?.let { box ->
            box.onDetaching()
            box.removeCallbacks(raiseRunnable)
            runCatching {
                if (windowParams != null) {
                    hostWindowManager?.removeViewImmediate(box)
                } else {
                    (box.parent as? ViewGroup)?.removeView(box)
                }
            }
        }
        view = null
        windowParams = null
        hostWindowManager = null
        attachedTarget = Target.NONE
    }

    /** True if the app may draw over other apps. Never throws. */
    fun canDrawOverlays(context: Context?): Boolean {
        if (context == null) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
    }

    private fun raiseAboveNewWindows() {
        if (attachedTarget != Target.ACTIVITY) return
        val activity = currentActivity ?: return
        val box = view ?: return
        val params = windowParams ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        if (box.isSearchInputFocused) return
        runCatching {
            activity.windowManager.removeViewImmediate(box)
            activity.windowManager.addView(box, params)
        }
    }

    private fun watchWindowFocus(activity: Activity) {
        stopWatchingWindowFocus()
        if (windowParams == null) return
        val decor = activity.window.decorView
        decor.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        watchedDecor = decor
    }

    private fun stopWatchingWindowFocus() {
        watchedDecor?.let { decor ->
            runCatching { decor.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener) }
        }
        watchedDecor = null
    }

    override fun onActivityResumed(activity: Activity) {
        trackScreen(activity)
        currentActivity = activity
        sync()
    }

    override fun onActivityPaused(activity: Activity) {
        if (currentActivity !== activity) return
        // A pause alone (system permission dialog, other translucent screen) keeps the box where it
        // is; the activity is only dropped once it finishes or stops (see onActivityStopped).
        if (!activity.isFinishing) return
        currentActivity = null
        sync()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = trackScreen(activity)
    override fun onActivityStarted(activity: Activity) {
        trackScreen(activity)
        startedCount++
    }

    override fun onActivityStopped(activity: Activity) {
        if (startedCount > 0) startedCount--
        if (currentActivity === activity) {
            // Stopped without another Activity taking over (e.g. the app went to the background).
            currentActivity = null
            sync()
        }
        // Last Activity gone: the app is in the background, so hand over to the overlay if allowed.
        if (startedCount == 0) sync()
    }
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) {
        if (currentActivity === activity) {
            currentActivity = null
            sync()
        }
    }

    /** Tracked from onCreate on, so events logged while a screen is being set up carry its name. */
    private fun trackScreen(activity: Activity) {
        val name = activity.javaClass.simpleName.ifEmpty { activity.javaClass.name.substringAfterLast('.') }
        OGEventBoxScreenTracker.onScreenShown(activity, name)
    }

    private const val RAISE_DELAY_MS = 150L
    private const val PILL_DURATION_MS = 5_000L
}

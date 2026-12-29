package com.marcosbhai.eventbox.view

import android.app.Activity
import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.view.isVisible
import com.marcosbhai.eventbox.R

/** The "Event Box hidden · SHOW" pill at the bottom of the screen, in a small window of its own. */
internal class OGEventBoxHiddenPill(private val onShow: () -> Unit) {

    private var view: View? = null
    private var host: Context? = null
    private var windowManager: WindowManager? = null

    /** Shows the pill over [context]: an Activity, or the app itself for the system overlay. */
    fun show(context: Context, shakeHint: Boolean) {
        if (view != null && host === context) return
        remove()
        val activity = context as? Activity
        if (activity != null && (activity.isFinishing || activity.isDestroyed)) return
        val pill = LayoutInflater.from(context).inflate(R.layout.og_event_box_hidden, FrameLayout(context), false)
        pill.findViewById<View>(R.id.og_event_box_hidden_shake).isVisible = shakeHint
        pill.setOnClickListener { onShow() }

        val bottom = context.resources.getDimensionPixelSize(R.dimen.og_event_box_close_margin)
        val place = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        val params = if (activity != null) OGEventBoxView.windowParams(activity) else OGEventBoxView.overlayWindowParams()
        params.gravity = place
        params.y = bottom
        val manager = activity?.windowManager ?: context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val inWindow = manager != null && runCatching { manager.addView(pill, params) }.isSuccess
        if (!inWindow) {
            val content = activity?.findViewById<ViewGroup>(android.R.id.content) ?: return
            val wrap = FrameLayout.LayoutParams.WRAP_CONTENT
            content.addView(pill, FrameLayout.LayoutParams(wrap, wrap, place).apply { bottomMargin = bottom })
        }
        view = pill
        host = context
        windowManager = if (inWindow) manager else null
        pill.alpha = 0f
        pill.animate().alpha(1f).setDuration(FADE_MS).start()
    }

    fun remove() {
        val pill = view ?: return
        val manager = windowManager
        view = null
        host = null
        windowManager = null
        runCatching {
            if (manager != null) manager.removeViewImmediate(pill) else (pill.parent as? ViewGroup)?.removeView(pill)
        }
    }

    private companion object {
        const val FADE_MS = 150L
    }
}

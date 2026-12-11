package com.marcosbhai.eventbox.data

import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Knows which screen is in front, so each event can be tagged with it.
 *
 * A screen is named after its Activity unless the app names it with [setScreenName]. That custom
 * name belongs to the Activity it was set on, so it comes back when the user returns to it.
 *
 * Takes any object as the screen's key, which keeps it testable on the JVM. Keys are held weakly.
 */
internal object OGEventBoxScreenTracker {

    private val customNames = WeakHashMap<Any, String>()
    private var frontKey: WeakReference<Any>? = null
    private var frontDefaultName: String? = null

    /** A name set before any Activity was seen, e.g. from `Application.onCreate`. */
    private var earlyName: String? = null

    @get:Synchronized
    val currentScreen: String?
        get() {
            val defaultName = frontDefaultName ?: return earlyName
            return frontKey?.get()?.let { customNames[it] } ?: defaultName
        }

    @Synchronized
    fun onScreenShown(key: Any, defaultName: String) {
        frontKey = WeakReference(key)
        frontDefaultName = defaultName
    }

    /** Names the screen in front. `null` or blank goes back to the Activity's name. */
    @Synchronized
    fun setScreenName(name: String?) {
        val custom = name?.takeIf { it.isNotBlank() }
        val key = frontKey?.get()
        when {
            key == null -> earlyName = custom
            custom == null -> customNames.remove(key)
            else -> customNames[key] = custom
        }
    }

    @Synchronized
    fun reset() {
        customNames.clear()
        frontKey = null
        frontDefaultName = null
        earlyName = null
    }
}

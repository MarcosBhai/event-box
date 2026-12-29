package com.marcosbhai.eventbox.view

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/** Decides whether accelerometer samples add up to a deliberate shake. */
internal class OGEventBoxShakeDetector {

    private val jolts = ArrayDeque<Long>()

    /** Feeds one sample in m/s². Returns true once [JOLTS] strong jolts land within [WINDOW_MS]. */
    fun onSample(x: Float, y: Float, z: Float, timeMs: Long): Boolean {
        val force = sqrt(x * x + y * y + z * z) / GRAVITY
        if (force < MIN_FORCE_G) return false
        // One swing of the hand gives several strong samples in a row; count it once.
        if (jolts.isNotEmpty() && timeMs - jolts.last() < MIN_GAP_MS) return false
        jolts.addLast(timeMs)
        while (timeMs - jolts.first() > WINDOW_MS) jolts.removeFirst()
        if (jolts.size < JOLTS) return false
        jolts.clear()
        return true
    }

    fun reset() = jolts.clear()

    companion object {
        private const val GRAVITY = 9.81f
        /** Above walking or putting the phone down, below what needs a violent shake. */
        private const val MIN_FORCE_G = 2.2f
        private const val MIN_GAP_MS = 100L
        private const val WINDOW_MS = 1_200L
        private const val JOLTS = 3
    }
}

/** Listens for a shake, only between [start] and [stop]. The accelerometer needs no permission. */
internal class OGEventBoxShakeSensor(private val onShake: () -> Unit) : SensorEventListener {

    private val detector = OGEventBoxShakeDetector()
    private var manager: SensorManager? = null

    fun isAvailable(context: Context): Boolean =
        runCatching { sensorManager(context)?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null }.getOrDefault(false)

    fun start(context: Context) {
        if (manager != null) return
        runCatching {
            val sensors = sensorManager(context) ?: return
            val accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            detector.reset()
            if (sensors.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)) manager = sensors
        }
    }

    fun stop() {
        runCatching { manager?.unregisterListener(this) }
        manager = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        // A sample may still be queued after stop().
        if (manager == null || event.values.size < 3) return
        val (x, y, z) = event.values
        if (detector.onSample(x, y, z, event.timestamp / 1_000_000L)) onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun sensorManager(context: Context) =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
}

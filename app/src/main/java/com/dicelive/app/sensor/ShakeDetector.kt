package com.dicelive.app.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/**
 * Listens to the device accelerometer to detect intentional shakes while filtering out
 * casual movement via an acceleration threshold and cooldown window.
 *
 * Uses [Sensor.TYPE_ACCELEROMETER], which requires no runtime Android permissions.
 */
class ShakeDetector(
    context: Context,
    private val shakeThresholdG: Float = DEFAULT_SHAKE_THRESHOLD_G,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val onShake: () -> Unit
) : SensorEventListener {

    private val sensorManager: SensorManager? =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var lastTriggerTimeMs: Long = 0L
    private var isListening: Boolean = false

    val isAvailable: Boolean
        get() = accelerometer != null

    fun start() {
        val sensor = accelerometer ?: return
        if (isListening) return
        sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        isListening = true
    }

    fun stop() {
        if (!isListening) return
        sensorManager?.unregisterListener(this)
        isListening = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val gX = event.values[0] / SensorManager.GRAVITY_EARTH
        val gY = event.values[1] / SensorManager.GRAVITY_EARTH
        val gZ = event.values[2] / SensorManager.GRAVITY_EARTH

        val gForce = sqrt(gX * gX + gY * gY + gZ * gZ)
        if (gForce < shakeThresholdG) return

        val now = timeProvider()
        if (now - lastTriggerTimeMs < cooldownMs) return

        lastTriggerTimeMs = now
        onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No action required
    }

    companion object {
        const val DEFAULT_SHAKE_THRESHOLD_G: Float = 2.35f
        const val DEFAULT_COOLDOWN_MS: Long = 1_100L
    }
}

package com.Lia.assistant.voice

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Lightweight accelerometer pickup detector used ONLY while Voice Mode is active.
 * Fires once after the phone rests still (>= 2.5s) and is then picked up / moved.
 */
class PhonePickupDetector(
    context: Context,
    private val onPickupDetected: () -> Unit
) : SensorEventListener {
    companion object {
        private const val GRAVITY_MS2 = 9.80665f
        private const val STILL_DELTA_THRESHOLD = 0.55f
        private const val PICKUP_DELTA_THRESHOLD = 2.1f
        private const val MIN_STILL_DURATION_MS = 2_500L
        private const val COOLDOWN_MS = 25_000L
    }

    private val sensorManager = context.applicationContext.getSystemService(SensorManager::class.java)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Volatile
    private var running = false

    private var stillSinceMs = 0L
    private var armedAfterStill = false
    private var lastTriggerMs = 0L

    fun start(): Boolean {
        if (running) return true
        val sm = sensorManager ?: return false
        val sensor = accelerometer ?: return false
        stillSinceMs = 0L
        armedAfterStill = false
        running = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        return running
    }

    fun stop() {
        if (!running) return
        running = false
        stillSinceMs = 0L
        armedAfterStill = false
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!running || event == null || event.values.size < 3) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val mag = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
        val delta = abs(mag - GRAVITY_MS2)
        val now = System.currentTimeMillis()

        if (delta <= STILL_DELTA_THRESHOLD) {
            if (stillSinceMs == 0L) stillSinceMs = now
            if (now - stillSinceMs >= MIN_STILL_DURATION_MS) {
                armedAfterStill = true
            }
        } else {
            stillSinceMs = 0L
            if (armedAfterStill && delta >= PICKUP_DELTA_THRESHOLD && now - lastTriggerMs >= COOLDOWN_MS) {
                armedAfterStill = false
                lastTriggerMs = now
                onPickupDetected()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

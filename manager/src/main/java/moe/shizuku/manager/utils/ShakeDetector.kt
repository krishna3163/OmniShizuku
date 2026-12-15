package moe.shizuku.manager.utils

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/**
 * Detects deliberate device shakes using normalized g-force thresholds so it behaves
 * consistently across devices regardless of sensor sampling rate.
 */
class ShakeDetector(
    context: Context,
    private val onShake: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var lastShakeTime = 0L
    private var lastTriggerTime = 0L
    private var shakeCount = 0
    private var isListening = false

    fun start() {
        if (isListening) return
        val manager = sensorManager ?: return
        val sensor = accelerometer ?: return
        isListening = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (!isListening) return
        sensorManager?.unregisterListener(this)
        isListening = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        val gX = event.values[0] / SensorManager.GRAVITY_EARTH
        val gY = event.values[1] / SensorManager.GRAVITY_EARTH
        val gZ = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gX * gX + gY * gY + gZ * gZ)

        if (gForce > SHAKE_THRESHOLD_GRAVITY) {
            val now = System.currentTimeMillis()
            if (now - lastTriggerTime < TRIGGER_COOLDOWN_MS) return
            if (now - lastShakeTime > SHAKE_RESET_MS) {
                shakeCount = 0
            }
            if (now - lastShakeTime > SHAKE_SLOP_TIME_MS) {
                lastShakeTime = now
                shakeCount++
                if (shakeCount >= SHAKE_COUNT_THRESHOLD) {
                    shakeCount = 0
                    lastTriggerTime = now
                    onShake()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        private const val SHAKE_THRESHOLD_GRAVITY = 2.6f
        private const val SHAKE_SLOP_TIME_MS = 220L
        private const val SHAKE_RESET_MS = 1600L
        private const val TRIGGER_COOLDOWN_MS = 3000L
        private const val SHAKE_COUNT_THRESHOLD = 3
    }
}

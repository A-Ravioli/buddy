package buddy.android.surface

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Which way is up, for him to keep his balance by: tip the phone and he leans the other way.
 * Runs only while the surface is in front of someone.
 */
class Balance(context: Context) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)

    /** Degrees to lean, clockwise. */
    @Volatile
    var lean = 0f
        private set

    fun start() {
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        sensors?.unregisterListener(this)
        lean = 0f
    }

    override fun onSensorChanged(event: SensorEvent) {
        // x is the share of gravity along the short edge: 0 upright, about 9.8 on its side.
        val target = (event.values[0] / SensorManager.GRAVITY_EARTH * MAX_LEAN * 1.6f).coerceIn(-MAX_LEAN, MAX_LEAN)
        lean += (target - lean) * 0.12f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val MAX_LEAN = 14f
    }
}

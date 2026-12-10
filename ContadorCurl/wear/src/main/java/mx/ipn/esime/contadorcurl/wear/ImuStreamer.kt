package mx.ipn.esime.contadorcurl.wear

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import mx.ipn.esime.contadorcurl.core.ImuSample
import mx.ipn.esime.contadorcurl.core.SensorType

/**
 * Registra el giroscopio y el acelerómetro en SensorManager con un periodo de 20 000 µs
 * (≈ 50 Hz). El periodo es una sugerencia al sistema; la frecuencia real se calcula con las
 * marcas de tiempo (apartado 2.2.3). Los eventos llegan en un hilo propio.
 */
class ImuStreamer(context: Context) : SensorEventListener {

    companion object {
        const val SAMPLING_PERIOD_US = 20_000
    }

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroscope: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var thread: HandlerThread? = null
    @Volatile private var onSample: ((ImuSample) -> Unit)? = null

    val hasSensors: Boolean get() = gyroscope != null && accelerometer != null

    /** @return false si el reloj no tiene alguno de los dos sensores. */
    fun start(onSample: (ImuSample) -> Unit): Boolean {
        val gyro = gyroscope ?: return false
        val acc = accelerometer ?: return false
        if (thread != null) return true

        this.onSample = onSample
        val handlerThread = HandlerThread("imu-sensores").also { it.start() }
        thread = handlerThread
        val handler = Handler(handlerThread.looper)
        sensorManager.registerListener(this, gyro, SAMPLING_PERIOD_US, 0, handler)
        sensorManager.registerListener(this, acc, SAMPLING_PERIOD_US, 0, handler)
        return true
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        onSample = null
        thread?.quitSafely()
        thread = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        val type = when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> SensorType.GYROSCOPE
            Sensor.TYPE_ACCELEROMETER -> SensorType.ACCELEROMETER
            else -> return
        }
        onSample?.invoke(ImuSample(type, event.timestamp, event.values[0], event.values[1], event.values[2]))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

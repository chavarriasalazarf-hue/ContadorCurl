package mx.ipn.esime.contadorcurl.core

import kotlin.math.sqrt

/**
 * Detección del reposo (apartado 3.5.4): hay reposo cuando la desviación estándar de la
 * magnitud de la aceleración en una ventana de 1 s es menor que un umbral y, al mismo
 * tiempo, la magnitud de la velocidad angular filtrada es menor que 0.35 rad/s.
 *
 * La desviación estándar es poblacional (divide entre N), igual que numpy.std por omisión.
 */
class RestDetector(private val params: CounterParams) {

    private val windowNs = (params.restWindowS * 1e9).toLong()
    private val times = ArrayDeque<Long>()
    private val magnitudes = ArrayDeque<Double>()

    private var gyroMagnitude = Double.POSITIVE_INFINITY
    private var restSinceNs: Long? = null

    /** Desviación estándar de |a| en la ventana actual; NaN mientras la ventana no está completa. */
    var accStd: Double = Double.NaN
        private set

    val atRest: Boolean get() = restSinceNs != null

    fun reset() {
        times.clear()
        magnitudes.clear()
        gyroMagnitude = Double.POSITIVE_INFINITY
        restSinceNs = null
        accStd = Double.NaN
    }

    fun onAccelerometer(tNs: Long, ax: Double, ay: Double, az: Double) {
        times.addLast(tNs)
        magnitudes.addLast(sqrt(ax * ax + ay * ay + az * az))
        while (tNs - times.first() > windowNs) {
            times.removeFirst()
            magnitudes.removeFirst()
        }
        val covered = (tNs - times.first()) >= windowNs * 9 / 10
        accStd = if (covered && magnitudes.size >= 3) std(magnitudes) else Double.NaN
        update(tNs)
    }

    fun onGyroscope(tNs: Long, filteredMagnitude: Double) {
        gyroMagnitude = filteredMagnitude
        update(tNs)
    }

    /** Segundos de reposo continuo hasta [tNs]; 0 si no hay reposo. */
    fun restDurationS(tNs: Long): Double = restSinceNs?.let { (tNs - it) / 1e9 } ?: 0.0

    private fun update(tNs: Long) {
        val rest = !accStd.isNaN() &&
            accStd < params.restAccStdMax &&
            gyroMagnitude < params.restGyroMax
        restSinceNs = if (rest) (restSinceNs ?: tNs) else null
    }

    private fun std(values: Collection<Double>): Double {
        val mean = values.sum() / values.size
        var acc = 0.0
        for (v in values) acc += (v - mean) * (v - mean)
        return sqrt(acc / values.size)
    }
}

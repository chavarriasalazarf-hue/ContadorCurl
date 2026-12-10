package mx.ipn.esime.contadorcurl.core

import kotlin.math.abs

/** Estado de una serie según la calidad de sus datos (apartado 3.5.5). */
enum class SeriesStatus(val label: String) {
    VALID("Válida"),
    LOW_QUALITY("Calidad baja"),
    INTERRUPTED("Interrumpida"),
}

/** Umbrales de la Tabla 10 y de RNF-03. */
data class QualityLimits(
    /** Frecuencia real mínima por sensor (Hz). */
    val minRateHz: Double = 45.0,
    /** Fracción de paquetes perdidos a partir de la cual la serie es de calidad baja. */
    val maxLossFraction: Double = 0.01,
    /** Tiempo sin paquetes que se considera conexión perdida (s). */
    val linkTimeoutS: Double = 1.0,
    /** Paquetes perdidos seguidos que se consideran interrupción. */
    val maxConsecutiveLost: Long = 10,
    /** Rango físico del giroscopio (rad/s); ±2000 °/s ≈ 34.9 rad/s. */
    val maxAbsGyro: Double = 35.0,
    /** Rango físico del acelerómetro (m/s²); ±16 g ≈ 157 m/s². */
    val maxAbsAcc: Double = 160.0,
    /** Ventana para la frecuencia "en vivo" que se muestra en pantalla (s). */
    val liveWindowS: Double = 2.0,
)

/**
 * Calidad de los datos: continuidad de los paquetes, frecuencia real, muestras anómalas
 * y huecos (RF-03, RNF-03, RNF-07, Tabla 10).
 *
 * Usa dos relojes distintos:
 *  - las marcas de tiempo de las muestras (reloj del reloj inteligente) para la frecuencia real;
 *  - el instante de recepción en el teléfono ([receivedAtNs], [nowNs]) para los huecos de conexión.
 */
class QualityMonitor(val limits: QualityLimits = QualityLimits()) {

    var receivedPackets = 0L; private set
    var lostPackets = 0L; private set
    var decodeErrors = 0L; private set
    var discardedSamples = 0L; private set
    var gyroSamples = 0L; private set
    var accSamples = 0L; private set

    /** Hubo una interrupción en algún momento (la serie se marca como interrumpida). */
    var interrupted = false; private set

    /** La conexión está perdida en este momento (para mostrar «Conexión perdida»). */
    var linkLost = false; private set

    private var expectedSequence: Long? = null
    private var lastPacketAtNs: Long? = null
    private var firstGyroNs = 0L
    private var lastGyroNs = 0L
    private var firstAccNs = 0L
    private var lastAccNs = 0L
    private val gyroMin = DoubleArray(3) { Double.POSITIVE_INFINITY }
    private val gyroMax = DoubleArray(3) { Double.NEGATIVE_INFINITY }
    private val liveGyroTimes = ArrayDeque<Long>()

    /** Reinicia todo. [nowNs] es el instante de inicio en el reloj del teléfono. */
    fun reset(nowNs: Long? = null) {
        receivedPackets = 0; lostPackets = 0; decodeErrors = 0; discardedSamples = 0
        gyroSamples = 0; accSamples = 0
        interrupted = false; linkLost = false
        expectedSequence = null
        lastPacketAtNs = nowNs
        firstGyroNs = 0; lastGyroNs = 0; firstAccNs = 0; lastAccNs = 0
        gyroMin.fill(Double.POSITIVE_INFINITY)
        gyroMax.fill(Double.NEGATIVE_INFINITY)
        liveGyroTimes.clear()
    }

    fun onDecodeError() {
        decodeErrors++
    }

    fun onPacket(sequence: Long, receivedAtNs: Long) {
        val expected = expectedSequence
        if (expected != null && sequence > expected) {
            val gap = sequence - expected
            lostPackets += gap
            if (gap >= limits.maxConsecutiveLost) interrupted = true
        }
        // sequence < expected: el reloj reinició su transmisión; no se cuentan pérdidas.
        expectedSequence = (sequence + 1) and PacketCodec.MAX_SEQUENCE
        receivedPackets++
        lastPacketAtNs = receivedAtNs
        linkLost = false
    }

    /**
     * Revisa el enlace con el reloj del teléfono. Llamar periódicamente (p. ej. cada 250 ms).
     * @return true si la conexión está perdida.
     */
    fun checkLink(nowNs: Long): Boolean {
        val last = lastPacketAtNs ?: return false
        if ((nowNs - last) / 1e9 > limits.linkTimeoutS) {
            linkLost = true
            interrupted = true
        }
        return linkLost
    }

    /**
     * Valida una muestra y actualiza las estadísticas.
     * @return false si la muestra es anómala y debe descartarse.
     */
    fun acceptSample(s: ImuSample): Boolean {
        val limit = if (s.sensor == SensorType.GYROSCOPE) limits.maxAbsGyro else limits.maxAbsAcc
        val valid = s.x.isFinite() && s.y.isFinite() && s.z.isFinite() &&
            abs(s.x) <= limit && abs(s.y) <= limit && abs(s.z) <= limit
        if (!valid) {
            discardedSamples++
            return false
        }
        when (s.sensor) {
            SensorType.GYROSCOPE -> {
                if (gyroSamples == 0L) firstGyroNs = s.timestampNs
                lastGyroNs = s.timestampNs
                gyroSamples++
                trackRange(0, s.x.toDouble()); trackRange(1, s.y.toDouble()); trackRange(2, s.z.toDouble())
                liveGyroTimes.addLast(s.timestampNs)
                val windowNs = (limits.liveWindowS * 1e9).toLong()
                while (s.timestampNs - liveGyroTimes.first() > windowNs) liveGyroTimes.removeFirst()
            }
            SensorType.ACCELEROMETER -> {
                if (accSamples == 0L) firstAccNs = s.timestampNs
                lastAccNs = s.timestampNs
                accSamples++
            }
        }
        return true
    }

    private fun trackRange(axis: Int, v: Double) {
        if (v < gyroMin[axis]) gyroMin[axis] = v
        if (v > gyroMax[axis]) gyroMax[axis] = v
    }

    /** Frecuencia real del giroscopio en toda la serie (Hz), a partir de las marcas de tiempo. */
    val gyroRateHz: Double get() = rate(gyroSamples, firstGyroNs, lastGyroNs)

    /** Frecuencia real del acelerómetro en toda la serie (Hz). */
    val accRateHz: Double get() = rate(accSamples, firstAccNs, lastAccNs)

    /** Frecuencia real del giroscopio en los últimos segundos (para mostrar en pantalla). */
    val liveGyroRateHz: Double
        get() = if (liveGyroTimes.size < 2) Double.NaN
        else rate(liveGyroTimes.size.toLong(), liveGyroTimes.first(), liveGyroTimes.last())

    val lossFraction: Double
        get() {
            val expected = receivedPackets + lostPackets
            return if (expected == 0L) 0.0 else lostPackets.toDouble() / expected
        }

    /** El giroscopio entregó exactamente el mismo valor en toda la serie (sensor trabado). */
    val constantSignal: Boolean
        get() = gyroSamples >= 10 && (0..2).all { gyroMin[it] == gyroMax[it] }

    val lowRate: Boolean
        get() = gyroRateHz.isNaN() || gyroRateHz < limits.minRateHz ||
            accRateHz.isNaN() || accRateHz < limits.minRateHz

    val status: SeriesStatus
        get() = when {
            interrupted -> SeriesStatus.INTERRUPTED
            lowRate || lossFraction >= limits.maxLossFraction || discardedSamples > 0 || constantSignal ->
                SeriesStatus.LOW_QUALITY
            else -> SeriesStatus.VALID
        }

    private fun rate(n: Long, firstNs: Long, lastNs: Long): Double =
        if (n < 2 || lastNs <= firstNs) Double.NaN else (n - 1) * 1e9 / (lastNs - firstNs)
}

package mx.ipn.esime.contadorcurl.core

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Motor de conteo de una serie (Tabla 4): integra la verificación de calidad, el filtro,
 * la proyección en el eje del codo, la máquina de estados y la detección de reposo.
 *
 * Uso típico en el teléfono:
 *   engine.start(ahora)            // RF-06
 *   engine.onMessage(bytes, ahora) // por cada paquete recibido
 *   engine.tick(ahora)             // periódicamente, para detectar la conexión perdida
 *   engine.stop()                  // RF-06, o se detiene solo con el fin automático (RF-07)
 *
 * Todo lo que decide el conteo usa las marcas de tiempo de las muestras, de modo que el
 * mismo registro produce exactamente el mismo resultado en el teléfono, en las pruebas y
 * en la implementación de referencia en Python.
 */
class RepCounterEngine(
    val params: CounterParams = CounterParams(),
    qualityLimits: QualityLimits = QualityLimits(),
) {
    companion object {
        const val GRAVITY = 9.80665

        /** Constante de tiempo del estimador de la gravedad en el eje x del reloj (s). */
        const val GRAVITY_TAU_S = 0.3

        /**
         * |g_x| mínimo, como fracción de g, para decidir en qué muñeca está el reloj:
         * el antebrazo debe estar a menos de ~45° de la vertical (brazo abajo).
         */
        const val WRIST_MIN_FRACTION = 0.7
    }

    val quality = QualityMonitor(qualityLimits)

    private val filters = Array(3) { LowPassFilter.butterworth2(params.cutoffHz, params.nominalRateHz) }
    private val detector = CycleDetector(params)
    private val rest = RestDetector(params)
    private val reps = mutableListOf<Repetition>()

    val repetitions: List<Repetition> get() = reps
    val count: Int get() = detector.count
    val detectorState: CycleDetector.State get() = detector.state

    /** La serie está iniciada y aceptando muestras. */
    var running = false
        private set

    /** La serie se cerró sola por reposo (RF-07). */
    var autoEnded = false
        private set

    /** Marca de tiempo (reloj del dispositivo) de la muestra que cerró la serie por reposo. */
    var autoEndedAtNs: Long? = null
        private set

    /**
     * +1 o −1: convierte ω_y del reloj en ω_p, positiva al subir (RNF-04).
     * Con el brazo abajo, la gravedad sobre el eje x del reloj es negativa en la muñeca
     * izquierda y positiva en la derecha; en la izquierda la subida da ω_y > 0.
     */
    var wristSign = 1.0
        private set

    private var gravityX: Double? = null
    private var lastAccNs: Long? = null

    /** Inicia una serie desde cero. [nowNs] es el reloj del teléfono (para los huecos de conexión). */
    fun start(nowNs: Long) {
        filters.forEach { it.reset() }
        detector.reset()
        rest.reset()
        quality.reset(nowNs)
        reps.clear()
        gravityX = null
        lastAccNs = null
        wristSign = 1.0
        autoEnded = false
        autoEndedAtNs = null
        running = true
    }

    /** Termina la serie a petición de la persona usuaria. */
    fun stop() {
        running = false
    }

    /** Procesa un mensaje tal como llega por MessageClient. Devuelve las repeticiones contadas. */
    fun onMessage(bytes: ByteArray, receivedAtNs: Long): List<Repetition> {
        if (!running) return emptyList()
        return when (val result = PacketCodec.decode(bytes)) {
            is PacketCodec.Result.Error -> {
                quality.onDecodeError()
                emptyList()
            }
            is PacketCodec.Result.Ok -> onPacket(result.packet, receivedAtNs)
        }
    }

    fun onPacket(packet: ImuPacket, receivedAtNs: Long): List<Repetition> {
        if (!running) return emptyList()
        quality.onPacket(packet.sequence, receivedAtNs)
        val counted = ArrayList<Repetition>(1)
        for (sample in packet.samples) {
            if (!running) break
            processSample(sample)?.let(counted::add)
        }
        return counted
    }

    /** Revisa la conexión. @return true si está perdida. */
    fun tick(nowNs: Long): Boolean = if (running) quality.checkLink(nowNs) else quality.linkLost

    /** Procesa una muestra (también sirve para reproducir un CSV grabado). */
    fun processSample(sample: ImuSample): Repetition? {
        if (!running) return null
        if (!quality.acceptSample(sample)) return null

        val rep = when (sample.sensor) {
            SensorType.ACCELEROMETER -> {
                onAccelerometer(sample)
                null
            }
            SensorType.GYROSCOPE -> onGyroscope(sample)
        }

        if (detector.count >= 1 && rest.restDurationS(sample.timestampNs) >= params.autoEndRestS) {
            autoEnded = true
            autoEndedAtNs = sample.timestampNs
            running = false
        }
        return rep
    }

    private fun onAccelerometer(s: ImuSample) {
        val ax = s.x.toDouble()
        val ay = s.y.toDouble()
        val az = s.z.toDouble()
        rest.onAccelerometer(s.timestampNs, ax, ay, az)

        val previousNs = lastAccNs
        val gx = gravityX
        gravityX = if (gx == null || previousNs == null) {
            ax
        } else {
            val dt = ((s.timestampNs - previousNs) / 1e9).coerceIn(0.0, CycleDetector.MAX_DT_S)
            gx + dt / (GRAVITY_TAU_S + dt) * (ax - gx)
        }
        lastAccNs = s.timestampNs

        // La muñeca se decide solo con el brazo abajo, mientras se espera una subida.
        val g = gravityX ?: return
        if (detector.state == CycleDetector.State.WAIT_A && abs(g) >= WRIST_MIN_FRACTION * GRAVITY) {
            wristSign = if (g < 0) 1.0 else -1.0
        }
    }

    private fun onGyroscope(s: ImuSample): Repetition? {
        val wx = filters[0].process(s.x.toDouble())
        val wy = filters[1].process(s.y.toDouble())
        val wz = filters[2].process(s.z.toDouble())
        rest.onGyroscope(s.timestampNs, sqrt(wx * wx + wy * wy + wz * wz))

        // Giro del antebrazo alrededor del codo: eje y del reloj (perpendicular al antebrazo,
        // en el plano de la pantalla), con el signo de la muñeca.
        val omegaP = wristSign * wy
        return detector.process(s.timestampNs, omegaP)?.also { reps.add(it) }
    }
}

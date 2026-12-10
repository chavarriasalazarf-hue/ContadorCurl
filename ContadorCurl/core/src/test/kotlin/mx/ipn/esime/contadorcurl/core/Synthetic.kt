package mx.ipn.esime.contadorcurl.core

import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class Wrist { LEFT, RIGHT }

/**
 * Genera series sintéticas físicamente coherentes para las pruebas: el antebrazo gira
 * alrededor del codo con un ángulo φ(t) (0 = brazo abajo) y el reloj va en el dorso de la
 * muñeca. No sustituyen a los registros reales del apartado 3.6.3; sirven para verificar
 * que el software hace lo que su diseño especifica.
 *
 * Marco del reloj con el brazo abajo y agarre supino:
 *   muñeca izquierda: x hacia la mano, a_x = −g·cos φ, subida → ω_y > 0
 *   muñeca derecha:   x hacia el codo, a_x = +g·cos φ, subida → ω_y < 0
 *   en ambas: a_z = −g·sin φ (más la aceleración tangencial)
 */
class Synthetic(
    private val wrist: Wrist = Wrist.LEFT,
    private val rateHz: Double = 50.0,
    seed: Long = 7,
    private val gyroNoise: Double = 0.02,
    private val accNoise: Double = 0.03,
    private val tremor: Double = 0.05,
    private val radiusM: Double = 0.30,
) {
    companion object {
        const val G = 9.80665
        const val START_NS = 1_000_000_000_000L
    }

    private val random = Random(seed)
    private val segments = mutableListOf<Pair<Double, (Double) -> Double>>()
    private var angle = 0.0

    /** Momentos de llegada arriba de cada subida completa (s desde el inicio). */
    val topTimesS = mutableListOf<Double>()
    private var elapsedS = 0.0

    fun hold(durationS: Double) = apply {
        val a = angle
        add(durationS) { a }
    }

    fun up(durationS: Double, theta: Double) = apply {
        val a0 = angle
        add(durationS) { tau -> a0 + theta * (1 - cos(PI * tau / durationS)) / 2 }
        angle = a0 + theta
        topTimesS.add(elapsedS)
    }

    fun down(durationS: Double, theta: Double) = apply {
        val a0 = angle
        add(durationS) { tau -> a0 - theta * (1 - cos(PI * tau / durationS)) / 2 }
        angle = a0 - theta
    }

    /** Una repetición completa: la subida ocupa la mitad del ciclo (Tabla 6). */
    fun rep(cycleS: Double, theta: Double = 2.0) = up(cycleS / 2, theta).down(cycleS / 2, theta)

    fun reps(n: Int, cycleS: Double, theta: Double = 2.0) = apply { repeat(n) { rep(cycleS, theta) } }

    private fun add(durationS: Double, phi: (Double) -> Double) {
        segments.add(durationS to phi)
        elapsedS += durationS
    }

    private fun phiAt(t: Double): Double {
        var start = 0.0
        for ((d, f) in segments) {
            if (t < start + d) return f(t - start)
            start += d
        }
        val (d, f) = segments.last()
        return f(d)
    }

    val durationS: Double get() = elapsedS

    fun build(): List<ImuSample> {
        val sign = if (wrist == Wrist.LEFT) 1.0 else -1.0
        val h = 1e-4
        val period = 1.0 / rateHz
        val out = ArrayList<ImuSample>()
        var k = 0
        while (true) {
            val tGyro = k * period + (random.nextDouble() - 0.5) * 0.002
            if (tGyro > elapsedS) break
            val tAcc = tGyro + 0.004

            // Giroscopio
            val omega = (phiAt(tGyro + h) - phiAt(tGyro - h)) / (2 * h)
            val wy = sign * omega + tremor * sin(2 * PI * 10.0 * tGyro) + gyroNoise * random.nextGaussian()
            out.add(sample(SensorType.GYROSCOPE, tGyro,
                gyroNoise * random.nextGaussian(), wy, gyroNoise * random.nextGaussian()))

            // Acelerómetro: gravedad + aceleración centrípeta (hacia el codo) y tangencial
            val phi = phiAt(tAcc)
            val w = (phiAt(tAcc + h) - phiAt(tAcc - h)) / (2 * h)
            val alpha = (phiAt(tAcc + h) - 2 * phi + phiAt(tAcc - h)) / (h * h)
            val ax = -sign * G * cos(phi) - sign * radiusM * w * w
            val az = -G * sin(phi) - radiusM * alpha
            out.add(sample(SensorType.ACCELEROMETER, tAcc,
                ax + accNoise * random.nextGaussian(),
                accNoise * random.nextGaussian(),
                az + accNoise * random.nextGaussian()))
            k++
        }
        return out.sortedBy { it.timestampNs }
    }

    private fun sample(type: SensorType, tS: Double, x: Double, y: Double, z: Double) =
        ImuSample(type, START_NS + (tS * 1e9).toLong(), x.toFloat(), y.toFloat(), z.toFloat())
}

/** Resultado de pasar una serie por el flujo completo: paquetes → bytes → motor. */
class Run(val engine: RepCounterEngine, val packets: List<ImuPacket>)

/**
 * Agrupa las muestras en paquetes como lo hace el reloj, los codifica y los entrega al motor
 * con 50 ms de latencia. [drop] permite simular paquetes perdidos por número de secuencia.
 */
fun runThroughEngine(
    samples: List<ImuSample>,
    engine: RepCounterEngine = RepCounterEngine(),
    drop: (Long) -> Boolean = { false },
): Run {
    val batcher = PacketBatcher()
    val packets = ArrayList<ImuPacket>()
    for (s in samples) batcher.add(s)?.let(packets::add)
    batcher.flush()?.let(packets::add)

    val latencyNs = 50_000_000L
    engine.start(samples.first().timestampNs)
    for (p in packets) {
        if (drop(p.sequence)) continue
        val receivedAt = p.samples.last().timestampNs + latencyNs
        engine.tick(receivedAt)
        engine.onMessage(PacketCodec.encode(p), receivedAt)
    }
    return Run(engine, packets)
}

package mx.ipn.esime.contadorcurl.core

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/** Pruebas directas de la máquina de estados con ω_p ideal (sin filtro ni ruido). */
class CycleDetectorTest {

    private val dtNs = 20_000_000L

    /** ω_p de ciclos senoidales: lóbulo positivo (subida) y negativo (bajada) de igual duración. */
    private fun cycles(n: Int, cycleS: Double, theta: Double = 2.0, pauseTopS: Double = 0.0): List<Double> {
        val half = cycleS / 2
        val peak = PI * theta / (2 * half)
        val out = ArrayList<Double>()
        repeat(n) {
            var t = 0.0
            while (t < half) { out.add(peak * sin(PI * t / half)); t += 0.02 }
            repeat((pauseTopS / 0.02).toInt()) { out.add(-0.01) }
            t = 0.0
            while (t < half) { out.add(-peak * sin(PI * t / half)); t += 0.02 }
        }
        return out
    }

    private fun count(omegas: List<Double>): Int {
        val d = CycleDetector(CounterParams())
        omegas.forEachIndexed { i, w -> d.process(i * dtNs, w) }
        return d.count
    }

    @Test
    fun `cuenta ciclos completos a las tres velocidades`() {
        assertEquals(6, count(cycles(6, 4.0)))
        assertEquals(6, count(cycles(6, 2.5)))
        assertEquals(6, count(cycles(6, 1.5)))
    }

    @Test
    fun `no cuenta movimientos pequenos`() {
        // pico de 0.6 rad/s, por debajo de ω_min
        assertEquals(0, count(cycles(5, 2.5, theta = 0.48)))
    }

    @Test
    fun `no cuenta elevaciones parciales`() {
        // rápida, supera ω_min, pero recorre menos de θ_min
        assertEquals(0, count(cycles(5, 0.8, theta = 0.6)))
    }

    @Test
    fun `no cuenta con pausa larga arriba`() {
        assertEquals(0, count(cycles(3, 2.5, pauseTopS = 3.5)))
        assertEquals(3, count(cycles(3, 2.5, pauseTopS = 2.0)))
    }

    @Test
    fun `respeta la separacion minima entre repeticiones`() {
        // ciclos de 0.6 s: la 2.ª, 4.ª y 6.ª subidas inician a menos de 0.8 s de la última contada
        assertEquals(3, count(cycles(6, 0.6)))
    }

    @Test
    fun `cuenta al iniciar la bajada, no en el pico`() {
        val d = CycleDetector(CounterParams())
        val omegas = cycles(1, 2.5)
        var countedAt = -1
        omegas.forEachIndexed { i, w -> if (d.process(i * dtNs, w) != null) countedAt = i }
        val topIndex = omegas.indexOfFirst { it < 0 }
        assert(countedAt > topIndex)
    }
}

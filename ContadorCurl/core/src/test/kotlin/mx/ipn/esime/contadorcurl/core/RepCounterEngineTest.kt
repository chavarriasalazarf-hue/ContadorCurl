package mx.ipn.esime.contadorcurl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas del flujo completo: muestras → paquetes → bytes → motor. */
class RepCounterEngineTest {

    private fun series(wrist: Wrist, reps: Int, cycleS: Double, seed: Long = 1) =
        Synthetic(wrist, seed = seed).hold(1.5).reps(reps, cycleS).hold(5.0)

    private fun assertCounts(cycleS: Double) {
        for (wrist in Wrist.entries) {
            for (seed in 1L..3L) {
                val run = runThroughEngine(series(wrist, 10, cycleS, seed).build())
                assertEquals("$wrist, ciclo $cycleS s, semilla $seed", 10, run.engine.count)
            }
        }
    }

    @Test fun `cuenta series lentas en cualquier muneca`() = assertCounts(4.0)
    @Test fun `cuenta series normales en cualquier muneca`() = assertCounts(2.5)
    @Test fun `cuenta series rapidas en cualquier muneca`() = assertCounts(1.5)

    @Test
    fun `detecta la muneca con la gravedad`() {
        val left = runThroughEngine(series(Wrist.LEFT, 3, 2.5).build()).engine
        val right = runThroughEngine(series(Wrist.RIGHT, 3, 2.5).build()).engine
        assertEquals(1.0, left.wristSign, 0.0)
        assertEquals(-1.0, right.wristSign, 0.0)
    }

    @Test
    fun `no cuenta al tomar, acomodar ni dejar la barra`() {
        val samples = Synthetic(Wrist.LEFT)
            .hold(1.0)
            .up(0.6, 0.3).down(0.6, 0.3)   // acomodo
            .hold(1.0)
            .up(0.8, 0.25).hold(0.5).down(0.8, 0.25)
            .hold(2.0)
            .build()
        val engine = runThroughEngine(samples).engine
        assertEquals(0, engine.count)
        assertFalse(engine.autoEnded)
    }

    @Test
    fun `no cuenta una subida sin regreso`() {
        val samples = Synthetic(Wrist.RIGHT)
            .hold(1.5).up(1.25, 2.0).hold(4.0).down(2.0, 2.0).hold(1.0)
            .build()
        assertEquals(0, runThroughEngine(samples).engine.count)
    }

    @Test
    fun `cierra la serie tras 3 s de reposo si hubo al menos una repeticion`() {
        val synthetic = series(Wrist.LEFT, 5, 2.5)
        val engine = runThroughEngine(synthetic.build()).engine
        assertTrue(engine.autoEnded)
        assertFalse(engine.running)
        assertEquals(5, engine.count)
        val lastCount = engine.repetitions.last().countedAtNs
        val endedAfterS = (engine.autoEndedAtNs!! - lastCount) / 1e9
        assertTrue("terminó ${endedAfterS}s después", endedAfterS >= 3.0 && endedAfterS < 6.0)
    }

    @Test
    fun `no cierra por reposo sin repeticiones`() {
        val engine = runThroughEngine(Synthetic(Wrist.LEFT).hold(10.0).build()).engine
        assertFalse(engine.autoEnded)
        assertTrue(engine.running)
    }

    @Test
    fun `cada serie inicia desde cero`() {
        val engine = RepCounterEngine()
        runThroughEngine(series(Wrist.LEFT, 4, 2.5).build(), engine)
        assertEquals(4, engine.count)
        runThroughEngine(series(Wrist.RIGHT, 2, 1.5, seed = 9).build(), engine)
        assertEquals(2, engine.count)
        assertEquals(listOf(1, 2), engine.repetitions.map { it.number })
    }

    @Test
    fun `el conteo se actualiza poco despues de que la barra llega arriba`() {
        val synthetic = series(Wrist.LEFT, 6, 4.0)
        val engine = runThroughEngine(synthetic.build()).engine
        val start = Synthetic.START_NS
        engine.repetitions.forEachIndexed { i, rep ->
            val trueTopNs = start + (synthetic.topTimesS[i] * 1e9).toLong()
            val delayS = (rep.countedAtNs - trueTopNs) / 1e9
            assertTrue("rep ${rep.number}: $delayS s", delayS in 0.0..0.6)
        }
    }

    @Test
    fun `serie limpia a 50 Hz queda como valida`() {
        val engine = runThroughEngine(series(Wrist.LEFT, 6, 2.5).build()).engine
        assertEquals(SeriesStatus.VALID, engine.quality.status)
        assertTrue(engine.quality.gyroRateHz in 49.0..51.0)
    }

    @Test
    fun `paquete danado se descarta y se registra`() {
        val engine = RepCounterEngine()
        engine.start(0)
        assertTrue(engine.onMessage(byteArrayOf(1, 2, 3), 0).isEmpty())
        assertEquals(1L, engine.quality.decodeErrors)
    }

    @Test
    fun `una perdida larga de paquetes marca la serie como interrumpida`() {
        val run = runThroughEngine(series(Wrist.LEFT, 6, 2.5).build(), drop = { it in 30L..44L })
        assertEquals(SeriesStatus.INTERRUPTED, run.engine.quality.status)
    }
}

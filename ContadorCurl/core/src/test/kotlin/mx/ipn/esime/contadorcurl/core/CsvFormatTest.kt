package mx.ipn.esime.contadorcurl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CsvFormatTest {

    @Test
    fun `encabezado y fila con el formato documentado`() {
        assertEquals("secuencia,sensor,t_ns,x,y,z", CsvFormat.HEADER)
        val line = CsvFormat.line(41, ImuSample(SensorType.GYROSCOPE, 512340118000, 0.0123f, -1.2041f, 0.0518f))
        assertEquals("41,giroscopio,512340118000,0.0123,-1.2041,0.0518", line)
    }

    @Test
    fun `escribir y leer conserva exactamente los valores`() {
        val sample = ImuSample(SensorType.ACCELEROMETER, 9_000_000_123L, -9.80665f, 1.0e-7f, 123.456789f)
        assertEquals(7L to sample, CsvFormat.parse(CsvFormat.line(7, sample)))
    }

    @Test
    fun `el encabezado y las filas mal formadas no se leen como muestras`() {
        assertNull(CsvFormat.parse(CsvFormat.HEADER))
        assertNull(CsvFormat.parse("1,magnetometro,0,0,0,0"))
        assertNull(CsvFormat.parse("1,giroscopio,0,0,0"))
    }

    @Test
    fun `reproducir un CSV da el mismo conteo que el flujo en vivo`() {
        val samples = Synthetic(Wrist.RIGHT).hold(1.5).reps(7, 2.5).hold(5.0).build()
        val live = runThroughEngine(samples)
        val csv = live.packets.flatMap { p -> p.samples.map { CsvFormat.line(p.sequence, it) } }

        val replay = RepCounterEngine()
        replay.start(0)
        csv.mapNotNull(CsvFormat::parse).forEach { (_, s) -> replay.processSample(s) }

        assertEquals(live.engine.count, replay.count)
        assertEquals(live.engine.repetitions, replay.repetitions)
        assertEquals(live.engine.autoEndedAtNs, replay.autoEndedAtNs)
    }
}

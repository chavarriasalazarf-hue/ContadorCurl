package mx.ipn.esime.contadorcurl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityMonitorTest {

    private val s = 1_000_000_000L

    /** Alimenta [seconds] de datos a [hz] por sensor, con valores que varían. */
    private fun feed(q: QualityMonitor, hz: Double, seconds: Double) {
        val step = (1e9 / hz).toLong()
        var t = 0L
        var i = 0
        while (t <= (seconds * 1e9).toLong()) {
            q.acceptSample(ImuSample(SensorType.GYROSCOPE, t, 0.01f * (i % 7), 0.1f * (i % 5), 0f))
            q.acceptSample(ImuSample(SensorType.ACCELEROMETER, t + 3_000_000, 0f, 0f, 9.8f))
            t += step; i++
        }
    }

    private fun packets(q: QualityMonitor, sequences: Iterable<Long>) =
        sequences.forEach { q.onPacket(it, it * 110_000_000L) }

    @Test
    fun `serie completa a 50 Hz es valida`() {
        val q = QualityMonitor().apply { reset(0) }
        packets(q, 0L..99L)
        feed(q, 50.0, 10.0)
        assertEquals(SeriesStatus.VALID, q.status)
        assertEquals(50.0, q.gyroRateHz, 0.5)
    }

    @Test
    fun `cuenta paquetes perdidos por numero de secuencia`() {
        val q = QualityMonitor().apply { reset(0) }
        packets(q, listOf(0L, 1L, 2L, 5L, 6L))
        assertEquals(2L, q.lostPackets)
        assertEquals(5L, q.receivedPackets)
        assertEquals(2.0 / 7.0, q.lossFraction, 1e-9)
    }

    @Test
    fun `1 por ciento o mas de perdidas es calidad baja`() {
        val q = QualityMonitor().apply { reset(0) }
        packets(q, (0L..99L).filter { it != 50L })   // 1 de 100
        feed(q, 50.0, 10.0)
        assertEquals(SeriesStatus.LOW_QUALITY, q.status)
    }

    @Test
    fun `diez paquetes perdidos seguidos es interrupcion`() {
        val q = QualityMonitor().apply { reset(0) }
        packets(q, listOf(0L, 1L, 12L))
        assertTrue(q.interrupted)
        assertEquals(SeriesStatus.INTERRUPTED, q.status)
    }

    @Test
    fun `mas de 1 s sin paquetes es conexion perdida`() {
        val q = QualityMonitor().apply { reset(0) }
        q.onPacket(0, 0)
        assertFalse(q.checkLink(900_000_000L))
        assertTrue(q.checkLink(1_200_000_000L))
        q.onPacket(1, 1_300_000_000L)
        assertFalse(q.linkLost)
        assertTrue(q.interrupted)
    }

    @Test
    fun `sin ningun paquete tras iniciar tambien es conexion perdida`() {
        val q = QualityMonitor().apply { reset(5 * s) }
        assertTrue(q.checkLink(7 * s))
    }

    @Test
    fun `reinicio del flujo en el reloj no cuenta como perdida`() {
        val q = QualityMonitor().apply { reset(0) }
        packets(q, listOf(40L, 41L, 0L, 1L))
        assertEquals(0L, q.lostPackets)
    }

    @Test
    fun `frecuencia real menor que 45 Hz es calidad baja`() {
        val q = QualityMonitor().apply { reset(0) }
        packets(q, 0L..99L)
        feed(q, 30.0, 10.0)
        assertEquals(SeriesStatus.LOW_QUALITY, q.status)
    }

    @Test
    fun `descarta muestras no finitas o fuera de rango`() {
        val q = QualityMonitor()
        assertFalse(q.acceptSample(ImuSample(SensorType.GYROSCOPE, 0, Float.NaN, 0f, 0f)))
        assertFalse(q.acceptSample(ImuSample(SensorType.GYROSCOPE, 0, 0f, 40f, 0f)))
        assertFalse(q.acceptSample(ImuSample(SensorType.ACCELEROMETER, 0, 0f, 0f, Float.POSITIVE_INFINITY)))
        assertTrue(q.acceptSample(ImuSample(SensorType.ACCELEROMETER, 0, 0f, 0f, 9.8f)))
        assertEquals(3L, q.discardedSamples)
    }

    @Test
    fun `senal constante del giroscopio es calidad baja`() {
        val q = QualityMonitor().apply { reset(0) }
        packets(q, 0L..99L)
        var t = 0L
        repeat(500) {
            q.acceptSample(ImuSample(SensorType.GYROSCOPE, t, 0.5f, 0.5f, 0.5f))
            q.acceptSample(ImuSample(SensorType.ACCELEROMETER, t, 0f, 0f, 9.8f))
            t += 20_000_000
        }
        assertTrue(q.constantSignal)
        assertEquals(SeriesStatus.LOW_QUALITY, q.status)
    }
}

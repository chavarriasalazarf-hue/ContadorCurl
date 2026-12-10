package mx.ipn.esime.contadorcurl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketBatcherTest {

    /** 50 Hz por sensor: un giroscopio y un acelerómetro cada 20 ms. */
    private fun stream(seconds: Double): List<ImuSample> {
        val out = ArrayList<ImuSample>()
        var t = 0L
        while (t <= (seconds * 1e9).toLong()) {
            out.add(ImuSample(SensorType.GYROSCOPE, t, 0f, 0f, 0f))
            out.add(ImuSample(SensorType.ACCELEROMETER, t + 4_000_000, 0f, 0f, 9.8f))
            t += 20_000_000
        }
        return out
    }

    @Test
    fun `agrupa en paquetes de unos 100 ms con secuencia consecutiva`() {
        val batcher = PacketBatcher()
        val packets = stream(5.0).mapNotNull { batcher.add(it) }
        assertTrue(packets.size > 40)
        packets.forEachIndexed { i, p ->
            assertEquals(i.toLong(), p.sequence)
            val span = p.samples.last().timestampNs - p.samples.first().timestampNs
            assertTrue("span $span", span in 100_000_000L..120_000_000L)
            assertTrue("muestras ${p.samples.size}", p.samples.size in 10..13)
        }
    }

    @Test
    fun `flush entrega lo pendiente y luego nada`() {
        val batcher = PacketBatcher()
        batcher.add(ImuSample(SensorType.GYROSCOPE, 0, 0f, 0f, 0f))
        assertEquals(1, batcher.flush()?.samples?.size)
        assertNull(batcher.flush())
    }
}

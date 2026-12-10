package mx.ipn.esime.contadorcurl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketCodecTest {

    private fun samples(n: Int) = List(n) { i ->
        ImuSample(
            if (i % 2 == 0) SensorType.GYROSCOPE else SensorType.ACCELEROMETER,
            1_000_000_000_000L + i * 10_000_000L,
            -1.25f + i, 9.80665f, Float.MIN_VALUE * i,
        )
    }

    @Test
    fun `codificar y decodificar no pierde informacion`() {
        val packet = ImuPacket(PacketCodec.MAX_SEQUENCE, samples(11))
        val result = PacketCodec.decode(PacketCodec.encode(packet))
        assertEquals(PacketCodec.Result.Ok(packet), result)
    }

    @Test
    fun `encabezado de 7 bytes y 21 bytes por muestra`() {
        val bytes = PacketCodec.encode(ImuPacket(3, samples(11)))
        assertEquals(7 + 11 * 21, bytes.size)
        assertEquals(PacketCodec.VERSION, bytes[0].toInt())
    }

    @Test
    fun `paquete sin muestras es valido`() {
        val packet = ImuPacket(0, emptyList())
        assertEquals(PacketCodec.Result.Ok(packet), PacketCodec.decode(PacketCodec.encode(packet)))
    }

    @Test
    fun `rechaza version invalida`() {
        val bytes = PacketCodec.encode(ImuPacket(1, samples(2)))
        bytes[0] = 9
        assertEquals(PacketCodec.Result.Error(PacketCodec.DecodeError.BAD_VERSION), PacketCodec.decode(bytes))
    }

    @Test
    fun `rechaza longitud invalida`() {
        val bytes = PacketCodec.encode(ImuPacket(1, samples(2)))
        val shorter = bytes.copyOf(bytes.size - 1)
        val longer = bytes.copyOf(bytes.size + 1)
        assertEquals(PacketCodec.Result.Error(PacketCodec.DecodeError.BAD_LENGTH), PacketCodec.decode(shorter))
        assertEquals(PacketCodec.Result.Error(PacketCodec.DecodeError.BAD_LENGTH), PacketCodec.decode(longer))
        assertEquals(PacketCodec.Result.Error(PacketCodec.DecodeError.TOO_SHORT), PacketCodec.decode(ByteArray(3)))
    }

    @Test
    fun `rechaza tipo de sensor invalido`() {
        val bytes = PacketCodec.encode(ImuPacket(1, samples(2)))
        bytes[PacketCodec.HEADER_BYTES + PacketCodec.SAMPLE_BYTES] = 7
        assertEquals(PacketCodec.Result.Error(PacketCodec.DecodeError.BAD_SENSOR), PacketCodec.decode(bytes))
    }

    @Test
    fun `el numero de secuencia se lee sin signo`() {
        val result = PacketCodec.decode(PacketCodec.encode(ImuPacket(3_000_000_000L, emptyList())))
        assertTrue(result is PacketCodec.Result.Ok)
        assertEquals(3_000_000_000L, (result as PacketCodec.Result.Ok).packet.sequence)
    }
}

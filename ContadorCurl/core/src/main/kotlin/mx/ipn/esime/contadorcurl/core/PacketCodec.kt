package mx.ipn.esime.contadorcurl.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Formato binario de los paquetes (apartado 3.5.1, Tabla 5). Todo en little-endian.
 *
 * Encabezado (7 bytes):
 *   versión            1 byte  (entero sin signo)
 *   número de secuencia 4 bytes (entero sin signo de 32 bits)
 *   número de muestras  2 bytes (entero sin signo de 16 bits)
 *
 * Cada muestra (21 bytes):
 *   sensor             1 byte  (1 = giroscopio, 2 = acelerómetro)
 *   marca de tiempo    8 bytes (entero de 64 bits, ns)
 *   x, y, z            3 × 4 bytes (flotante de 32 bits)
 */
object PacketCodec {
    /** Ruta de MessageClient por la que viajan los paquetes. */
    const val PATH = "/imu"
    const val VERSION = 1
    const val HEADER_BYTES = 7
    const val SAMPLE_BYTES = 21
    const val MAX_SAMPLES = 0xFFFF
    const val MAX_SEQUENCE = 0xFFFFFFFFL

    enum class DecodeError { TOO_SHORT, BAD_VERSION, BAD_LENGTH, BAD_SENSOR }

    sealed interface Result {
        data class Ok(val packet: ImuPacket) : Result
        data class Error(val reason: DecodeError) : Result
    }

    fun encode(packet: ImuPacket): ByteArray {
        require(packet.samples.size <= MAX_SAMPLES) { "Demasiadas muestras: ${packet.samples.size}" }
        require(packet.sequence in 0..MAX_SEQUENCE) { "Secuencia fuera de rango: ${packet.sequence}" }

        val buffer = ByteBuffer
            .allocate(HEADER_BYTES + packet.samples.size * SAMPLE_BYTES)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(VERSION.toByte())
        buffer.putInt(packet.sequence.toInt())
        buffer.putShort(packet.samples.size.toShort())
        for (s in packet.samples) {
            buffer.put(s.sensor.code.toByte())
            buffer.putLong(s.timestampNs)
            buffer.putFloat(s.x)
            buffer.putFloat(s.y)
            buffer.putFloat(s.z)
        }
        return buffer.array()
    }

    /** Verifica versión, longitud y tipo de sensor; si algo no cuadra, rechaza el paquete completo. */
    fun decode(bytes: ByteArray): Result {
        if (bytes.size < HEADER_BYTES) return Result.Error(DecodeError.TOO_SHORT)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        val version = buffer.get().toInt() and 0xFF
        if (version != VERSION) return Result.Error(DecodeError.BAD_VERSION)
        val sequence = buffer.getInt().toLong() and MAX_SEQUENCE
        val count = buffer.getShort().toInt() and 0xFFFF
        if (bytes.size != HEADER_BYTES + count * SAMPLE_BYTES) return Result.Error(DecodeError.BAD_LENGTH)

        val samples = ArrayList<ImuSample>(count)
        repeat(count) {
            val sensor = SensorType.fromCode(buffer.get().toInt() and 0xFF)
                ?: return Result.Error(DecodeError.BAD_SENSOR)
            val timestamp = buffer.getLong()
            val x = buffer.getFloat()
            val y = buffer.getFloat()
            val z = buffer.getFloat()
            samples.add(ImuSample(sensor, timestamp, x, y, z))
        }
        return Result.Ok(ImuPacket(sequence, samples))
    }
}

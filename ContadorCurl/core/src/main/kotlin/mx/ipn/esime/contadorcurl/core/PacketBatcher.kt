package mx.ipn.esime.contadorcurl.core

/**
 * Agrupa las muestras de ambos sensores en paquetes numerados.
 *
 * Se cierra un paquete cuando las marcas de tiempo que contiene abarcan al menos [periodNs]
 * (100 ms por omisión, de modo que cada paquete sale aproximadamente cada 110 ms con unas
 * 11 muestras a 50 Hz por sensor) o cuando alcanza [maxSamples].
 *
 * No es seguro para hilos: se usa desde el hilo que recibe los eventos de los sensores.
 */
class PacketBatcher(
    private val periodNs: Long = DEFAULT_PERIOD_NS,
    private val maxSamples: Int = DEFAULT_MAX_SAMPLES,
    firstSequence: Long = 0,
) {
    companion object {
        const val DEFAULT_PERIOD_NS = 100_000_000L
        const val DEFAULT_MAX_SAMPLES = 256
    }

    init {
        require(periodNs > 0)
        require(maxSamples in 1..PacketCodec.MAX_SAMPLES)
    }

    private var nextSequence = firstSequence and PacketCodec.MAX_SEQUENCE
    private val pending = ArrayList<ImuSample>()

    val pendingCount: Int get() = pending.size

    /** Agrega una muestra; devuelve un paquete cuando se completa. */
    fun add(sample: ImuSample): ImuPacket? {
        pending.add(sample)
        val span = sample.timestampNs - pending.first().timestampNs
        return if (span >= periodNs || pending.size >= maxSamples) flush() else null
    }

    /** Cierra el paquete con lo que haya pendiente (por ejemplo, al detener la transmisión). */
    fun flush(): ImuPacket? {
        if (pending.isEmpty()) return null
        val packet = ImuPacket(nextSequence, pending.toList())
        nextSequence = (nextSequence + 1) and PacketCodec.MAX_SEQUENCE
        pending.clear()
        return packet
    }
}

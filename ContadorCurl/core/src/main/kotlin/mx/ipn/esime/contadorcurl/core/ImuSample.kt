package mx.ipn.esime.contadorcurl.core

/** Sensor de origen de una muestra (primer byte de cada muestra en el paquete, Tabla 5). */
enum class SensorType(val code: Int, val csvLabel: String) {
    /** Velocidad angular en rad/s. Señal principal del conteo. */
    GYROSCOPE(1, "giroscopio"),

    /** Aceleración en m/s², incluida la gravedad. Señal de apoyo (reposo). */
    ACCELEROMETER(2, "acelerometro");

    companion object {
        fun fromCode(code: Int): SensorType? = entries.firstOrNull { it.code == code }
    }
}

/**
 * Una lectura de un sensor del reloj.
 * [timestampNs] es SensorEvent.timestamp: nanosegundos en el reloj del dispositivo.
 * x, y, z están en el marco de referencia del reloj.
 */
data class ImuSample(
    val sensor: SensorType,
    val timestampNs: Long,
    val x: Float,
    val y: Float,
    val z: Float,
)

/** Paquete numerado que el reloj envía al teléfono (apartado 3.5.1). */
data class ImuPacket(
    /** Número de secuencia sin signo de 32 bits; permite detectar paquetes perdidos. */
    val sequence: Long,
    val samples: List<ImuSample>,
)

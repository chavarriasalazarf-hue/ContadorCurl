package mx.ipn.esime.contadorcurl.core

/**
 * Formato de los CSV de datos crudos (RF-04): una fila por muestra, en el orden de llegada.
 *
 *   secuencia,sensor,t_ns,x,y,z
 *   41,giroscopio,512340118000,0.0123,-1.2041,0.0518
 *   41,acelerometro,512340121000,-9.6312,0.1102,-1.8735
 *
 * secuencia: número del paquete en que llegó la muestra (permite revisar pérdidas).
 * t_ns: marca de tiempo del reloj en nanosegundos.
 * x, y, z: valor en rad/s (giroscopio) o m/s² (acelerómetro), escrito con la representación
 * más corta que conserva exactamente el flotante de 32 bits, para que Python lea el mismo valor.
 */
object CsvFormat {
    const val HEADER = "secuencia,sensor,t_ns,x,y,z"

    fun line(sequence: Long, s: ImuSample): String = buildString {
        append(sequence).append(',')
        append(s.sensor.csvLabel).append(',')
        append(s.timestampNs).append(',')
        append(s.x.toString()).append(',')
        append(s.y.toString()).append(',')
        append(s.z.toString())
    }

    /** Lee una fila; devuelve null si no tiene el formato esperado (incluido el encabezado). */
    fun parse(line: String): Pair<Long, ImuSample>? {
        val parts = line.trim().split(',')
        if (parts.size != 6) return null
        val sequence = parts[0].toLongOrNull() ?: return null
        val sensor = SensorType.entries.firstOrNull { it.csvLabel == parts[1] } ?: return null
        val t = parts[2].toLongOrNull() ?: return null
        val x = parts[3].toFloatOrNull() ?: return null
        val y = parts[4].toFloatOrNull() ?: return null
        val z = parts[5].toFloatOrNull() ?: return null
        return sequence to ImuSample(sensor, t, x, y, z)
    }
}

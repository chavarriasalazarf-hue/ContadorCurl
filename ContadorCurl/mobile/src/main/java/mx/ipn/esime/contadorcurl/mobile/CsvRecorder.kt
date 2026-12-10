package mx.ipn.esime.contadorcurl.mobile

import mx.ipn.esime.contadorcurl.core.CsvFormat
import mx.ipn.esime.contadorcurl.core.ImuPacket
import java.io.BufferedWriter
import java.io.File

/**
 * Graba los datos crudos de una serie en CSV (RF-04), con el formato de CsvFormat:
 * una fila por muestra, tal como llegó del reloj.
 */
class CsvRecorder(val file: File) {

    private val writer: BufferedWriter = file.bufferedWriter()

    init {
        writer.write(CsvFormat.HEADER)
        writer.newLine()
    }

    fun write(packet: ImuPacket) {
        for (s in packet.samples) {
            writer.write(CsvFormat.line(packet.sequence, s))
            writer.newLine()
        }
        // Se vacía en cada paquete para no perder datos si el sistema cierra la app.
        writer.flush()
    }

    fun close() {
        writer.flush()
        writer.close()
    }
}

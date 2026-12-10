package mx.ipn.esime.contadorcurl.mobile

import android.util.Log
import org.json.JSONArray
import java.io.File

/**
 * Historial local de series en un archivo JSON dentro del almacenamiento privado de la app
 * (RF-09, RNF-06). Se reescribe completo en cada cambio, a través de un archivo temporal,
 * para no dejar el historial a medias si el teléfono se apaga.
 */
class HistoryStore(private val file: File) {

    @Synchronized
    fun load(): List<SeriesRecord> {
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            List(array.length()) { SeriesRecord.fromJson(array.getJSONObject(it)) }
        } catch (e: Exception) {
            Log.e("HistoryStore", "Historial ilegible; se conserva una copia", e)
            file.copyTo(File(file.parentFile, file.name + ".danado"), overwrite = true)
            emptyList()
        }
    }

    @Synchronized
    fun add(record: SeriesRecord): List<SeriesRecord> {
        val all = load() + record
        val array = JSONArray()
        all.forEach { array.put(it.toJson()) }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(array.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(array.toString())
            tmp.delete()
        }
        return all
    }
}

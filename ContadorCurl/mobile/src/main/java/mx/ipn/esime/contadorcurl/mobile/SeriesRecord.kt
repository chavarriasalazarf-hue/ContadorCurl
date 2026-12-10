package mx.ipn.esime.contadorcurl.mobile

import mx.ipn.esime.contadorcurl.core.SeriesStatus
import org.json.JSONObject

enum class EndReason(val label: String) {
    AUTO("Automático (reposo)"),
    MANUAL("Manual"),
}

/** Una serie del historial (RF-09): fecha, duración, conteo y estado, más la calidad de sus datos. */
data class SeriesRecord(
    val id: String,
    /** Inicio de la sesión (ms desde época) a la que pertenece la serie. */
    val sessionStartMs: Long,
    /** Número de la serie dentro de su sesión. */
    val number: Int,
    val startEpochMs: Long,
    val durationMs: Long,
    val count: Int,
    val status: SeriesStatus,
    val endReason: EndReason,
    val gyroRateHz: Double,
    val accRateHz: Double,
    val receivedPackets: Long,
    val lostPackets: Long,
    val discardedSamples: Long,
    val decodeErrors: Long,
    /** Nombre del archivo CSV con los datos crudos; null si no se pudo grabar. */
    val csvFileName: String?,
) {
    val totalPackets: Long get() = receivedPackets + lostPackets
    val lossPercent: Double get() = if (totalPackets == 0L) 0.0 else 100.0 * lostPackets / totalPackets

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("sessionStartMs", sessionStartMs)
        .put("number", number)
        .put("startEpochMs", startEpochMs)
        .put("durationMs", durationMs)
        .put("count", count)
        .put("status", status.name)
        .put("endReason", endReason.name)
        .put("gyroRateHz", finiteOrZero(gyroRateHz))
        .put("accRateHz", finiteOrZero(accRateHz))
        .put("receivedPackets", receivedPackets)
        .put("lostPackets", lostPackets)
        .put("discardedSamples", discardedSamples)
        .put("decodeErrors", decodeErrors)
        .put("csvFileName", csvFileName ?: JSONObject.NULL)

    companion object {
        private fun finiteOrZero(v: Double) = if (v.isFinite()) v else 0.0

        fun fromJson(o: JSONObject) = SeriesRecord(
            id = o.getString("id"),
            sessionStartMs = o.getLong("sessionStartMs"),
            number = o.getInt("number"),
            startEpochMs = o.getLong("startEpochMs"),
            durationMs = o.getLong("durationMs"),
            count = o.getInt("count"),
            status = SeriesStatus.valueOf(o.getString("status")),
            endReason = EndReason.valueOf(o.getString("endReason")),
            gyroRateHz = o.getDouble("gyroRateHz"),
            accRateHz = o.getDouble("accRateHz"),
            receivedPackets = o.getLong("receivedPackets"),
            lostPackets = o.getLong("lostPackets"),
            discardedSamples = o.getLong("discardedSamples"),
            decodeErrors = o.getLong("decodeErrors"),
            csvFileName = if (o.isNull("csvFileName")) null else o.getString("csvFileName"),
        )
    }
}

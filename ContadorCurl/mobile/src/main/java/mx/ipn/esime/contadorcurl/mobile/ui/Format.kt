package mx.ipn.esime.contadorcurl.mobile.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Spanish = Locale("es", "MX")

/** 0:31, 12:05 */
fun minutesSeconds(totalSeconds: Long): String = "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)

fun hz(value: Double): String = if (value.isFinite()) String.format(Locale.US, "%.1f Hz", value) else "— Hz"

fun percent(value: Double): String = String.format(Locale.US, "%.1f %%", value)

/** 15 oct 2026 */
fun day(epochMs: Long): String =
    SimpleDateFormat("d MMM yyyy", Spanish).format(Date(epochMs)).replace(".", "")

/** «Hoy · 15 oct 2026» o «13 oct 2026» */
fun dayLabel(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val a = Calendar.getInstance().apply { timeInMillis = epochMs }
    val b = Calendar.getInstance().apply { timeInMillis = nowMs }
    val today = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    return if (today) "Hoy · ${day(epochMs)}" else day(epochMs)
}

fun clock(epochMs: Long): String = SimpleDateFormat("HH:mm", Spanish).format(Date(epochMs))

fun clockSeconds(epochMs: Long): String = SimpleDateFormat("HH:mm:ss", Spanish).format(Date(epochMs))

/** Llave para agrupar por día. */
fun dayKey(epochMs: Long): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(epochMs))

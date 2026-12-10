package mx.ipn.esime.contadorcurl.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.ipn.esime.contadorcurl.mobile.SeriesRecord

/** HistoryScreen (Tabla 4): series guardadas con fecha, duración, conteo y estado (RF-09). */
@Composable
fun HistoryScreen(history: List<SeriesRecord>, onBack: () -> Unit, onOpen: (SeriesRecord) -> Unit) {
    // Más recientes primero, agrupadas por día.
    val groups = history
        .sortedByDescending { it.startEpochMs }
        .groupBy { dayKey(it.startEpochMs) }
        .values
        .toList()

    Column(Modifier.fillMaxSize().background(Palette.Background)) {
        Header(
            title = "Historial",
            navigation = { HeaderIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Volver a la sesión", onBack) },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (groups.isEmpty()) {
                item {
                    Text(
                        "Aún no hay series guardadas. Inicia una serie desde la pantalla de sesión.",
                        fontSize = 15.sp, color = Palette.Muted,
                    )
                }
            }
            items(groups) { group ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(dayLabel(group.first().startEpochMs))
                    Column(Modifier.fillMaxWidth().background(Palette.Surface, RoundedCornerShape(16.dp))) {
                        group.forEachIndexed { i, record ->
                            HistoryRow(record, onClick = { onOpen(record) })
                            if (i < group.lastIndex) HorizontalDivider(color = Palette.Divider)
                        }
                    }
                }
            }
            item {
                Text(
                    "El historial se guarda solo en este teléfono, sin conexión a internet.",
                    fontSize = 13.sp, color = Palette.Muted,
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(record: SeriesRecord, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClickLabel = "Ver detalle", role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Serie ${record.number}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("${clock(record.startEpochMs)} · ${minutesSeconds(record.durationMs / 1000)}", fontSize = 14.sp, color = Palette.Muted)
        }
        Text("${record.count} rep.", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        StatusChip(record.status)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Palette.Disabled, modifier = Modifier.size(20.dp))
    }
}

/** Detalle de una serie: calidad de los datos y CSV para compartir (RF-03, RF-04, Anexo A). */
@Composable
fun SeriesDetailScreen(record: SeriesRecord, onBack: () -> Unit, onShare: (SeriesRecord) -> Unit) {
    Column(Modifier.fillMaxSize().background(Palette.Background)) {
        Header(
            title = "Serie ${record.number}",
            subtitle = "${day(record.startEpochMs)} · ${clock(record.startEpochMs)}",
            navigation = { HeaderIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Volver al historial", onBack) },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(contentPaddingDp = 20) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(record.count.toString(), fontSize = 64.sp, lineHeight = 64.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text("repeticiones", fontSize = 17.sp, color = Palette.Muted, modifier = Modifier.weight(1f))
                    StatusChip(record.status, large = true)
                }
            }
            Card {
                SectionTitle("Datos de la serie")
                DataRow("Inicio", clockSeconds(record.startEpochMs))
                DataRow("Duración", minutesSeconds(record.durationMs / 1000))
                DataRow("Cierre", record.endReason.label)
                DataRow("Frecuencia real", "${hz(record.gyroRateHz)} / ${hz(record.accRateHz)}", hint = "giroscopio / acelerómetro")
                DataRow("Paquetes perdidos", "${record.lostPackets} de ${record.totalPackets} (${percent(record.lossPercent)})")
                DataRow("Muestras descartadas", record.discardedSamples.toString())
                DataRow("Paquetes dañados", record.decodeErrors.toString(), divider = false)
            }
            CsvCard(record, onShare)
        }
    }
}

@Composable
private fun DataRow(label: String, value: String, hint: String? = null, divider: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, color = Palette.RowLabel)
            if (hint != null) Text(hint, fontSize = 12.sp, color = Palette.Muted)
        }
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
    if (divider) HorizontalDivider(color = Palette.Divider)
}

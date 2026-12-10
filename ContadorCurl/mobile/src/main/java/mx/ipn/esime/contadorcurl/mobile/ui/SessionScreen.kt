package mx.ipn.esime.contadorcurl.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.ipn.esime.contadorcurl.core.SeriesStatus
import mx.ipn.esime.contadorcurl.mobile.ActiveSeries
import mx.ipn.esime.contadorcurl.mobile.EndReason
import mx.ipn.esime.contadorcurl.mobile.SeriesRecord
import mx.ipn.esime.contadorcurl.mobile.SessionPhase
import mx.ipn.esime.contadorcurl.mobile.SessionUiState
import mx.ipn.esime.contadorcurl.mobile.WatchLink

/** SessionScreen (Tabla 4): conteo de la serie en curso y estado de la conexión (RF-06, RF-07, RF-08). */
@Composable
fun SessionScreen(
    state: SessionUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenHistory: () -> Unit,
    onShare: (SeriesRecord) -> Unit,
) {
    val active = state.active
    val result = state.lastResult
    val title = when {
        state.phase == SessionPhase.ACTIVE && active != null -> "Curl con barra · Serie ${active.number}"
        state.phase == SessionPhase.FINISHED && result != null -> "Curl con barra · Serie ${result.number}"
        else -> "Curl con barra"
    }

    Column(Modifier.fillMaxSize().background(Palette.Background)) {
        Header(title = title, action = { HeaderIconButton(HistoryIcon, "Historial de series", onOpenHistory) })
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                state.phase == SessionPhase.ACTIVE && active != null -> {
                    if (active.linkLost) {
                        LinkLostCard()
                        LostCountCard(active.count)
                        PrimaryButton("Terminar serie", onClick = onStop)
                    } else {
                        ConnectionCard(state)
                        CountCard(active)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryButton("Terminar serie", onClick = onStop)
                            Caption("La serie se cierra sola tras 3 s de reposo.")
                        }
                        SessionSeriesCard(state.sessionSeries, activeNumber = active.number)
                    }
                }

                state.phase == SessionPhase.FINISHED && result != null -> {
                    ResultBanner(result.endReason)
                    ResultCard(result)
                    CsvCard(result, onShare)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("Iniciar serie ${state.nextNumber}", enabled = state.canStart, heightDp = 60, onClick = onStart)
                        if (!state.canStart) Caption("Para iniciar, el reloj debe estar transmitiendo.")
                    }
                }

                else -> {
                    ConnectionCard(state)
                    NextSeriesCard(state, onStart)
                    if (state.sessionSeries.isNotEmpty()) SessionSeriesCard(state.sessionSeries, activeNumber = null)
                }
            }
        }
    }
}

// ------------------------------------------------------------------- conexión

@Composable
private fun ConnectionCard(state: SessionUiState) {
    val (title, detail, dot, receiving) = when (state.watchLink) {
        WatchLink.RECEIVING -> Quad(
            "Reloj conectado",
            "${hz(state.liveRateHz).replace(" Hz", " muestras/s")} · ${percent(state.liveLossPercent)} perdidas",
            Palette.GreenDot, true,
        )
        WatchLink.CONNECTED_IDLE -> Quad(
            "Reloj conectado, sin transmitir",
            "Toca «Iniciar» en el reloj para enviar las señales.",
            Palette.AmberDot, false,
        )
        WatchLink.NO_WATCH -> Quad(
            "Reloj no conectado",
            "Empareja el reloj y abre Contador Curl en él.",
            Palette.RedBorder, false,
        )
        WatchLink.SEARCHING -> Quad("Buscando reloj…", null, Palette.Disabled, false)
    }
    val border = if (receiving) Palette.Teal else Palette.Divider
    val background = if (receiving) Palette.TealLight else Palette.Surface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(background, RoundedCornerShape(14.dp))
            .border(BorderStroke(1.5.dp, border), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(12.dp).background(dot, CircleShape))
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                color = if (receiving) Palette.TealText else Palette.Ink, modifier = Modifier.weight(1f))
            if (state.watchName != null && receiving) Text(state.watchName, fontSize = 14.sp, color = Palette.TealSoftText)
        }
        if (detail != null) {
            Text(detail, fontSize = 14.sp, color = if (receiving) Palette.TealSoftText else Palette.Muted,
                modifier = Modifier.padding(start = 22.dp))
        }
    }
}

private data class Quad(val title: String, val detail: String?, val dot: Color, val receiving: Boolean)

@Composable
private fun LinkLostCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.RedBg, RoundedCornerShape(14.dp))
            .border(BorderStroke(1.5.dp, Palette.RedBorder), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Assertive },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = Palette.RedBorder, modifier = Modifier.size(20.dp))
            Text("Conexión perdida", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.RedText)
        }
        Text(
            "No llegan paquetes del reloj. Revisa que la app del reloj siga abierta.",
            fontSize = 14.sp, color = Palette.RedSoftText, modifier = Modifier.padding(start = 30.dp),
        )
    }
}

// ------------------------------------------------------------------- serie

@Composable
private fun NextSeriesCard(state: SessionUiState, onStart: () -> Unit) {
    Card(horizontalAlignment = Alignment.CenterHorizontally, contentPaddingDp = 20) {
        Text("Siguiente", fontSize = 17.sp, color = Palette.Muted)
        Text("Serie ${state.nextNumber}", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Iniciar serie", enabled = state.canStart, heightDp = 64, onClick = onStart)
        Spacer(Modifier.height(18.dp))
        Text(
            if (state.canStart) "Toma la barra y comienza. La serie se cierra sola tras 3 s de reposo, o con «Terminar serie»."
            else "Para iniciar, el reloj debe estar transmitiendo.",
            fontSize = 14.sp, color = Palette.Muted, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CountCard(active: ActiveSeries) {
    Card(horizontalAlignment = Alignment.CenterHorizontally, contentPaddingDp = 20) {
        Text("Repeticiones", fontSize = 17.sp, color = Palette.Muted)
        Text(
            active.count.toString(),
            fontSize = 168.sp,
            lineHeight = 168.sp,
            fontWeight = FontWeight.Bold,
            color = Palette.Ink,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tiempo ${minutesSeconds(active.elapsedS)}", fontSize = 15.sp, color = Palette.Muted)
            Text("·", fontSize = 15.sp, color = Palette.Muted)
            val label = if (active.status == SeriesStatus.VALID) "Datos completos" else active.status.label
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = active.status.colors().text)
        }
    }
}

@Composable
private fun LostCountCard(count: Int) {
    Card(horizontalAlignment = Alignment.CenterHorizontally, contentPaddingDp = 20) {
        Text("Repeticiones", fontSize = 17.sp, color = Palette.Muted)
        Text(count.toString(), fontSize = 168.sp, lineHeight = 168.sp, fontWeight = FontWeight.Bold, color = Palette.Disabled)
        StatusChip(SeriesStatus.INTERRUPTED, large = true)
        Spacer(Modifier.height(10.dp))
        Text(
            "El conteo no está garantizado durante la interrupción. Esta serie queda marcada y no se usa en la evaluación.",
            fontSize = 14.sp, color = Palette.Muted, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SessionSeriesCard(series: List<SeriesRecord>, activeNumber: Int?) {
    Card {
        SectionTitle("Series de esta sesión")
        val rows = series.size + if (activeNumber != null) 1 else 0
        var index = 0
        series.forEach { record ->
            index++
            SeriesRow(label = "Serie ${record.number}", duration = record.durationMs / 1000, divider = index < rows) {
                Text("${record.count} rep.", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(12.dp))
                StatusChip(record.status)
            }
        }
        if (activeNumber != null) {
            SeriesRow(label = "Serie $activeNumber", duration = null, divider = false) {
                Text("en curso", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.Teal)
            }
        }
    }
}

@Composable
private fun SeriesRow(label: String, duration: Long?, divider: Boolean, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 16.sp, color = Palette.RowLabel)
        if (duration != null) {
            Spacer(Modifier.width(10.dp))
            Text(minutesSeconds(duration), fontSize = 14.sp, color = Palette.Muted)
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
    if (divider) HorizontalDivider(color = Palette.Divider)
}

// ------------------------------------------------------------------- resultado (RF-07, RF-04)

@Composable
private fun ResultBanner(reason: EndReason) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.Teal, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Column {
            if (reason == EndReason.AUTO) {
                Text("Fin automático", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text("Se detectaron 3 s de reposo", fontSize = 14.sp, color = Color(0xFFD7EEF0))
            } else {
                Text("Serie terminada", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

@Composable
private fun ResultCard(record: SeriesRecord) {
    Card(horizontalAlignment = Alignment.CenterHorizontally, contentPaddingDp = 20) {
        Text("Serie ${record.number} terminada", fontSize = 17.sp, color = Palette.Muted)
        Text(record.count.toString(), fontSize = 120.sp, lineHeight = 120.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
        Text("repeticiones", fontSize = 17.sp, color = Palette.Muted)
        Spacer(Modifier.height(14.dp))
        StatusChip(record.status, large = true)
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = Palette.Divider)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            Metric("Duración", minutesSeconds(record.durationMs / 1000), Modifier.weight(1f))
            Metric("Frec. real", hz(minOf(record.gyroRateHz, record.accRateHz)), Modifier.weight(1f))
            Metric("Perdidas", percent(record.lossPercent), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = Palette.Muted)
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
    }
}

@Composable
fun CsvCard(record: SeriesRecord, onShare: (SeriesRecord) -> Unit) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Datos crudos", fontSize = 13.sp, color = Palette.Muted)
                Text(
                    record.csvFileName ?: "No se pudo grabar el archivo",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (record.csvFileName != null) {
                OutlinedButton(
                    onClick = { onShare(record) },
                    border = BorderStroke(1.5.dp, Palette.Teal),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.Teal),
                    modifier = Modifier.height(44.dp),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Compartir CSV", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ------------------------------------------------------------------- comunes

@Composable
fun PrimaryButton(label: String, enabled: Boolean = true, heightDp: Int = 56, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Palette.Guinda,
            contentColor = Color.White,
            disabledContainerColor = Palette.Divider,
            disabledContentColor = Palette.Muted,
        ),
        modifier = Modifier.fillMaxWidth().height(heightDp.dp),
    ) {
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, fontSize = 14.sp, color = Palette.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

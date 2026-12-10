package mx.ipn.esime.contadorcurl.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import java.util.Locale

private val Teal = Color(0xFF7FD3DA)
private val Muted = Color(0xFFA9A9A9)
private val Soft = Color(0xFFCFCFCF)
private val Green = Color(0xFF4CC26A)
private val Warning = Color(0xFFFFB4A8)
private val DarkButton = Color(0xFF2A2A2A)

/** Interfaz del reloj con Compose for Wear OS (Tabla 4). */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: StreamingViewModel = viewModel()
            val state by vm.ui.collectAsStateWithLifecycle()
            MaterialTheme {
                WatchApp(state, onStart = vm::start, onStop = vm::stop, onRetry = vm::retry)
            }
        }
    }
}

@Composable
fun WatchApp(state: WatchUiState, onStart: () -> Unit, onStop: () -> Unit, onRetry: () -> Unit) {
    // La app debe seguir abierta y con la pantalla encendida mientras transmite (apartado 3.2).
    val view = LocalView.current
    val streaming = state.phase == WatchPhase.STREAMING
    DisposableEffect(streaming) {
        view.keepScreenOn = streaming
        onDispose { view.keepScreenOn = false }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (state.phase) {
            WatchPhase.SEARCHING -> Message(title = "Buscando teléfono…", body = null)
            WatchPhase.READY -> ReadyScreen(onStart)
            WatchPhase.STREAMING -> StreamingScreen(state, onStop)
            WatchPhase.NO_PHONE -> NoPhoneScreen(onRetry)
            WatchPhase.NO_SENSORS -> Message(
                title = "Sensores no disponibles",
                body = "Este reloj no tiene giroscopio o acelerómetro.",
            )
        }
    }
}

@Composable
private fun ReadyScreen(onStart: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Contador Curl", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(8.dp).background(Green, CircleShape))
            Text("Teléfono conectado", fontSize = 14.sp, color = Soft)
        }
        PillButton("Iniciar", background = Teal, content = Color.Black, onClick = onStart)
        Text("Muestreo a 50 Hz", fontSize = 13.sp, color = Muted)
    }
}

@Composable
private fun StreamingScreen(state: WatchUiState, onStop: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(8.dp).background(Teal, CircleShape))
            Text("Transmitiendo", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Teal)
        }
        Text(
            text = buildAnnotatedString {
                append(state.realRateHz.toString())
                withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Soft)) { append(" Hz") }
            },
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text("frecuencia real", fontSize = 12.sp, color = Muted)
        Text(
            String.format(Locale("es", "MX"), "%,d paquetes enviados", state.packetsSent),
            fontSize = 13.sp,
            color = Soft,
        )
        PillButton("Detener", background = DarkButton, content = Color.White, onClick = onStop)
        Text("Mantén esta pantalla abierta", fontSize = 11.sp, color = Muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun NoPhoneScreen(onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(30.dp).background(Warning, CircleShape), contentAlignment = Alignment.Center) {
            Text("!", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        }
        Text("Teléfono no encontrado", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, textAlign = TextAlign.Center)
        Text(
            "Abre Contador Curl en el teléfono y revisa el Bluetooth.",
            fontSize = 13.sp, color = Soft, textAlign = TextAlign.Center,
        )
        PillButton("Reintentar", background = Teal, content = Color.Black, onClick = onRetry)
    }
}

@Composable
private fun Message(title: String, body: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, textAlign = TextAlign.Center)
        if (body != null) Text(body, fontSize = 13.sp, color = Soft, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PillButton(label: String, background: Color, content: Color, onClick: () -> Unit) {
    Chip(
        onClick = onClick,
        label = {
            Text(
                label,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        colors = ChipDefaults.chipColors(backgroundColor = background, contentColor = content),
        modifier = Modifier.width(150.dp).height(48.dp),
    )
}

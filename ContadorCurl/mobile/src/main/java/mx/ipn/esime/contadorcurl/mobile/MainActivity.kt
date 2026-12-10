package mx.ipn.esime.contadorcurl.mobile

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import mx.ipn.esime.contadorcurl.mobile.ui.ContadorTheme
import mx.ipn.esime.contadorcurl.mobile.ui.HistoryScreen
import mx.ipn.esime.contadorcurl.mobile.ui.SeriesDetailScreen
import mx.ipn.esime.contadorcurl.mobile.ui.SessionScreen
import java.io.File

/** Pantallas de sesión (SessionScreen) e historial (HistoryScreen), Tabla 4. */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // El teléfono queda a la vista durante la serie y aparece en el video de referencia.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            ContadorTheme {
                val vm: SessionViewModel = viewModel()
                val state by vm.ui.collectAsStateWithLifecycle()
                val history by vm.history.collectAsStateWithLifecycle()
                val context = LocalContext.current

                var screen by rememberSaveable { mutableStateOf(Screen.SESSION) }
                var detailId by rememberSaveable { mutableStateOf<String?>(null) }
                val share: (SeriesRecord) -> Unit = { record ->
                    val file = vm.csvFile(record)
                    if (file != null) shareCsv(context, file)
                    else Toast.makeText(context, "No se encontró el archivo CSV", Toast.LENGTH_SHORT).show()
                }

                BackHandler(enabled = screen != Screen.SESSION) {
                    screen = if (screen == Screen.DETAIL) Screen.HISTORY else Screen.SESSION
                }

                val detail = history.firstOrNull { it.id == detailId }
                when {
                    screen == Screen.DETAIL && detail != null -> SeriesDetailScreen(
                        record = detail,
                        onBack = { screen = Screen.HISTORY },
                        onShare = share,
                    )
                    screen == Screen.HISTORY || screen == Screen.DETAIL -> HistoryScreen(
                        history = history,
                        onBack = { screen = Screen.SESSION },
                        onOpen = { detailId = it.id; screen = Screen.DETAIL },
                    )
                    else -> SessionScreen(
                        state = state,
                        onStart = vm::startSeries,
                        onStop = vm::stopSeries,
                        onOpenHistory = { screen = Screen.HISTORY },
                        onShare = share,
                    )
                }
            }
        }
    }

    private enum class Screen { SESSION, HISTORY, DETAIL }
}

private fun shareCsv(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/csv")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, file.name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(send, "Compartir ${file.name}"))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No hay apps para compartir el archivo", Toast.LENGTH_SHORT).show()
    }
}

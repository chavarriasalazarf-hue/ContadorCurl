package mx.ipn.esime.contadorcurl.mobile

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import mx.ipn.esime.contadorcurl.core.PacketCodec
import mx.ipn.esime.contadorcurl.core.QualityMonitor
import mx.ipn.esime.contadorcurl.core.RepCounterEngine
import mx.ipn.esime.contadorcurl.core.SeriesStatus
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

enum class WatchLink { SEARCHING, NO_WATCH, CONNECTED_IDLE, RECEIVING }

enum class SessionPhase { IDLE, ACTIVE, FINISHED }

data class ActiveSeries(
    val number: Int,
    val count: Int,
    val elapsedS: Long,
    /** «Conexión perdida» en este momento. */
    val linkLost: Boolean,
    /** Estado provisional de la calidad de los datos. */
    val status: SeriesStatus,
)

data class SessionUiState(
    val watchLink: WatchLink = WatchLink.SEARCHING,
    val watchName: String? = null,
    val liveRateHz: Double = Double.NaN,
    val liveLossPercent: Double = 0.0,
    val phase: SessionPhase = SessionPhase.IDLE,
    val active: ActiveSeries? = null,
    val lastResult: SeriesRecord? = null,
    val sessionSeries: List<SeriesRecord> = emptyList(),
) {
    val nextNumber: Int get() = sessionSeries.size + 1
    val canStart: Boolean get() = watchLink == WatchLink.RECEIVING && phase != SessionPhase.ACTIVE
}

/**
 * Recepción de paquetes y estado de la interfaz (Tabla 4).
 *
 * El receptor se registra con MessageClient.addListener() y decodifica cada paquete en
 * onMessageReceived() (apartado 3.5.1). Todo el procesamiento ocurre en un solo hilo, en el
 * orden de llegada, para que el conteo sea el mismo que al reproducir el CSV.
 */
class SessionViewModel(app: Application) : AndroidViewModel(app), MessageClient.OnMessageReceivedListener {

    companion object {
        private const val TAG = "SessionViewModel"
        private const val LINK_TIMEOUT_NS = 1_000_000_000L
        private const val TICK_MS = 250L
        private const val NODE_POLL_MS = 2_000L
        /** Antes de 2 s no hay datos suficientes para juzgar la frecuencia real. */
        private const val PROVISIONAL_S = 2.0
    }

    private val messageClient = Wearable.getMessageClient(app)
    private val nodeClient = Wearable.getNodeClient(app)
    private val executor = Executors.newSingleThreadExecutor()
    private val processing = executor.asCoroutineDispatcher()

    private val engine = RepCounterEngine()
    private val live = QualityMonitor()
    @Volatile private var lastPacketNs: Long? = null
    @Volatile private var nodesChecked = false

    private val historyStore = HistoryStore(File(app.filesDir, "historial.json"))
    val seriesDir: File = File(app.getExternalFilesDir(null) ?: app.filesDir, "series").apply { mkdirs() }

    private val sessionStartMs = System.currentTimeMillis()
    private var recorder: CsvRecorder? = null
    private var activeNumber = 0
    private var seriesStartEpochMs = 0L
    private var seriesStartNs = 0L

    private val _ui = MutableStateFlow(SessionUiState())
    val ui: StateFlow<SessionUiState> = _ui.asStateFlow()

    private val _history = MutableStateFlow<List<SeriesRecord>>(emptyList())
    val history: StateFlow<List<SeriesRecord>> = _history.asStateFlow()

    init {
        messageClient.addListener(this)
        viewModelScope.launch(processing) { _history.value = historyStore.load() }
        viewModelScope.launch { nodeLoop() }
        viewModelScope.launch(processing) { tickLoop() }
    }

    // ---------------------------------------------------------------- recepción

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != PacketCodec.PATH) return
        val receivedAt = SystemClock.elapsedRealtimeNanos()
        val data = event.data
        viewModelScope.launch(processing) { handleMessage(data, receivedAt) }
    }

    private fun handleMessage(bytes: ByteArray, receivedAt: Long) {
        when (val result = PacketCodec.decode(bytes)) {
            is PacketCodec.Result.Error -> {
                Log.w(TAG, "Paquete descartado: ${result.reason}")
                if (engine.running) engine.quality.onDecodeError()
            }
            is PacketCodec.Result.Ok -> {
                val packet = result.packet
                val stale = lastPacketNs?.let { receivedAt - it > LINK_TIMEOUT_NS } ?: true
                if (stale) live.reset(receivedAt)
                lastPacketNs = receivedAt
                live.onPacket(packet.sequence, receivedAt)
                packet.samples.forEach { live.acceptSample(it) }

                if (engine.running) {
                    try {
                        recorder?.write(packet)
                    } catch (e: IOException) {
                        Log.e(TAG, "No se pudo escribir el CSV", e)
                    }
                    engine.onPacket(packet, receivedAt)
                    if (engine.autoEnded) finishSeries(EndReason.AUTO, receivedAt)
                }
            }
        }
        publish(receivedAt)
    }

    private suspend fun tickLoop() {
        while (viewModelScope.isActive) {
            delay(TICK_MS)
            val now = SystemClock.elapsedRealtimeNanos()
            if (engine.running) engine.tick(now)
            publish(now)
        }
    }

    private suspend fun nodeLoop() {
        while (viewModelScope.isActive) {
            val name = try {
                val nodes = nodeClient.connectedNodes.await()
                (nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull())?.displayName
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "NodeClient no disponible", e)
                null
            }
            nodesChecked = true
            _ui.update { it.copy(watchName = name, watchLink = linkState(it.watchLink, name, isReceiving())) }
            delay(NODE_POLL_MS)
        }
    }

    private fun isReceiving(now: Long = SystemClock.elapsedRealtimeNanos()): Boolean =
        lastPacketNs?.let { now - it <= LINK_TIMEOUT_NS } ?: false

    /** Mientras no termina la primera búsqueda de nodos se queda en SEARCHING. */
    private fun linkState(previous: WatchLink, watchName: String?, receiving: Boolean): WatchLink = when {
        receiving -> WatchLink.RECEIVING
        watchName != null -> WatchLink.CONNECTED_IDLE
        previous == WatchLink.SEARCHING && !nodesChecked -> WatchLink.SEARCHING
        else -> WatchLink.NO_WATCH
    }

    /** Solo se llama desde el hilo de procesamiento. */
    private fun publish(now: Long) {
        val receiving = isReceiving(now)
        val active = if (engine.running) {
            val elapsedS = (now - seriesStartNs) / 1e9
            val quality = engine.quality
            ActiveSeries(
                number = activeNumber,
                count = engine.count,
                elapsedS = elapsedS.toLong(),
                linkLost = quality.linkLost,
                status = when {
                    quality.interrupted -> SeriesStatus.INTERRUPTED
                    elapsedS < PROVISIONAL_S -> SeriesStatus.VALID
                    else -> quality.status
                },
            )
        } else null

        _ui.update { s ->
            s.copy(
                watchLink = linkState(s.watchLink, s.watchName, receiving),
                liveRateHz = if (receiving) live.liveGyroRateHz else Double.NaN,
                liveLossPercent = live.lossFraction * 100,
                active = active ?: if (s.phase == SessionPhase.ACTIVE) s.active else null,
            )
        }
    }

    // ---------------------------------------------------------------- series (RF-06, RF-07)

    fun startSeries() {
        viewModelScope.launch(processing) {
            if (engine.running) return@launch
            val now = SystemClock.elapsedRealtimeNanos()
            activeNumber = _ui.value.sessionSeries.size + 1
            seriesStartEpochMs = System.currentTimeMillis()
            seriesStartNs = now
            val name = "serie_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(seriesStartEpochMs)) + ".csv"
            recorder = try {
                CsvRecorder(File(seriesDir, name))
            } catch (e: IOException) {
                Log.e(TAG, "No se pudo crear el CSV", e)
                null
            }
            engine.start(now)
            _ui.update { it.copy(phase = SessionPhase.ACTIVE, lastResult = null) }
            publish(now)
        }
    }

    fun stopSeries() {
        viewModelScope.launch(processing) {
            if (!engine.running) return@launch
            val now = SystemClock.elapsedRealtimeNanos()
            engine.tick(now)   // registra una interrupción en curso antes de cerrar
            engine.stop()
            finishSeries(EndReason.MANUAL, now)
        }
    }

    private fun finishSeries(reason: EndReason, now: Long) {
        val csvName = recorder?.file?.name
        try {
            recorder?.close()
        } catch (e: IOException) {
            Log.e(TAG, "No se pudo cerrar el CSV", e)
        }
        recorder = null

        val q = engine.quality
        val record = SeriesRecord(
            id = UUID.randomUUID().toString(),
            sessionStartMs = sessionStartMs,
            number = activeNumber,
            startEpochMs = seriesStartEpochMs,
            durationMs = (now - seriesStartNs) / 1_000_000,
            count = engine.count,
            status = q.status,
            endReason = reason,
            gyroRateHz = q.gyroRateHz,
            accRateHz = q.accRateHz,
            receivedPackets = q.receivedPackets,
            lostPackets = q.lostPackets,
            discardedSamples = q.discardedSamples,
            decodeErrors = q.decodeErrors,
            csvFileName = csvName,
        )
        _history.value = try {
            historyStore.add(record)
        } catch (e: IOException) {
            Log.e(TAG, "No se pudo guardar el historial", e)
            _history.value + record
        }
        _ui.update {
            it.copy(
                phase = SessionPhase.FINISHED,
                active = null,
                lastResult = record,
                sessionSeries = it.sessionSeries + record,
            )
        }
    }

    fun csvFile(record: SeriesRecord): File? =
        record.csvFileName?.let { File(seriesDir, it) }?.takeIf { it.exists() }

    override fun onCleared() {
        messageClient.removeListener(this)
        executor.execute {
            try {
                recorder?.close()
            } catch (_: IOException) {
            }
        }
        executor.shutdown()
        super.onCleared()
    }
}

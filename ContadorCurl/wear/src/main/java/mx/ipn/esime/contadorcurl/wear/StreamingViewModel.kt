package mx.ipn.esime.contadorcurl.wear

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import mx.ipn.esime.contadorcurl.core.ImuPacket
import mx.ipn.esime.contadorcurl.core.PacketBatcher
import mx.ipn.esime.contadorcurl.core.PacketCodec
import mx.ipn.esime.contadorcurl.core.SensorType
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

enum class WatchPhase { SEARCHING, READY, NO_PHONE, STREAMING, NO_SENSORS }

data class WatchUiState(
    val phase: WatchPhase = WatchPhase.SEARCHING,
    val phoneName: String? = null,
    /** Frecuencia real del giroscopio en el último segundo (Hz). */
    val realRateHz: Int = 0,
    val packetsSent: Long = 0,
    val sendErrors: Long = 0,
)

/** Coordina la adquisición (ImuStreamer), el agrupamiento en paquetes y el envío (PhoneLink). */
class StreamingViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "StreamingViewModel"
        private const val SEARCH_INTERVAL_MS = 5_000L
        private const val RESOLVE_RETRY_MS = 3_000L
    }

    private val streamer = ImuStreamer(application)
    private val link = PhoneLink(application)

    /** Un solo agrupador durante la vida de la app: la secuencia sigue creciendo entre series. */
    private val batcher = PacketBatcher()
    private val outgoing = Channel<ImuPacket>(Channel.UNLIMITED)

    private val gyroEvents = AtomicInteger(0)
    private val packetsSent = AtomicLong(0)
    private val sendErrors = AtomicLong(0)

    @Volatile private var phoneNodeId: String? = null
    private var lastResolveAt = 0L
    private var rateJob: Job? = null

    private val _ui = MutableStateFlow(WatchUiState())
    val ui: StateFlow<WatchUiState> = _ui.asStateFlow()

    init {
        if (!streamer.hasSensors) {
            _ui.update { it.copy(phase = WatchPhase.NO_SENSORS) }
        } else {
            viewModelScope.launch { searchLoop() }
            viewModelScope.launch { sendLoop() }
        }
    }

    /** Mientras no se transmite, revisa periódicamente si el teléfono está conectado. */
    private suspend fun searchLoop() {
        while (viewModelScope.isActive) {
            if (_ui.value.phase != WatchPhase.STREAMING) findPhone()
            delay(SEARCH_INTERVAL_MS)
        }
    }

    private suspend fun findPhone() {
        val node = try {
            link.findPhone()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo consultar NodeClient", e)
            null
        }
        phoneNodeId = node?.id
        _ui.update {
            if (it.phase == WatchPhase.STREAMING) it.copy(phoneName = node?.displayName ?: it.phoneName)
            else it.copy(
                phase = if (node != null) WatchPhase.READY else WatchPhase.NO_PHONE,
                phoneName = node?.displayName,
            )
        }
    }

    fun retry() {
        _ui.update { it.copy(phase = WatchPhase.SEARCHING) }
        viewModelScope.launch { findPhone() }
    }

    fun start() {
        if (_ui.value.phase == WatchPhase.STREAMING) return
        if (phoneNodeId == null) {
            retry()
            return
        }
        val started = streamer.start { sample ->
            // Hilo de los sensores
            if (sample.sensor == SensorType.GYROSCOPE) gyroEvents.incrementAndGet()
            val packet = synchronized(batcher) { batcher.add(sample) }
            if (packet != null) outgoing.trySend(packet)
        }
        if (!started) {
            _ui.update { it.copy(phase = WatchPhase.NO_SENSORS) }
            return
        }
        gyroEvents.set(0)
        _ui.update { it.copy(phase = WatchPhase.STREAMING, realRateHz = 0) }
        rateJob = viewModelScope.launch { rateLoop() }
    }

    fun stop() {
        if (_ui.value.phase != WatchPhase.STREAMING) return
        streamer.stop()
        synchronized(batcher) { batcher.flush() }?.let { outgoing.trySend(it) }
        rateJob?.cancel()
        rateJob = null
        _ui.update { it.copy(phase = if (phoneNodeId != null) WatchPhase.READY else WatchPhase.NO_PHONE, realRateHz = 0) }
    }

    /** Indicadores en pantalla: frecuencia real y paquetes enviados (apartado 3.6.2, paso 4). */
    private suspend fun rateLoop() {
        var mark = SystemClock.elapsedRealtime()
        while (viewModelScope.isActive) {
            delay(1_000)
            val now = SystemClock.elapsedRealtime()
            val hz = (gyroEvents.getAndSet(0) * 1_000L / (now - mark).coerceAtLeast(1)).toInt()
            mark = now
            _ui.update {
                it.copy(realRateHz = hz, packetsSent = packetsSent.get(), sendErrors = sendErrors.get())
            }
        }
    }

    /** Envía los paquetes en orden, uno a la vez. */
    private suspend fun sendLoop() {
        for (packet in outgoing) {
            val nodeId = phoneNodeId ?: resolveAgain()
            if (nodeId == null) {
                sendErrors.incrementAndGet()
                continue
            }
            try {
                link.send(nodeId, PacketCodec.encode(packet))
                packetsSent.incrementAndGet()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo enviar el paquete ${packet.sequence}", e)
                sendErrors.incrementAndGet()
                phoneNodeId = null
            }
        }
    }

    private suspend fun resolveAgain(): String? {
        val now = SystemClock.elapsedRealtime()
        if (now - lastResolveAt < RESOLVE_RETRY_MS) return null
        lastResolveAt = now
        findPhone()
        return phoneNodeId
    }

    override fun onCleared() {
        streamer.stop()
        outgoing.close()
        super.onCleared()
    }
}

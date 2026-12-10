package mx.ipn.esime.contadorcurl.wear

import android.content.Context
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await
import mx.ipn.esime.contadorcurl.core.PacketCodec

/**
 * Enlace con el teléfono por la Wearable Data Layer API (apartado 2.2.4):
 * NodeClient localiza el teléfono emparejado y MessageClient envía los paquetes por la ruta /imu.
 * MessageClient no garantiza la entrega; el teléfono detecta las pérdidas con la secuencia.
 */
class PhoneLink(context: Context) {

    private val nodeClient = Wearable.getNodeClient(context)
    private val messageClient = Wearable.getMessageClient(context)

    /** Teléfono conectado, preferentemente el que está cerca (enlace Bluetooth directo). */
    suspend fun findPhone(): Node? {
        val nodes = nodeClient.connectedNodes.await()
        return nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
    }

    suspend fun send(nodeId: String, packet: ByteArray) {
        messageClient.sendMessage(nodeId, PacketCodec.PATH, packet).await()
    }
}

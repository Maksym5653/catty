package com.catguard.network

import android.util.Log
import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ServerHandshake
import java.net.URI
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

class StreamClient(
    serverUri: URI,
    val cameraId: String,
    private val onStatus:     (cameraId: String, status: String) -> Unit,
    private val onFrame:      (cameraId: String, jpeg: ByteArray) -> Unit = { _, _ -> },
    private val onAudio:      (pcm: ByteArray) -> Unit = {},
    private val onConnect:    (cameraId: String) -> Unit,
    private val onDisconnect: (cameraId: String) -> Unit
) : WebSocketClient(serverUri) {

    private val disconnected = AtomicBoolean(false)

    override fun onOpen(handshake: ServerHandshake) {
        disconnected.set(false)
        Log.i("StreamClient", "Підключено до $cameraId")
        onConnect(cameraId)
    }

    override fun onMessage(message: String) {
        if (message.startsWith("STATUS:")) {
            val status = message.removePrefix("STATUS:")
            Log.d("StreamClient", "$cameraId → $status")
            onStatus(cameraId, status)
        }
    }

    /**
     * Binary frame:
     *   перший байт = 0x01 → JPEG відео кадр
     *   перший байт = 0x02 → PCM аудіо
     */
    override fun onMessage(bytes: ByteBuffer) {
        if (bytes.remaining() < 1) return
        val marker = bytes.get()
        val arr = ByteArray(bytes.remaining())
        bytes.get(arr)
        when (marker) {
            0x01.toByte() -> onFrame(cameraId, arr)
            0x02.toByte() -> onAudio(arr)
            else -> Log.w("StreamClient", "$cameraId: невідомий маркер ${marker.toInt()}")
        }
    }

    override fun onClose(code: Int, reason: String, remote: Boolean) {
        Log.w("StreamClient", "$cameraId закрито (code=$code)")
        if (disconnected.compareAndSet(false, true)) {
            onDisconnect(cameraId)
        }
    }

    override fun onError(ex: Exception) {
        Log.e("StreamClient", "$cameraId помилка: ${ex.message}")
    }

    fun sendCommand(command: String) {
        if (isOpen) send(command)
    }
}

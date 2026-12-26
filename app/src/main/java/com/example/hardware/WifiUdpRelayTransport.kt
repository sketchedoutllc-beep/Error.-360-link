package com.example.hardware

import com.example.model.ControllerInputState
import com.example.model.XInputPacketCodec
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

interface UdpPacketSender {
    fun send(host: String, port: Int, payload: ByteArray)
    fun close() {}
}

class DatagramSocketUdpSender : UdpPacketSender {
    private var socket: DatagramSocket? = null
    private var cachedHostName: String? = null
    private var cachedAddress: InetAddress? = null

    @Synchronized
    override fun send(host: String, port: Int, payload: ByteArray) {
        val activeSocket = socket?.takeIf { !it.isClosed } ?: DatagramSocket().also { socket = it }
        val address = if (cachedHostName == host && cachedAddress != null) {
            cachedAddress!!
        } else {
            InetAddress.getByName(host).also {
                cachedHostName = host
                cachedAddress = it
            }
        }
        val packet = DatagramPacket(payload, payload.size, address, port)
        activeSocket.send(packet)
    }

    @Synchronized
    override fun close() {
        runCatching { socket?.close() }
        socket = null
        cachedHostName = null
        cachedAddress = null
    }
}

data class WifiUdpStatus(
    val isActive: Boolean = false,
    val targetHost: String = "192.168.1.100",
    val targetPort: Int = 36000,
    val useFramedPacket: Boolean = true,
    val packetsSent: Long = 0L,
    val lastPacketHex: String = "",
    val lastError: String? = null
)

class WifiUdpRelayTransport(
    private val sender: UdpPacketSender = DatagramSocketUdpSender(),
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val running = AtomicBoolean(false)

    private val _status = MutableStateFlow(WifiUdpStatus())
    val status: StateFlow<WifiUdpStatus> = _status.asStateFlow()

    fun start(host: String, port: Int, useFramedPacket: Boolean): Result<Unit> {
        val trimmedHost = host.trim()
        if (trimmedHost.isBlank()) {
            val err = "Enter a valid LAN IP address or hostname"
            _status.update { it.copy(isActive = false, lastError = err) }
            return Result.failure(IllegalArgumentException(err))
        }
        if (port !in 1024..65535) {
            val err = "UDP port must be between 1024 and 65535"
            _status.update { it.copy(isActive = false, lastError = err) }
            return Result.failure(IllegalArgumentException(err))
        }
        running.set(true)
        _status.value = WifiUdpStatus(
            isActive = true,
            targetHost = trimmedHost,
            targetPort = port,
            useFramedPacket = useFramedPacket,
            packetsSent = 0L,
            lastPacketHex = "",
            lastError = null
        )
        return Result.success(Unit)
    }

    fun stop() {
        running.set(false)
        sender.close()
        _status.update { it.copy(isActive = false, lastError = null) }
    }

    fun setFramedMode(framed: Boolean) {
        _status.update { it.copy(useFramedPacket = framed) }
    }

    fun sendControllerState(state: ControllerInputState) {
        if (!running.get()) return
        val current = _status.value
        val xinput20 = XInputPacketCodec.encodeXInput20ByteReport(state)
        val payload = if (current.useFramedPacket) {
            XInputPacketCodec.wrapBridgeFrame(xinput20)
        } else {
            xinput20
        }
        val hex = XInputPacketCodec.formatHex(payload)
        scope.launch {
            if (!running.get()) return@launch
            try {
                sender.send(current.targetHost, current.targetPort, payload)
                _status.update {
                    if (!it.isActive) it else it.copy(
                        packetsSent = it.packetsSent + 1L,
                        lastPacketHex = hex,
                        lastError = null
                    )
                }
            } catch (e: Exception) {
                _status.update {
                    it.copy(lastError = e.localizedMessage ?: "UDP send error")
                }
            }
        }
    }

    fun release() {
        stop()
        scope.cancel()
    }
}

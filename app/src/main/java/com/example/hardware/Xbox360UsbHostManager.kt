package com.example.hardware

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.content.ContextCompat
import com.example.model.ControllerInputState
import com.example.model.UsbBridgeDirection
import com.example.model.UsbBridgeFrameAccumulator
import com.example.model.UsbBridgeProtocol
import com.example.model.UsbInputBridgeCodec
import com.example.model.XInputPacketCodec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream

enum class UsbDriverKind(val label: String) {
    XBOX_360_XINPUT("Xbox 360 Wired XInput"),
    XBOX_360_WIRELESS_RECEIVER("Xbox 360 Wireless USB Receiver"),
    CDC_ACM_BRIDGE("CDC-ACM XInput Bridge"),
    CP210X_BRIDGE("CP210x Serial Bridge"),
    CH340_BRIDGE("CH340 Serial Bridge"),
    FTDI_BRIDGE("FTDI Serial Bridge"),
    AOA_ACCESSORY("USB Accessory Bridge"),
    GENERIC_BULK("USB Bulk HID/Data");

    val isXbox360Controller: Boolean
        get() = this == XBOX_360_XINPUT || this == XBOX_360_WIRELESS_RECEIVER
}

enum class UsbPermissionState(val label: String) {
    UNKNOWN("Idle"),
    REQUESTING("Awaiting USB Permission"),
    GRANTED("USB Permission Granted"),
    DENIED("USB Permission Denied")
}

enum class UsbReconnectionState {
    NONE,
    DISCONNECTED_AWAITING_RECONNECT,
    RECONNECTING,
    RECONNECTED
}

data class UsbDisconnectedSessionInfo(
    val deviceName: String,
    val productName: String,
    val vendorId: Int,
    val productId: Int,
    val driverKind: UsbDriverKind,
    val isAccessory: Boolean = false,
    val accessoryModel: String? = null,
    val attemptCount: Int = 0,
    val disconnectedAtMs: Long = System.currentTimeMillis()
)

data class UsbAttachedDeviceInfo(
    val deviceName: String,
    val productName: String,
    val vendorId: Int,
    val productId: Int,
    val driverKind: UsbDriverKind,
    val interfaceCount: Int = 1,
    val hasPermission: Boolean,
    val permissionState: UsbPermissionState = if (hasPermission) UsbPermissionState.GRANTED else UsbPermissionState.UNKNOWN,
    val isLinked: Boolean,
    val isAccessory: Boolean = false
)

data class UsbLinkStatus(
    val usbHostSupported: Boolean = true,
    val devices: List<UsbAttachedDeviceInfo> = emptyList(),
    val linkedDeviceName: String? = null,
    val linkedDriver: UsbDriverKind? = null,
    val permissionState: UsbPermissionState = UsbPermissionState.UNKNOWN,
    val baudRate: Int = 921600,
    val bridgeDirection: UsbBridgeDirection = UsbBridgeDirection.BIDIRECTIONAL,
    val bridgeProtocol: UsbBridgeProtocol = UsbBridgeProtocol.FRAMED_XINPUT_23B,
    val bridgePaused: Boolean = false,
    val activeInterfaceInfo: String = "—",
    val txPacketCount: Long = 0L,
    val rxPacketCount: Long = 0L,
    val rxValidFrames: Long = 0L,
    val rxChecksumErrors: Long = 0L,
    val bytesSent: Long = 0L,
    val bytesReceived: Long = 0L,
    val lastTxHex: String = "",
    val lastRxHex: String = "",
    val statusNote: String = "Connect Xbox 360 controller or XInput bridge via USB OTG cable",
    val reconnectionState: UsbReconnectionState = UsbReconnectionState.NONE,
    val disconnectedSession: UsbDisconnectedSessionInfo? = null
)

/**
 * Dedicated Android USB Host API manager for Xbox 360 controllers and USB-to-XInput bridges over OTG.
 *
 * Responsibilities:
 * - Enumerates attached [UsbDevice]s and [UsbAccessory]s via [UsbManager].
 * - Identifies Xbox 360 Wired Controllers (VID 0x045E, XInput subclass 0x5D), Wireless Receivers (PID 0x0719),
 *   and USB-UART/CDC bridges.
 * - Handles runtime OTG USB permission requests via [UsbManager.requestPermission] and [PendingIntent].
 * - Claims the XInput / Bulk interface, configures serial line coding when applicable, and manages
 *   bi-directional I/O (20-byte XInput input reports, rumble motor packets, and Player 1-4 LED ring commands).
 */
class Xbox360UsbHostManager(
    private val context: Context,
    private val onXInputPacketReceived: (ControllerInputState) -> Unit,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val reconnectionPollIntervalMs: Long = 1200L,
    private val onUnexpectedDisconnect: ((UsbDisconnectedSessionInfo) -> Unit)? = null,
    private val onSessionReconnected: ((UsbDriverKind, String) -> Unit)? = null,
    private val onXInputPacketWithTimestampNs: ((ControllerInputState, Long) -> Unit)? = null
) {
    private val usbManager: UsbManager? = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _status = MutableStateFlow(UsbLinkStatus())
    val status: StateFlow<UsbLinkStatus> = _status.asStateFlow()

    private var activeDevice: UsbDevice? = null
    private var activeConnection: UsbDeviceConnection? = null
    private var activeInterface: UsbInterface? = null
    private var endpointIn: UsbEndpoint? = null
    private var endpointOut: UsbEndpoint? = null
    private var activeDriver: UsbDriverKind? = null

    private var activeAccessory: UsbAccessory? = null
    private var accessoryFd: ParcelFileDescriptor? = null
    private var accessoryIn: FileInputStream? = null
    private var accessoryOut: FileOutputStream? = null

    private val permissionStates = mutableMapOf<String, UsbPermissionState>()
    private var readLoopJob: Job? = null
    private var reconnectionListenerJob: Job? = null
    private var reconnectAcknowledgeJob: Job? = null
    private var activeSessionTarget: UsbDisconnectedSessionInfo? = null
    private var receiverRegistered = false
    private var configuredBaudRate = 921600
    private var autoLinkOnAttach = true
    @Volatile
    private var configuredBridgeDirection = UsbBridgeDirection.BIDIRECTIONAL
    @Volatile
    private var configuredBridgeProtocol = UsbBridgeProtocol.FRAMED_XINPUT_23B
    @Volatile
    private var isBridgePaused = false
    private val serialFrameAccumulator = UsbBridgeFrameAccumulator()

    internal val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent == null) return
            handleIntent(intent)
        }
    }

    fun startMonitoring() {
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_USB_PERMISSION)
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
                addAction(UsbManager.ACTION_USB_ACCESSORY_ATTACHED)
                addAction(UsbManager.ACTION_USB_ACCESSORY_DETACHED)
            }
            ContextCompat.registerReceiver(
                context,
                usbReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
        refreshDevices()
    }

    fun stopAll() {
        unlinkActiveDevice()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(usbReceiver) }
            receiverRegistered = false
        }
        scope.cancel()
    }

    /**
     * Handles USB Host / Permission / Accessory intents from both [BroadcastReceiver]
     * and Activity launch / `onNewIntent`.
     */
    fun handleIntent(intent: Intent) {
        when (intent.action) {
            ACTION_USB_PERMISSION -> {
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                val device = extractUsbDevice(intent)
                val accessory = extractUsbAccessory(intent)

                if (device != null) {
                    permissionStates[device.deviceName] =
                        if (granted) UsbPermissionState.GRANTED else UsbPermissionState.DENIED
                    if (granted) {
                        openAndLinkDevice(device)
                    } else {
                        _status.value = _status.value.copy(
                            permissionState = UsbPermissionState.DENIED,
                            statusNote = "USB permission denied for ${device.productName ?: device.deviceName}. Tap Link USB to retry."
                        )
                        refreshDevices()
                    }
                } else if (accessory != null) {
                    val key = accessoryKey(accessory)
                    permissionStates[key] =
                        if (granted) UsbPermissionState.GRANTED else UsbPermissionState.DENIED
                    if (granted) {
                        openAndLinkAccessory(accessory)
                    } else {
                        _status.value = _status.value.copy(
                            permissionState = UsbPermissionState.DENIED,
                            statusNote = "USB accessory permission denied."
                        )
                        refreshDevices()
                    }
                }
            }
            UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                val device = extractUsbDevice(intent)
                refreshDevices()
                val target = activeSessionTarget
                if (device != null && target != null && !target.isAccessory && matchesTargetDevice(device, target)) {
                    _status.value = _status.value.copy(
                        reconnectionState = UsbReconnectionState.RECONNECTING,
                        statusNote = "Reconnecting ${target.productName}..."
                    )
                    requestOrOpenDevice(device)
                } else if (autoLinkOnAttach && device != null) {
                    requestOrOpenDevice(device)
                }
            }
            UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                val device = extractUsbDevice(intent)
                if (device != null) {
                    permissionStates.remove(device.deviceName)
                    if (device.deviceName == activeDevice?.deviceName) {
                        handleUnexpectedDisconnect()
                    }
                }
                refreshDevices()
            }
            UsbManager.ACTION_USB_ACCESSORY_ATTACHED -> {
                val accessory = extractUsbAccessory(intent)
                refreshDevices()
                val target = activeSessionTarget
                if (accessory != null && target != null && target.isAccessory && matchesTargetAccessory(accessory, target)) {
                    _status.value = _status.value.copy(
                        reconnectionState = UsbReconnectionState.RECONNECTING,
                        statusNote = "Reconnecting ${target.productName}..."
                    )
                    requestOrOpenAccessory(accessory)
                } else if (autoLinkOnAttach && accessory != null) {
                    requestOrOpenAccessory(accessory)
                }
            }
            UsbManager.ACTION_USB_ACCESSORY_DETACHED -> {
                val accessory = extractUsbAccessory(intent)
                if (accessory != null) {
                    permissionStates.remove(accessoryKey(accessory))
                    if (accessory.model == activeAccessory?.model) {
                        handleUnexpectedDisconnect()
                    }
                }
                refreshDevices()
            }
        }
    }

    fun setAutoLink(enabled: Boolean) {
        autoLinkOnAttach = enabled
    }

    fun setBaudRate(baud: Int) {
        configuredBaudRate = baud
        _status.value = _status.value.copy(baudRate = baud)
        activeConnection?.let { conn ->
            activeDriver?.let { driver ->
                configureSerialLine(conn, driver, baud)
            }
        }
    }

    fun setBridgeDirection(direction: UsbBridgeDirection) {
        configuredBridgeDirection = direction
        _status.value = _status.value.copy(bridgeDirection = direction)
    }

    fun setBridgeProtocol(protocol: UsbBridgeProtocol) {
        configuredBridgeProtocol = protocol
        serialFrameAccumulator.reset()
        _status.value = _status.value.copy(bridgeProtocol = protocol)
    }

    fun setBridgePaused(paused: Boolean) {
        isBridgePaused = paused
        _status.value = _status.value.copy(bridgePaused = paused)
    }

    fun resetBridgeCounters() {
        serialFrameAccumulator.reset()
        _status.value = _status.value.copy(
            txPacketCount = 0L,
            rxPacketCount = 0L,
            rxValidFrames = 0L,
            rxChecksumErrors = 0L,
            bytesSent = 0L,
            bytesReceived = 0L,
            lastTxHex = "",
            lastRxHex = ""
        )
    }

    fun refreshDevices() {
        val mgr = usbManager
        if (mgr == null) {
            _status.value = _status.value.copy(
                usbHostSupported = false,
                statusNote = "USB Host API not supported on this device"
            )
            return
        }

        val hostList = mgr.deviceList.values.map { dev ->
            val permitted = mgr.hasPermission(dev)
            val trackedPerm = when {
                permitted -> UsbPermissionState.GRANTED
                else -> permissionStates[dev.deviceName] ?: UsbPermissionState.UNKNOWN
            }
            UsbAttachedDeviceInfo(
                deviceName = dev.deviceName,
                productName = dev.productName
                    ?: "${detectDriver(dev).label} (${"%04X:%04X".format(dev.vendorId, dev.productId)})",
                vendorId = dev.vendorId,
                productId = dev.productId,
                driverKind = detectDriver(dev),
                interfaceCount = dev.interfaceCount,
                hasPermission = permitted,
                permissionState = trackedPerm,
                isLinked = dev.deviceName == activeDevice?.deviceName && activeConnection != null,
                isAccessory = false
            )
        }

        val accessoryList = mgr.accessoryList.orEmpty().mapIndexed { idx, acc ->
            val key = "accessory:$idx:${acc.model}"
            val permitted = mgr.hasPermission(acc)
            val trackedPerm = if (permitted) {
                UsbPermissionState.GRANTED
            } else {
                permissionStates[accessoryKey(acc)] ?: UsbPermissionState.UNKNOWN
            }
            UsbAttachedDeviceInfo(
                deviceName = key,
                productName = acc.description ?: acc.model ?: "Xbox 360 S USB Accessory",
                vendorId = MICROSOFT_VENDOR_ID,
                productId = XBOX_360_WIRED_PID,
                driverKind = UsbDriverKind.AOA_ACCESSORY,
                interfaceCount = 1,
                hasPermission = permitted,
                permissionState = trackedPerm,
                isLinked = activeAccessory != null && activeAccessory?.model == acc.model && accessoryFd != null,
                isAccessory = true
            )
        }

        val combined = hostList + accessoryList
        val latestPerm = when {
            activeConnection != null || accessoryFd != null -> UsbPermissionState.GRANTED
            combined.any { it.permissionState == UsbPermissionState.REQUESTING } -> UsbPermissionState.REQUESTING
            combined.any { it.permissionState == UsbPermissionState.DENIED } -> UsbPermissionState.DENIED
            combined.any { it.hasPermission } -> UsbPermissionState.GRANTED
            else -> UsbPermissionState.UNKNOWN
        }

        val isAwaitingReconnect = activeConnection == null && accessoryFd == null &&
            (_status.value.reconnectionState == UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT ||
                _status.value.reconnectionState == UsbReconnectionState.RECONNECTING)

        _status.value = _status.value.copy(
            usbHostSupported = true,
            devices = combined,
            permissionState = latestPerm,
            statusNote = when {
                activeConnection != null || accessoryFd != null ->
                    "OTG Linked: ${_status.value.linkedDeviceName ?: "Xbox 360 USB"}"
                isAwaitingReconnect -> _status.value.statusNote
                combined.isNotEmpty() -> {
                    val first = combined.first()
                    if (first.hasPermission) {
                        "${combined.size} USB OTG device(s) ready — tap Link USB"
                    } else {
                        "${combined.size} USB OTG device(s) detected — permission required"
                    }
                }
                else -> "No USB OTG device detected — attach Xbox 360 controller or bridge cable"
            }
        )
    }

    fun linkDeviceByName(deviceName: String) {
        val mgr = usbManager ?: return
        if (deviceName.startsWith("accessory:")) {
            val acc = mgr.accessoryList.orEmpty().firstOrNull {
                deviceName.endsWith(":${it.model}")
            } ?: return
            requestOrOpenAccessory(acc)
            return
        }
        val dev = mgr.deviceList[deviceName] ?: return
        requestOrOpenDevice(dev)
    }

    fun requestOrOpenDevice(device: UsbDevice) {
        val mgr = usbManager ?: return
        if (mgr.hasPermission(device)) {
            permissionStates[device.deviceName] = UsbPermissionState.GRANTED
            openAndLinkDevice(device)
        } else {
            permissionStates[device.deviceName] = UsbPermissionState.REQUESTING
            _status.value = _status.value.copy(
                permissionState = UsbPermissionState.REQUESTING,
                statusNote = "Requesting Android USB Host permission..."
            )
            refreshDevices()
            val pendingIntent = buildUsbPermissionPendingIntent(requestCode = device.deviceId)
            mgr.requestPermission(device, pendingIntent)
        }
    }

    fun requestOrOpenAccessory(accessory: UsbAccessory) {
        val mgr = usbManager ?: return
        if (mgr.hasPermission(accessory)) {
            permissionStates[accessoryKey(accessory)] = UsbPermissionState.GRANTED
            openAndLinkAccessory(accessory)
        } else {
            permissionStates[accessoryKey(accessory)] = UsbPermissionState.REQUESTING
            _status.value = _status.value.copy(
                permissionState = UsbPermissionState.REQUESTING,
                statusNote = "Requesting USB Accessory permission..."
            )
            refreshDevices()
            val pendingIntent = buildUsbPermissionPendingIntent(requestCode = 9001)
            mgr.requestPermission(accessory, pendingIntent)
        }
    }

    fun unlinkActiveDevice() {
        reconnectionListenerJob?.cancel()
        reconnectionListenerJob = null
        reconnectAcknowledgeJob?.cancel()
        reconnectAcknowledgeJob = null
        activeSessionTarget = null
        closeHardwareHandlesOnly()
        _status.value = _status.value.copy(
            linkedDeviceName = null,
            linkedDriver = null,
            activeInterfaceInfo = "—",
            reconnectionState = UsbReconnectionState.NONE,
            disconnectedSession = null
        )
        refreshDevices()
    }

    fun retryReconnectNow() {
        val target = activeSessionTarget ?: _status.value.disconnectedSession ?: run {
            refreshDevices()
            return
        }
        val mgr = usbManager ?: return
        val nextAttempt = target.attemptCount + 1
        val updatedTarget = target.copy(attemptCount = nextAttempt)
        activeSessionTarget = updatedTarget

        if (target.isAccessory) {
            val acc = mgr.accessoryList.orEmpty().firstOrNull { matchesTargetAccessory(it, updatedTarget) }
                ?: mgr.accessoryList.orEmpty().firstOrNull()
            if (acc != null) {
                permissionStates.remove(accessoryKey(acc))
                _status.value = _status.value.copy(
                    reconnectionState = UsbReconnectionState.RECONNECTING,
                    disconnectedSession = updatedTarget,
                    statusNote = "Retrying USB accessory link (attempt #$nextAttempt)..."
                )
                requestOrOpenAccessory(acc)
            } else {
                _status.value = _status.value.copy(
                    reconnectionState = UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT,
                    disconnectedSession = updatedTarget,
                    statusNote = "Waiting for ${updatedTarget.productName} on USB OTG (check #$nextAttempt)..."
                )
                refreshDevices()
            }
            return
        }

        val matchingDev = mgr.deviceList.values.firstOrNull { matchesTargetDevice(it, updatedTarget) }
            ?: mgr.deviceList.values.firstOrNull { detectDriver(it).isXbox360Controller }
        if (matchingDev != null) {
            permissionStates.remove(matchingDev.deviceName)
            _status.value = _status.value.copy(
                reconnectionState = UsbReconnectionState.RECONNECTING,
                disconnectedSession = updatedTarget,
                statusNote = "Retrying USB OTG link for ${updatedTarget.productName} (attempt #$nextAttempt)..."
            )
            requestOrOpenDevice(matchingDev)
        } else {
            _status.value = _status.value.copy(
                reconnectionState = UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT,
                disconnectedSession = updatedTarget,
                statusNote = "No matching USB controller detected yet (check #$nextAttempt) — plug cable back in"
            )
            refreshDevices()
        }
    }

    fun dismissDisconnectPrompt() {
        reconnectionListenerJob?.cancel()
        reconnectionListenerJob = null
        reconnectAcknowledgeJob?.cancel()
        reconnectAcknowledgeJob = null
        activeSessionTarget = null
        _status.value = _status.value.copy(
            reconnectionState = UsbReconnectionState.NONE,
            disconnectedSession = null
        )
        refreshDevices()
    }

    fun acknowledgeReconnected() {
        reconnectAcknowledgeJob?.cancel()
        reconnectAcknowledgeJob = null
        if (_status.value.reconnectionState == UsbReconnectionState.RECONNECTED) {
            _status.value = _status.value.copy(reconnectionState = UsbReconnectionState.NONE)
        }
    }

    internal fun markDeviceLinkedForTesting(
        device: UsbDevice,
        driver: UsbDriverKind = detectDriver(device)
    ) {
        activeDevice = device
        activeDriver = driver
        val target = UsbDisconnectedSessionInfo(
            deviceName = device.deviceName,
            productName = device.productName ?: driver.label,
            vendorId = device.vendorId,
            productId = device.productId,
            driverKind = driver,
            isAccessory = false
        )
        activeSessionTarget = target
        _status.value = _status.value.copy(
            linkedDeviceName = target.productName,
            linkedDriver = driver,
            permissionState = UsbPermissionState.GRANTED,
            reconnectionState = UsbReconnectionState.NONE,
            disconnectedSession = null,
            statusNote = "USB OTG linked (${driver.label})"
        )
    }

    private fun closeHardwareHandlesOnly() {
        readLoopJob?.cancel()
        readLoopJob = null
        serialFrameAccumulator.reset()
        runCatching {
            activeInterface?.let { activeConnection?.releaseInterface(it) }
            activeConnection?.close()
        }
        runCatching {
            accessoryIn?.close()
            accessoryOut?.close()
            accessoryFd?.close()
        }
        activeConnection = null
        activeInterface = null
        activeDevice = null
        endpointIn = null
        endpointOut = null
        activeAccessory = null
        accessoryFd = null
        accessoryIn = null
        accessoryOut = null
        activeDriver = null
    }

    private fun handleUnexpectedDisconnect() {
        val target = activeSessionTarget ?: run {
            unlinkActiveDevice()
            return
        }
        closeHardwareHandlesOnly()
        val disconnectedInfo = target.copy(
            attemptCount = 0,
            disconnectedAtMs = System.currentTimeMillis()
        )
        activeSessionTarget = disconnectedInfo
        _status.value = _status.value.copy(
            linkedDeviceName = null,
            linkedDriver = null,
            reconnectionState = UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT,
            disconnectedSession = disconnectedInfo,
            statusNote = "${disconnectedInfo.productName} disconnected during session — listening for reconnect..."
        )
        onUnexpectedDisconnect?.invoke(disconnectedInfo)
        refreshDevices()
        startReconnectionListener(disconnectedInfo)
    }

    private fun startReconnectionListener(initialTarget: UsbDisconnectedSessionInfo) {
        reconnectionListenerJob?.cancel()
        reconnectionListenerJob = scope.launch {
            var currentTarget = initialTarget
            while (isActive && activeSessionTarget != null && activeConnection == null && accessoryFd == null) {
                delay(reconnectionPollIntervalMs)
                if (!isActive || activeSessionTarget == null || activeConnection != null || accessoryFd != null) {
                    break
                }

                val mgr = usbManager ?: break
                val nextAttempt = currentTarget.attemptCount + 1
                currentTarget = currentTarget.copy(attemptCount = nextAttempt)
                activeSessionTarget = currentTarget

                if (currentTarget.isAccessory) {
                    val acc = mgr.accessoryList.orEmpty().firstOrNull { matchesTargetAccessory(it, currentTarget) }
                    if (acc != null) {
                        val key = accessoryKey(acc)
                        val perm = permissionStates[key]
                        if (mgr.hasPermission(acc)) {
                            _status.value = _status.value.copy(
                                reconnectionState = UsbReconnectionState.RECONNECTING,
                                disconnectedSession = currentTarget,
                                statusNote = "Reconnecting ${currentTarget.productName}..."
                            )
                            openAndLinkAccessory(acc)
                            if (accessoryFd != null) break
                        } else if (perm != UsbPermissionState.REQUESTING && perm != UsbPermissionState.DENIED) {
                            _status.value = _status.value.copy(
                                reconnectionState = UsbReconnectionState.RECONNECTING,
                                disconnectedSession = currentTarget,
                                statusNote = "Requesting USB permission to reconnect ${currentTarget.productName}..."
                            )
                            requestOrOpenAccessory(acc)
                        }
                    } else {
                        _status.value = _status.value.copy(
                            disconnectedSession = currentTarget
                        )
                        refreshDevices()
                    }
                } else {
                    val dev = mgr.deviceList.values.firstOrNull { matchesTargetDevice(it, currentTarget) }
                    if (dev != null) {
                        val perm = permissionStates[dev.deviceName]
                        if (mgr.hasPermission(dev)) {
                            _status.value = _status.value.copy(
                                reconnectionState = UsbReconnectionState.RECONNECTING,
                                disconnectedSession = currentTarget,
                                statusNote = "Reconnecting ${currentTarget.productName}..."
                            )
                            openAndLinkDevice(dev)
                            if (activeConnection != null) break
                        } else if (perm != UsbPermissionState.REQUESTING && perm != UsbPermissionState.DENIED) {
                            _status.value = _status.value.copy(
                                reconnectionState = UsbReconnectionState.RECONNECTING,
                                disconnectedSession = currentTarget,
                                statusNote = "Requesting USB permission to reconnect ${currentTarget.productName}..."
                            )
                            requestOrOpenDevice(dev)
                        }
                    } else {
                        _status.value = _status.value.copy(
                            disconnectedSession = currentTarget
                        )
                        refreshDevices()
                    }
                }
            }
        }
    }

    private fun matchesTargetDevice(device: UsbDevice, target: UsbDisconnectedSessionInfo): Boolean {
        if (target.isAccessory) return false
        return device.deviceName == target.deviceName ||
            (device.vendorId == target.vendorId && device.productId == target.productId)
    }

    private fun matchesTargetAccessory(accessory: UsbAccessory, target: UsbDisconnectedSessionInfo): Boolean {
        if (!target.isAccessory) return false
        return target.accessoryModel == null || accessory.model == target.accessoryModel
    }

    fun sendControllerState(state: ControllerInputState): Boolean {
        if (isBridgePaused || configuredBridgeDirection == UsbBridgeDirection.USB_INPUT_TO_WIRELESS) {
            return false
        }
        return writeBridgePayload(state, forceWrite = false)
    }

    fun sendBridgeTestFrame(state: ControllerInputState): Boolean {
        return writeBridgePayload(state, forceWrite = true)
    }

    private fun writeBridgePayload(state: ControllerInputState, forceWrite: Boolean): Boolean {
        val frame = UsbInputBridgeCodec.encodeOutgoingFrame(state, configuredBridgeProtocol)
        val hex = XInputPacketCodec.formatHex(frame)

        val accOut = accessoryOut
        if (accOut != null && activeDriver == UsbDriverKind.AOA_ACCESSORY) {
            val sent = runCatching {
                accOut.write(frame)
                accOut.flush()
                true
            }.getOrDefault(false)
            if (sent) {
                val cur = _status.value
                _status.value = cur.copy(
                    txPacketCount = cur.txPacketCount + 1,
                    bytesSent = cur.bytesSent + frame.size,
                    lastTxHex = hex
                )
            }
            return sent
        }

        val conn = activeConnection ?: return false
        val outEp = endpointOut ?: return false
        val driver = activeDriver ?: return false
        if (driver.isXbox360Controller && !forceWrite) {
            return false // Physical Xbox 360 controller receives rumble/LED, not virtual stick output
        }
        if (driver.isXbox360Controller && forceWrite) {
            // For physical Xbox 360 pad, send LED ring sync pulse as hardware probe
            val ok = sendXbox360LedRing(state.playerSlot)
            if (ok) {
                val cur = _status.value
                _status.value = cur.copy(
                    txPacketCount = cur.txPacketCount + 1,
                    bytesSent = cur.bytesSent + 3L,
                    lastTxHex = "01 03 %02X".format(0x05 + state.playerSlot.coerceIn(1, 4))
                )
            }
            return ok
        }
        val written = conn.bulkTransfer(outEp, frame, frame.size, 25)
        if (written > 0) {
            val cur = _status.value
            _status.value = cur.copy(
                txPacketCount = cur.txPacketCount + 1,
                bytesSent = cur.bytesSent + written,
                lastTxHex = hex
            )
            return true
        }
        return false
    }

    fun sendXbox360LedRing(playerSlot: Int): Boolean {
        val conn = activeConnection ?: return false
        val outEp = endpointOut ?: return false
        val ledCode = when (playerSlot.coerceIn(1, 4)) {
            1 -> 0x06
            2 -> 0x07
            3 -> 0x08
            else -> 0x09
        }.toByte()
        val packet = byteArrayOf(0x01, 0x03, ledCode)
        return conn.bulkTransfer(outEp, packet, packet.size, 50) > 0
    }

    fun sendXbox360Rumble(left: Int, right: Int): Boolean {
        val conn = activeConnection ?: return false
        val outEp = endpointOut ?: return false
        val packet = byteArrayOf(
            0x00, 0x08, 0x00,
            left.coerceIn(0, 255).toByte(),
            right.coerceIn(0, 255).toByte(),
            0x00, 0x00, 0x00
        )
        return conn.bulkTransfer(outEp, packet, packet.size, 50) > 0
    }

    private fun openAndLinkAccessory(accessory: UsbAccessory) {
        val mgr = usbManager ?: return
        val wasReconnecting = activeSessionTarget != null ||
            _status.value.reconnectionState == UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT ||
            _status.value.reconnectionState == UsbReconnectionState.RECONNECTING
        closeHardwareHandlesOnly()
        val pfd = mgr.openAccessory(accessory) ?: run {
            _status.value = _status.value.copy(
                reconnectionState = if (wasReconnecting) {
                    UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT
                } else {
                    UsbReconnectionState.NONE
                },
                statusNote = "Could not open USB accessory"
            )
            return
        }
        reconnectionListenerJob?.cancel()
        reconnectionListenerJob = null
        reconnectAcknowledgeJob?.cancel()
        reconnectAcknowledgeJob = null

        val fd = pfd.fileDescriptor
        accessoryFd = pfd
        activeAccessory = accessory
        accessoryIn = FileInputStream(fd)
        accessoryOut = FileOutputStream(fd)
        activeDriver = UsbDriverKind.AOA_ACCESSORY

        val displayName = accessory.description ?: accessory.model ?: "Xbox 360 S USB Bridge"
        activeSessionTarget = UsbDisconnectedSessionInfo(
            deviceName = accessoryKey(accessory),
            productName = displayName,
            vendorId = MICROSOFT_VENDOR_ID,
            productId = XBOX_360_WIRED_PID,
            driverKind = UsbDriverKind.AOA_ACCESSORY,
            isAccessory = true,
            accessoryModel = accessory.model
        )

        _status.value = _status.value.copy(
            linkedDeviceName = displayName,
            linkedDriver = UsbDriverKind.AOA_ACCESSORY,
            activeInterfaceInfo = "AOA Pipe • Bidirectional Bulk Stream",
            permissionState = UsbPermissionState.GRANTED,
            reconnectionState = if (wasReconnecting) UsbReconnectionState.RECONNECTED else UsbReconnectionState.NONE,
            disconnectedSession = null,
            statusNote = if (wasReconnecting) {
                "Reconnected USB Accessory: $displayName"
            } else {
                "Phone -> Xbox 360 S USB Accessory linked"
            }
        )
        refreshDevices()
        if (wasReconnecting) {
            onSessionReconnected?.invoke(UsbDriverKind.AOA_ACCESSORY, displayName)
            reconnectAcknowledgeJob = scope.launch {
                delay(4000L)
                acknowledgeReconnected()
            }
        }

        val inStream = accessoryIn ?: return
        serialFrameAccumulator.reset()
        readLoopJob = scope.launch {
            val buf = ByteArray(128)
            while (isActive) {
                val read = runCatching { inStream.read(buf) }.getOrDefault(-1)
                if (read > 0) {
                    val arrivalNs = System.nanoTime()
                    val parsed = serialFrameAccumulator.feed(buf, read, configuredBridgeProtocol)
                    val cur = _status.value
                    _status.value = cur.copy(
                        rxPacketCount = cur.rxPacketCount + 1,
                        rxValidFrames = cur.rxValidFrames + parsed.packets.size,
                        rxChecksumErrors = cur.rxChecksumErrors + parsed.checksumErrors,
                        bytesReceived = cur.bytesReceived + read,
                        lastRxHex = parsed.packets.lastOrNull()?.let {
                            XInputPacketCodec.formatHex(it.rawFrame)
                        } ?: XInputPacketCodec.formatHex(buf.copyOf(minOf(read, 24)))
                    )
                    if (!isBridgePaused && configuredBridgeDirection != UsbBridgeDirection.APP_TO_USB_OUTPUT) {
                        parsed.packets.forEach { pkt ->
                            dispatchDecodedInput(pkt.state, arrivalNs)
                        }
                    }
                } else if (read < 0) {
                    if (isActive && activeAccessory != null) {
                        handleUnexpectedDisconnect()
                    }
                    break
                }
            }
        }
    }

    private fun openAndLinkDevice(device: UsbDevice) {
        val mgr = usbManager ?: return
        val wasReconnecting = activeSessionTarget != null ||
            _status.value.reconnectionState == UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT ||
            _status.value.reconnectionState == UsbReconnectionState.RECONNECTING
        closeHardwareHandlesOnly()

        val conn = runCatching { mgr.openDevice(device) }.getOrNull() ?: run {
            _status.value = _status.value.copy(
                reconnectionState = if (wasReconnecting) {
                    UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT
                } else {
                    UsbReconnectionState.NONE
                },
                statusNote = "Failed to open USB device connection"
            )
            return
        }
        val driver = detectDriver(device)
        val selection = selectInterfaceAndEndpoints(device, driver)

        if (selection == null || !conn.claimInterface(selection.usbInterface, true)) {
            conn.close()
            _status.value = _status.value.copy(
                reconnectionState = if (wasReconnecting) {
                    UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT
                } else {
                    UsbReconnectionState.NONE
                },
                statusNote = "Could not claim USB OTG interface"
            )
            return
        }

        reconnectionListenerJob?.cancel()
        reconnectionListenerJob = null
        reconnectAcknowledgeJob?.cancel()
        reconnectAcknowledgeJob = null

        configureSerialLine(conn, driver, configuredBaudRate)

        activeDevice = device
        activeConnection = conn
        activeInterface = selection.usbInterface
        endpointIn = selection.inEndpoint
        endpointOut = selection.outEndpoint
        activeDriver = driver

        val displayName = device.productName ?: driver.label
        activeSessionTarget = UsbDisconnectedSessionInfo(
            deviceName = device.deviceName,
            productName = displayName,
            vendorId = device.vendorId,
            productId = device.productId,
            driverKind = driver,
            isAccessory = false
        )

        val inDesc = selection.inEndpoint?.let { "IN 0x%02X (%dB)".format(it.address, it.maxPacketSize) } ?: "IN —"
        val outDesc = selection.outEndpoint?.let { "OUT 0x%02X (%dB)".format(it.address, it.maxPacketSize) } ?: "OUT —"
        val intfSummary = "IF#${selection.usbInterface.id} Class 0x%02X • $inDesc / $outDesc".format(
            selection.usbInterface.interfaceClass
        )

        _status.value = _status.value.copy(
            linkedDeviceName = displayName,
            linkedDriver = driver,
            activeInterfaceInfo = intfSummary,
            permissionState = UsbPermissionState.GRANTED,
            reconnectionState = if (wasReconnecting) UsbReconnectionState.RECONNECTED else UsbReconnectionState.NONE,
            disconnectedSession = null,
            statusNote = if (wasReconnecting) {
                "USB OTG reconnected (${driver.label})"
            } else {
                "USB OTG linked (${driver.label})"
            }
        )
        refreshDevices()
        if (wasReconnecting) {
            onSessionReconnected?.invoke(driver, displayName)
            reconnectAcknowledgeJob = scope.launch {
                delay(4000L)
                acknowledgeReconnected()
            }
        }

        if (driver == UsbDriverKind.XBOX_360_XINPUT) {
            sendXbox360LedRing(1)
        } else if (driver == UsbDriverKind.XBOX_360_WIRELESS_RECEIVER) {
            // Wake & set Player 1 LED ring on wireless receiver channel 0
            selection.outEndpoint?.let { outEp ->
                val initPacket = byteArrayOf(0x00, 0x00, 0x08, 0x46, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
                conn.bulkTransfer(outEp, initPacket, initPacket.size, 50)
            }
        }

        if (selection.inEndpoint != null) {
            startReadLoop(device, conn, selection.inEndpoint, driver)
        }
    }

    private data class InterfaceEndpointSelection(
        val usbInterface: UsbInterface,
        val inEndpoint: UsbEndpoint?,
        val outEndpoint: UsbEndpoint?
    )

    private fun selectInterfaceAndEndpoints(
        device: UsbDevice,
        driver: UsbDriverKind
    ): InterfaceEndpointSelection? {
        var fallback: InterfaceEndpointSelection? = null
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            var foundIn: UsbEndpoint? = null
            var foundOut: UsbEndpoint? = null
            for (e in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK ||
                    ep.type == UsbConstants.USB_ENDPOINT_XFER_INT
                ) {
                    if (ep.direction == UsbConstants.USB_DIR_IN && foundIn == null) {
                        foundIn = ep
                    } else if (ep.direction == UsbConstants.USB_DIR_OUT && foundOut == null) {
                        foundOut = ep
                    }
                }
            }
            if (foundIn != null || foundOut != null) {
                val candidate = InterfaceEndpointSelection(intf, foundIn, foundOut)
                if (fallback == null) fallback = candidate

                val isXInputIntf = intf.interfaceClass == USB_CLASS_VENDOR_SPEC &&
                    intf.interfaceSubclass == XINPUT_SUBCLASS &&
                    (intf.interfaceProtocol == XINPUT_PROTOCOL_WIRED || intf.interfaceProtocol == XINPUT_PROTOCOL_WIRELESS)

                if (driver.isXbox360Controller && isXInputIntf) {
                    return candidate
                }
                if (driver == UsbDriverKind.CDC_ACM_BRIDGE && intf.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA) {
                    return candidate
                }
            }
        }
        return fallback
    }

    private fun startReadLoop(
        device: UsbDevice,
        conn: UsbDeviceConnection,
        inEp: UsbEndpoint,
        driver: UsbDriverKind
    ) {
        readLoopJob?.cancel()
        serialFrameAccumulator.reset()
        readLoopJob = scope.launch {
            val buf = ByteArray(maxOf(inEp.maxPacketSize, 64))
            var missingChecks = 0
            while (isActive) {
                val read = conn.bulkTransfer(inEp, buf, buf.size, 40)
                if (read > 0) {
                    val packetArrivalNs = System.nanoTime()
                    missingChecks = 0

                    if (driver.isXbox360Controller || driver == UsbDriverKind.GENERIC_BULK) {
                        val decodedPacket = UsbInputBridgeCodec.decodeDiscreteUsbPacket(
                            bytes = buf,
                            length = read,
                            isWirelessReceiver = driver == UsbDriverKind.XBOX_360_WIRELESS_RECEIVER
                        )
                        val cur = _status.value
                        _status.value = cur.copy(
                            rxPacketCount = cur.rxPacketCount + 1,
                            rxValidFrames = cur.rxValidFrames + if (decodedPacket != null) 1L else 0L,
                            bytesReceived = cur.bytesReceived + read,
                            lastRxHex = decodedPacket?.let { XInputPacketCodec.formatHex(it.rawFrame) }
                                ?: XInputPacketCodec.formatHex(buf.copyOf(minOf(read, 24)))
                        )
                        if (decodedPacket != null &&
                            !isBridgePaused &&
                            configuredBridgeDirection != UsbBridgeDirection.APP_TO_USB_OUTPUT
                        ) {
                            dispatchDecodedInput(decodedPacket.state, packetArrivalNs)
                        }
                    } else {
                        // Serial USB-UART / CDC-ACM Bridge stream reassembly
                        val parsed = serialFrameAccumulator.feed(buf, read, configuredBridgeProtocol)
                        val cur = _status.value
                        _status.value = cur.copy(
                            rxPacketCount = cur.rxPacketCount + 1,
                            rxValidFrames = cur.rxValidFrames + parsed.packets.size,
                            rxChecksumErrors = cur.rxChecksumErrors + parsed.checksumErrors,
                            bytesReceived = cur.bytesReceived + read,
                            lastRxHex = parsed.packets.lastOrNull()?.let {
                                XInputPacketCodec.formatHex(it.rawFrame)
                            } ?: XInputPacketCodec.formatHex(buf.copyOf(minOf(read, 24)))
                        )
                        if (!isBridgePaused && configuredBridgeDirection != UsbBridgeDirection.APP_TO_USB_OUTPUT) {
                            parsed.packets.forEach { pkt ->
                                dispatchDecodedInput(pkt.state, packetArrivalNs)
                            }
                        }
                    }
                } else {
                    val stillPresent = usbManager?.deviceList?.containsKey(device.deviceName) == true
                    if (!stillPresent) {
                        missingChecks++
                        if (missingChecks >= 3 && activeDevice?.deviceName == device.deviceName) {
                            handleUnexpectedDisconnect()
                            break
                        }
                    } else {
                        missingChecks = 0
                    }
                }
            }
        }
    }

    private fun dispatchDecodedInput(decoded: ControllerInputState, packetArrivalNs: Long) {
        if (onXInputPacketWithTimestampNs != null) {
            onXInputPacketWithTimestampNs.invoke(decoded, packetArrivalNs)
        } else {
            onXInputPacketReceived(decoded)
        }
    }

    private fun configureSerialLine(conn: UsbDeviceConnection, driver: UsbDriverKind, baud: Int) {
        when (driver) {
            UsbDriverKind.CDC_ACM_BRIDGE -> {
                val lineCoding = byteArrayOf(
                    (baud and 0xFF).toByte(),
                    ((baud ushr 8) and 0xFF).toByte(),
                    ((baud ushr 16) and 0xFF).toByte(),
                    ((baud ushr 24) and 0xFF).toByte(),
                    0x00, 0x00, 0x08
                )
                conn.controlTransfer(0x21, 0x20, 0, 0, lineCoding, lineCoding.size, 200)
                conn.controlTransfer(0x21, 0x22, 0x03, 0, null, 0, 200)
            }
            UsbDriverKind.CP210X_BRIDGE -> {
                conn.controlTransfer(0x41, 0x00, 0x01, 0, null, 0, 200)
                val baudBytes = byteArrayOf(
                    (baud and 0xFF).toByte(),
                    ((baud ushr 8) and 0xFF).toByte(),
                    ((baud ushr 16) and 0xFF).toByte(),
                    ((baud ushr 24) and 0xFF).toByte()
                )
                conn.controlTransfer(0x41, 0x1E, 0, 0, baudBytes, baudBytes.size, 200)
            }
            UsbDriverKind.CH340_BRIDGE -> {
                // CH340 init + baud prescaler + DTR/RTS assert
                conn.controlTransfer(0x40, 0xA1, 0, 0, null, 0, 200)
                val baudPair = when (baud) {
                    115200 -> 0xCC03
                    1000000 -> 0xF303
                    else -> 0xF303 // 921600 / high-speed fallback
                }
                conn.controlTransfer(0x40, 0x9A, 0x1312, baudPair, null, 0, 200)
                conn.controlTransfer(0x40, 0xA4, 0x009F.inv() and 0xFFFF, 0, null, 0, 200)
            }
            UsbDriverKind.FTDI_BRIDGE -> {
                // Reset + set DTR/RTS + high-speed baud divisor (FTDI 3MHz base clock)
                conn.controlTransfer(0x40, 0x00, 0x00, 0, null, 0, 200)
                conn.controlTransfer(0x40, 0x01, 0x0303, 0, null, 0, 200)
                val divisor = when (baud) {
                    115200 -> 26
                    921600 -> 3
                    1000000 -> 3
                    else -> 26
                }
                conn.controlTransfer(0x40, 0x03, divisor, 0, null, 0, 200)
            }
            else -> Unit
        }
    }

    internal fun detectDriver(device: UsbDevice): UsbDriverKind {
        if (device.vendorId == MICROSOFT_VENDOR_ID) {
            return when (device.productId) {
                XBOX_360_WIRELESS_PID, XBOX_360_WIRELESS_ALT_PID -> UsbDriverKind.XBOX_360_WIRELESS_RECEIVER
                else -> UsbDriverKind.XBOX_360_XINPUT
            }
        }
        // Detect third-party wired Xbox 360 controllers by XInput interface descriptor (Class 0xFF, Subclass 0x5D)
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            if (intf.interfaceClass == USB_CLASS_VENDOR_SPEC &&
                intf.interfaceSubclass == XINPUT_SUBCLASS
            ) {
                return UsbDriverKind.XBOX_360_XINPUT
            }
        }
        return when (device.vendorId) {
            0x2E8A, 0x16C0, 0x2341 -> UsbDriverKind.CDC_ACM_BRIDGE
            0x10C4 -> UsbDriverKind.CP210X_BRIDGE
            0x1A86 -> UsbDriverKind.CH340_BRIDGE
            0x0403 -> UsbDriverKind.FTDI_BRIDGE
            else -> UsbDriverKind.GENERIC_BULK
        }
    }

    private fun buildUsbPermissionPendingIntent(requestCode: Int): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    private fun accessoryKey(accessory: UsbAccessory): String =
        "acc:${accessory.manufacturer}:${accessory.model}"

    @Suppress("DEPRECATION")
    private fun extractUsbDevice(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractUsbAccessory(intent: Intent): UsbAccessory? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY, UsbAccessory::class.java)
        } else {
            intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY)
        }
    }

    companion object {
        const val ACTION_USB_PERMISSION = "com.aistudio.xbox360link.USB_PERMISSION"
        const val MICROSOFT_VENDOR_ID = 0x045E
        const val XBOX_360_WIRED_PID = 0x028E
        const val XBOX_360_WIRELESS_PID = 0x0719
        const val XBOX_360_WIRELESS_ALT_PID = 0x0291

        private const val USB_CLASS_VENDOR_SPEC = 0xFF
        private const val XINPUT_SUBCLASS = 0x5D
        private const val XINPUT_PROTOCOL_WIRED = 0x01
        private const val XINPUT_PROTOCOL_WIRELESS = 0x81
    }
}

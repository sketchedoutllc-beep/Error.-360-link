package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.example.model.BleGattFormatter
import com.example.model.BlePeripheralClientInfo
import com.example.model.BlePeripheralTelemetry
import com.example.model.BluetoothTransportMode
import com.example.model.ControllerInputState
import com.example.model.PairingPulseState
import com.example.model.XInputPacketCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.Executors

data class Bluetooth5Capabilities(
    val bluetoothSupported: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val leSupported: Boolean = false,
    val le2MPhySupported: Boolean = false,
    val leCodedPhySupported: Boolean = false,
    val leExtendedAdvertisingSupported: Boolean = false,
    val hidDeviceProfileSupported: Boolean = false,
    val maxAdvertisingBytes: Int = 31
)

data class BondedBtHost(
    val name: String,
    val address: String,
    val bondState: Int,
    val isConnected: Boolean = false
)

enum class BtLinkPhase {
    PERMISSION_REQUIRED,
    BLUETOOTH_DISABLED,
    IDLE,
    REGISTERING,
    READY_ADVERTISING,
    CONNECTING,
    CONNECTED
}

data class Bluetooth5Status(
    val phase: BtLinkPhase = BtLinkPhase.IDLE,
    val hasPermissions: Boolean = false,
    val capabilities: Bluetooth5Capabilities = Bluetooth5Capabilities(),
    val activeTransportMode: BluetoothTransportMode = BluetoothTransportMode.DUAL_AUTO,
    val hidRegistered: Boolean = false,
    val bleHogpAdvertising: Boolean = false,
    val ble2MPhyActive: Boolean = false,
    val connectedHostName: String? = null,
    val connectedHostAddress: String? = null,
    val bondedHosts: List<BondedBtHost> = emptyList(),
    val statusNote: String = "Tap Enable BT 5.0 Link to pair directly with PCs & phones",
    val txPacketCount: Long = 0L,
    val peripheralTelemetry: BlePeripheralTelemetry = BlePeripheralTelemetry(),
    val isPairingDiscoverable: Boolean = false,
    val isClassicDiscoverableGranted: Boolean = false,
    val pairingSecondsRemaining: Int = 0,
    val pairingDurationSeconds: Int = PairingPulseState.DEFAULT_PAIRING_DURATION_SECONDS
)

/**
 * Dual-mode Bluetooth 5.0 Wireless Controller Transport:
 * 1) Classic Bluetooth HID Device Profile (BluetoothHidDevice, API 28+) for universal PC/Mac/Linux/Android pairing.
 * 2) BLE 5.0 HID-over-GATT Peripheral (BluetoothGattServer + PHY_LE_2M extended/legacy advertising) for BT 5.0 low-latency hosts.
 * Operates 100% offline with zero internet or dedicated USB adapter required.
 */
class Bluetooth5ControllerManager(
    private val context: Context,
    private val onHostRumble: (leftMotor: Int, rightMotor: Int) -> Unit
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val executor = Executors.newSingleThreadExecutor()

    private val _status = MutableStateFlow(Bluetooth5Status())
    val status: StateFlow<Bluetooth5Status> = _status.asStateFlow()

    private var hidDevice: BluetoothHidDevice? = null
    private var connectedClassicHost: BluetoothDevice? = null
    private var lastInputReportPayload: ByteArray = XInputPacketCodec.encodeHidGamepadReport(ControllerInputState())

    // BLE 5.0 HOGP GATT Server state
    private var gattServer: BluetoothGattServer? = null
    private var bleInputReportChar: BluetoothGattCharacteristic? = null
    private var bleBatteryChar: BluetoothGattCharacteristic? = null
    private val connectedBleClients = mutableMapOf<String, BlePeripheralClientInfo>()
    private val connectedBleDevices = mutableMapOf<String, BluetoothDevice>()
    private val subscribedBleHosts = mutableMapOf<String, BluetoothDevice>()
    private var leAdvertiser: BluetoothLeAdvertiser? = null
    private var activeAdvertisingSetCallback: AdvertisingSetCallback? = null
    private var legacyAdvertiseCallback: AdvertiseCallback? = null

    private var receiverRegistered = false
    private var preferredMode: BluetoothTransportMode = BluetoothTransportMode.DUAL_AUTO

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED,
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> refreshState()
            }
        }
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            emptyArray()
        }
    }

    fun hasRequiredPermissions(): Boolean {
        return requiredPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun startMonitoring() {
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            }
            ContextCompat.registerReceiver(
                context,
                stateReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
        }
        refreshState()
    }

    fun stopAll() {
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(stateReceiver) }
            receiverRegistered = false
        }
        stopLinkServices()
    }

    @SuppressLint("MissingPermission")
    fun refreshState() {
        val perms = hasRequiredPermissions()
        val caps = probeCapabilities()
        val bonded = if (perms && caps.bluetoothEnabled) {
            runCatching {
                adapter?.bondedDevices.orEmpty().map { dev ->
                    BondedBtHost(
                        name = dev.name ?: "Bluetooth Device",
                        address = dev.address,
                        bondState = dev.bondState,
                        isConnected = dev.address == connectedClassicHost?.address ||
                            subscribedBleHosts.containsKey(dev.address)
                    )
                }.sortedByDescending { it.isConnected }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val current = _status.value
        val activeHost = connectedClassicHost
            ?: subscribedBleHosts.values.firstOrNull()
            ?: connectedBleDevices.values.firstOrNull()
        val newPhase = when {
            !perms -> BtLinkPhase.PERMISSION_REQUIRED
            !caps.bluetoothEnabled -> BtLinkPhase.BLUETOOTH_DISABLED
            activeHost != null -> BtLinkPhase.CONNECTED
            current.hidRegistered || current.bleHogpAdvertising -> BtLinkPhase.READY_ADVERTISING
            else -> BtLinkPhase.IDLE
        }

        val updatedClients = connectedBleClients.values.toList()
        val effectiveMtu = updatedClients.maxOfOrNull { it.mtu } ?: current.peripheralTelemetry.negotiatedMtu
        val effectivePhy = when {
            updatedClients.any { it.phyLabel == "LE 2M" } -> "LE 2M"
            current.ble2MPhyActive -> "LE 2M"
            updatedClients.isNotEmpty() -> updatedClients.first().phyLabel
            else -> "LE 1M"
        }

        val clearPairing = newPhase == BtLinkPhase.CONNECTED
        _status.value = current.copy(
            phase = newPhase,
            hasPermissions = perms,
            capabilities = caps,
            activeTransportMode = preferredMode,
            bondedHosts = bonded,
            connectedHostName = activeHost?.let { runCatching { it.name }.getOrNull() ?: "Paired Host" },
            connectedHostAddress = activeHost?.address,
            isPairingDiscoverable = if (clearPairing) false else current.isPairingDiscoverable,
            isClassicDiscoverableGranted = if (clearPairing) false else current.isClassicDiscoverableGranted,
            pairingSecondsRemaining = if (clearPairing) 0 else current.pairingSecondsRemaining,
            peripheralTelemetry = current.peripheralTelemetry.copy(
                advertisingActive = current.bleHogpAdvertising,
                extendedAdvertisingActive = current.bleHogpAdvertising && caps.leExtendedAdvertisingSupported,
                activePhyLabel = effectivePhy,
                negotiatedMtu = effectiveMtu,
                connectedClients = updatedClients,
                batteryPercent = readBatteryPercent()
            )
        )
    }

    fun updatePairingState(pulse: PairingPulseState) {
        val current = _status.value
        _status.value = current.copy(
            isPairingDiscoverable = pulse.isActive,
            isClassicDiscoverableGranted = pulse.isDiscoverableGranted,
            pairingSecondsRemaining = pulse.secondsRemaining,
            pairingDurationSeconds = pulse.durationSeconds,
            statusNote = pulse.statusMessage ?: current.statusNote
        )
    }

    fun setTransportMode(mode: BluetoothTransportMode) {
        preferredMode = mode
        _status.value = _status.value.copy(activeTransportMode = mode)
        if (_status.value.hidRegistered || _status.value.bleHogpAdvertising) {
            stopLinkServices()
            enableWirelessLink(mode)
        }
    }

    @SuppressLint("MissingPermission")
    fun enableWirelessLink(mode: BluetoothTransportMode = preferredMode) {
        preferredMode = mode
        refreshState()
        val state = _status.value
        if (!state.hasPermissions) {
            _status.value = state.copy(
                phase = BtLinkPhase.PERMISSION_REQUIRED,
                statusNote = "Grant Bluetooth permissions to advertise Xbox 360 S controller"
            )
            return
        }
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _status.value = state.copy(
                phase = BtLinkPhase.BLUETOOTH_DISABLED,
                statusNote = "Turn on Bluetooth to start plug-and-play pairing"
            )
            return
        }

        _status.value = state.copy(
            phase = BtLinkPhase.REGISTERING,
            activeTransportMode = mode,
            statusNote = "Starting Bluetooth 5.0 HID & BLE HOGP services..."
        )

        if (mode == BluetoothTransportMode.CLASSIC_HID || mode == BluetoothTransportMode.DUAL_AUTO) {
            startClassicHidProfile(btAdapter)
        }
        if (mode == BluetoothTransportMode.BLE_5_HOGP || mode == BluetoothTransportMode.DUAL_AUTO) {
            startBle5HogpServer(btAdapter)
        }
    }

    @SuppressLint("MissingPermission")
    fun stopLinkServices() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                if (hasRequiredPermissions()) {
                    connectedClassicHost?.let { hidDevice?.disconnect(it) }
                    hidDevice?.unregisterApp()
                    adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice)
                }
            }
        }
        hidDevice = null
        connectedClassicHost = null

        stopBleAdvertising()
        runCatching {
            if (hasRequiredPermissions()) {
                gattServer?.close()
            }
        }
        gattServer = null
        bleInputReportChar = null
        bleBatteryChar = null
        subscribedBleHosts.clear()
        connectedBleClients.clear()
        connectedBleDevices.clear()

        _status.value = _status.value.copy(
            hidRegistered = false,
            bleHogpAdvertising = false,
            ble2MPhyActive = false,
            connectedHostName = null,
            connectedHostAddress = null,
            isPairingDiscoverable = false,
            isClassicDiscoverableGranted = false,
            pairingSecondsRemaining = 0,
            statusNote = "Bluetooth 5.0 wireless link paused",
            peripheralTelemetry = BlePeripheralTelemetry(batteryPercent = readBatteryPercent())
        )
        refreshState()
    }

    @SuppressLint("MissingPermission")
    fun connectToBondedHost(address: String) {
        if (!hasRequiredPermissions()) return
        val dev = adapter?.bondedDevices?.firstOrNull { it.address == address } ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val hid = hidDevice
            if (hid == null) {
                enableWirelessLink(preferredMode)
                _status.value = _status.value.copy(
                    statusNote = "Registering HID profile — tap Connect again once ready"
                )
                return
            }
            _status.value = _status.value.copy(
                phase = BtLinkPhase.CONNECTING,
                statusNote = "Linking with ${dev.name ?: dev.address}..."
            )
            val initiated = runCatching { hid.connect(dev) }.getOrDefault(false)
            if (!initiated) {
                _status.value = _status.value.copy(
                    phase = BtLinkPhase.READY_ADVERTISING,
                    statusNote = "Host did not accept incoming HID connect; initiate pairing from PC/phone Bluetooth menu"
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectHost() {
        if (!hasRequiredPermissions()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            connectedClassicHost?.let { runCatching { hidDevice?.disconnect(it) } }
        }
        connectedClassicHost = null
        subscribedBleHosts.clear()
        refreshState()
    }

    @SuppressLint("MissingPermission")
    fun sendGamepadState(state: ControllerInputState): Boolean {
        if (!hasRequiredPermissions()) return false
        val payload = XInputPacketCodec.encodeHidGamepadReport(state)
        lastInputReportPayload = payload
        var sentAny = false

        // 1) Classic Bluetooth HID report
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val host = connectedClassicHost
            val hid = hidDevice
            if (host != null && hid != null) {
                val ok = runCatching {
                    hid.sendReport(host, XInputPacketCodec.HID_REPORT_ID_GAMEPAD, payload)
                }.getOrDefault(false)
                if (ok) sentAny = true
            }
        }

        // 2) BLE 5.0 HOGP GATT Notification
        val server = gattServer
        val inputChar = bleInputReportChar
        if (server != null && inputChar != null && subscribedBleHosts.isNotEmpty()) {
            subscribedBleHosts.values.forEach { bleHost ->
                val notified = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        server.notifyCharacteristicChanged(
                            bleHost,
                            inputChar,
                            false,
                            payload
                        ) == BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        inputChar.value = payload
                        @Suppress("DEPRECATION")
                        server.notifyCharacteristicChanged(bleHost, inputChar, false)
                    }
                }.getOrDefault(false)
                if (notified) sentAny = true
            }
        }

        if (sentAny) {
            val current = _status.value
            val hexPreview = XInputPacketCodec.formatHex(payload)
            _status.value = current.copy(
                txPacketCount = current.txPacketCount + 1,
                peripheralTelemetry = current.peripheralTelemetry.copy(
                    txInputPackets = current.peripheralTelemetry.txInputPackets + 1,
                    lastInputHex = hexPreview,
                    lastEventTimestamp = currentTimestampString()
                )
            )
        }
        return sentAny
    }

    @SuppressLint("MissingPermission")
    fun notifyBatteryLevel(): Boolean {
        if (!hasRequiredPermissions()) return false
        val server = gattServer ?: return false
        val battChar = bleBatteryChar ?: return false
        val pct = readBatteryPercent()
        val payload = byteArrayOf(pct.toByte())
        var sentAny = false
        connectedBleDevices.values.forEach { bleHost ->
            val ok = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    server.notifyCharacteristicChanged(bleHost, battChar, false, payload) ==
                        BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    battChar.value = payload
                    @Suppress("DEPRECATION")
                    server.notifyCharacteristicChanged(bleHost, battChar, false)
                }
            }.getOrDefault(false)
            if (ok) sentAny = true
        }
        _status.value = _status.value.copy(
            peripheralTelemetry = _status.value.peripheralTelemetry.copy(
                batteryPercent = pct,
                lastEventTimestamp = currentTimestampString()
            ),
            statusNote = if (sentAny) {
                "Pushed BLE Battery ($pct%) notification to host"
            } else {
                "Battery level updated ($pct%) — awaiting BLE subscriber"
            }
        )
        refreshState()
        return sentAny
    }

    @SuppressLint("MissingPermission")
    fun refreshPeripheralPhy() {
        if (!hasRequiredPermissions()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val server = gattServer
            if (server != null) {
                connectedBleDevices.values.forEach { dev ->
                    runCatching { server.readPhy(dev) }
                }
            }
        }
        refreshState()
    }

    @SuppressLint("MissingPermission")
    private fun startClassicHidProfile(btAdapter: BluetoothAdapter) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            _status.value = _status.value.copy(
                statusNote = "Classic BT HID requires Android 9+; using BLE 5.0 HOGP"
            )
            return
        }

        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile != BluetoothProfile.HID_DEVICE) return
                val hid = proxy as? BluetoothHidDevice ?: return
                hidDevice = hid

                val sdp = BluetoothHidDeviceAppSdpSettings(
                    "Xbox 360 S Wireless Link",
                    "Bluetooth 5.0 Gamepad",
                    "360 Link",
                    BluetoothHidDevice.SUBCLASS1_COMBO,
                    XInputPacketCodec.HID_GAMEPAD_REPORT_DESCRIPTOR
                )
                val qosOut = BluetoothHidDeviceAppQosSettings(
                    BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
                    800,
                    9,
                    0,
                    8000,
                    BluetoothHidDeviceAppQosSettings.MAX
                )

                val callback = object : BluetoothHidDevice.Callback() {
                    override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                        _status.value = _status.value.copy(
                            hidRegistered = registered,
                            statusNote = if (registered) {
                                "BT HID Gamepad active — select this phone on your PC/mobile Bluetooth list"
                            } else {
                                "BT HID registration released"
                            }
                        )
                        if (registered && pluggedDevice != null) {
                            connectedClassicHost = pluggedDevice
                        }
                        refreshState()
                    }

                    override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                        when (state) {
                            BluetoothProfile.STATE_CONNECTED -> {
                                connectedClassicHost = device
                                _status.value = _status.value.copy(
                                    phase = BtLinkPhase.CONNECTED,
                                    statusNote = "Linked via Bluetooth HID to ${device.name ?: device.address}"
                                )
                            }
                            BluetoothProfile.STATE_CONNECTING -> {
                                _status.value = _status.value.copy(
                                    phase = BtLinkPhase.CONNECTING,
                                    statusNote = "Connecting to ${device.name ?: device.address}..."
                                )
                            }
                            BluetoothProfile.STATE_DISCONNECTED -> {
                                if (connectedClassicHost?.address == device.address) {
                                    connectedClassicHost = null
                                }
                                _status.value = _status.value.copy(
                                    statusNote = "Host disconnected — ready to re-link offline"
                                )
                            }
                        }
                        refreshState()
                    }

                    override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
                        if (type == BluetoothHidDevice.REPORT_TYPE_INPUT) {
                            hid.replyReport(device, type, id, lastInputReportPayload)
                        }
                    }

                    override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
                        hid.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
                        handleOutputRumble(data)
                    }

                    override fun onInterruptData(device: BluetoothDevice, reportId: Byte, data: ByteArray) {
                        handleOutputRumble(data)
                    }
                }

                runCatching {
                    hid.registerApp(sdp, null, qosOut, executor, callback)
                }.onFailure { err ->
                    _status.value = _status.value.copy(
                        statusNote = "HID register failed: ${err.localizedMessage}"
                    )
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                if (profile == BluetoothProfile.HID_DEVICE) {
                    hidDevice = null
                    connectedClassicHost = null
                    refreshState()
                }
            }
        }

        btAdapter.getProfileProxy(context, listener, BluetoothProfile.HID_DEVICE)
    }

    @SuppressLint("MissingPermission")
    private fun startBle5HogpServer(btAdapter: BluetoothAdapter) {
        val manager = bluetoothManager ?: return
        val server = manager.openGattServer(context, object : BluetoothGattServerCallback() {
            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                val hostName = runCatching { device.name }.getOrNull() ?: "BLE Host"
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        connectedBleDevices[device.address] = device
                        connectedBleClients[device.address] = BlePeripheralClientInfo(
                            address = device.address,
                            name = hostName,
                            mtu = 23,
                            phyLabel = if (_status.value.ble2MPhyActive) "LE 2M" else "LE 1M",
                            subscribedToInput = subscribedBleHosts.containsKey(device.address)
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            runCatching { gattServer?.readPhy(device) }
                        }
                        _status.value = _status.value.copy(
                            statusNote = "BLE GATT connected: $hostName (${device.address})"
                        )
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        connectedBleDevices.remove(device.address)
                        connectedBleClients.remove(device.address)
                        subscribedBleHosts.remove(device.address)
                        _status.value = _status.value.copy(
                            statusNote = "BLE host disconnected ($hostName) — advertising continues"
                        )
                    }
                }
                refreshState()
            }

            override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
                val existing = connectedBleClients[device.address]
                if (existing != null) {
                    connectedBleClients[device.address] = existing.copy(mtu = mtu)
                } else {
                    val hostName = runCatching { device.name }.getOrNull() ?: "BLE Host"
                    connectedBleClients[device.address] = BlePeripheralClientInfo(
                        address = device.address,
                        name = hostName,
                        mtu = mtu,
                        phyLabel = if (_status.value.ble2MPhyActive) "LE 2M" else "LE 1M",
                        subscribedToInput = subscribedBleHosts.containsKey(device.address)
                    )
                }
                refreshState()
            }

            override fun onPhyUpdate(device: BluetoothDevice, txPhy: Int, rxPhy: Int, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    val label = BleGattFormatter.phyLabel(txPhy)
                    connectedBleClients[device.address]?.let { existing ->
                        connectedBleClients[device.address] = existing.copy(phyLabel = label)
                    }
                    _status.value = _status.value.copy(
                        ble2MPhyActive = txPhy == BluetoothDevice.PHY_LE_2M
                    )
                    refreshState()
                }
            }

            override fun onPhyRead(device: BluetoothDevice, txPhy: Int, rxPhy: Int, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    val label = BleGattFormatter.phyLabel(txPhy)
                    connectedBleClients[device.address]?.let { existing ->
                        connectedBleClients[device.address] = existing.copy(phyLabel = label)
                    }
                    _status.value = _status.value.copy(
                        ble2MPhyActive = txPhy == BluetoothDevice.PHY_LE_2M
                    )
                    refreshState()
                }
            }

            override fun onCharacteristicReadRequest(
                device: BluetoothDevice,
                requestId: Int,
                offset: Int,
                characteristic: BluetoothGattCharacteristic
            ) {
                val value = when (characteristic.uuid) {
                    UUID_HID_INFO -> byteArrayOf(0x11, 0x01, 0x00, 0x02) // HID 1.11, country 0, normally connectable
                    UUID_REPORT_MAP -> XInputPacketCodec.HID_GAMEPAD_REPORT_DESCRIPTOR
                    UUID_PROTOCOL_MODE -> byteArrayOf(0x01) // Report Protocol
                    UUID_HID_REPORT -> lastInputReportPayload
                    UUID_BATTERY_LEVEL -> byteArrayOf(readBatteryPercent().toByte())
                    UUID_PNP_ID -> byteArrayOf(0x02, 0x5E, 0x04, 0x8E.toByte(), 0x02, 0x14, 0x01) // MS VID 0x045E PID 0x028E
                    else -> byteArrayOf()
                }
                val slice = if (offset < value.size) value.copyOfRange(offset, value.size) else byteArrayOf()
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
            }

            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                characteristic: BluetoothGattCharacteristic,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?
            ) {
                if (characteristic.uuid == UUID_HID_OUTPUT_REPORT && value != null) {
                    handleOutputRumble(value)
                    val cur = _status.value
                    _status.value = cur.copy(
                        peripheralTelemetry = cur.peripheralTelemetry.copy(
                            rxOutputWrites = cur.peripheralTelemetry.rxOutputWrites + 1,
                            lastOutputHex = XInputPacketCodec.formatHex(value),
                            lastEventTimestamp = currentTimestampString()
                        )
                    )
                }
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                }
            }

            override fun onDescriptorReadRequest(
                device: BluetoothDevice,
                requestId: Int,
                offset: Int,
                descriptor: BluetoothGattDescriptor
            ) {
                val valBytes = when (descriptor.uuid) {
                    UUID_REPORT_REF -> {
                        if (descriptor.characteristic.uuid == UUID_HID_OUTPUT_REPORT) {
                            byteArrayOf(XInputPacketCodec.HID_REPORT_ID_RUMBLE.toByte(), 0x02)
                        } else {
                            byteArrayOf(XInputPacketCodec.HID_REPORT_ID_GAMEPAD.toByte(), 0x01)
                        }
                    }
                    UUID_CCCD -> {
                        if (subscribedBleHosts.containsKey(device.address)) {
                            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        } else {
                            BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                        }
                    }
                    else -> byteArrayOf()
                }
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, valBytes)
            }

            override fun onDescriptorWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                descriptor: BluetoothGattDescriptor,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray?
            ) {
                if (descriptor.uuid == UUID_CCCD && value != null) {
                    val enabled = value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    val hostName = runCatching { device.name }.getOrNull() ?: "BLE Host"
                    if (enabled) {
                        subscribedBleHosts[device.address] = device
                        connectedBleDevices[device.address] = device
                        val existing = connectedBleClients[device.address]
                        connectedBleClients[device.address] = (existing ?: BlePeripheralClientInfo(
                            address = device.address,
                            name = hostName,
                            mtu = _status.value.peripheralTelemetry.negotiatedMtu,
                            phyLabel = if (_status.value.ble2MPhyActive) "LE 2M" else "LE 1M"
                        )).copy(subscribedToInput = true)
                        _status.value = _status.value.copy(
                            statusNote = "Linked via BLE 5.0 HOGP to $hostName"
                        )
                    } else {
                        subscribedBleHosts.remove(device.address)
                        connectedBleClients[device.address]?.let {
                            connectedBleClients[device.address] = it.copy(subscribedToInput = false)
                        }
                    }
                    refreshState()
                }
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                }
            }
        }) ?: return

        gattServer = server

        // Build HID Service (0x1812)
        val hidService = BluetoothGattService(UUID_HID_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)

        val hidInfoChar = BluetoothGattCharacteristic(
            UUID_HID_INFO,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        val reportMapChar = BluetoothGattCharacteristic(
            UUID_REPORT_MAP,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        val controlPointChar = BluetoothGattCharacteristic(
            UUID_HID_CONTROL_POINT,
            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        val protocolModeChar = BluetoothGattCharacteristic(
            UUID_PROTOCOL_MODE,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        val inputReportChar = BluetoothGattCharacteristic(
            UUID_HID_REPORT,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        ).apply {
            addDescriptor(
                BluetoothGattDescriptor(
                    UUID_CCCD,
                    BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
                )
            )
            addDescriptor(
                BluetoothGattDescriptor(
                    UUID_REPORT_REF,
                    BluetoothGattDescriptor.PERMISSION_READ
                )
            )
        }
        val outputReportChar = BluetoothGattCharacteristic(
            UUID_HID_OUTPUT_REPORT,
            BluetoothGattCharacteristic.PROPERTY_READ or
                BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE
        ).apply {
            addDescriptor(
                BluetoothGattDescriptor(
                    UUID_REPORT_REF,
                    BluetoothGattDescriptor.PERMISSION_READ
                )
            )
        }

        bleInputReportChar = inputReportChar
        hidService.addCharacteristic(hidInfoChar)
        hidService.addCharacteristic(reportMapChar)
        hidService.addCharacteristic(controlPointChar)
        hidService.addCharacteristic(protocolModeChar)
        hidService.addCharacteristic(inputReportChar)
        hidService.addCharacteristic(outputReportChar)

        // Device Info Service (0x180A)
        val devInfoService = BluetoothGattService(UUID_DEVICE_INFO_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        devInfoService.addCharacteristic(
            BluetoothGattCharacteristic(
                UUID_PNP_ID,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            )
        )

        // Battery Service (0x180F)
        val batteryService = BluetoothGattService(UUID_BATTERY_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val battChar = BluetoothGattCharacteristic(
            UUID_BATTERY_LEVEL,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ
        ).apply {
            addDescriptor(
                BluetoothGattDescriptor(
                    UUID_CCCD,
                    BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
                )
            )
        }
        bleBatteryChar = battChar
        batteryService.addCharacteristic(battChar)

        server.addService(hidService)
        server.addService(devInfoService)
        server.addService(batteryService)

        startBleAdvertising(btAdapter)
    }

    @SuppressLint("MissingPermission")
    private fun startBleAdvertising(btAdapter: BluetoothAdapter) {
        val advertiser = btAdapter.bluetoothLeAdvertiser ?: return
        leAdvertiser = advertiser

        val advData = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .addServiceUuid(ParcelUuid(UUID_HID_SERVICE))
            .build()

        // Prefer Bluetooth 5.0 Extended Advertising + 2M PHY when supported by hardware
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            btAdapter.isLeExtendedAdvertisingSupported
        ) {
            val secondaryPhy = if (btAdapter.isLe2MPhySupported) {
                BluetoothDevice.PHY_LE_2M
            } else {
                BluetoothDevice.PHY_LE_1M
            }
            val params = AdvertisingSetParameters.Builder()
                .setLegacyMode(true)
                .setConnectable(true)
                .setScannable(true)
                .setInterval(AdvertisingSetParameters.INTERVAL_LOW)
                .setTxPowerLevel(AdvertisingSetParameters.TX_POWER_HIGH)
                .setPrimaryPhy(BluetoothDevice.PHY_LE_1M)
                .setSecondaryPhy(secondaryPhy)
                .build()

            val callback = object : AdvertisingSetCallback() {
                override fun onAdvertisingSetStarted(
                    advertisingSet: AdvertisingSet?,
                    txPower: Int,
                    status: Int
                ) {
                    val ok = status == ADVERTISE_SUCCESS
                    _status.value = _status.value.copy(
                        bleHogpAdvertising = ok,
                        ble2MPhyActive = ok && btAdapter.isLe2MPhySupported
                    )
                    refreshState()
                }
            }
            activeAdvertisingSetCallback = callback
            runCatching {
                advertiser.startAdvertisingSet(params, advData, null, null, null, callback)
            }.onFailure {
                startLegacyBleAdvertising(advertiser, advData)
            }
        } else {
            startLegacyBleAdvertising(advertiser, advData)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLegacyBleAdvertising(advertiser: BluetoothLeAdvertiser, advData: AdvertiseData) {
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(true)
            .setTimeout(0)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .build()
        val cb = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
                _status.value = _status.value.copy(bleHogpAdvertising = true, ble2MPhyActive = false)
                refreshState()
            }

            override fun onStartFailure(errorCode: Int) {
                _status.value = _status.value.copy(bleHogpAdvertising = false)
                refreshState()
            }
        }
        legacyAdvertiseCallback = cb
        runCatching { advertiser.startAdvertising(settings, advData, cb) }
    }

    @SuppressLint("MissingPermission")
    private fun stopBleAdvertising() {
        val adv = leAdvertiser ?: return
        if (!hasRequiredPermissions()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activeAdvertisingSetCallback?.let { runCatching { adv.stopAdvertisingSet(it) } }
            activeAdvertisingSetCallback = null
        }
        legacyAdvertiseCallback?.let { runCatching { adv.stopAdvertising(it) } }
        legacyAdvertiseCallback = null
    }

    private fun handleOutputRumble(data: ByteArray) {
        if (data.size >= 2) {
            val left = data[0].toInt() and 0xFF
            val right = data[1].toInt() and 0xFF
            onHostRumble(left, right)
        }
    }

    private fun readBatteryPercent(): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(1, 100) ?: 100
    }

    private fun currentTimestampString(): String {
        val now = Calendar.getInstance()
        return "%02d:%02d:%02d".format(
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
            now.get(Calendar.SECOND)
        )
    }

    private fun probeCapabilities(): Bluetooth5Capabilities {
        val btAdapter = adapter ?: return Bluetooth5Capabilities()
        val pm = context.packageManager
        val hasLe = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Bluetooth5Capabilities(
                bluetoothSupported = true,
                bluetoothEnabled = btAdapter.isEnabled,
                leSupported = hasLe,
                le2MPhySupported = btAdapter.isLe2MPhySupported,
                leCodedPhySupported = btAdapter.isLeCodedPhySupported,
                leExtendedAdvertisingSupported = btAdapter.isLeExtendedAdvertisingSupported,
                hidDeviceProfileSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
                maxAdvertisingBytes = btAdapter.leMaximumAdvertisingDataLength
            )
        } else {
            Bluetooth5Capabilities(
                bluetoothSupported = true,
                bluetoothEnabled = btAdapter.isEnabled,
                leSupported = hasLe,
                hidDeviceProfileSupported = false
            )
        }
    }

    companion object {
        private val UUID_HID_SERVICE: UUID = UUID.fromString("00001812-0000-1000-8000-00805f9b34fb")
        private val UUID_DEVICE_INFO_SERVICE: UUID = UUID.fromString("0000180A-0000-1000-8000-00805f9b34fb")
        private val UUID_BATTERY_SERVICE: UUID = UUID.fromString("0000180F-0000-1000-8000-00805f9b34fb")

        private val UUID_HID_INFO: UUID = UUID.fromString("00002A4A-0000-1000-8000-00805f9b34fb")
        private val UUID_REPORT_MAP: UUID = UUID.fromString("00002A4B-0000-1000-8000-00805f9b34fb")
        private val UUID_HID_CONTROL_POINT: UUID = UUID.fromString("00002A4C-0000-1000-8000-00805f9b34fb")
        private val UUID_HID_REPORT: UUID = UUID.fromString("00002A4D-0000-1000-8000-00805f9b34fb")
        private val UUID_HID_OUTPUT_REPORT: UUID = UUID.fromString("00002A4D-0000-1000-8000-00805f9b34fc")
        private val UUID_PROTOCOL_MODE: UUID = UUID.fromString("00002A4E-0000-1000-8000-00805f9b34fb")
        private val UUID_BATTERY_LEVEL: UUID = UUID.fromString("00002A19-0000-1000-8000-00805f9b34fb")
        private val UUID_PNP_ID: UUID = UUID.fromString("00002A50-0000-1000-8000-00805f9b34fb")

        private val UUID_CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private val UUID_REPORT_REF: UUID = UUID.fromString("00002908-0000-1000-8000-00805f9b34fb")
    }
}

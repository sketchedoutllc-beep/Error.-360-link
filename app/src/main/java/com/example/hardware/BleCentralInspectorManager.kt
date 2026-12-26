package com.example.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.BleGattCharacteristicItem
import com.example.model.BleGattConnectionPhase
import com.example.model.BleGattFormatter
import com.example.model.BleGattInspectorState
import com.example.model.BleGattServiceItem
import com.example.model.BleHidReportEntry
import com.example.model.BleScanFilter
import com.example.model.BleScannedDevice
import com.example.model.XInputPacketCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/**
 * BLE Central Scanner & Live GATT Service / HID Report Inspector.
 * Implements bounded 12-second LE scanning with RSSI & filter chips,
 * serialized BluetoothGatt read/CCCD operations, and live HID report decoding.
 */
class BleCentralInspectorManager(
    private val context: Context
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(BleGattInspectorState())
    val state: StateFlow<BleGattInspectorState> = _state.asStateFlow()

    private val discoveredMap = linkedMapOf<String, BleScannedDevice>()
    private var leScanner: BluetoothLeScanner? = null
    private var scanTimerJob: Job? = null
    private var activeGatt: BluetoothGatt? = null

    private val gattQueue = ArrayDeque<() -> Unit>()
    private var gattBusy = false
    private var nextReportId = 1L

    fun requiredScanPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasScanPermissions(): Boolean {
        return requiredScanPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun refreshCapabilities() {
        val btAdapter = adapter
        val leSupported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val hasPerm = hasScanPermissions()
        val enabled = btAdapter?.isEnabled == true
        val current = _state.value
        _state.value = current.copy(
            hasScanPermission = hasPerm,
            bluetoothEnabled = enabled,
            leSupported = leSupported,
            filteredDevices = BleGattFormatter.filterAndSortDevices(
                discoveredMap.values.toList(),
                current.scanFilter
            )
        )
    }

    fun setScanFilter(filter: BleScanFilter) {
        val current = _state.value
        _state.value = current.copy(
            scanFilter = filter,
            filteredDevices = BleGattFormatter.filterAndSortDevices(
                discoveredMap.values.toList(),
                filter
            )
        )
    }

    fun setAutoSubscribeHid(enabled: Boolean) {
        _state.value = _state.value.copy(autoSubscribeHid = enabled)
    }

    fun clearHidReportStream() {
        _state.value = _state.value.copy(hidReportStream = emptyList())
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        refreshCapabilities()
        val current = _state.value
        if (!current.leSupported) {
            _state.value = current.copy(statusMessage = "Bluetooth Low Energy is not supported on this device")
            return
        }
        if (!current.hasScanPermission) {
            _state.value = current.copy(statusMessage = "Grant Bluetooth scan permission to discover BLE devices")
            return
        }
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _state.value = current.copy(statusMessage = "Turn on Bluetooth before scanning BLE peripherals")
            return
        }
        val scanner = btAdapter.bluetoothLeScanner
        if (scanner == null) {
            _state.value = current.copy(statusMessage = "BLE scanner unavailable on this Bluetooth adapter")
            return
        }

        stopScanInternal(silent = true)
        leScanner = scanner
        discoveredMap.clear()

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    setLegacy(false)
                    setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
                }
            }
            .build()

        val started = runCatching {
            scanner.startScan(emptyList(), settings, scanCallback)
        }.isSuccess

        if (!started) {
            _state.value = _state.value.copy(
                isScanning = false,
                scanSecondsRemaining = 0,
                statusMessage = "Unable to start BLE scan — check Bluetooth state"
            )
            return
        }

        _state.value = _state.value.copy(
            isScanning = true,
            scanSecondsRemaining = SCAN_DURATION_SECONDS,
            discoveredDevices = emptyList(),
            filteredDevices = emptyList(),
            statusMessage = "Scanning BLE 5.0 peripherals (${SCAN_DURATION_SECONDS}s)..."
        )

        scanTimerJob = scope.launch {
            for (remaining in SCAN_DURATION_SECONDS downTo 1) {
                _state.value = _state.value.copy(scanSecondsRemaining = remaining)
                delay(1000L)
            }
            stopScanInternal(silent = false)
        }
    }

    fun stopScan() {
        stopScanInternal(silent = false)
    }

    @SuppressLint("MissingPermission")
    private fun stopScanInternal(silent: Boolean) {
        scanTimerJob?.cancel()
        scanTimerJob = null
        val wasScanning = _state.value.isScanning
        if (hasScanPermissions()) {
            runCatching { leScanner?.stopScan(scanCallback) }
        }
        if (!silent && wasScanning) {
            val count = discoveredMap.size
            _state.value = _state.value.copy(
                isScanning = false,
                scanSecondsRemaining = 0,
                statusMessage = if (count == 0) {
                    "Scan complete — no nearby BLE peripherals found"
                } else {
                    "Scan complete — $count BLE device(s) discovered"
                }
            )
        } else {
            _state.value = _state.value.copy(
                isScanning = false,
                scanSecondsRemaining = 0
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun connectAndInspect(address: String) {
        refreshCapabilities()
        if (!hasScanPermissions()) {
            _state.value = _state.value.copy(statusMessage = "Bluetooth permission required to inspect GATT")
            return
        }
        val btAdapter = adapter ?: return
        if (!btAdapter.isEnabled) {
            _state.value = _state.value.copy(statusMessage = "Turn on Bluetooth first")
            return
        }

        // Always halt active LE scanning prior to connectGatt for clean radio handshake.
        stopScanInternal(silent = true)
        closeActiveGatt()

        val device = runCatching { btAdapter.getRemoteDevice(address) }.getOrNull() ?: return
        val knownName = discoveredMap[address]?.name
            ?: runCatching { device.name }.getOrNull()
            ?: "BLE Peripheral"

        _state.value = _state.value.copy(
            phase = BleGattConnectionPhase.CONNECTING,
            connectedAddress = address,
            connectedName = knownName,
            liveRssi = discoveredMap[address]?.rssi,
            negotiatedMtu = 23,
            activePhyLabel = discoveredMap[address]?.primaryPhyLabel ?: "LE 1M",
            services = emptyList(),
            statusMessage = "Connecting GATT client to $knownName..."
        )

        activeGatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    fun disconnectGatt() {
        closeActiveGatt()
        _state.value = _state.value.copy(
            phase = BleGattConnectionPhase.DISCONNECTED,
            connectedAddress = null,
            connectedName = null,
            liveRssi = null,
            negotiatedMtu = 23,
            services = emptyList(),
            statusMessage = "GATT inspector disconnected"
        )
    }

    @SuppressLint("MissingPermission")
    fun refreshRemoteRssi() {
        val gatt = activeGatt ?: return
        if (!hasScanPermissions()) return
        runCatching { gatt.readRemoteRssi() }
    }

    @SuppressLint("MissingPermission")
    fun readCharacteristic(serviceUuid: String, charUuid: String, instanceId: Int) {
        val gatt = activeGatt ?: return
        if (!hasScanPermissions()) return
        val char = findCharacteristic(gatt, serviceUuid, charUuid, instanceId) ?: return
        enqueueGattOp {
            val ok = runCatching { gatt.readCharacteristic(char) }.getOrDefault(false)
            if (!ok) completeGattOp()
        }
    }

    @SuppressLint("MissingPermission")
    fun setCharacteristicNotification(
        serviceUuid: String,
        charUuid: String,
        instanceId: Int,
        enable: Boolean
    ) {
        val gatt = activeGatt ?: return
        if (!hasScanPermissions()) return
        val char = findCharacteristic(gatt, serviceUuid, charUuid, instanceId) ?: return
        val cccd = char.getDescriptor(UUID.fromString(BleGattFormatter.UUID_DESC_CCCD))
        val useIndicate = (char.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0 &&
            (char.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0

        runCatching { gatt.setCharacteristicNotification(char, enable) }

        if (cccd != null) {
            val payload = when {
                !enable -> BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                useIndicate -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                else -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            }
            enqueueGattOp {
                val started = writeDescriptorCompat(gatt, cccd, payload)
                if (!started) {
                    updateCharacteristicNotifyState(charUuid, instanceId, enable)
                    completeGattOp()
                }
            }
        } else {
            updateCharacteristicNotifyState(charUuid, instanceId, enable)
        }
    }

    fun stopAll() {
        stopScanInternal(silent = true)
        closeActiveGatt()
        scope.cancel()
    }

    @SuppressLint("MissingPermission")
    private fun closeActiveGatt() {
        synchronized(gattQueue) {
            gattQueue.clear()
            gattBusy = false
        }
        val gatt = activeGatt
        activeGatt = null
        if (gatt != null) {
            runCatching {
                if (hasScanPermissions()) {
                    gatt.disconnect()
                }
                gatt.close()
            }
        }
    }

    private fun enqueueGattOp(op: () -> Unit) {
        var toRunNow: (() -> Unit)? = null
        synchronized(gattQueue) {
            if (!gattBusy) {
                gattBusy = true
                toRunNow = op
            } else {
                gattQueue.addLast(op)
            }
        }
        toRunNow?.invoke()
    }

    private fun completeGattOp() {
        val next: (() -> Unit)? = synchronized(gattQueue) {
            if (gattQueue.isEmpty()) {
                gattBusy = false
                null
            } else {
                gattQueue.removeFirst()
            }
        }
        next?.invoke()
    }

    @SuppressLint("MissingPermission")
    private fun writeDescriptorCompat(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray
    ): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                descriptor.value = value
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(descriptor)
            }
        }.getOrDefault(false)
    }

    private fun findCharacteristic(
        gatt: BluetoothGatt,
        serviceUuid: String,
        charUuid: String,
        instanceId: Int
    ): BluetoothGattCharacteristic? {
        val sUuid = runCatching { UUID.fromString(serviceUuid) }.getOrNull() ?: return null
        val cUuid = runCatching { UUID.fromString(charUuid) }.getOrNull() ?: return null
        return gatt.getService(sUuid)?.characteristics?.firstOrNull {
            it.uuid == cUuid && it.instanceId == instanceId
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val record = result.scanRecord
            val rawName = record?.deviceName
                ?: runCatching { device.name }.getOrNull()
                ?: "Unnamed BLE Device"
            val uuids = record?.serviceUuids.orEmpty().map { it.uuid.toString().lowercase(Locale.US) }
            val hasHid = uuids.any { it == BleGattFormatter.UUID_16_HID_SERVICE }
            val mfgIds = record?.manufacturerSpecificData
            val firstMfg = if (mfgIds != null && mfgIds.size() > 0) mfgIds.keyAt(0) else null
            val primaryPhy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                BleGattFormatter.phyLabel(result.primaryPhy)
            } else {
                "LE 1M"
            }
            val secondaryPhy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && result.secondaryPhy != 0) {
                BleGattFormatter.phyLabel(result.secondaryPhy)
            } else {
                null
            }
            val connectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                result.isConnectable
            } else {
                true
            }

            discoveredMap[address] = BleScannedDevice(
                address = address,
                name = rawName.ifBlank { "Unnamed BLE Device" },
                rssi = result.rssi,
                isConnectable = connectable,
                primaryPhyLabel = primaryPhy,
                secondaryPhyLabel = secondaryPhy,
                serviceUuids = uuids,
                hasHidService = hasHid,
                manufacturerId = firstMfg,
                lastSeenMs = System.currentTimeMillis()
            )

            val all = discoveredMap.values.toList()
            val current = _state.value
            _state.value = current.copy(
                discoveredDevices = all,
                filteredDevices = BleGattFormatter.filterAndSortDevices(all, current.scanFilter)
            )
        }

        override fun onScanFailed(errorCode: Int) {
            _state.value = _state.value.copy(
                isScanning = false,
                scanSecondsRemaining = 0,
                statusMessage = "BLE scan failed (code $errorCode)"
            )
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            scope.launch {
                when {
                    status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED -> {
                        closeActiveGatt()
                        _state.value = _state.value.copy(
                            phase = BleGattConnectionPhase.ERROR,
                            services = emptyList(),
                            statusMessage = "GATT connection error (status $status)"
                        )
                    }
                    newState == BluetoothProfile.STATE_CONNECTED -> {
                        _state.value = _state.value.copy(
                            phase = BleGattConnectionPhase.DISCOVERING_SERVICES,
                            statusMessage = "Connected — discovering GATT services & HID map..."
                        )
                        runCatching { gatt.requestMtu(64) }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            runCatching { gatt.readPhy() }
                        }
                        runCatching { gatt.readRemoteRssi() }
                        runCatching { gatt.discoverServices() }
                    }
                    newState == BluetoothProfile.STATE_DISCONNECTED -> {
                        closeActiveGatt()
                        _state.value = _state.value.copy(
                            phase = BleGattConnectionPhase.DISCONNECTED,
                            services = emptyList(),
                            statusMessage = "Peripheral disconnected"
                        )
                    }
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                scope.launch {
                    _state.value = _state.value.copy(negotiatedMtu = mtu)
                }
            }
        }

        override fun onPhyRead(gatt: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                scope.launch {
                    _state.value = _state.value.copy(activePhyLabel = BleGattFormatter.phyLabel(txPhy))
                }
            }
        }

        override fun onPhyUpdate(gatt: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                scope.launch {
                    _state.value = _state.value.copy(activePhyLabel = BleGattFormatter.phyLabel(txPhy))
                }
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                scope.launch {
                    _state.value = _state.value.copy(liveRssi = rssi)
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            scope.launch {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    _state.value = _state.value.copy(
                        phase = BleGattConnectionPhase.ERROR,
                        statusMessage = "Service discovery failed (status $status)"
                    )
                    return@launch
                }

                val mappedServices = gatt.services.orEmpty().map { svc ->
                    val sUuid = svc.uuid.toString().lowercase(Locale.US)
                    val chars = svc.characteristics.orEmpty().map { ch ->
                        val cUuid = ch.uuid.toString().lowercase(Locale.US)
                        val props = ch.properties
                        val cccd = ch.getDescriptor(UUID.fromString(BleGattFormatter.UUID_DESC_CCCD))
                        BleGattCharacteristicItem(
                            uuid = cUuid,
                            instanceId = ch.instanceId,
                            name = BleGattFormatter.resolveCharacteristicName(cUuid),
                            canRead = (props and BluetoothGattCharacteristic.PROPERTY_READ) != 0,
                            canWrite = (props and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0,
                            canNotify = (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0,
                            canIndicate = (props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0,
                            hasCccd = cccd != null
                        )
                    }
                    BleGattServiceItem(
                        uuid = sUuid,
                        instanceId = svc.instanceId,
                        name = BleGattFormatter.resolveServiceName(sUuid),
                        isPrimary = svc.type == android.bluetooth.BluetoothGattService.SERVICE_TYPE_PRIMARY,
                        characteristics = chars
                    )
                }

                _state.value = _state.value.copy(
                    phase = BleGattConnectionPhase.CONNECTED,
                    services = mappedServices,
                    statusMessage = "Ready — ${mappedServices.size} GATT service(s) discovered"
                )

                // Queue initial metadata reads (Device Name, Battery Level, HID Info, PnP ID)
                // and auto-subscribe to HID Input Reports when enabled.
                mappedServices.forEach { svc ->
                    svc.characteristics.forEach { ch ->
                        val isInterestingMeta = ch.uuid in setOf(
                            BleGattFormatter.UUID_CHAR_DEVICE_NAME,
                            BleGattFormatter.UUID_CHAR_BATTERY_LEVEL,
                            BleGattFormatter.UUID_CHAR_HID_INFO,
                            BleGattFormatter.UUID_CHAR_PROTOCOL_MODE,
                            BleGattFormatter.UUID_CHAR_PNP_ID
                        )
                        if (ch.canRead && isInterestingMeta) {
                            readCharacteristic(svc.uuid, ch.uuid, ch.instanceId)
                        }
                        if (_state.value.autoSubscribeHid &&
                            ch.uuid == BleGattFormatter.UUID_CHAR_HID_REPORT &&
                            (ch.canNotify || ch.canIndicate)
                        ) {
                            setCharacteristicNotification(svc.uuid, ch.uuid, ch.instanceId, true)
                        }
                    }
                }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            scope.launch {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    applyCharacteristicValue(characteristic, value)
                }
                completeGattOp()
            }
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            val bytes = characteristic.value ?: byteArrayOf()
            scope.launch {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    applyCharacteristicValue(characteristic, bytes)
                }
                completeGattOp()
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            scope.launch {
                if (status == BluetoothGatt.GATT_SUCCESS &&
                    descriptor.uuid.toString().equals(BleGattFormatter.UUID_DESC_CCCD, ignoreCase = true)
                ) {
                    val ch = descriptor.characteristic
                    @Suppress("DEPRECATION")
                    val descVal = descriptor.value
                    val enabled = descVal == null || !descVal.contentEquals(BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE)
                    updateCharacteristicNotifyState(
                        charUuid = ch.uuid.toString().lowercase(Locale.US),
                        instanceId = ch.instanceId,
                        isNotifying = enabled
                    )
                }
                completeGattOp()
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            scope.launch {
                recordNotificationPacket(characteristic, value)
            }
        }

        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            val bytes = characteristic.value ?: byteArrayOf()
            scope.launch {
                recordNotificationPacket(characteristic, bytes)
            }
        }
    }

    private fun applyCharacteristicValue(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray
    ) {
        val uuid = characteristic.uuid.toString().lowercase(Locale.US)
        val hex = XInputPacketCodec.formatHex(value)
        val summary = BleGattFormatter.formatValueSummary(uuid, value)
        val ts = currentTimestampString()
        val updated = _state.value.services.map { svc ->
            svc.copy(
                characteristics = svc.characteristics.map { ch ->
                    if (ch.uuid == uuid && ch.instanceId == characteristic.instanceId) {
                        ch.copy(
                            lastHexValue = hex,
                            lastDecodedText = summary,
                            lastUpdatedLabel = ts
                        )
                    } else {
                        ch
                    }
                }
            )
        }
        _state.value = _state.value.copy(services = updated)
    }

    private fun recordNotificationPacket(
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray
    ) {
        applyCharacteristicValue(characteristic, value)
        val uuid = characteristic.uuid.toString().lowercase(Locale.US)
        val ts = currentTimestampString()
        val hex = XInputPacketCodec.formatHex(value)
        val decoded = if (uuid == BleGattFormatter.UUID_CHAR_HID_REPORT) {
            BleGattFormatter.decodeHidReportSummary(value)
        } else {
            BleGattFormatter.formatValueSummary(uuid, value)
        }
        val entry = BleHidReportEntry(
            id = nextReportId++,
            timestamp = ts,
            characteristicUuid = uuid,
            characteristicName = BleGattFormatter.resolveCharacteristicName(uuid),
            byteCount = value.size,
            hexPayload = hex,
            decodedSummary = decoded
        )
        val nextStream = (listOf(entry) + _state.value.hidReportStream).take(25)
        _state.value = _state.value.copy(hidReportStream = nextStream)
    }

    private fun updateCharacteristicNotifyState(
        charUuid: String,
        instanceId: Int,
        isNotifying: Boolean
    ) {
        val updated = _state.value.services.map { svc ->
            svc.copy(
                characteristics = svc.characteristics.map { ch ->
                    if (ch.uuid == charUuid && ch.instanceId == instanceId) {
                        ch.copy(isNotifying = isNotifying)
                    } else {
                        ch
                    }
                }
            )
        }
        _state.value = _state.value.copy(services = updated)
    }

    private fun currentTimestampString(): String {
        val now = Calendar.getInstance()
        return "%02d:%02d:%02d.%03d".format(
            Locale.US,
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
            now.get(Calendar.SECOND),
            now.get(Calendar.MILLISECOND)
        )
    }

    companion object {
        const val SCAN_DURATION_SECONDS = 12
    }
}

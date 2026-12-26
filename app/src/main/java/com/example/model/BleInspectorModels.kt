package com.example.model

import java.util.Locale
import kotlin.math.abs

enum class BleScanFilter(val label: String) {
    ALL("All BLE"),
    HID_GAMEPADS("HID 0x1812"),
    NAMED_ONLY("Named"),
    STRONG_SIGNAL("RSSI ≥ -70")
}

enum class BleSignalTier(val label: String, val bars: Int) {
    EXCELLENT("Excellent", 4),
    GOOD("Good", 3),
    FAIR("Fair", 2),
    WEAK("Weak", 1)
}

enum class BleGattConnectionPhase(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting GATT..."),
    DISCOVERING_SERVICES("Discovering Services..."),
    CONNECTED("GATT Connected"),
    ERROR("GATT Error")
}

data class BlePeripheralClientInfo(
    val address: String,
    val name: String,
    val mtu: Int = 23,
    val phyLabel: String = "LE 1M",
    val subscribedToInput: Boolean = false
)

data class BlePeripheralTelemetry(
    val advertisingActive: Boolean = false,
    val extendedAdvertisingActive: Boolean = false,
    val activePhyLabel: String = "LE 1M",
    val negotiatedMtu: Int = 23,
    val connectedClients: List<BlePeripheralClientInfo> = emptyList(),
    val txInputPackets: Long = 0L,
    val rxOutputWrites: Long = 0L,
    val lastInputHex: String = "",
    val lastOutputHex: String = "",
    val lastEventTimestamp: String = "--:--:--",
    val batteryPercent: Int = 100
) {
    val subscribedCount: Int
        get() = connectedClients.count { it.subscribedToInput }
}

data class BleScannedDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val isConnectable: Boolean = true,
    val primaryPhyLabel: String = "LE 1M",
    val secondaryPhyLabel: String? = null,
    val serviceUuids: List<String> = emptyList(),
    val hasHidService: Boolean = false,
    val manufacturerId: Int? = null,
    val lastSeenMs: Long = 0L
) {
    val signalTier: BleSignalTier
        get() = BleGattFormatter.signalTier(rssi)
}

data class BleGattCharacteristicItem(
    val uuid: String,
    val instanceId: Int,
    val name: String,
    val canRead: Boolean,
    val canWrite: Boolean,
    val canNotify: Boolean,
    val canIndicate: Boolean,
    val isNotifying: Boolean = false,
    val hasCccd: Boolean = false,
    val reportId: Int? = null,
    val reportType: Int? = null,
    val lastHexValue: String = "",
    val lastDecodedText: String = "",
    val lastUpdatedLabel: String = ""
)

data class BleGattServiceItem(
    val uuid: String,
    val instanceId: Int,
    val name: String,
    val isPrimary: Boolean = true,
    val characteristics: List<BleGattCharacteristicItem> = emptyList()
)

data class BleHidReportEntry(
    val id: Long,
    val timestamp: String,
    val characteristicUuid: String,
    val characteristicName: String,
    val byteCount: Int,
    val hexPayload: String,
    val decodedSummary: String
)

data class BleGattInspectorState(
    val hasScanPermission: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val leSupported: Boolean = true,
    val isScanning: Boolean = false,
    val scanSecondsRemaining: Int = 0,
    val scanFilter: BleScanFilter = BleScanFilter.ALL,
    val discoveredDevices: List<BleScannedDevice> = emptyList(),
    val filteredDevices: List<BleScannedDevice> = emptyList(),
    val phase: BleGattConnectionPhase = BleGattConnectionPhase.DISCONNECTED,
    val connectedAddress: String? = null,
    val connectedName: String? = null,
    val liveRssi: Int? = null,
    val negotiatedMtu: Int = 23,
    val activePhyLabel: String = "LE 1M",
    val services: List<BleGattServiceItem> = emptyList(),
    val hidReportStream: List<BleHidReportEntry> = emptyList(),
    val autoSubscribeHid: Boolean = true,
    val statusMessage: String = "Tap Scan BLE to discover nearby HOGP gamepads and GATT peripherals"
)

object BleGattFormatter {
    const val UUID_16_HID_SERVICE = "00001812-0000-1000-8000-00805f9b34fb"
    const val UUID_16_BATTERY_SERVICE = "0000180f-0000-1000-8000-00805f9b34fb"
    const val UUID_16_DEVICE_INFO_SERVICE = "0000180a-0000-1000-8000-00805f9b34fb"
    const val UUID_16_GENERIC_ACCESS = "00001800-0000-1000-8000-00805f9b34fb"
    const val UUID_16_GENERIC_ATTRIBUTE = "00001801-0000-1000-8000-00805f9b34fb"
    const val UUID_16_SCAN_PARAMS = "00001813-0000-1000-8000-00805f9b34fb"
    const val UUID_NORDIC_UART_SERVICE = "6e400001-b5a3-f393-e0a9-e50e24dcca9e"

    const val UUID_CHAR_DEVICE_NAME = "00002a00-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_APPEARANCE = "00002a01-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_BATTERY_LEVEL = "00002a19-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_SYSTEM_ID = "00002a23-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_MODEL_NUMBER = "00002a24-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_SERIAL_NUMBER = "00002a25-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_FIRMWARE_REV = "00002a26-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_HARDWARE_REV = "00002a27-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_MANUFACTURER = "00002a29-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_HID_INFO = "00002a4a-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_REPORT_MAP = "00002a4b-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_HID_CONTROL_POINT = "00002a4c-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_HID_REPORT = "00002a4d-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_HID_OUTPUT_CUSTOM = "00002a4d-0000-1000-8000-00805f9b34fc"
    const val UUID_CHAR_PROTOCOL_MODE = "00002a4e-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_PNP_ID = "00002a50-0000-1000-8000-00805f9b34fb"
    const val UUID_CHAR_NUS_RX = "6e400002-b5a3-f393-e0a9-e50e24dcca9e"
    const val UUID_CHAR_NUS_TX = "6e400003-b5a3-f393-e0a9-e50e24dcca9e"

    const val UUID_DESC_CCCD = "00002902-0000-1000-8000-00805f9b34fb"
    const val UUID_DESC_REPORT_REF = "00002908-0000-1000-8000-00805f9b34fb"

    fun signalTier(rssi: Int): BleSignalTier {
        return when {
            rssi >= -58 -> BleSignalTier.EXCELLENT
            rssi >= -70 -> BleSignalTier.GOOD
            rssi >= -82 -> BleSignalTier.FAIR
            else -> BleSignalTier.WEAK
        }
    }

    fun filterAndSortDevices(
        devices: List<BleScannedDevice>,
        filter: BleScanFilter
    ): List<BleScannedDevice> {
        val filtered = when (filter) {
            BleScanFilter.ALL -> devices
            BleScanFilter.HID_GAMEPADS -> devices.filter {
                it.hasHidService || it.serviceUuids.any { uuid ->
                    uuid.equals(UUID_16_HID_SERVICE, ignoreCase = true) ||
                        shortUuid(uuid).equals("1812", ignoreCase = true)
                }
            }
            BleScanFilter.NAMED_ONLY -> devices.filter {
                it.name.isNotBlank() && it.name != "Unnamed BLE Device"
            }
            BleScanFilter.STRONG_SIGNAL -> devices.filter { it.rssi >= -70 }
        }
        return filtered.sortedWith(
            compareByDescending<BleScannedDevice> { it.hasHidService }
                .thenByDescending { it.rssi }
                .thenBy { it.name }
        )
    }

    fun shortUuid(uuid: String): String {
        val lower = uuid.lowercase(Locale.US)
        return if (lower.startsWith("0000") && lower.endsWith("-0000-1000-8000-00805f9b34fb")) {
            lower.substring(4, 8).uppercase(Locale.US)
        } else {
            lower.take(8).uppercase(Locale.US)
        }
    }

    fun resolveServiceName(uuid: String): String {
        return when (uuid.lowercase(Locale.US)) {
            UUID_16_HID_SERVICE -> "Human Interface Device (HID)"
            UUID_16_BATTERY_SERVICE -> "Battery Service"
            UUID_16_DEVICE_INFO_SERVICE -> "Device Information"
            UUID_16_GENERIC_ACCESS -> "Generic Access"
            UUID_16_GENERIC_ATTRIBUTE -> "Generic Attribute"
            UUID_16_SCAN_PARAMS -> "Scan Parameters"
            UUID_NORDIC_UART_SERVICE -> "Nordic UART Bridge (NUS)"
            else -> "Service 0x${shortUuid(uuid)}"
        }
    }

    fun resolveCharacteristicName(uuid: String, reportId: Int? = null, reportType: Int? = null): String {
        val base = when (uuid.lowercase(Locale.US)) {
            UUID_CHAR_DEVICE_NAME -> "Device Name"
            UUID_CHAR_APPEARANCE -> "Appearance"
            UUID_CHAR_BATTERY_LEVEL -> "Battery Level"
            UUID_CHAR_SYSTEM_ID -> "System ID"
            UUID_CHAR_MODEL_NUMBER -> "Model Number"
            UUID_CHAR_SERIAL_NUMBER -> "Serial Number"
            UUID_CHAR_FIRMWARE_REV -> "Firmware Revision"
            UUID_CHAR_HARDWARE_REV -> "Hardware Revision"
            UUID_CHAR_MANUFACTURER -> "Manufacturer Name"
            UUID_CHAR_HID_INFO -> "HID Information"
            UUID_CHAR_REPORT_MAP -> "HID Report Map"
            UUID_CHAR_HID_CONTROL_POINT -> "HID Control Point"
            UUID_CHAR_HID_REPORT -> "HID Report"
            UUID_CHAR_HID_OUTPUT_CUSTOM -> "HID Rumble Output Report"
            UUID_CHAR_PROTOCOL_MODE -> "Protocol Mode"
            UUID_CHAR_PNP_ID -> "PnP ID"
            UUID_CHAR_NUS_RX -> "NUS Write (RX)"
            UUID_CHAR_NUS_TX -> "NUS Notify (TX)"
            else -> "Characteristic 0x${shortUuid(uuid)}"
        }
        return if (reportId != null) {
            val typeLabel = when (reportType) {
                1 -> "Input"
                2 -> "Output"
                3 -> "Feature"
                else -> "Report"
            }
            "$base (ID $reportId • $typeLabel)"
        } else {
            base
        }
    }

    fun phyLabel(phy: Int): String {
        return when (phy) {
            1 -> "LE 1M"
            2 -> "LE 2M"
            3 -> "LE Coded"
            else -> "LE Auto"
        }
    }

    fun formatValueSummary(uuid: String, bytes: ByteArray): String {
        if (bytes.isEmpty()) return "Empty (0B)"
        return when (uuid.lowercase(Locale.US)) {
            UUID_CHAR_BATTERY_LEVEL -> {
                val pct = bytes[0].toInt() and 0xFF
                "Battery: $pct%"
            }
            UUID_CHAR_DEVICE_NAME,
            UUID_CHAR_MODEL_NUMBER,
            UUID_CHAR_SERIAL_NUMBER,
            UUID_CHAR_FIRMWARE_REV,
            UUID_CHAR_HARDWARE_REV,
            UUID_CHAR_MANUFACTURER -> {
                val utf8 = bytes.decodeToString().trim { it <= ' ' || it == '\u0000' }
                if (utf8.isNotBlank()) "\"$utf8\"" else XInputPacketCodec.formatHex(bytes)
            }
            UUID_CHAR_PROTOCOL_MODE -> {
                when (bytes[0].toInt() and 0xFF) {
                    0 -> "Boot Protocol (0x00)"
                    1 -> "Report Protocol (0x01)"
                    else -> "Mode 0x%02X".format(bytes[0].toInt() and 0xFF)
                }
            }
            UUID_CHAR_HID_INFO -> {
                if (bytes.size >= 4) {
                    val verMajor = bytes[1].toInt() and 0xFF
                    val verMinor = bytes[0].toInt() and 0xFF
                    val flags = bytes[3].toInt() and 0xFF
                    "HID v%X.%02X • Flags 0x%02X".format(verMajor, verMinor, flags)
                } else {
                    XInputPacketCodec.formatHex(bytes)
                }
            }
            UUID_CHAR_PNP_ID -> {
                if (bytes.size >= 7) {
                    val src = bytes[0].toInt() and 0xFF
                    val vid = (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
                    val pid = (bytes[3].toInt() and 0xFF) or ((bytes[4].toInt() and 0xFF) shl 8)
                    val ver = (bytes[5].toInt() and 0xFF) or ((bytes[6].toInt() and 0xFF) shl 8)
                    "Src $src • VID %04X • PID %04X • Ver %04X".format(vid, pid, ver)
                } else {
                    XInputPacketCodec.formatHex(bytes)
                }
            }
            UUID_CHAR_REPORT_MAP -> {
                "Descriptor (${bytes.size} bytes)"
            }
            UUID_CHAR_HID_REPORT -> decodeHidReportSummary(bytes)
            else -> {
                val printable = bytes.all { b -> val c = b.toInt() and 0xFF; c in 0x20..0x7E }
                if (printable && bytes.size >= 2) {
                    "\"${bytes.decodeToString()}\" (${bytes.size}B)"
                } else {
                    "${bytes.size}B • ${XInputPacketCodec.formatHex(bytes.copyOfRange(0, minOf(8, bytes.size)))}"
                }
            }
        }
    }

    fun decodeHidReportSummary(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "Empty report"
        val xinput = XInputPacketCodec.decodeXInput20ByteReport(bytes)
        if (xinput != null) {
            return formatDecodedState("XInput", xinput)
        }
        val hid = XInputPacketCodec.decodeHidGamepadReport(bytes)
        if (hid != null) {
            return formatDecodedState("HID", hid)
        }
        val preview = XInputPacketCodec.formatHex(bytes.copyOfRange(0, minOf(10, bytes.size)))
        return "${bytes.size}B raw • $preview"
    }

    private fun formatDecodedState(tag: String, state: ControllerInputState): String {
        val btns = if (state.buttons.isEmpty()) {
            "No buttons"
        } else {
            state.buttons.joinToString("+") { it.shortLabel }
        }
        val lsActive = abs(state.leftStickX) > 0.08f || abs(state.leftStickY) > 0.08f
        val rsActive = abs(state.rightStickX) > 0.08f || abs(state.rightStickY) > 0.08f
        val trigActive = state.leftTrigger > 0.05f || state.rightTrigger > 0.05f
        val axes = buildList {
            if (lsActive) add("LS(%.2f,%.2f)".format(Locale.US, state.leftStickX, state.leftStickY))
            if (rsActive) add("RS(%.2f,%.2f)".format(Locale.US, state.rightStickX, state.rightStickY))
            if (trigActive) add("LT %.0f%%/RT %.0f%%".format(Locale.US, state.leftTrigger * 100f, state.rightTrigger * 100f))
        }
        return if (axes.isEmpty()) {
            "$tag: $btns"
        } else {
            "$tag: $btns • ${axes.joinToString(" ")}"
        }
    }
}

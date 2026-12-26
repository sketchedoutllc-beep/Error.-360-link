package com.example

import com.example.model.BleGattFormatter
import com.example.model.BleScanFilter
import com.example.model.BleScannedDevice
import com.example.model.BleSignalTier
import com.example.model.ControllerInputState
import com.example.model.XInputPacketCodec
import com.example.model.XboxButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BleGattFormatterTest {

    private val sampleDevices = listOf(
        BleScannedDevice(
            address = "AA:BB:CC:DD:EE:01",
            name = "Xbox Wireless Controller",
            rssi = -52,
            hasHidService = true,
            serviceUuids = listOf(BleGattFormatter.UUID_16_HID_SERVICE)
        ),
        BleScannedDevice(
            address = "AA:BB:CC:DD:EE:02",
            name = "Unnamed BLE Device",
            rssi = -64,
            hasHidService = false,
            serviceUuids = listOf(BleGattFormatter.UUID_16_BATTERY_SERVICE)
        ),
        BleScannedDevice(
            address = "AA:BB:CC:DD:EE:03",
            name = "nRF52 XInput Bridge",
            rssi = -84,
            hasHidService = false,
            serviceUuids = listOf(BleGattFormatter.UUID_NORDIC_UART_SERVICE)
        )
    )

    @Test
    fun filterAndSortDevices_respectsAllFilterChips() {
        val all = BleGattFormatter.filterAndSortDevices(sampleDevices, BleScanFilter.ALL)
        assertEquals(3, all.size)
        assertEquals("AA:BB:CC:DD:EE:01", all.first().address)

        val hidOnly = BleGattFormatter.filterAndSortDevices(sampleDevices, BleScanFilter.HID_GAMEPADS)
        assertEquals(1, hidOnly.size)
        assertEquals("Xbox Wireless Controller", hidOnly.first().name)

        val namedOnly = BleGattFormatter.filterAndSortDevices(sampleDevices, BleScanFilter.NAMED_ONLY)
        assertEquals(2, namedOnly.size)
        assertTrue(namedOnly.none { it.name == "Unnamed BLE Device" })

        val strongOnly = BleGattFormatter.filterAndSortDevices(sampleDevices, BleScanFilter.STRONG_SIGNAL)
        assertEquals(2, strongOnly.size)
        assertTrue(strongOnly.all { it.rssi >= -70 })
    }

    @Test
    fun signalTier_classifiesRssiThresholds() {
        assertEquals(BleSignalTier.EXCELLENT, BleGattFormatter.signalTier(-50))
        assertEquals(BleSignalTier.GOOD, BleGattFormatter.signalTier(-68))
        assertEquals(BleSignalTier.FAIR, BleGattFormatter.signalTier(-78))
        assertEquals(BleSignalTier.WEAK, BleGattFormatter.signalTier(-92))
    }

    @Test
    fun resolveNamesAndValues_decodesStandardSigGattCharacteristics() {
        assertEquals(
            "Human Interface Device (HID)",
            BleGattFormatter.resolveServiceName(BleGattFormatter.UUID_16_HID_SERVICE)
        )
        assertEquals(
            "HID Report (ID 1 • Input)",
            BleGattFormatter.resolveCharacteristicName(
                BleGattFormatter.UUID_CHAR_HID_REPORT,
                reportId = 1,
                reportType = 1
            )
        )
        assertEquals(
            "Battery: 87%",
            BleGattFormatter.formatValueSummary(
                BleGattFormatter.UUID_CHAR_BATTERY_LEVEL,
                byteArrayOf(87.toByte())
            )
        )
        // Microsoft VID 0x045E, PID 0x028E
        val pnpBytes = byteArrayOf(0x02, 0x5E, 0x04, 0x8E.toByte(), 0x02, 0x14, 0x01)
        assertEquals(
            "Src 2 • VID 045E • PID 028E • Ver 0114",
            BleGattFormatter.formatValueSummary(BleGattFormatter.UUID_CHAR_PNP_ID, pnpBytes)
        )
    }

    @Test
    fun decodeHidReportSummary_extractsButtonsAndTriggersFromHidPayload() {
        val state = ControllerInputState(
            buttons = setOf(XboxButton.A, XboxButton.RB),
            leftStickX = 0.5f,
            rightTrigger = 1.0f
        )
        val payload = XInputPacketCodec.encodeHidGamepadReport(state)
        val summary = BleGattFormatter.decodeHidReportSummary(payload)

        assertTrue(summary.contains("HID:"))
        assertTrue(summary.contains("A"))
        assertTrue(summary.contains("RB"))
        assertTrue(summary.contains("LS("))
        assertTrue(summary.contains("RT 100%"))
    }
}

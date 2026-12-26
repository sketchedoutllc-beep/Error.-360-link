package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hardware.BleCentralInspectorManager
import com.example.model.BleGattCharacteristicItem
import com.example.model.BleGattConnectionPhase
import com.example.model.BleGattFormatter
import com.example.model.BleGattInspectorState
import com.example.model.BleGattServiceItem
import com.example.model.BlePeripheralTelemetry
import com.example.model.BleScanFilter
import com.example.model.BleScannedDevice
import com.example.model.BleSignalTier
import com.example.ui.theme.AcidLime
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.BluetoothCyan
import com.example.ui.theme.BluetoothCyanDeep
import com.example.ui.theme.ChassisDark
import com.example.ui.theme.ChassisElevated
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TitaniumBorder
import com.example.ui.theme.XboxEmeraldDeep

@Composable
fun BlePeripheralTelemetryPanel(
    telemetry: BlePeripheralTelemetry,
    onRefreshPhy: () -> Unit,
    onNotifyBattery: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ble_peripheral_telemetry_panel"),
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (telemetry.subscribedCount > 0) BluetoothCyan.copy(alpha = 0.7f) else TitaniumBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.ble_peripheral_stats_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = BluetoothCyan
                )
                Text(
                    text = telemetry.lastEventTimestamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryMetricPill(
                    label = "PHY",
                    value = telemetry.activePhyLabel,
                    accent = if (telemetry.activePhyLabel == "LE 2M") AcidLime else BluetoothCyan,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricPill(
                    label = "MTU",
                    value = "${telemetry.negotiatedMtu}B",
                    accent = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricPill(
                    label = "CCCD SUB",
                    value = "${telemetry.subscribedCount}/${telemetry.connectedClients.size}",
                    accent = if (telemetry.subscribedCount > 0) AcidLime else AmberSignal,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricPill(
                    label = "BATT",
                    value = "${telemetry.batteryPercent}%",
                    accent = BluetoothCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TX Reports: ${telemetry.txInputPackets} • RX Rumble: ${telemetry.rxOutputWrites}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onRefreshPhy,
                        border = BorderStroke(1.dp, TitaniumBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ble_refresh_phy_button")
                    ) {
                        Text("PHY", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = onNotifyBattery,
                        border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ble_notify_battery_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryStd,
                            contentDescription = "Push BLE Battery notification",
                            tint = BluetoothCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Ping", style = MaterialTheme.typography.labelMedium, color = BluetoothCyan)
                    }
                }
            }

            if (telemetry.lastInputHex.isNotBlank()) {
                Text(
                    text = "LAST HID TX: ${telemetry.lastInputHex}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AcidLime,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (telemetry.lastOutputHex.isNotBlank()) {
                Text(
                    text = "LAST RUMBLE RX: ${telemetry.lastOutputHex}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberSignal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BleScannerAndInspectorCard(
    bleState: BleGattInspectorState,
    onRequestPermissionsOrEnableBt: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onSelectFilter: (BleScanFilter) -> Unit,
    onInspectDevice: (String) -> Unit,
    onDisconnectGatt: () -> Unit,
    onRefreshRssi: () -> Unit,
    onReadCharacteristic: (serviceUuid: String, charUuid: String, instanceId: Int) -> Unit,
    onToggleNotify: (serviceUuid: String, charUuid: String, instanceId: Int, enable: Boolean) -> Unit,
    onToggleAutoSubscribeHid: (Boolean) -> Unit,
    onClearReportStream: () -> Unit,
    modifier: Modifier = Modifier
) {
    val expandedServices = remember { mutableStateMapOf<String, Boolean>() }

    Card(
        modifier = modifier.testTag("ble_scanner_card"),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            1.dp,
            when (bleState.phase) {
                BleGattConnectionPhase.CONNECTED -> BluetoothCyan
                BleGattConnectionPhase.ERROR -> CrimsonAlert
                else -> TitaniumBorder
            }
        ),
        colors = CardDefaults.cardColors(containerColor = ChassisDark)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = BluetoothCyanDeep,
                        shape = CircleShape,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when {
                                    bleState.phase == BleGattConnectionPhase.CONNECTED -> Icons.Rounded.BluetoothConnected
                                    bleState.isScanning -> Icons.Rounded.BluetoothSearching
                                    else -> Icons.Rounded.Sensors
                                },
                                contentDescription = "BLE Scanner and GATT Inspector",
                                tint = BluetoothCyan
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.ble_scanner_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = bleState.statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Primary Scan Action Button + Countdown Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        when {
                            !bleState.hasScanPermission || !bleState.bluetoothEnabled -> onRequestPermissionsOrEnableBt()
                            bleState.isScanning -> onStopScan()
                            else -> onStartScan()
                        }
                    },
                    enabled = bleState.leSupported,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (bleState.isScanning) ChassisElevated else BluetoothCyan,
                        contentColor = if (bleState.isScanning) TextPrimary else ObsidianBg
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("ble_scan_toggle_button")
                ) {
                    Icon(
                        imageVector = if (bleState.isScanning) Icons.Rounded.LinkOff else Icons.Rounded.BluetoothSearching,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            !bleState.leSupported -> "BLE Unavailable"
                            !bleState.hasScanPermission -> "Grant BLE Scan"
                            !bleState.bluetoothEnabled -> "Enable Bluetooth"
                            bleState.isScanning -> "Stop Scan (${bleState.scanSecondsRemaining}s)"
                            else -> stringResource(R.string.ble_scan_start)
                        }
                    )
                }

                if (bleState.phase != BleGattConnectionPhase.DISCONNECTED) {
                    OutlinedButton(
                        onClick = onDisconnectGatt,
                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ble_gatt_disconnect_button")
                    ) {
                        Text("Close GATT", color = CrimsonAlert)
                    }
                }
            }

            if (bleState.isScanning) {
                val progress = bleState.scanSecondsRemaining.toFloat() /
                    BleCentralInspectorManager.SCAN_DURATION_SECONDS.toFloat()
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = BluetoothCyan,
                    trackColor = TitaniumBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            // Filter Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "BLE SCAN FILTERS (${bleState.filteredDevices.size}/${bleState.discoveredDevices.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BleScanFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = bleState.scanFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            label = {
                                Text(filter.label, style = MaterialTheme.typography.labelMedium)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BluetoothCyanDeep,
                                selectedLabelColor = BluetoothCyan
                            ),
                            modifier = Modifier.testTag("ble_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            // Scanned Peripheral List
            if (bleState.filteredDevices.isEmpty()) {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, TitaniumBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            tint = TextMuted
                        )
                        Text(
                            text = if (bleState.isScanning) {
                                "Listening for nearby BLE advertisements & HID 0x1812 controllers..."
                            } else {
                                stringResource(R.string.ble_scanner_subtitle)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    bleState.filteredDevices.take(12).forEach { device ->
                        val isTarget = bleState.connectedAddress == device.address &&
                            bleState.phase != BleGattConnectionPhase.DISCONNECTED
                        BleScannedDeviceRow(
                            device = device,
                            isActiveGatt = isTarget,
                            onInspect = {
                                if (isTarget) onDisconnectGatt() else onInspectDevice(device.address)
                            }
                        )
                    }
                }
            }

            // Live GATT Service & HID Report Inspector Panel
            AnimatedVisibility(visible = bleState.phase != BleGattConnectionPhase.DISCONNECTED) {
                BleGattInspectorPanel(
                    bleState = bleState,
                    expandedServices = expandedServices,
                    onToggleService = { key ->
                        expandedServices[key] = !(expandedServices[key] ?: (key.contains("1812")))
                    },
                    onRefreshRssi = onRefreshRssi,
                    onReadCharacteristic = onReadCharacteristic,
                    onToggleNotify = onToggleNotify,
                    onToggleAutoSubscribeHid = onToggleAutoSubscribeHid,
                    onClearReportStream = onClearReportStream
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BleScannedDeviceRow(
    device: BleScannedDevice,
    isActiveGatt: Boolean,
    onInspect: () -> Unit
) {
    val tierColor = when (device.signalTier) {
        BleSignalTier.EXCELLENT -> AcidLime
        BleSignalTier.GOOD -> BluetoothCyan
        BleSignalTier.FAIR -> AmberSignal
        BleSignalTier.WEAK -> CrimsonAlert
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            when {
                isActiveGatt -> BluetoothCyan
                device.hasHidService -> AcidLime.copy(alpha = 0.55f)
                else -> TitaniumBorder
            }
        ),
        modifier = Modifier.testTag("ble_device_row_${device.address}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${device.address} • ${device.primaryPhyLabel}" +
                            (device.secondaryPhyLabel?.let { "/$it" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }

                // RSSI Badge
                Surface(
                    color = tierColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, tierColor.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SignalCellularAlt,
                            contentDescription = "Signal ${device.signalTier.label}",
                            tint = tierColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${device.rssi} dBm",
                            style = MaterialTheme.typography.labelMedium,
                            color = tierColor
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (device.hasHidService) {
                        BleBadgeChip(label = "HID 0x1812", color = AcidLime, bg = XboxEmeraldDeep)
                    }
                    device.serviceUuids
                        .filterNot { it == BleGattFormatter.UUID_16_HID_SERVICE }
                        .take(3)
                        .forEach { uuid ->
                            BleBadgeChip(
                                label = "0x${BleGattFormatter.shortUuid(uuid)}",
                                color = BluetoothCyan,
                                bg = BluetoothCyanDeep
                            )
                        }
                    if (!device.isConnectable) {
                        BleBadgeChip(label = "Beacon", color = TextMuted, bg = ChassisElevated)
                    }
                }

                Spacer(Modifier.width(8.dp))

                Button(
                    onClick = onInspect,
                    enabled = device.isConnectable || isActiveGatt,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isActiveGatt) ChassisElevated else BluetoothCyan,
                        contentColor = if (isActiveGatt) TextPrimary else ObsidianBg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ble_inspect_button")
                ) {
                    Text(if (isActiveGatt) "Disconnect" else "Inspect GATT")
                }
            }
        }
    }
}

@Composable
private fun BleGattInspectorPanel(
    bleState: BleGattInspectorState,
    expandedServices: Map<String, Boolean>,
    onToggleService: (String) -> Unit,
    onRefreshRssi: () -> Unit,
    onReadCharacteristic: (serviceUuid: String, charUuid: String, instanceId: Int) -> Unit,
    onToggleNotify: (serviceUuid: String, charUuid: String, instanceId: Int, enable: Boolean) -> Unit,
    onToggleAutoSubscribeHid: (Boolean) -> Unit,
    onClearReportStream: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ble_gatt_inspector_panel")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ble_gatt_inspector_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = BluetoothCyan
                    )
                    Text(
                        text = "${bleState.connectedName ?: "Target"} (${bleState.connectedAddress ?: "--"}) • ${bleState.phase.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                IconButton(
                    onClick = onRefreshRssi,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ble_refresh_rssi_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh remote BLE RSSI",
                        tint = BluetoothCyan
                    )
                }
            }

            // Live Link Metrics Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryMetricPill(
                    label = "LIVE RSSI",
                    value = bleState.liveRssi?.let { "$it dBm" } ?: "--",
                    accent = AcidLime,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricPill(
                    label = "ATT MTU",
                    value = "${bleState.negotiatedMtu}B",
                    accent = BluetoothCyan,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricPill(
                    label = "PHY",
                    value = bleState.activePhyLabel,
                    accent = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricPill(
                    label = "SERVICES",
                    value = "${bleState.services.size}",
                    accent = AcidLime,
                    modifier = Modifier.weight(1f)
                )
            }

            // Auto-subscribe HID switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Subscribe HID 0x2A4D Reports",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Writes CCCD 0x2902 upon discovery to stream live gamepad inputs",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                Switch(
                    checked = bleState.autoSubscribeHid,
                    onCheckedChange = onToggleAutoSubscribeHid,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = AcidLime
                    ),
                    modifier = Modifier.testTag("switch_ble_auto_subscribe_hid")
                )
            }

            // Discovered GATT Service Tree
            if (bleState.services.isNotEmpty()) {
                Text(
                    text = "DISCOVERED GATT SERVICES (${bleState.services.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    bleState.services.forEach { service ->
                        val key = "${service.uuid}_${service.instanceId}"
                        val isExpanded = expandedServices[key] ?: (service.uuid == BleGattFormatter.UUID_16_HID_SERVICE)
                        GattServiceCard(
                            service = service,
                            expanded = isExpanded,
                            onToggleExpand = { onToggleService(key) },
                            onReadCharacteristic = { ch ->
                                onReadCharacteristic(service.uuid, ch.uuid, ch.instanceId)
                            },
                            onToggleNotify = { ch, enable ->
                                onToggleNotify(service.uuid, ch.uuid, ch.instanceId, enable)
                            }
                        )
                    }
                }
            }

            // Live HID & GATT Notification Stream
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = AcidLime,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "LIVE HID & NOTIFY STREAM (${bleState.hidReportStream.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = AcidLime
                    )
                }
                IconButton(
                    onClick = onClearReportStream,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ble_clear_hid_stream_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CleaningServices,
                        contentDescription = "Clear BLE HID stream",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (bleState.hidReportStream.isEmpty()) {
                Surface(
                    color = ChassisDark,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TitaniumBorder)
                ) {
                    Text(
                        text = "Enable Notify on any HID Report (0x2A4D) or GATT characteristic to capture live reports.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    bleState.hidReportStream.take(10).forEach { entry ->
                        Surface(
                            color = ChassisDark,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${entry.characteristicName} (${entry.byteCount}B)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BluetoothCyan
                                    )
                                    Text(
                                        text = entry.timestamp,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                Text(
                                    text = entry.decodedSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AcidLime
                                )
                                Text(
                                    text = entry.hexPayload,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GattServiceCard(
    service: BleGattServiceItem,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onReadCharacteristic: (BleGattCharacteristicItem) -> Unit,
    onToggleNotify: (BleGattCharacteristicItem, Boolean) -> Unit
) {
    val isHid = service.uuid == BleGattFormatter.UUID_16_HID_SERVICE
    Surface(
        color = ChassisDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isHid) AcidLime.copy(alpha = 0.5f) else TitaniumBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = service.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isHid) AcidLime else TextPrimary
                    )
                    Text(
                        text = "0x${BleGattFormatter.shortUuid(service.uuid)} • ${service.characteristics.size} char(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse service" else "Expand service",
                    tint = TextSecondary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    service.characteristics.forEach { ch ->
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TitaniumBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ch.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = TextPrimary
                                        )
                                        val props = buildList {
                                            if (ch.canRead) add("READ")
                                            if (ch.canWrite) add("WRITE")
                                            if (ch.canNotify) add("NOTIFY")
                                            if (ch.canIndicate) add("INDICATE")
                                        }.joinToString(" • ")
                                        Text(
                                            text = "0x${BleGattFormatter.shortUuid(ch.uuid)} • $props",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (ch.canRead) {
                                            OutlinedButton(
                                                onClick = { onReadCharacteristic(ch) },
                                                border = BorderStroke(1.dp, TitaniumBorder),
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text("Read", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                            }
                                        }
                                        if (ch.canNotify || ch.canIndicate) {
                                            OutlinedButton(
                                                onClick = { onToggleNotify(ch, !ch.isNotifying) },
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (ch.isNotifying) AcidLime else BluetoothCyan
                                                ),
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text(
                                                    text = if (ch.isNotifying) "Live" else "Notify",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (ch.isNotifying) AcidLime else BluetoothCyan
                                                )
                                            }
                                        }
                                    }
                                }

                                if (ch.lastDecodedText.isNotBlank() || ch.lastHexValue.isNotBlank()) {
                                    Text(
                                        text = "${ch.lastDecodedText} (${ch.lastUpdatedLabel})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AcidLime
                                    )
                                    if (ch.lastHexValue.isNotBlank()) {
                                        Text(
                                            text = ch.lastHexValue,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = ChassisDark,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BleBadgeChip(label: String, color: Color, bg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

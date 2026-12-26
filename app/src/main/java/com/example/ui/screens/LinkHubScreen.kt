package com.example.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hardware.BtLinkPhase
import com.example.hardware.UsbReconnectionState
import com.example.model.BleScanFilter
import com.example.model.BluetoothTransportMode
import com.example.model.UsbBridgeDirection
import com.example.model.UsbBridgeProtocol
import com.example.ui.components.BlePeripheralTelemetryPanel
import com.example.ui.components.BleScannerAndInspectorCard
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
import com.example.viewmodel.ControllerDashboardUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkHubScreen(
    state: ControllerDashboardUiState,
    requiredBtPermissions: Array<String>,
    requiredBleScanPermissions: Array<String>,
    onEnableBt5: () -> Unit,
    onStopBt5: () -> Unit,
    onSelectBtMode: (BluetoothTransportMode) -> Unit,
    onConnectBondedBt: (String) -> Unit,
    onDisconnectBt: () -> Unit,
    onRefreshBlePhy: () -> Unit,
    onNotifyBleBattery: () -> Unit,
    onStartBleScan: () -> Unit,
    onStopBleScan: () -> Unit,
    onSelectBleFilter: (BleScanFilter) -> Unit,
    onInspectBleDevice: (String) -> Unit,
    onDisconnectBleGatt: () -> Unit,
    onRefreshBleRssi: () -> Unit,
    onReadBleCharacteristic: (String, String, Int) -> Unit,
    onToggleBleNotify: (String, String, Int, Boolean) -> Unit,
    onToggleBleAutoSubscribeHid: (Boolean) -> Unit,
    onClearBleHidStream: () -> Unit,
    onRefreshHardware: () -> Unit,
    onLinkUsb: (String) -> Unit,
    onUnlinkUsb: () -> Unit,
    onRetryUsbReconnect: () -> Unit,
    onDismissUsbDisconnect: () -> Unit,
    onSetBaudRate: (Int) -> Unit,
    onToggleAutoLinkUsb: (Boolean) -> Unit,
    onToggleBridgeUsbToBt: (Boolean) -> Unit,
    onTestRumble: () -> Unit,
    onSetUsbBridgeDirection: (UsbBridgeDirection) -> Unit = {},
    onSetUsbBridgeProtocol: (UsbBridgeProtocol) -> Unit = {},
    onToggleUsbBridgePaused: (Boolean) -> Unit = {},
    onSendUsbBridgeTestFrame: () -> Unit = {},
    onResetUsbBridgeCounters: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshHardware()
        onEnableBt5()
    }

    val bleScanPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshHardware()
        onStartBleScan()
    }

    val btEnableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshHardware()
        onEnableBt5()
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshHardware()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (state.settings.wallpaperSkin.applyAppWide) {
                    androidx.compose.ui.graphics.Color.Transparent
                } else {
                    ObsidianBg
                }
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Banner with Xbox 360 S Hardware Art
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_xbox360s_setup),
                            contentDescription = "Xbox 360 S wireless and wired hardware setup",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            ObsidianBg.copy(alpha = 0.2f),
                                            ObsidianBg.copy(alpha = 0.92f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = XboxEmeraldDeep.copy(alpha = 0.9f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WifiOff,
                                        contentDescription = null,
                                        tint = AcidLime,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "ZERO INTERNET • NO ADAPTER NEEDED FOR PC & MOBILE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AcidLime
                                    )
                                }
                            }
                            Text(
                                text = "Plug & Play Link Hub",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Pair over Bluetooth 5.0 directly with PCs & phones, or plug into Xbox 360 S over USB OTG.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Bluetooth 5.0 Direct Wireless Pairing Card
            item {
                val bt = state.bluetoothStatus
                val isBtActive = bt.hidRegistered || bt.bleHogpAdvertising || bt.phase == BtLinkPhase.CONNECTED

                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (bt.phase == BtLinkPhase.CONNECTED) BluetoothCyan else TitaniumBorder
                    ),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                                            imageVector = when (bt.phase) {
                                                BtLinkPhase.CONNECTED -> Icons.Rounded.BluetoothConnected
                                                BtLinkPhase.READY_ADVERTISING -> Icons.AutoMirrored.Rounded.BluetoothSearching
                                                else -> Icons.Rounded.Bluetooth
                                            },
                                            contentDescription = "Bluetooth 5.0 controller status",
                                            tint = BluetoothCyan
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Bluetooth 5.0 Wireless Controller",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = bt.statusNote,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }

                            IconButton(
                                onClick = onRefreshHardware,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("refresh_bt_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh Bluetooth devices",
                                    tint = TextSecondary
                                )
                            }
                        }

                        // Real BT 5.0 Capability Chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CapabilityChip(
                                label = "HID Gamepad",
                                supported = bt.capabilities.hidDeviceProfileSupported,
                                active = bt.hidRegistered
                            )
                            CapabilityChip(
                                label = "BT 5.0 2M PHY",
                                supported = bt.capabilities.le2MPhySupported,
                                active = bt.ble2MPhyActive
                            )
                            CapabilityChip(
                                label = "BLE HOGP",
                                supported = bt.capabilities.leSupported,
                                active = bt.bleHogpAdvertising
                            )
                            CapabilityChip(
                                label = "Coded Long-Range",
                                supported = bt.capabilities.leCodedPhySupported,
                                active = false
                            )
                        }

                        // Transport Mode Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "BLUETOOTH TRANSPORT MODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BluetoothTransportMode.entries.forEach { mode ->
                                    val selected = state.settings.bluetoothMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectBtMode(mode) },
                                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BluetoothCyanDeep,
                                            selectedLabelColor = BluetoothCyan
                                        ),
                                        modifier = Modifier.testTag("bt_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        // Primary BT Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    when {
                                        !bt.hasPermissions && requiredBtPermissions.isNotEmpty() -> {
                                            btPermLauncher.launch(requiredBtPermissions)
                                        }
                                        !bt.capabilities.bluetoothEnabled -> {
                                            btEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                        }
                                        isBtActive -> onStopBt5()
                                        else -> onEnableBt5()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isBtActive) ChassisElevated else BluetoothCyan,
                                    contentColor = if (isBtActive) TextPrimary else ObsidianBg
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("bt_primary_action_button")
                            ) {
                                Icon(
                                    imageVector = if (isBtActive) Icons.Rounded.LinkOff else Icons.Rounded.Bluetooth,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        !bt.hasPermissions -> "Grant Bluetooth"
                                        !bt.capabilities.bluetoothEnabled -> "Turn On Bluetooth"
                                        isBtActive -> "Stop BT Link"
                                        else -> "Enable BT 5.0 Link"
                                    }
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (!bt.hasPermissions && requiredBtPermissions.isNotEmpty()) {
                                        btPermLauncher.launch(requiredBtPermissions)
                                    } else {
                                        val discIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                                            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 180)
                                        }
                                        discoverableLauncher.launch(discIntent)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, TitaniumBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("bt_discoverable_button")
                            ) {
                                Text("Pair Mode", color = TextPrimary)
                            }
                        }

                        // Live BLE Peripheral HOGP Telemetry Strip
                        if (isBtActive || bt.peripheralTelemetry.txInputPackets > 0L || bt.peripheralTelemetry.connectedClients.isNotEmpty()) {
                            BlePeripheralTelemetryPanel(
                                telemetry = bt.peripheralTelemetry,
                                onRefreshPhy = onRefreshBlePhy,
                                onNotifyBattery = onNotifyBleBattery
                            )
                        }

                        // Connected Host Banner or Bonded Hosts List
                        if (bt.connectedHostName != null) {
                            Surface(
                                color = BluetoothCyanDeep.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Connected: ${bt.connectedHostName}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "${bt.connectedHostAddress ?: ""} • ${bt.txPacketCount} packets sent",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BluetoothCyan
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton(
                                            onClick = onTestRumble,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("test_rumble_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Vibration,
                                                contentDescription = "Test haptic rumble",
                                                tint = AcidLime
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = onDisconnectBt,
                                            border = BorderStroke(1.dp, BluetoothCyan),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("Unlink", color = TextPrimary)
                                        }
                                    }
                                }
                            }
                        }

                        // Paired PCs & Phones
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PAIRED PCs & MOBILE DEVICES (${bt.bondedHosts.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Text(
                                text = "Open BT Settings",
                                style = MaterialTheme.typography.labelMedium,
                                color = BluetoothCyan,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("open_bt_settings_button")
                            )
                        }

                        if (bt.bondedHosts.isEmpty()) {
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
                                        imageVector = Icons.Rounded.SettingsBluetooth,
                                        contentDescription = null,
                                        tint = TextMuted
                                    )
                                    Text(
                                        text = "Tap Pair Mode above, then select this phone from your PC, Steam Deck, or mobile Bluetooth menu.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                bt.bondedHosts.forEach { host ->
                                    Surface(
                                        color = ObsidianSurface,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (host.isConnected) BluetoothCyan else TitaniumBorder
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = host.name,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Medium,
                                                    color = TextPrimary
                                                )
                                                Text(
                                                    text = host.address,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextMuted
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    if (host.isConnected) onDisconnectBt()
                                                    else onConnectBondedBt(host.address)
                                                },
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (host.isConnected) BluetoothCyan else TitaniumBorder
                                                ),
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text(
                                                    text = if (host.isConnected) "Linked" else "Connect",
                                                    color = if (host.isConnected) BluetoothCyan else TextPrimary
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

            // Dedicated BLE Scanner Card + Live GATT Service & HID Report Inspector
            item {
                val bleState = state.bleInspectorState
                BleScannerAndInspectorCard(
                    bleState = bleState,
                    onRequestPermissionsOrEnableBt = {
                        when {
                            !bleState.hasScanPermission && requiredBleScanPermissions.isNotEmpty() -> {
                                bleScanPermLauncher.launch(requiredBleScanPermissions)
                            }
                            !bleState.bluetoothEnabled -> {
                                btEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                            }
                            else -> onStartBleScan()
                        }
                    },
                    onStartScan = onStartBleScan,
                    onStopScan = onStopBleScan,
                    onSelectFilter = onSelectBleFilter,
                    onInspectDevice = onInspectBleDevice,
                    onDisconnectGatt = onDisconnectBleGatt,
                    onRefreshRssi = onRefreshBleRssi,
                    onReadCharacteristic = onReadBleCharacteristic,
                    onToggleNotify = onToggleBleNotify,
                    onToggleAutoSubscribeHid = onToggleBleAutoSubscribeHid,
                    onClearReportStream = onClearBleHidStream
                )
            }

            // USB OTG Plug-and-Play Xbox 360 S Card
            item {
                val usb = state.usbStatus
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (usb.linkedDeviceName != null) AcidLime else TitaniumBorder
                    ),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                                    color = XboxEmeraldDeep,
                                    shape = CircleShape,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Cable,
                                            contentDescription = "USB OTG XInput Link",
                                            tint = AcidLime
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "USB OTG • Xbox 360 S Bridge",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = usb.statusNote,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }

                            IconButton(
                                onClick = onRefreshHardware,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("refresh_usb_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Rescan USB OTG devices",
                                    tint = TextSecondary
                                )
                            }
                        }

                        // Auto-Reconnect Listener Banner when a USB controller disconnects mid-session
                        val session = usb.disconnectedSession
                        if (session != null &&
                            (usb.reconnectionState == UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT ||
                                usb.reconnectionState == UsbReconnectionState.RECONNECTING)
                        ) {
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (usb.reconnectionState == UsbReconnectionState.RECONNECTING) {
                                        AmberSignal
                                    } else {
                                        CrimsonAlert
                                    }
                                ),
                                modifier = Modifier.testTag("usb_reconnect_banner")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LinkOff,
                                            contentDescription = null,
                                            tint = AmberSignal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (usb.reconnectionState == UsbReconnectionState.RECONNECTING) {
                                                    "Reconnecting ${session.productName}..."
                                                } else {
                                                    "Auto-Reconnect Listener Active"
                                                },
                                                style = MaterialTheme.typography.titleMedium,
                                                color = AmberSignal
                                            )
                                            Text(
                                                text = "${session.driverKind.label} • Poll #${session.attemptCount} • Plug cable back in to resume",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = onRetryUsbReconnect,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = AcidLime,
                                                contentColor = ObsidianBg
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .testTag("linkhub_usb_retry_button")
                                        ) {
                                            Text("Retry Now")
                                        }
                                        OutlinedButton(
                                            onClick = onDismissUsbDisconnect,
                                            border = BorderStroke(1.dp, TitaniumBorder),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("linkhub_usb_stop_reconnect_button")
                                        ) {
                                            Text("Stop", color = TextPrimary)
                                        }
                                    }
                                }
                            }
                        }

                        // Auto-Link & Bridge Switches
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Link on USB Plug-In",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Instant plug-and-play handshake without console settings",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = state.settings.autoLinkUsb,
                                onCheckedChange = onToggleAutoLinkUsb,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianBg,
                                    checkedTrackColor = AcidLime
                                ),
                                modifier = Modifier.testTag("switch_auto_link_usb")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Forward Wired 360 S -> Bluetooth 5.0",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Plug a wired Xbox 360 S pad via OTG and relay wirelessly",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            }
                            Switch(
                                checked = state.settings.bridgeUsbToBluetooth,
                                onCheckedChange = onToggleBridgeUsbToBt,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianBg,
                                    checkedTrackColor = BluetoothCyan
                                ),
                                modifier = Modifier.testTag("switch_bridge_usb_bt")
                            )
                        }

                        // Baud Rate Selector for USB-XInput Serial Bridges
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "USB BRIDGE BAUD RATE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(115200, 921600, 1000000).forEach { baud ->
                                    FilterChip(
                                        selected = state.settings.usbBaudRate == baud,
                                        onClick = { onSetBaudRate(baud) },
                                        label = {
                                            Text(
                                                text = if (baud == 1000000) "1M bps" else "${baud / 1000}k",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = XboxEmeraldDeep,
                                            selectedLabelColor = AcidLime
                                        ),
                                        modifier = Modifier.testTag("usb_baud_$baud")
                                    )
                                }
                            }
                        }

                        // USB Input Bridge Routing, Protocol & Live Stream Inspector
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                when {
                                    usb.bridgePaused -> AmberSignal.copy(alpha = 0.7f)
                                    usb.linkedDeviceName != null -> AcidLime.copy(alpha = 0.55f)
                                    else -> TitaniumBorder
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.usb_bridge_section_title),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AcidLime
                                    )
                                    Surface(
                                        color = when {
                                            usb.bridgePaused -> AmberSignal.copy(alpha = 0.16f)
                                            usb.linkedDeviceName != null -> XboxEmeraldDeep
                                            else -> ChassisElevated
                                        },
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            when {
                                                usb.bridgePaused -> AmberSignal
                                                usb.linkedDeviceName != null -> AcidLime
                                                else -> TitaniumBorder
                                            }
                                        )
                                    ) {
                                        Text(
                                            text = when {
                                                usb.bridgePaused -> "PAUSED"
                                                usb.linkedDeviceName != null -> "ACTIVE"
                                                else -> "STANDBY"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                usb.bridgePaused -> AmberSignal
                                                usb.linkedDeviceName != null -> AcidLime
                                                else -> TextSecondary
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "BRIDGE DIRECTION",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        UsbBridgeDirection.entries.forEach { dir ->
                                            FilterChip(
                                                selected = usb.bridgeDirection == dir,
                                                onClick = { onSetUsbBridgeDirection(dir) },
                                                label = {
                                                    Text(
                                                        text = dir.label,
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = XboxEmeraldDeep,
                                                    selectedLabelColor = AcidLime
                                                ),
                                                modifier = Modifier.testTag("usb_bridge_dir_${dir.name.lowercase()}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = usb.bridgeDirection.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "WIRE PROTOCOL",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        UsbBridgeProtocol.entries.forEach { proto ->
                                            FilterChip(
                                                selected = usb.bridgeProtocol == proto,
                                                onClick = { onSetUsbBridgeProtocol(proto) },
                                                label = {
                                                    Text(
                                                        text = proto.label,
                                                        style = MaterialTheme.typography.labelMedium
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = BluetoothCyanDeep,
                                                    selectedLabelColor = BluetoothCyan
                                                ),
                                                modifier = Modifier.testTag("usb_bridge_proto_${proto.name.lowercase()}")
                                            )
                                        }
                                    }
                                }

                                // Live Endpoint & Stream Counters
                                Surface(
                                    color = ChassisDark,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, TitaniumBorder)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Endpoint: ${usb.activeInterfaceInfo}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BluetoothCyan,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            BridgeStatItem(
                                                label = "RX FRAMES",
                                                value = "${usb.rxValidFrames} (${usb.rxPacketCount} pkts)",
                                                valueColor = AcidLime,
                                                modifier = Modifier.weight(1f)
                                            )
                                            BridgeStatItem(
                                                label = "TX PACKETS",
                                                value = "${usb.txPacketCount}",
                                                valueColor = BluetoothCyan,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            BridgeStatItem(
                                                label = "CRC ERRORS",
                                                value = "${usb.rxChecksumErrors}",
                                                valueColor = if (usb.rxChecksumErrors > 0L) CrimsonAlert else TextPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            BridgeStatItem(
                                                label = "BYTES TX / RX",
                                                value = "${usb.bytesSent}B / ${usb.bytesReceived}B",
                                                valueColor = TextPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (usb.lastRxHex.isNotEmpty() || usb.lastTxHex.isNotEmpty()) {
                                            Text(
                                                text = "RX HEX: ${usb.lastRxHex.ifEmpty { "—" }}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = AcidLime,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "TX HEX: ${usb.lastTxHex.ifEmpty { "—" }}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = BluetoothCyan,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onToggleUsbBridgePaused(!usb.bridgePaused) },
                                        border = BorderStroke(
                                            1.dp,
                                            if (usb.bridgePaused) AmberSignal else TitaniumBorder
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("usb_bridge_pause_button")
                                    ) {
                                        Icon(
                                            imageVector = if (usb.bridgePaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                            contentDescription = null,
                                            tint = if (usb.bridgePaused) AmberSignal else TextPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(
                                                if (usb.bridgePaused) R.string.usb_bridge_resume else R.string.usb_bridge_pause
                                            ),
                                            color = if (usb.bridgePaused) AmberSignal else TextPrimary
                                        )
                                    }

                                    Button(
                                        onClick = onSendUsbBridgeTestFrame,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = XboxEmeraldDeep,
                                            contentColor = AcidLime
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("usb_bridge_test_tx_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.usb_bridge_probe_tx))
                                    }

                                    IconButton(
                                        onClick = onResetUsbBridgeCounters,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("usb_bridge_reset_stats_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.RestartAlt,
                                            contentDescription = stringResource(R.string.usb_bridge_reset_stats),
                                            tint = TextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        if (usb.devices.isEmpty()) {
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
                                        imageVector = Icons.Rounded.SportsEsports,
                                        contentDescription = null,
                                        tint = TextMuted
                                    )
                                    Text(
                                        text = "No USB OTG cable detected. Plug an Xbox 360 S wired controller or USB-XInput bridge adapter to auto-detect.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                usb.devices.forEach { dev ->
                                    Surface(
                                        color = ObsidianSurface,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, if (dev.isLinked) AcidLime else TitaniumBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = dev.productName,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Medium,
                                                    color = TextPrimary
                                                )
                                                Text(
                                                    text = "${dev.driverKind.label} • VID %04X PID %04X • %d intf".format(
                                                        dev.vendorId,
                                                        dev.productId,
                                                        dev.interfaceCount
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = AcidLime
                                                )
                                                Text(
                                                    text = dev.permissionState.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (dev.hasPermission) BluetoothCyan else AmberSignal
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (dev.isLinked && dev.driverKind.isXbox360Controller) {
                                                    IconButton(
                                                        onClick = onTestRumble,
                                                        modifier = Modifier
                                                            .minimumInteractiveComponentSize()
                                                            .testTag("usb_test_rumble_button")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Vibration,
                                                            contentDescription = "Test Xbox 360 controller rumble",
                                                            tint = AcidLime
                                                        )
                                                    }
                                                }
                                                Button(
                                                    onClick = {
                                                        if (dev.isLinked) onUnlinkUsb() else onLinkUsb(dev.deviceName)
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = if (dev.isLinked) ChassisElevated else AcidLime,
                                                        contentColor = if (dev.isLinked) TextPrimary else ObsidianBg
                                                    ),
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("usb_link_action_button")
                                                ) {
                                                    Text(
                                                        when {
                                                            dev.isLinked -> "Unlink"
                                                            dev.hasPermission -> "Link USB"
                                                            else -> "Grant & Link"
                                                        }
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

            // Local Physical Gamepad Detection Card
            if (state.physicalGamepads.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, TitaniumBorder),
                        colors = CardDefaults.cardColors(containerColor = ChassisDark)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "PHYSICAL CONTROLLERS FORWARDING TO LINK",
                                style = MaterialTheme.typography.labelSmall,
                                color = AcidLime
                            )
                            state.physicalGamepads.forEach { pad ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = pad.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "%04X:%04X".format(pad.vendorId, pad.productId),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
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

@Composable
private fun CapabilityChip(
    label: String,
    supported: Boolean,
    active: Boolean
) {
    val bg = when {
        active -> XboxEmeraldDeep
        supported -> ChassisElevated
        else -> ObsidianSurface
    }
    val fg = when {
        active -> AcidLime
        supported -> TextPrimary
        else -> TextMuted
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (active) AcidLime else TitaniumBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (active || supported) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = if (active) AcidLime else AmberSignal,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg
            )
        }
    }
}

@Composable
private fun BridgeStatItem(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}

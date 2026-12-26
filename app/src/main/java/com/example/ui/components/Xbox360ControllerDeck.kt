package com.example.ui.components

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ControllerProfile
import com.example.model.PairingPulseState
import com.example.model.XboxButton
import com.example.ui.theme.AcidLime
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.BluetoothCyan
import com.example.ui.theme.BluetoothCyanDeep
import com.example.ui.theme.BrushedMetal
import com.example.ui.theme.ChassisDark
import com.example.ui.theme.ChassisElevated
import com.example.ui.theme.JewelAmberY
import com.example.ui.theme.JewelBlueX
import com.example.ui.theme.JewelGreenA
import com.example.ui.theme.JewelRedB
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RingGlow
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TitaniumBorder
import com.example.ui.theme.XboxEmerald
import com.example.ui.theme.XboxEmeraldDeep
import com.example.viewmodel.ActiveLinkBadge
import com.example.viewmodel.ControllerDashboardUiState
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun Xbox360ControllerDeck(
    state: ControllerDashboardUiState,
    isLandscapeLocked: Boolean,
    onToggleLandscape: () -> Unit,
    onOpenLinkHub: () -> Unit,
    onSelectPreset: (ControllerProfile) -> Unit = {},
    onButtonChange: (XboxButton, Boolean) -> Unit,
    onToggleSticky: (XboxButton) -> Unit,
    onLeftStickChange: (Float, Float) -> Unit,
    onRightStickChange: (Float, Float) -> Unit,
    onTriggerChange: (left: Float?, right: Float?) -> Unit,
    onDpadChange: (up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit,
    onSelectWallpaperSkin: (String) -> Unit = {},
    onImportCustomWallpaperUri: (Uri) -> Unit = {},
    onClearCustomWallpaper: () -> Unit = {},
    onUpdateWallpaperDim: (Float) -> Unit = {},
    onUpdateChassisOpacity: (Float) -> Unit = {},
    onSetWallpaperAppWide: (Boolean) -> Unit = {},
    requiredBtPermissions: Array<String> = emptyArray(),
    onRefreshHardware: () -> Unit = {},
    onStartPairing: (Int) -> Unit = {},
    onCancelPairing: () -> Unit = {},
    onDiscoverableResult: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showWallpaperDialog by remember { mutableStateOf(false) }
    val skinSettings = state.settings.wallpaperSkin
    val bt = state.bluetoothStatus
    val currentBtEnabled by rememberUpdatedState(bt.capabilities.bluetoothEnabled)
    val isPairingActive = bt.isPairingDiscoverable || state.activeLinkBadge == ActiveLinkBadge.BLUETOOTH_ADVERTISING

    val discoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode > 0) {
            onDiscoverableResult(result.resultCode)
        } else {
            onDiscoverableResult(0)
        }
    }

    val launchPairingFlow = {
        onStartPairing(PairingPulseState.DEFAULT_PAIRING_DURATION_SECONDS)
        val discIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(
                BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,
                PairingPulseState.DEFAULT_PAIRING_DURATION_SECONDS
            )
        }
        runCatching { discoverableLauncher.launch(discIntent) }
            .onFailure { onDiscoverableResult(0) }
    }

    val btEnableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        onRefreshHardware()
        if (currentBtEnabled || result.resultCode == android.app.Activity.RESULT_OK) {
            launchPairingFlow()
        }
    }

    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        onRefreshHardware()
        val allGranted = grants.values.all { it }
        if (allGranted) {
            if (!currentBtEnabled) {
                runCatching { btEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            } else {
                launchPairingFlow()
            }
        }
    }

    val onPairButtonTap: () -> Unit = {
        when {
            isPairingActive -> onCancelPairing()
            !bt.hasPermissions && requiredBtPermissions.isNotEmpty() -> {
                runCatching { btPermLauncher.launch(requiredBtPermissions) }
            }
            !bt.capabilities.bluetoothEnabled -> {
                runCatching { btEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            }
            else -> launchPairingFlow()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (!skinSettings.applyAppWide) {
            WallpaperSkinBackdrop(
                skinSettings = skinSettings,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Slim Top Telemetry HUD
            ControllerTopTelemetryHud(
                state = state,
                isLandscapeLocked = isLandscapeLocked,
                onToggleLandscape = onToggleLandscape,
                onOpenLinkHub = onOpenLinkHub,
                onOpenWallpaperPicker = { showWallpaperDialog = true },
                onSelectPreset = onSelectPreset
            )

            // Adaptive Ergonomic Controller Surface
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val isWideLayout = maxWidth > maxHeight * 1.1f
                if (isWideLayout) {
                    LandscapeXbox360Layout(
                        state = state,
                        chassisAlpha = skinSettings.chassisOpacity,
                        onButtonChange = onButtonChange,
                        onToggleSticky = onToggleSticky,
                        onLeftStickChange = onLeftStickChange,
                        onRightStickChange = onRightStickChange,
                        onTriggerChange = onTriggerChange,
                        onDpadChange = onDpadChange,
                        onPairClick = onPairButtonTap
                    )
                } else {
                    PortraitXbox360Layout(
                        state = state,
                        chassisAlpha = skinSettings.chassisOpacity,
                        onButtonChange = onButtonChange,
                        onToggleSticky = onToggleSticky,
                        onLeftStickChange = onLeftStickChange,
                        onRightStickChange = onRightStickChange,
                        onTriggerChange = onTriggerChange,
                        onDpadChange = onDpadChange,
                        onPairClick = onPairButtonTap
                    )
                }
            }

            // Live Offline Packet Ticker
            AnimatedVisibility(visible = state.settings.showHexTelemetry) {
                PacketTelemetryBar(
                    xinputHex = state.xinputHexPreview,
                    hidHex = state.hidHexPreview,
                    androidKeySummary = state.lastAndroidKeySummary,
                    btPackets = state.bluetoothStatus.txPacketCount,
                    usbPackets = state.usbStatus.txPacketCount
                )
            }
        }
    }

    if (showWallpaperDialog) {
        WallpaperSkinPickerDialog(
            skinSettings = skinSettings,
            onDismiss = { showWallpaperDialog = false },
            onSelectSkin = onSelectWallpaperSkin,
            onPickCustomPhotoUri = onImportCustomWallpaperUri,
            onClearCustomPhoto = onClearCustomWallpaper,
            onUpdateWallpaperDim = onUpdateWallpaperDim,
            onUpdateChassisOpacity = onUpdateChassisOpacity,
            onSetWallpaperAppWide = onSetWallpaperAppWide
        )
    }
}

@Composable
private fun ControllerTopTelemetryHud(
    state: ControllerDashboardUiState,
    isLandscapeLocked: Boolean,
    onToggleLandscape: () -> Unit,
    onOpenLinkHub: () -> Unit,
    onOpenWallpaperPicker: () -> Unit,
    onSelectPreset: (ControllerProfile) -> Unit
) {
    var showPresetMenu by remember { mutableStateOf(false) }
    val (badgeColor, badgeBg, badgeText, badgeIcon) = when (state.activeLinkBadge) {
        ActiveLinkBadge.BLUETOOTH_CONNECTED -> Quad(
            BluetoothCyan,
            BluetoothCyanDeep,
            "BT 5.0 • ${state.bluetoothStatus.connectedHostName ?: "Linked"}",
            Icons.Rounded.Bluetooth
        )
        ActiveLinkBadge.USB_LINKED -> Quad(
            AcidLime,
            XboxEmeraldDeep,
            "USB OTG • ${state.usbStatus.linkedDeviceName ?: "Linked"}",
            Icons.Rounded.Cable
        )
        ActiveLinkBadge.BLUETOOTH_ADVERTISING -> {
            val sec = state.bluetoothStatus.pairingSecondsRemaining
            val pairingLabel = if (state.bluetoothStatus.isPairingDiscoverable && sec > 0) {
                "Pairing • ${sec}s Left"
            } else {
                "BT 5.0 Advertising • Ready to Pair"
            }
            Quad(
                if (state.bluetoothStatus.isPairingDiscoverable) AcidLime else AmberSignal,
                if (state.bluetoothStatus.isPairingDiscoverable) XboxEmeraldDeep else Color(0xFF332408),
                pairingLabel,
                Icons.AutoMirrored.Rounded.BluetoothSearching
            )
        }
        ActiveLinkBadge.STANDBY_OFFLINE -> Quad(
            TextSecondary,
            ChassisDark,
            "Offline Standby • Tap to Link",
            Icons.Rounded.SportsEsports
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("link_status_pill")
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenLinkHub),
            color = badgeBg,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = "Active link status",
                    tint = badgeColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = ObsidianBg.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = "Offline mode",
                            tint = AcidLime,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "P${state.settings.playerSlot}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AcidLime
                        )
                    }
                }
            }
        }

        // Quick Game Profile Switcher Button with Dropdown
        Box {
            Surface(
                color = ChassisDark,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.6f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("quick_preset_switcher_button")
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showPresetMenu = true }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Switch game profile",
                        tint = AcidLime,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = state.settings.activeProfile.name.substringBefore(" ("),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        maxLines = 1
                    )
                }
            }

            val allProfiles = ControllerProfile.Presets + state.settings.savedPresets
            DropdownMenu(
                expanded = showPresetMenu,
                onDismissRequest = { showPresetMenu = false },
                modifier = Modifier.background(ChassisDark)
            ) {
                Text(
                    text = "QUICK SWITCH GAME PRESET",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
                allProfiles.forEach { p ->
                    val isCurrent = p.id == state.settings.activeProfile.id
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) AcidLime else TextPrimary
                                    )
                                    Text(
                                        text = "${p.gameGenre} • ${p.curve.name}${if (p.customKeyRemap.isNotEmpty()) " • ${p.customKeyRemap.size} Keys" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                if (isCurrent) {
                                    Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = AcidLime)
                                }
                            }
                        },
                        onClick = {
                            onSelectPreset(p)
                            showPresetMenu = false
                        },
                        modifier = Modifier.testTag("menu_preset_${p.id}")
                    )
                }
            }
        }

        Surface(
            color = ChassisDark,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                1.dp,
                if (state.settings.wallpaperSkin.skinId != com.example.model.WallpaperSkinCatalog.DEFAULT_SKIN_ID) {
                    BluetoothCyan
                } else {
                    TitaniumBorder
                }
            )
        ) {
            IconButton(
                onClick = onOpenWallpaperPicker,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("controller_wallpaper_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wallpaper,
                    contentDescription = "Choose wallpaper skin",
                    tint = if (state.settings.wallpaperSkin.skinId != com.example.model.WallpaperSkinCatalog.DEFAULT_SKIN_ID) {
                        BluetoothCyan
                    } else {
                        TextSecondary
                    }
                )
            }
        }

        Surface(
            color = ChassisDark,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, if (isLandscapeLocked) AcidLime else TitaniumBorder)
        ) {
            IconButton(
                onClick = onToggleLandscape,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("orientation_lock_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ScreenRotation,
                    contentDescription = if (isLandscapeLocked) "Unlock portrait orientation" else "Lock landscape controller mode",
                    tint = if (isLandscapeLocked) AcidLime else TextSecondary
                )
            }
        }
    }
}

@Composable
private fun LandscapeXbox360Layout(
    state: ControllerDashboardUiState,
    chassisAlpha: Float,
    onButtonChange: (XboxButton, Boolean) -> Unit,
    onToggleSticky: (XboxButton) -> Unit,
    onLeftStickChange: (Float, Float) -> Unit,
    onRightStickChange: (Float, Float) -> Unit,
    onTriggerChange: (left: Float?, right: Float?) -> Unit,
    onDpadChange: (up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit,
    onPairClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ChassisDark.copy(alpha = chassisAlpha.coerceIn(0.35f, 0.94f)),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Shoulder Row: LT/LB   Guide   RB/RT
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnalogTriggerPaddle(
                        label = "LT",
                        value = state.tunedInput.leftTrigger,
                        onValueChange = { onTriggerChange(it, null) },
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("trigger_lt")
                    )
                    ShoulderBumperButton(
                        label = "LB",
                        pressed = XboxButton.LB in state.tunedInput.buttons,
                        onPressChange = { onButtonChange(XboxButton.LB, it) },
                        modifier = Modifier
                            .width(86.dp)
                            .testTag("bumper_lb")
                    )
                }

                // Center Pair / Back / Guide Sphere / Start
                GuideConsoleCluster(
                    backPressed = XboxButton.BACK in state.tunedInput.buttons,
                    guidePressed = XboxButton.GUIDE in state.tunedInput.buttons,
                    startPressed = XboxButton.START in state.tunedInput.buttons,
                    playerSlot = state.settings.playerSlot,
                    linkBadge = state.activeLinkBadge,
                    isPairingActive = state.bluetoothStatus.isPairingDiscoverable ||
                        state.activeLinkBadge == ActiveLinkBadge.BLUETOOTH_ADVERTISING,
                    pairingSecondsRemaining = state.bluetoothStatus.pairingSecondsRemaining,
                    onPairClick = onPairClick,
                    onButtonChange = onButtonChange
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShoulderBumperButton(
                        label = "RB",
                        pressed = XboxButton.RB in state.tunedInput.buttons,
                        onPressChange = { onButtonChange(XboxButton.RB, it) },
                        modifier = Modifier
                            .width(86.dp)
                            .testTag("bumper_rb")
                    )
                    AnalogTriggerPaddle(
                        label = "RT",
                        value = state.tunedInput.rightTrigger,
                        onValueChange = { onTriggerChange(null, it) },
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("trigger_rt")
                    )
                }
            }

            // Main Ergonomic Dual-Zone Row (Asymmetric Xbox 360 S Stick/D-Pad & ABXY/R-Stick)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Zone: Upper Left Stick + Lower-Inner D-Pad
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AnalogThumbstick(
                            x = state.rawInput.leftStickX,
                            y = state.rawInput.leftStickY,
                            deadzone = state.settings.activeProfile.deadzone,
                            pressedL3R3 = XboxButton.L3 in state.tunedInput.buttons,
                            accentColor = AcidLime,
                            size = 136.dp,
                            label = "LS",
                            onMove = onLeftStickChange,
                            modifier = Modifier.testTag("left_analog_stick")
                        )
                        StickClickButton(
                            label = "L3",
                            active = XboxButton.L3 in state.rawInput.buttons,
                            onClick = { onToggleSticky(XboxButton.L3) },
                            modifier = Modifier.testTag("button_l3")
                        )
                    }

                    XboxDPad(
                        up = XboxButton.DPAD_UP in state.tunedInput.buttons,
                        down = XboxButton.DPAD_DOWN in state.tunedInput.buttons,
                        left = XboxButton.DPAD_LEFT in state.tunedInput.buttons,
                        right = XboxButton.DPAD_RIGHT in state.tunedInput.buttons,
                        size = 116.dp,
                        onDpadChange = onDpadChange,
                        modifier = Modifier
                            .padding(top = 24.dp)
                            .testTag("dpad_pad")
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Right Zone: Lower-Inner Right Stick + Upper-Outer ABXY Cluster
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.padding(top = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AnalogThumbstick(
                            x = state.rawInput.rightStickX,
                            y = state.rawInput.rightStickY,
                            deadzone = state.settings.activeProfile.deadzone,
                            pressedL3R3 = XboxButton.R3 in state.tunedInput.buttons,
                            accentColor = BluetoothCyan,
                            size = 122.dp,
                            label = "RS",
                            onMove = onRightStickChange,
                            modifier = Modifier.testTag("right_analog_stick")
                        )
                        StickClickButton(
                            label = "R3",
                            active = XboxButton.R3 in state.rawInput.buttons,
                            onClick = { onToggleSticky(XboxButton.R3) },
                            modifier = Modifier.testTag("button_r3")
                        )
                    }

                    AbxyCluster(
                        pressedButtons = state.tunedInput.buttons,
                        turboButtons = state.settings.activeProfile.turboButtons,
                        size = 152.dp,
                        onButtonChange = onButtonChange,
                        modifier = Modifier.testTag("abxy_cluster")
                    )
                }
            }
        }
    }
}

@Composable
private fun PortraitXbox360Layout(
    state: ControllerDashboardUiState,
    chassisAlpha: Float,
    onButtonChange: (XboxButton, Boolean) -> Unit,
    onToggleSticky: (XboxButton) -> Unit,
    onLeftStickChange: (Float, Float) -> Unit,
    onRightStickChange: (Float, Float) -> Unit,
    onTriggerChange: (left: Float?, right: Float?) -> Unit,
    onDpadChange: (up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit,
    onPairClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ChassisDark.copy(alpha = chassisAlpha.coerceIn(0.35f, 0.94f)),
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Triggers & Bumpers
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnalogTriggerPaddle(
                        label = "LT",
                        value = state.tunedInput.leftTrigger,
                        onValueChange = { onTriggerChange(it, null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("trigger_lt")
                    )
                    AnalogTriggerPaddle(
                        label = "RT",
                        value = state.tunedInput.rightTrigger,
                        onValueChange = { onTriggerChange(null, it) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("trigger_rt")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ShoulderBumperButton(
                        label = "LB",
                        pressed = XboxButton.LB in state.tunedInput.buttons,
                        onPressChange = { onButtonChange(XboxButton.LB, it) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bumper_lb")
                    )
                    ShoulderBumperButton(
                        label = "RB",
                        pressed = XboxButton.RB in state.tunedInput.buttons,
                        onPressChange = { onButtonChange(XboxButton.RB, it) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bumper_rb")
                    )
                }
            }

            // Center Xbox Guide Cluster with Top Pair Button
            GuideConsoleCluster(
                backPressed = XboxButton.BACK in state.tunedInput.buttons,
                guidePressed = XboxButton.GUIDE in state.tunedInput.buttons,
                startPressed = XboxButton.START in state.tunedInput.buttons,
                playerSlot = state.settings.playerSlot,
                linkBadge = state.activeLinkBadge,
                isPairingActive = state.bluetoothStatus.isPairingDiscoverable ||
                    state.activeLinkBadge == ActiveLinkBadge.BLUETOOTH_ADVERTISING,
                pairingSecondsRemaining = state.bluetoothStatus.pairingSecondsRemaining,
                onPairClick = onPairClick,
                onButtonChange = onButtonChange
            )

            // Primary Controls Row 1: Left Stick + ABXY
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AnalogThumbstick(
                        x = state.rawInput.leftStickX,
                        y = state.rawInput.leftStickY,
                        deadzone = state.settings.activeProfile.deadzone,
                        pressedL3R3 = XboxButton.L3 in state.tunedInput.buttons,
                        accentColor = AcidLime,
                        size = 132.dp,
                        label = "LS",
                        onMove = onLeftStickChange,
                        modifier = Modifier.testTag("left_analog_stick")
                    )
                    StickClickButton(
                        label = "L3",
                        active = XboxButton.L3 in state.rawInput.buttons,
                        onClick = { onToggleSticky(XboxButton.L3) },
                        modifier = Modifier.testTag("button_l3")
                    )
                }

                AbxyCluster(
                    pressedButtons = state.tunedInput.buttons,
                    turboButtons = state.settings.activeProfile.turboButtons,
                    size = 148.dp,
                    onButtonChange = onButtonChange,
                    modifier = Modifier.testTag("abxy_cluster")
                )
            }

            // Primary Controls Row 2: D-Pad + Right Stick
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                XboxDPad(
                    up = XboxButton.DPAD_UP in state.tunedInput.buttons,
                    down = XboxButton.DPAD_DOWN in state.tunedInput.buttons,
                    left = XboxButton.DPAD_LEFT in state.tunedInput.buttons,
                    right = XboxButton.DPAD_RIGHT in state.tunedInput.buttons,
                    size = 118.dp,
                    onDpadChange = onDpadChange,
                    modifier = Modifier.testTag("dpad_pad")
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AnalogThumbstick(
                        x = state.rawInput.rightStickX,
                        y = state.rawInput.rightStickY,
                        deadzone = state.settings.activeProfile.deadzone,
                        pressedL3R3 = XboxButton.R3 in state.tunedInput.buttons,
                        accentColor = BluetoothCyan,
                        size = 122.dp,
                        label = "RS",
                        onMove = onRightStickChange,
                        modifier = Modifier.testTag("right_analog_stick")
                    )
                    StickClickButton(
                        label = "R3",
                        active = XboxButton.R3 in state.rawInput.buttons,
                        onClick = { onToggleSticky(XboxButton.R3) },
                        modifier = Modifier.testTag("button_r3")
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideConsoleCluster(
    backPressed: Boolean,
    guidePressed: Boolean,
    startPressed: Boolean,
    playerSlot: Int,
    linkBadge: ActiveLinkBadge,
    isPairingActive: Boolean,
    pairingSecondsRemaining: Int,
    onPairClick: () -> Unit,
    onButtonChange: (XboxButton, Boolean) -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "guide_ring")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "guide_alpha"
    )
    val chaseAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "guide_chase_angle"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Authentic top-center Xbox 360 S wireless sync / Pair button
        ControllerPairButton(
            isPairing = isPairingActive,
            secondsRemaining = pairingSecondsRemaining,
            pulseAlpha = pulseAlpha,
            onClick = onPairClick
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TactilePillButton(
                label = "BACK",
                pressed = backPressed,
                onPressChange = { onButtonChange(XboxButton.BACK, it) },
                modifier = Modifier.testTag("button_back")
            )

            // Iconic Xbox 360 S Guide Sphere with 4-quadrant rotating Ring of Light
            val guideScale by animateFloatAsState(
                targetValue = if (guidePressed) 0.90f else 1f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                label = "guide_scale"
            )
            Box(
                modifier = Modifier
                    .size((54 * guideScale).dp)
                    .minimumInteractiveComponentSize()
                    .testTag("button_guide")
                    .semantics { contentDescription = "Xbox 360 Guide button" }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val down = event.changes.any { it.pressed }
                                onButtonChange(XboxButton.GUIDE, down)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Soft radial green halo pulse while pairing/discoverable
                    if (isPairingActive) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    RingGlow.copy(alpha = 0.35f * pulseAlpha),
                                    AcidLime.copy(alpha = 0.14f * pulseAlpha),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = r * 1.18f
                            ),
                            radius = r * 1.18f
                        )
                    }

                    // Outer metallic ring
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(ChassisElevated, ObsidianBg),
                            center = center,
                            radius = r
                        ),
                        radius = r
                    )

                    // 4 LED Quadrant Arcs (Xbox 360 Ring of Light)
                    val activeQuadrant = (playerSlot - 1).coerceIn(0, 3)
                    val startAngles = listOf(190f, 280f, 100f, 10f)
                    val arcInset = 4.dp.toPx()
                    val arcSize = Size(size.width - arcInset * 2, size.height - arcInset * 2)

                    if (isPairingActive) {
                        // Rotating green chase pulse across the 4 Xbox 360 LED quadrants
                        startAngles.forEach { startAngle ->
                            val midAngle = (startAngle + 35f) % 360f
                            val diff = ((chaseAngle - midAngle) % 360f + 360f) % 360f
                            val segmentColor = when {
                                diff < 95f -> RingGlow.copy(alpha = 1.0f)
                                diff < 190f -> AcidLime.copy(alpha = 0.65f)
                                diff < 280f -> XboxEmerald.copy(alpha = 0.30f)
                                else -> Color(0xFF22361A)
                            }
                            drawArc(
                                color = segmentColor,
                                startAngle = startAngle,
                                sweepAngle = 70f,
                                useCenter = false,
                                topLeft = Offset(arcInset, arcInset),
                                size = arcSize,
                                style = Stroke(
                                    width = if (diff < 95f) 4.2.dp.toPx() else 3.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            )
                        }
                        // Smooth chasing arc head overlay
                        drawArc(
                            color = RingGlow.copy(alpha = 0.85f),
                            startAngle = chaseAngle - 40f,
                            sweepAngle = 52f,
                            useCenter = false,
                            topLeft = Offset(arcInset, arcInset),
                            size = arcSize,
                            style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
                        )
                    } else {
                        val ringColor = when (linkBadge) {
                            ActiveLinkBadge.BLUETOOTH_CONNECTED -> BluetoothCyan
                            ActiveLinkBadge.USB_LINKED -> AcidLime
                            ActiveLinkBadge.BLUETOOTH_ADVERTISING -> AcidLime.copy(alpha = pulseAlpha)
                            ActiveLinkBadge.STANDBY_OFFLINE -> XboxEmerald.copy(alpha = 0.35f)
                        }
                        startAngles.forEachIndexed { idx, angle ->
                            val isActive = idx == activeQuadrant
                            drawArc(
                                color = if (isActive) ringColor else Color(0xFF283038),
                                startAngle = angle,
                                sweepAngle = 70f,
                                useCenter = false,
                                topLeft = Offset(arcInset, arcInset),
                                size = arcSize,
                                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Brushed chrome inner dome
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                when {
                                    guidePressed -> AcidLime.copy(alpha = 0.4f)
                                    isPairingActive -> XboxEmeraldDeep
                                    else -> Color(0xFF56606B)
                                },
                                Color(0xFF1D2228)
                            ),
                            center = center - Offset(r * 0.15f, r * 0.15f),
                            radius = r * 0.65f
                        ),
                        radius = r * 0.62f
                    )

                    // Stylized X arc emblem
                    val xStroke = 2.4.dp.toPx()
                    val innerR = r * 0.36f
                    val xColor = when {
                        isPairingActive -> RingGlow.copy(alpha = 0.6f + 0.4f * pulseAlpha)
                        guidePressed -> RingAccent(linkBadge)
                        else -> AcidLime
                    }
                    drawLine(
                        color = xColor,
                        start = Offset(center.x - innerR, center.y - innerR),
                        end = Offset(center.x + innerR, center.y + innerR),
                        strokeWidth = xStroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = xColor,
                        start = Offset(center.x + innerR, center.y - innerR),
                        end = Offset(center.x - innerR, center.y + innerR),
                        strokeWidth = xStroke,
                        cap = StrokeCap.Round
                    )
                }
            }

            TactilePillButton(
                label = "START",
                pressed = startPressed,
                onPressChange = { onButtonChange(XboxButton.START, it) },
                modifier = Modifier.testTag("button_start")
            )
        }
    }
}

@Composable
private fun ControllerPairButton(
    isPairing: Boolean,
    secondsRemaining: Int,
    pulseAlpha: Float,
    onClick: () -> Unit
) {
    val label = when {
        isPairing && secondsRemaining > 0 -> stringResource(R.string.controller_pair_active, secondsRemaining)
        isPairing -> stringResource(R.string.controller_pair_advertising)
        else -> stringResource(R.string.controller_pair_button)
    }
    val contentDesc = stringResource(
        if (isPairing) R.string.controller_pair_cd_active else R.string.controller_pair_cd_idle
    )
    val bgColor by animateColorAsState(
        targetValue = if (isPairing) XboxEmeraldDeep else ChassisElevated,
        animationSpec = spring(),
        label = "pair_btn_bg"
    )
    val borderColor = if (isPairing) AcidLime.copy(alpha = 0.65f + 0.35f * pulseAlpha) else TitaniumBorder
    val fgColor = if (isPairing) AcidLime else TextSecondary

    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .semantics { contentDescription = contentDesc }
            .testTag("button_pair"),
        color = bgColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (isPairing) {
                    Icons.AutoMirrored.Rounded.BluetoothSearching
                } else {
                    Icons.Rounded.Sync
                },
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isPairing) AcidLime else TextPrimary,
                maxLines = 1
            )
        }
    }
}

private fun RingAccent(badge: ActiveLinkBadge): Color =
    if (badge == ActiveLinkBadge.BLUETOOTH_CONNECTED) BluetoothCyan else AcidLime

@Composable
private fun TactilePillButton(
    label: String,
    pressed: Boolean,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (pressed) AcidLime else ChassisElevated,
        label = "pill_bg"
    )
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .pointerInput(label) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val down = event.changes.any { it.pressed }
                        onPressChange(down)
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, if (pressed) AcidLime else TitaniumBorder)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (pressed) ObsidianBg else TextSecondary
            )
        }
    }
}

@Composable
private fun ShoulderBumperButton(
    label: String,
    pressed: Boolean,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (pressed) AcidLime else ChassisElevated,
        label = "bumper_bg"
    )
    Surface(
        modifier = modifier
            .height(48.dp)
            .minimumInteractiveComponentSize()
            .pointerInput(label) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val down = event.changes.any { it.pressed }
                        onPressChange(down)
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        color = bg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (pressed) AcidLime else TitaniumBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (pressed) ObsidianBg else TextPrimary
            )
        }
    }
}

@Composable
private fun AnalogTriggerPaddle(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = value > 0.05f
    Surface(
        modifier = modifier
            .height(48.dp)
            .minimumInteractiveComponentSize()
            .pointerInput(label) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val activePtr = event.changes.firstOrNull { it.pressed }
                        if (activePtr != null) {
                            val ratio = (activePtr.position.x / size.width.toFloat()).coerceIn(0.25f, 1f)
                            onValueChange(ratio)
                        } else {
                            onValueChange(0f)
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        color = ChassisElevated,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (active) AcidLime else TitaniumBorder)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction = value.coerceIn(0f, 1f))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(XboxEmeraldDeep, AcidLime.copy(alpha = 0.85f))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "${(value * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) AcidLime else TextMuted
                )
            }
        }
    }
}

@Composable
private fun StickClickButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = if (active) AcidLime else ChassisElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (active) AcidLime else TitaniumBorder)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$label HOLD",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (active) ObsidianBg else TextSecondary
            )
        }
    }
}

@Composable
fun AnalogThumbstick(
    x: Float,
    y: Float,
    deadzone: Float,
    pressedL3R3: Boolean,
    accentColor: Color,
    size: Dp,
    label: String,
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var trackedPointerId by remember { mutableStateOf<PointerId?>(null) }

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "$label analog thumbstick" }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val centerX = this.size.width / 2f
                        val centerY = this.size.height / 2f
                        val maxTravel = (minOf(this.size.width, this.size.height) / 2f) * 0.65f

                        val currentPtr = trackedPointerId?.let { id ->
                            event.changes.firstOrNull { it.id == id }
                        } ?: event.changes.firstOrNull { it.pressed }

                        if (currentPtr != null && currentPtr.pressed) {
                            trackedPointerId = currentPtr.id
                            val dx = currentPtr.position.x - centerX
                            val dy = currentPtr.position.y - centerY
                            val dist = hypot(dx, dy).coerceAtLeast(1e-4f)
                            val clamped = dist.coerceAtMost(maxTravel)
                            val nx = (dx / dist) * (clamped / maxTravel)
                            val ny = (dy / dist) * (clamped / maxTravel)
                            onMove(nx.coerceIn(-1f, 1f), ny.coerceIn(-1f, 1f))
                            currentPtr.consume()
                        } else {
                            trackedPointerId = null
                            onMove(0f, 0f)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Recessed octagonal/circular stick housing
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0A0C0E), ChassisElevated),
                    center = center,
                    radius = r
                ),
                radius = r
            )
            drawCircle(
                color = if (pressedL3R3) accentColor else TitaniumBorder,
                radius = r - 1.dp.toPx(),
                style = Stroke(width = if (pressedL3R3) 2.5.dp.toPx() else 1.5.dp.toPx())
            )

            // Deadzone boundary ring
            drawCircle(
                color = accentColor.copy(alpha = 0.18f),
                radius = r * 0.65f * deadzone.coerceIn(0.02f, 0.35f),
                style = Stroke(width = 1.dp.toPx())
            )

            // Thumbstick cap offset
            val travel = r * 0.42f
            val capCenter = Offset(center.x + x * travel, center.y + y * travel)
            val capRadius = r * 0.56f

            // Stick displacement vector glow
            if (hypot(x, y) > 0.05f) {
                drawLine(
                    color = accentColor.copy(alpha = 0.55f),
                    start = center,
                    end = capCenter,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Matte concave Xbox 360 S thumbstick cap
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF2B333C), Color(0xFF14181D)),
                    center = capCenter,
                    radius = capRadius
                ),
                radius = capRadius,
                center = capCenter
            )
            drawCircle(
                color = if (hypot(x, y) > 0.08f) accentColor else BrushedMetal.copy(alpha = 0.5f),
                radius = capRadius,
                center = capCenter,
                style = Stroke(width = 2.dp.toPx())
            )

            // 4 signature Xbox 360 S thumbstick grip dots
            val dotDist = capRadius * 0.62f
            val dotAngles = listOf(45.0, 135.0, 225.0, 315.0)
            dotAngles.forEach { deg ->
                val rad = Math.toRadians(deg)
                val dotPos = Offset(
                    capCenter.x + (cos(rad) * dotDist).toFloat(),
                    capCenter.y + (sin(rad) * dotDist).toFloat()
                )
                drawCircle(
                    color = BrushedMetal.copy(alpha = 0.45f),
                    radius = 2.2.dp.toPx(),
                    center = dotPos
                )
            }
        }
    }
}

@Composable
private fun XboxDPad(
    up: Boolean,
    down: Boolean,
    left: Boolean,
    right: Boolean,
    size: Dp,
    onDpadChange: (up: Boolean, down: Boolean, left: Boolean, right: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Xbox 360 S 8-way D-Pad" }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val ptr = event.changes.firstOrNull { it.pressed }
                        if (ptr != null) {
                            val cx = this.size.width / 2f
                            val cy = this.size.height / 2f
                            val dx = ptr.position.x - cx
                            val dy = ptr.position.y - cy
                            if (hypot(dx, dy) < minOf(this.size.width, this.size.height) * 0.10f) {
                                onDpadChange(false, false, false, false)
                            } else {
                                val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
                                val r = deg in -67.5..67.5
                                val d = deg in 22.5..157.5
                                val l = deg >= 112.5 || deg <= -112.5
                                val u = deg in -157.5..-22.5
                                onDpadChange(u, d, l, r)
                            }
                            ptr.consume()
                        } else {
                            onDpadChange(false, false, false, false)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Transforming disc base
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ChassisElevated, ObsidianBg),
                    center = center,
                    radius = r
                ),
                radius = r
            )
            drawCircle(
                color = TitaniumBorder,
                radius = r - 1.dp.toPx(),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Cross arm dimensions
            val armHalf = r * 0.25f
            val armLen = r * 0.80f
            val crossPath = Path().apply {
                moveTo(center.x - armHalf, center.y - armLen)
                lineTo(center.x + armHalf, center.y - armLen)
                lineTo(center.x + armHalf, center.y - armHalf)
                lineTo(center.x + armLen, center.y - armHalf)
                lineTo(center.x + armLen, center.y + armHalf)
                lineTo(center.x + armHalf, center.y + armHalf)
                lineTo(center.x + armHalf, center.y + armLen)
                lineTo(center.x - armHalf, center.y + armLen)
                lineTo(center.x - armHalf, center.y + armHalf)
                lineTo(center.x - armLen, center.y + armHalf)
                lineTo(center.x - armLen, center.y - armHalf)
                lineTo(center.x - armHalf, center.y - armHalf)
                close()
            }
            drawPath(crossPath, color = Color(0xFF28303A))
            drawPath(crossPath, color = BrushedMetal.copy(alpha = 0.4f), style = Stroke(width = 1.2.dp.toPx()))

            // Active directional pips
            val pipR = armHalf * 0.45f
            val pipOffset = r * 0.56f
            if (up) drawCircle(AcidLime, pipR, Offset(center.x, center.y - pipOffset))
            if (down) drawCircle(AcidLime, pipR, Offset(center.x, center.y + pipOffset))
            if (left) drawCircle(AcidLime, pipR, Offset(center.x - pipOffset, center.y))
            if (right) drawCircle(AcidLime, pipR, Offset(center.x + pipOffset, center.y))
        }
    }
}

@Composable
private fun AbxyCluster(
    pressedButtons: Set<XboxButton>,
    turboButtons: Set<XboxButton>,
    size: Dp,
    onButtonChange: (XboxButton, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val btnSize = size * 0.34f
    val offset = size * 0.31f

    Box(
        modifier = modifier
            .size(size)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val w = this.size.width.toFloat()
                        val h = this.size.height.toFloat()
                        val cx = w / 2f
                        val cy = h / 2f
                        val offPx = w * 0.31f
                        val hitRadius = w * 0.24f

                        val centers = mapOf(
                            XboxButton.Y to Offset(cx, cy - offPx),
                            XboxButton.A to Offset(cx, cy + offPx),
                            XboxButton.X to Offset(cx - offPx, cy),
                            XboxButton.B to Offset(cx + offPx, cy)
                        )

                        val pressedNow = mutableSetOf<XboxButton>()
                        for (change in event.changes) {
                            if (change.pressed) {
                                centers.forEach { (btn, pos) ->
                                    if (hypot(change.position.x - pos.x, change.position.y - pos.y) <= hitRadius) {
                                        pressedNow.add(btn)
                                    }
                                }
                                change.consume()
                            }
                        }

                        centers.keys.forEach { btn ->
                            onButtonChange(btn, btn in pressedNow)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AbxyJewelButton(
            letter = "Y",
            jewelColor = JewelAmberY,
            pressed = XboxButton.Y in pressedButtons,
            turbo = XboxButton.Y in turboButtons,
            btnSize = btnSize,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .testTag("button_y")
        )
        AbxyJewelButton(
            letter = "X",
            jewelColor = JewelBlueX,
            pressed = XboxButton.X in pressedButtons,
            turbo = XboxButton.X in turboButtons,
            btnSize = btnSize,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .testTag("button_x")
        )
        AbxyJewelButton(
            letter = "B",
            jewelColor = JewelRedB,
            pressed = XboxButton.B in pressedButtons,
            turbo = XboxButton.B in turboButtons,
            btnSize = btnSize,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .testTag("button_b")
        )
        AbxyJewelButton(
            letter = "A",
            jewelColor = JewelGreenA,
            pressed = XboxButton.A in pressedButtons,
            turbo = XboxButton.A in turboButtons,
            btnSize = btnSize,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .testTag("button_a")
        )
    }
}

@Composable
private fun AbxyJewelButton(
    letter: String,
    jewelColor: Color,
    pressed: Boolean,
    turbo: Boolean,
    btnSize: Dp,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 550f),
        label = "jewel_$letter"
    )
    Box(
        modifier = modifier
            .size(btnSize)
            .padding(2.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = if (pressed) {
                        listOf(jewelColor, jewelColor.copy(alpha = 0.8f))
                    } else {
                        listOf(Color(0xFF2D353E), Color(0xFF13171C))
                    }
                )
            )
            .border(
                width = if (pressed) 2.5.dp else 1.5.dp,
                color = if (pressed) Color.White else jewelColor.copy(alpha = 0.85f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            fontSize = (18 * scale).sp,
            fontWeight = FontWeight.Bold,
            color = if (pressed) ObsidianBg else jewelColor
        )
        if (turbo) {
            Icon(
                imageVector = Icons.Rounded.FlashOn,
                contentDescription = "Turbo active on $letter",
                tint = AmberSignal,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(11.dp)
            )
        }
    }
}

@Composable
private fun PacketTelemetryBar(
    xinputHex: String,
    hidHex: String,
    androidKeySummary: String,
    btPackets: Long,
    usbPackets: Long
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "HID: $hidHex",
                    style = MaterialTheme.typography.labelSmall,
                    color = BluetoothCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "BT TX $btPackets • USB TX $usbPackets",
                    style = MaterialTheme.typography.labelSmall,
                    color = AcidLime
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "XINPUT: $xinputHex",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = androidKeySummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberSignal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

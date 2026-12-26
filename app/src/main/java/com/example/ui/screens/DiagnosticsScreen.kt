package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.InputLatencyTracker
import com.example.model.XboxButton
import com.example.ui.components.InputLatencyDiagnosticCard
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
import com.example.viewmodel.DiagnosticEvent
import kotlin.math.hypot
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    state: ControllerDashboardUiState,
    onTestButton: (XboxButton, Boolean) -> Unit,
    onTestLeftStick: (Float, Float) -> Unit,
    onTestRightStick: (Float, Float) -> Unit,
    onResetInputs: () -> Unit,
    onClearLog: () -> Unit,
    onProbeLatency: () -> Unit = {},
    onResetLatency: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val profile = state.settings.activeProfile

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
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Summary Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Live Mapping Diagnostics",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = "Profile: ${profile.name} • Deadzone ${(profile.deadzone * 100).roundToInt()}% • ${profile.curve.label}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = "Press physical gamepad, USB 360 S, or tap controls below to verify translation.",
                                style = MaterialTheme.typography.labelSmall,
                                color = AcidLime
                            )
                            state.lastHapticConfirmation?.let { haptic ->
                                Text(
                                    text = "Haptic Confirmed: ${haptic.buttonSummary} (${haptic.strength.label} • #${haptic.pulseCount})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BluetoothCyan,
                                    modifier = Modifier.testTag("diag_haptic_confirmed")
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onResetInputs,
                            border = BorderStroke(1.dp, TitaniumBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("diag_reset_inputs")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(" Reset", color = TextPrimary)
                        }
                    }
                }
            }

            // Input Latency Analyzer (Physical Press -> Software Event in ms)
            item {
                InputLatencyDiagnosticCard(
                    stats = state.latencyStats,
                    onProbeLatency = onProbeLatency,
                    onResetLatency = onResetLatency
                )
            }

            // Dual Stick Vector Oscilloscopes (Raw vs Translated Output)
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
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
                            Text(
                                text = "Thumbstick Translation Vector",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LegendDot(color = TextMuted, label = "Raw")
                                LegendDot(color = AcidLime, label = "Mapped")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StickDiagnosticPanel(
                                title = "Left Stick (LS)",
                                rawX = state.rawInput.leftStickX,
                                rawY = state.rawInput.leftStickY,
                                mappedX = state.tunedInput.leftStickX,
                                mappedY = state.tunedInput.leftStickY,
                                deadzone = profile.deadzone,
                                accentColor = AcidLime,
                                onDragStick = onTestLeftStick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("diag_left_stick_radar")
                            )
                            StickDiagnosticPanel(
                                title = "Right Stick (RS)",
                                rawX = state.rawInput.rightStickX,
                                rawY = state.rawInput.rightStickY,
                                mappedX = state.tunedInput.rightStickX,
                                mappedY = state.tunedInput.rightStickY,
                                deadzone = profile.deadzone,
                                accentColor = BluetoothCyan,
                                onDragStick = onTestRightStick,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("diag_right_stick_radar")
                            )
                        }

                        // Trigger Translation Bars
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TriggerDiagnosticBar(
                                label = "Left Trigger (LT)",
                                raw = state.rawInput.leftTrigger,
                                mapped = state.tunedInput.leftTrigger,
                                hairline = profile.triggerHairline,
                                accentColor = AcidLime,
                                modifier = Modifier.weight(1f)
                            )
                            TriggerDiagnosticBar(
                                label = "Right Trigger (RT)",
                                raw = state.rawInput.rightTrigger,
                                mapped = state.tunedInput.rightTrigger,
                                hairline = profile.triggerHairline,
                                accentColor = BluetoothCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Real-Time 15-Button Mapping Matrix
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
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
                            Column {
                                Text(
                                    text = "Button Translation Matrix",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Hold any tile or press your hardware pad to verify remaps & turbo",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            XboxButton.entries.forEach { btn ->
                                val rawPressed = btn in state.rawInput.buttons
                                val mappedTarget = profile.buttonRemap[btn]
                                val effectiveTarget = mappedTarget ?: btn
                                val outputActive = effectiveTarget in state.tunedInput.buttons
                                val isTurbo = btn in profile.turboButtons

                                DiagnosticButtonTile(
                                    button = btn,
                                    mappedTo = mappedTarget,
                                    rawPressed = rawPressed,
                                    outputActive = outputActive,
                                    isTurbo = isTurbo,
                                    onPressChange = { pressed -> onTestButton(btn, pressed) }
                                )
                            }
                        }
                    }
                }
            }

            // Outgoing Packet Byte Inspector
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Translated Output Frame Inspector",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TitaniumBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "20-BYTE XINPUT USB REPORT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AcidLime
                                )
                                Text(
                                    text = state.xinputHexPreview,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    modifier = Modifier.testTag("diag_xinput_hex")
                                )
                                Text(
                                    text = "13-BYTE BT 5.0 HID / BLE HOGP REPORT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BluetoothCyan
                                )
                                Text(
                                    text = state.hidHexPreview,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    modifier = Modifier.testTag("diag_hid_hex")
                                )
                            }
                        }
                    }
                }
            }

            // Live BLE HOGP Peripheral & Central GATT Summary Card
            item {
                val peripheral = state.bluetoothStatus.peripheralTelemetry
                val central = state.bleInspectorState
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark),
                    modifier = Modifier.testTag("diag_ble_telemetry_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "BLE HOGP & GATT Telemetry",
                            style = MaterialTheme.typography.titleMedium,
                            color = BluetoothCyan
                        )
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TitaniumBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "PERIPHERAL: ${peripheral.activePhyLabel} • MTU ${peripheral.negotiatedMtu}B • " +
                                        "CCCD ${peripheral.subscribedCount}/${peripheral.connectedClients.size} • " +
                                        "TX ${peripheral.txInputPackets} / RX ${peripheral.rxOutputWrites}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AcidLime
                                )
                                Text(
                                    text = "CENTRAL GATT: ${central.phase.label}" +
                                        (central.connectedName?.let { " ($it)" } ?: "") +
                                        (central.liveRssi?.let { " • $it dBm" } ?: "") +
                                        " • ${central.services.size} svc • ${central.hidReportStream.size} HID pkts",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                central.hidReportStream.firstOrNull()?.let { latest ->
                                    Text(
                                        text = "LATEST BLE PKT [${latest.timestamp}]: ${latest.decodedSummary}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BluetoothCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Input-to-Mapping Event Stream
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Translation Event Stream",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Recent raw inputs and mapped outputs",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            IconButton(
                                onClick = onClearLog,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("diag_clear_log")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CleaningServices,
                                    contentDescription = "Clear translation log",
                                    tint = TextSecondary
                                )
                            }
                        }

                        if (state.diagnosticLog.isEmpty()) {
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, TitaniumBorder)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No events yet — press any button or move a stick to verify live translation.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextMuted
                                    )
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.diagnosticLog.take(12).forEach { event ->
                                    DiagnosticLogRow(event = event)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun StickDiagnosticPanel(
    title: String,
    rawX: Float,
    rawY: Float,
    mappedX: Float,
    mappedY: Float,
    deadzone: Float,
    accentColor: Color,
    onDragStick: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val rawMag = hypot(rawX, rawY)
    val mappedMag = hypot(mappedX, mappedY)
    val suppressed = rawMag > 0.01f && mappedMag < 0.005f

    Surface(
        modifier = modifier,
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (mappedMag > 0.01f) accentColor.copy(alpha = 0.7f) else TitaniumBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary
            )

            Box(
                modifier = Modifier
                    .size(124.dp)
                    .pointerInput(title) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val ptr = event.changes.firstOrNull { it.pressed }
                                if (ptr != null) {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val maxR = minOf(size.width, size.height) * 0.42f
                                    val dx = ptr.position.x - cx
                                    val dy = ptr.position.y - cy
                                    val dist = hypot(dx, dy).coerceAtLeast(1e-4f)
                                    val clamped = dist.coerceAtMost(maxR)
                                    onDragStick(
                                        ((dx / dist) * (clamped / maxR)).coerceIn(-1f, 1f),
                                        ((dy / dist) * (clamped / maxR)).coerceIn(-1f, 1f)
                                    )
                                    ptr.consume()
                                } else {
                                    onDragStick(0f, 0f)
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension * 0.44f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Outer stick circle + crosshairs
                    drawCircle(color = ChassisDark, radius = r, center = center)
                    drawCircle(
                        color = TitaniumBorder,
                        radius = r,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawLine(
                        color = TitaniumBorder,
                        start = Offset(center.x - r, center.y),
                        end = Offset(center.x + r, center.y),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = TitaniumBorder,
                        start = Offset(center.x, center.y - r),
                        end = Offset(center.x, center.y + r),
                        strokeWidth = 1.dp.toPx()
                    )

                    // Deadzone circle
                    drawCircle(
                        color = AmberSignal.copy(alpha = 0.28f),
                        radius = r * deadzone.coerceIn(0.02f, 0.35f),
                        center = center,
                        style = Stroke(
                            width = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                        )
                    )

                    // Raw input dot
                    val rawPos = Offset(center.x + rawX * r, center.y + rawY * r)
                    drawLine(
                        color = TextMuted.copy(alpha = 0.55f),
                        start = center,
                        end = rawPos,
                        strokeWidth = 1.5.dp.toPx()
                    )
                    drawCircle(color = TextMuted, radius = 4.dp.toPx(), center = rawPos)

                    // Mapped output vector & dot
                    val mappedPos = Offset(center.x + mappedX * r, center.y + mappedY * r)
                    drawLine(
                        color = accentColor,
                        start = center,
                        end = mappedPos,
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = accentColor, radius = 5.5.dp.toPx(), center = mappedPos)
                }
            }

            Text(
                text = "RAW (%+.2f, %+.2f)".format(rawX, rawY),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = "OUT (%+.2f, %+.2f)".format(mappedX, mappedY),
                style = MaterialTheme.typography.labelSmall,
                color = if (suppressed) AmberSignal else accentColor
            )
            Text(
                text = when {
                    suppressed -> "DEADZONE SUPPRESSED"
                    mappedMag > 0.01f -> "INT16 (${(mappedX * 32767).roundToInt()}, ${(-mappedY * 32767).roundToInt()})"
                    else -> "CENTERED"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (suppressed) AmberSignal else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TriggerDiagnosticBar(
    label: String,
    raw: Float,
    mapped: Float,
    hairline: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val snapped = mapped >= 0.99f && raw in 0.05f..0.98f && hairline >= 0.25f
    Surface(
        modifier = modifier,
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = label, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                Text(
                    text = "${(mapped * 255).roundToInt()}/255",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .background(ChassisDark, RoundedCornerShape(6.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(raw.coerceIn(0f, 1f))
                        .background(TextMuted.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(mapped.coerceIn(0f, 1f))
                        .background(accentColor, RoundedCornerShape(6.dp))
                )
            }
            Text(
                text = if (snapped) "RAW ${(raw * 100).toInt()}% -> 100% SNAP" else "RAW ${(raw * 100).toInt()}% -> OUT ${(mapped * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = if (snapped) AmberSignal else TextMuted
            )
        }
    }
}

@Composable
private fun DiagnosticButtonTile(
    button: XboxButton,
    mappedTo: XboxButton?,
    rawPressed: Boolean,
    outputActive: Boolean,
    isTurbo: Boolean,
    onPressChange: (Boolean) -> Unit
) {
    val isHighlighted = rawPressed || outputActive
    val borderColor = when {
        outputActive -> AcidLime
        rawPressed -> BluetoothCyan
        mappedTo != null -> BluetoothCyan.copy(alpha = 0.45f)
        else -> TitaniumBorder
    }
    val bgColor = when {
        outputActive -> XboxEmeraldDeep
        rawPressed -> BluetoothCyanDeep
        else -> ObsidianSurface
    }

    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("diag_btn_${button.name.lowercase()}")
            .pointerInput(button) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val down = event.changes.any { it.pressed }
                        onPressChange(down)
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = button.shortLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (isHighlighted) TextPrimary else TextSecondary
            )
            if (mappedTo != null) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = "Remapped to ${mappedTo.shortLabel}",
                    tint = BluetoothCyan,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = mappedTo.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = BluetoothCyan
                )
            }
            if (isTurbo) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "Turbo enabled",
                    tint = AmberSignal,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun DiagnosticLogRow(event: DiagnosticEvent) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (event.wasTransformed) BluetoothCyan.copy(alpha = 0.4f) else TitaniumBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = event.timestamp,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Surface(
                color = ChassisElevated,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = event.source,
                    style = MaterialTheme.typography.labelSmall,
                    color = AcidLime,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Text(
                text = "${event.rawSummary} -> ${event.mappedSummary}",
                style = MaterialTheme.typography.labelSmall,
                color = if (event.wasTransformed) BluetoothCyan else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            event.latencyMs?.let { ms ->
                val msColor = when {
                    ms <= 8.0 -> AcidLime
                    ms <= 20.0 -> BluetoothCyan
                    else -> CrimsonAlert
                }
                Surface(
                    color = msColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = InputLatencyTracker.formatMs(ms),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = msColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

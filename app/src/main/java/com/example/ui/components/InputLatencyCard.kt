package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.InputLatencySample
import com.example.model.InputLatencyStats
import com.example.model.InputLatencyTracker
import com.example.model.LatencySource
import com.example.model.LatencyTier
import com.example.ui.theme.AcidLime
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.BluetoothCyan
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InputLatencyDiagnosticCard(
    stats: InputLatencyStats,
    onProbeLatency: () -> Unit,
    onResetLatency: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tierColor = latencyTierColor(stats.tier)

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, if (stats.lastLatencyMs != null) tierColor.copy(alpha = 0.55f) else TitaniumBorder),
        colors = CardDefaults.cardColors(containerColor = ChassisDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header + Status Tier Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = stringResource(R.string.diag_latency_title),
                        tint = tierColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.diag_latency_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.diag_latency_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                Surface(
                    color = tierColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, tierColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = stats.tier.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = tierColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("diag_latency_tier")
                    )
                }
            }

            // Live Primary Millisecond Readout & Action Controls
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TitaniumBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stats.lastLatencyMs?.let { InputLatencyTracker.formatMs(it) } ?: "—.— ms",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            ),
                            color = tierColor,
                            modifier = Modifier.testTag("diag_latency_latest_ms")
                        )
                        val sourceLabel = stats.lastSource?.label ?: "Press any physical button or probe"
                        Text(
                            text = if (stats.sampleCount > 0) {
                                "Last: ${stats.lastMeasuredButton} • $sourceLabel"
                            } else {
                                sourceLabel
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onProbeLatency,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = XboxEmeraldDeep,
                                contentColor = AcidLime
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("diag_probe_latency")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.diag_latency_probe),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        OutlinedButton(
                            onClick = onResetLatency,
                            enabled = stats.sampleCount > 0,
                            border = BorderStroke(1.dp, TitaniumBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("diag_reset_latency")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = stringResource(R.string.diag_latency_reset),
                                tint = if (stats.sampleCount > 0) TextPrimary else TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Rolling Statistics Pills (AVG, MIN, MAX, JITTER, SAMPLES)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LatencyStatChip(
                    label = "AVG",
                    value = if (stats.sampleCount > 0) InputLatencyTracker.formatMs(stats.averageMs) else "—",
                    accent = BluetoothCyan,
                    modifier = Modifier.testTag("diag_latency_avg")
                )
                LatencyStatChip(
                    label = "MIN",
                    value = if (stats.sampleCount > 0) InputLatencyTracker.formatMs(stats.minMs) else "—",
                    accent = AcidLime,
                    modifier = Modifier.testTag("diag_latency_min")
                )
                LatencyStatChip(
                    label = "MAX",
                    value = if (stats.sampleCount > 0) InputLatencyTracker.formatMs(stats.maxMs) else "—",
                    accent = if (stats.maxMs > 20.0) CrimsonAlert else AmberSignal,
                    modifier = Modifier.testTag("diag_latency_max")
                )
                LatencyStatChip(
                    label = "JITTER",
                    value = if (stats.sampleCount > 0) InputLatencyTracker.formatMs(stats.jitterMs) else "—",
                    accent = TextPrimary,
                    modifier = Modifier.testTag("diag_latency_jitter")
                )
                LatencyStatChip(
                    label = "PRESSES",
                    value = "${stats.sampleCount}",
                    accent = TextSecondary,
                    modifier = Modifier.testTag("diag_latency_count")
                )
            }

            // Real-Time Latency Waveform / Bar Chart (Chronological Left -> Right)
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TitaniumBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LATENCY TIMELINE (LAST ${stats.recentSamples.size}/30)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("8ms", style = MaterialTheme.typography.labelSmall, color = AcidLime)
                            Text("16.6ms (60Hz)", style = MaterialTheme.typography.labelSmall, color = AmberSignal)
                        }
                    }

                    LatencySparklineChart(
                        samplesChronological = stats.recentSamples.asReversed(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                            .testTag("diag_latency_chart")
                    )
                }
            }

            // Recent Sample Breakdown Rows
            if (stats.recentSamples.isEmpty()) {
                Surface(
                    color = ObsidianBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TitaniumBorder)
                ) {
                    Text(
                        text = "Waiting for Xbox 360 button press (USB OTG, Bluetooth HID, or Matrix tile) to compute HW -> Software ms.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    stats.recentSamples.take(5).forEach { sample ->
                        LatencySampleRow(sample = sample)
                    }
                }
            }
        }
    }
}

@Composable
private fun LatencyStatChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = ObsidianSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                ),
                color = accent
            )
        }
    }
}

@Composable
private fun LatencySparklineChart(
    samplesChronological: List<InputLatencySample>,
    modifier: Modifier = Modifier
) {
    val peakMs = samplesChronological.maxOfOrNull { it.totalLatencyMs } ?: 0.0
    val scaleMaxMs = maxOf(24.0, peakMs * 1.15)

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val slotCount = 30
            val stepW = w / slotCount

            // 8 ms & 16.6 ms reference lines
            val y8 = h - ((8.0 / scaleMaxMs).toFloat().coerceIn(0f, 1f) * h)
            val y16 = h - ((16.6 / scaleMaxMs).toFloat().coerceIn(0f, 1f) * h)
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))

            drawLine(
                color = AcidLime.copy(alpha = 0.45f),
                start = Offset(0f, y8),
                end = Offset(w, y8),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
            drawLine(
                color = AmberSignal.copy(alpha = 0.45f),
                start = Offset(0f, y16),
                end = Offset(w, y16),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )

            if (samplesChronological.isNotEmpty()) {
                val startSlot = slotCount - samplesChronological.size
                val linePath = Path()
                samplesChronological.forEachIndexed { idx, sample ->
                    val slotIdx = startSlot + idx
                    val cx = (slotIdx + 0.5f) * stepW
                    val frac = (sample.totalLatencyMs / scaleMaxMs).toFloat().coerceIn(0.03f, 1f)
                    val barH = frac * (h - 6.dp.toPx())
                    val topY = h - barH
                    val barColor = latencyValueColor(sample.totalLatencyMs)

                    drawRoundRect(
                        color = barColor.copy(alpha = 0.38f),
                        topLeft = Offset(cx - stepW * 0.28f, topY),
                        size = Size(stepW * 0.56f, barH),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                    drawCircle(
                        color = barColor,
                        radius = 2.6.dp.toPx(),
                        center = Offset(cx, topY)
                    )
                    if (idx == 0) {
                        linePath.moveTo(cx, topY)
                    } else {
                        linePath.lineTo(cx, topY)
                    }
                }
                if (samplesChronological.size >= 2) {
                    drawPath(
                        path = linePath,
                        color = BluetoothCyan.copy(alpha = 0.75f),
                        style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

@Composable
private fun LatencySampleRow(sample: InputLatencySample) {
    val valueColor = latencyValueColor(sample.totalLatencyMs)
    val sourceColor = when (sample.source) {
        LatencySource.USB_XINPUT -> AcidLime
        LatencySource.PHYSICAL_GAMEPAD -> BluetoothCyan
        LatencySource.TOUCH_PIPELINE -> TextSecondary
    }
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = sample.timestampLabel,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Surface(
                color = ChassisElevated,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = sample.buttonLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${sample.source.label} -> ${sample.mappedKeyLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = sourceColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "HW->App %.2f ms  |  SW %.2f ms",
                        sample.hardwareToAppMs,
                        sample.softwarePipelineMs
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            Surface(
                color = valueColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = InputLatencyTracker.formatMs(sample.totalLatencyMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = valueColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }
}

private fun latencyTierColor(tier: LatencyTier): Color = when (tier) {
    LatencyTier.IDLE -> TextSecondary
    LatencyTier.ULTRA_LOW -> AcidLime
    LatencyTier.RESPONSIVE -> BluetoothCyan
    LatencyTier.ELEVATED -> CrimsonAlert
}

private fun latencyValueColor(ms: Double): Color = when {
    ms <= 8.0 -> AcidLime
    ms <= 20.0 -> BluetoothCyan
    else -> CrimsonAlert
}

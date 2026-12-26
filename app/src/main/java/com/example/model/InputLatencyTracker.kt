package com.example.model

import java.util.Locale
import kotlin.math.sqrt

enum class LatencySource(val label: String) {
    PHYSICAL_GAMEPAD("Physical Pad"),
    USB_XINPUT("USB 360 OTG"),
    TOUCH_PIPELINE("Touch Pipeline")
}

enum class LatencyTier(val label: String) {
    IDLE("WAITING FOR INPUT"),
    ULTRA_LOW("ULTRA LOW (≤ 8 ms)"),
    RESPONSIVE("RESPONSIVE (≤ 20 ms)"),
    ELEVATED("HIGH LATENCY (> 20 ms)")
}

data class InputLatencySample(
    val id: Long,
    val buttonLabel: String,
    val source: LatencySource,
    val hardwareToAppMs: Double,
    val softwarePipelineMs: Double,
    val totalLatencyMs: Double,
    val mappedKeyLabel: String,
    val timestampLabel: String
)

data class InputLatencyStats(
    val lastLatencyMs: Double? = null,
    val averageMs: Double = 0.0,
    val minMs: Double = 0.0,
    val maxMs: Double = 0.0,
    val jitterMs: Double = 0.0,
    val sampleCount: Int = 0,
    val lastMeasuredButton: String = "—",
    val lastSource: LatencySource? = null,
    val recentSamples: List<InputLatencySample> = emptyList()
) {
    val tier: LatencyTier
        get() = when {
            lastLatencyMs == null -> LatencyTier.IDLE
            lastLatencyMs <= 8.0 -> LatencyTier.ULTRA_LOW
            lastLatencyMs <= 20.0 -> LatencyTier.RESPONSIVE
            else -> LatencyTier.ELEVATED
        }
}

/**
 * Thread-safe input-to-software latency analyzer.
 *
 * Measures:
 * - OS / hardware dispatch delay (`uptimeMillisProvider() - hardwareEventTimeMs`) for Android
 *   [android.view.KeyEvent] / [android.view.MotionEvent] inputs.
 * - Sub-millisecond software pipeline execution (`pipelineEndNs - pipelineStartNs` in nanoseconds)
 *   covering tuning, deadzone/curve shaping, keycode translation, and packet/frame emission.
 * - USB OTG XInput arrival-to-software-event elapsed time (`finishNs - usbPacketArrivalNs`).
 */
class InputLatencyTracker(
    private val uptimeMillisProvider: () -> Long,
    private val nanoTimeProvider: () -> Long,
    private val maxSamples: Int = 30
) {
    private val lock = Any()
    private val windowSamples = ArrayDeque<InputLatencySample>()
    private var nextSampleId = 1L
    private var totalRecordedCount = 0

    fun currentUptimeMs(): Long = uptimeMillisProvider()

    fun currentNanoTime(): Long = nanoTimeProvider()

    fun recordOsEventLatency(
        buttonLabel: String,
        source: LatencySource,
        hardwareEventTimeMs: Long,
        pipelineStartNs: Long,
        pipelineEndNs: Long,
        mappedKeyLabel: String,
        timestampLabel: String
    ): InputLatencyStats = synchronized(lock) {
        val nowUptimeMs = uptimeMillisProvider()
        val osDispatchMs = if (hardwareEventTimeMs > 0L) {
            (nowUptimeMs - hardwareEventTimeMs).coerceAtLeast(0L).toDouble()
        } else {
            0.0
        }
        val pipelineMs = ((pipelineEndNs - pipelineStartNs).coerceAtLeast(0L)) / 1_000_000.0
        val totalMs = osDispatchMs + pipelineMs
        val sample = InputLatencySample(
            id = nextSampleId++,
            buttonLabel = buttonLabel,
            source = source,
            hardwareToAppMs = osDispatchMs,
            softwarePipelineMs = pipelineMs,
            totalLatencyMs = totalMs,
            mappedKeyLabel = mappedKeyLabel,
            timestampLabel = timestampLabel
        )
        pushSampleLocked(sample)
        buildStatsLocked()
    }

    fun recordStartToFinishLatency(
        buttonLabel: String,
        source: LatencySource,
        startNs: Long,
        finishNs: Long,
        hardwareToAppMs: Double = 0.0,
        mappedKeyLabel: String,
        timestampLabel: String
    ): InputLatencyStats = synchronized(lock) {
        val pipelineMs = ((finishNs - startNs).coerceAtLeast(0L)) / 1_000_000.0
        val clampedHwMs = hardwareToAppMs.coerceAtLeast(0.0)
        val totalMs = clampedHwMs + pipelineMs
        val sample = InputLatencySample(
            id = nextSampleId++,
            buttonLabel = buttonLabel,
            source = source,
            hardwareToAppMs = clampedHwMs,
            softwarePipelineMs = pipelineMs,
            totalLatencyMs = totalMs,
            mappedKeyLabel = mappedKeyLabel,
            timestampLabel = timestampLabel
        )
        pushSampleLocked(sample)
        buildStatsLocked()
    }

    fun snapshot(): InputLatencyStats = synchronized(lock) {
        buildStatsLocked()
    }

    fun reset(): InputLatencyStats = synchronized(lock) {
        windowSamples.clear()
        totalRecordedCount = 0
        InputLatencyStats()
    }

    private fun pushSampleLocked(sample: InputLatencySample) {
        totalRecordedCount++
        windowSamples.addFirst(sample)
        while (windowSamples.size > maxSamples) {
            windowSamples.removeLast()
        }
    }

    private fun buildStatsLocked(): InputLatencyStats {
        if (windowSamples.isEmpty()) {
            return InputLatencyStats()
        }
        val list = windowSamples.toList()
        val latest = list.first()
        var sum = 0.0
        var minVal = Double.MAX_VALUE
        var maxVal = Double.MIN_VALUE
        for (s in list) {
            val v = s.totalLatencyMs
            sum += v
            if (v < minVal) minVal = v
            if (v > maxVal) maxVal = v
        }
        val avg = sum / list.size
        var varianceSum = 0.0
        for (s in list) {
            val diff = s.totalLatencyMs - avg
            varianceSum += diff * diff
        }
        val stdDev = sqrt(varianceSum / list.size)

        return InputLatencyStats(
            lastLatencyMs = latest.totalLatencyMs,
            averageMs = avg,
            minMs = minVal,
            maxMs = maxVal,
            jitterMs = stdDev,
            sampleCount = totalRecordedCount,
            lastMeasuredButton = latest.buttonLabel,
            lastSource = latest.source,
            recentSamples = list
        )
    }

    companion object {
        fun formatMs(ms: Double): String = String.format(Locale.US, "%.2f ms", ms)
    }
}

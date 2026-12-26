package com.example

import com.example.model.InputLatencyTracker
import com.example.model.LatencySource
import com.example.model.LatencyTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InputLatencyTrackerTest {

    @Test
    fun recordOsEventLatency_computesHardwareAndSoftwareMillisecondsAccurately() {
        var uptimeMs = 10_005L
        val tracker = InputLatencyTracker(
            uptimeMillisProvider = { uptimeMs },
            nanoTimeProvider = { 0L }
        )

        // Hardware press at 10_000ms, arrived at 10_005ms (5.00 ms OS dispatch),
        // software pipeline ran 450_000 ns (0.45 ms) -> total 5.45 ms.
        val stats = tracker.recordOsEventLatency(
            buttonLabel = "A",
            source = LatencySource.PHYSICAL_GAMEPAD,
            hardwareEventTimeMs = 10_000L,
            pipelineStartNs = 1_000_000L,
            pipelineEndNs = 1_450_000L,
            mappedKeyLabel = "KEYCODE_BUTTON_A",
            timestampLabel = "12:00:00.005"
        )

        assertEquals(1, stats.sampleCount)
        assertEquals("A", stats.lastMeasuredButton)
        assertEquals(LatencySource.PHYSICAL_GAMEPAD, stats.lastSource)
        assertEquals(LatencyTier.ULTRA_LOW, stats.tier)
        assertEquals(5.45, stats.lastLatencyMs ?: -1.0, 0.0001)
        assertEquals(5.00, stats.recentSamples.first().hardwareToAppMs, 0.0001)
        assertEquals(0.45, stats.recentSamples.first().softwarePipelineMs, 0.0001)
        assertEquals("5.45 ms", InputLatencyTracker.formatMs(stats.lastLatencyMs!!))
    }

    @Test
    fun recordStartToFinishLatency_measuresUsbPacketArrivalToSoftwareEmission() {
        val tracker = InputLatencyTracker(
            uptimeMillisProvider = { 0L },
            nanoTimeProvider = { 0L }
        )

        // USB packet arrived at 50_000_000 ns, software event emitted at 52_250_000 ns -> 2.25 ms
        val stats = tracker.recordStartToFinishLatency(
            buttonLabel = "RB",
            source = LatencySource.USB_XINPUT,
            startNs = 50_000_000L,
            finishNs = 52_250_000L,
            mappedKeyLabel = "KEYCODE_BUTTON_R1",
            timestampLabel = "12:00:01.000"
        )

        assertEquals(1, stats.sampleCount)
        assertEquals(2.25, stats.lastLatencyMs ?: -1.0, 0.0001)
        assertEquals(LatencySource.USB_XINPUT, stats.lastSource)
        assertEquals(LatencyTier.ULTRA_LOW, stats.tier)
    }

    @Test
    fun rollingStatisticsAndJitterAndTierClassification_areAccurate() {
        var uptimeMs = 1_000L
        val tracker = InputLatencyTracker(
            uptimeMillisProvider = { uptimeMs },
            nanoTimeProvider = { 0L },
            maxSamples = 3
        )

        // Sample 1: 4.0 ms
        uptimeMs = 1_004L
        tracker.recordOsEventLatency("A", LatencySource.PHYSICAL_GAMEPAD, 1_000L, 0L, 0L, "A", "01")
        // Sample 2: 12.0 ms (Responsive tier <= 20ms)
        uptimeMs = 2_012L
        val midStats = tracker.recordOsEventLatency("B", LatencySource.PHYSICAL_GAMEPAD, 2_000L, 0L, 0L, "B", "02")
        assertEquals(LatencyTier.RESPONSIVE, midStats.tier)

        // Sample 3: 24.0 ms (Elevated tier > 20ms)
        uptimeMs = 3_024L
        tracker.recordOsEventLatency("X", LatencySource.PHYSICAL_GAMEPAD, 3_000L, 0L, 0L, "X", "03")

        // Sample 4: 10.0 ms -> evicts Sample 1 (4.0 ms) from maxSamples=3 window, leaving [12.0, 24.0, 10.0]
        uptimeMs = 4_010L
        val stats = tracker.recordOsEventLatency("Y", LatencySource.PHYSICAL_GAMEPAD, 4_000L, 0L, 0L, "Y", "04")

        assertEquals(4, stats.sampleCount)
        assertEquals(3, stats.recentSamples.size)
        assertEquals("Y", stats.recentSamples.first().buttonLabel)
        assertEquals(10.0, stats.minMs, 0.0001)
        assertEquals(24.0, stats.maxMs, 0.0001)
        // Average of [12.0, 24.0, 10.0] = 46.0 / 3 = 15.3333...
        assertEquals(46.0 / 3.0, stats.averageMs, 0.001)
        assertTrue(stats.jitterMs > 5.0)
        assertEquals(LatencyTier.RESPONSIVE, stats.tier)
    }

    @Test
    fun resetAndInvalidTimestamps_behaveSafely() {
        val tracker = InputLatencyTracker(
            uptimeMillisProvider = { 500L },
            nanoTimeProvider = { 0L }
        )

        // Negative delta or non-positive hardwareEventTime clamps safely to 0.0 + pipeline
        val clamped = tracker.recordOsEventLatency(
            buttonLabel = "START",
            source = LatencySource.PHYSICAL_GAMEPAD,
            hardwareEventTimeMs = 900L, // ahead of clock
            pipelineStartNs = 2_000_000L,
            pipelineEndNs = 2_500_000L,
            mappedKeyLabel = "KEYCODE_BUTTON_START",
            timestampLabel = "12:00:05.000"
        )
        assertEquals(0.50, clamped.lastLatencyMs ?: -1.0, 0.0001)

        val cleared = tracker.reset()
        assertNull(cleared.lastLatencyMs)
        assertEquals(0, cleared.sampleCount)
        assertEquals(0.0, cleared.averageMs, 0.0001)
        assertEquals(LatencyTier.IDLE, cleared.tier)
        assertTrue(cleared.recentSamples.isEmpty())
    }
}

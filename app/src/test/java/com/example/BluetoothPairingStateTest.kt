package com.example

import com.example.model.BluetoothPairingStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothPairingStateTest {

    @Test
    fun startSetsActiveCountdownAndDiscoverableFlag() {
        val sm = BluetoothPairingStateMachine()
        val state = sm.start(durationSeconds = 180, discoverableGranted = true)

        assertTrue(state.isActive)
        assertTrue(state.isDiscoverableGranted)
        assertEquals(180, state.secondsRemaining)
        assertEquals(180, state.durationSeconds)
    }

    @Test
    fun tickDecrementsAndCompletesAtZero() {
        val sm = BluetoothPairingStateMachine()
        sm.start(durationSeconds = 2, discoverableGranted = true)

        val t1 = sm.tick()
        assertTrue(t1.isActive)
        assertEquals(1, t1.secondsRemaining)

        val t2 = sm.tick()
        assertFalse(t2.isActive)
        assertFalse(t2.isDiscoverableGranted)
        assertEquals(0, t2.secondsRemaining)
    }

    @Test
    fun applyDiscoverableResultUpdatesDurationOrFallbackMessage() {
        val sm = BluetoothPairingStateMachine()
        sm.start(durationSeconds = 180, discoverableGranted = true)

        val capped = sm.applyDiscoverableResult(120)
        assertTrue(capped.isActive)
        assertTrue(capped.isDiscoverableGranted)
        assertEquals(120, capped.secondsRemaining)

        val denied = sm.applyDiscoverableResult(0)
        assertTrue(denied.isActive)
        assertFalse(denied.isDiscoverableGranted)
        assertEquals(120, denied.secondsRemaining)
    }

    @Test
    fun hostConnectAndCancelStopPairingPulse() {
        val sm = BluetoothPairingStateMachine()
        sm.start(durationSeconds = 60, discoverableGranted = true)

        val connected = sm.onHostConnected("Gaming PC")
        assertFalse(connected.isActive)
        assertEquals(0, connected.secondsRemaining)
        assertTrue(connected.statusMessage.orEmpty().contains("Gaming PC"))

        sm.start(durationSeconds = 60, discoverableGranted = true)
        val cancelled = sm.cancel()
        assertFalse(cancelled.isActive)
        assertFalse(cancelled.isDiscoverableGranted)
        assertEquals(0, cancelled.secondsRemaining)
    }
}

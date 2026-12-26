package com.example

import com.example.hardware.UdpPacketSender
import com.example.hardware.WifiUdpRelayTransport
import com.example.model.ControllerInputState
import com.example.model.XboxButton
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiUdpRelayTest {

    private class FakeUdpSender : UdpPacketSender {
        data class SentPacket(val host: String, val port: Int, val payload: ByteArray)
        val packets = mutableListOf<SentPacket>()
        var shouldThrow = false
        var closed = false

        override fun send(host: String, port: Int, payload: ByteArray) {
            if (shouldThrow) error("Network unreachable")
            packets += SentPacket(host, port, payload)
        }

        override fun close() {
            closed = true
        }
    }

    @Test
    fun startValidatesHostAndPort() {
        val transport = WifiUdpRelayTransport(FakeUdpSender(), Dispatchers.Unconfined)
        assertTrue(transport.start("", 36000, true).isFailure)
        assertFalse(transport.status.value.isActive)
        assertNotNull(transport.status.value.lastError)

        assertTrue(transport.start("192.168.1.50", 80, true).isFailure)
        assertFalse(transport.status.value.isActive)

        assertTrue(transport.start("192.168.1.50", 36000, true).isSuccess)
        assertTrue(transport.status.value.isActive)
        assertNull(transport.status.value.lastError)
        transport.release()
    }

    @Test
    fun sends23ByteFramedAnd20ByteRawXInputPackets() {
        val fake = FakeUdpSender()
        val transport = WifiUdpRelayTransport(fake, Dispatchers.Unconfined)
        transport.start("192.168.1.77", 36000, useFramedPacket = true)

        val state = ControllerInputState(
            buttons = setOf(XboxButton.A, XboxButton.RB),
            leftStickX = 0.5f,
            rightTrigger = 1.0f
        )
        transport.sendControllerState(state)

        assertEquals(1, fake.packets.size)
        val framed = fake.packets.first()
        assertEquals("192.168.1.77", framed.host)
        assertEquals(36000, framed.port)
        assertEquals(23, framed.payload.size)
        assertEquals(0xAA.toByte(), framed.payload[0])
        assertEquals(0x55.toByte(), framed.payload[1])
        assertEquals(1L, transport.status.value.packetsSent)

        // Switch to 20-byte raw XInput
        transport.setFramedMode(false)
        transport.sendControllerState(state)
        assertEquals(2, fake.packets.size)
        assertEquals(20, fake.packets[1].payload.size)
        assertEquals(0x00.toByte(), fake.packets[1].payload[0])
        assertEquals(0x14.toByte(), fake.packets[1].payload[1])

        transport.stop()
        assertTrue(fake.closed)
        assertFalse(transport.status.value.isActive)
        transport.release()
    }

    @Test
    fun recordsSendErrorWithoutCrashing() {
        val fake = FakeUdpSender().apply { shouldThrow = true }
        val transport = WifiUdpRelayTransport(fake, Dispatchers.Unconfined)
        transport.start("10.0.0.5", 36000, useFramedPacket = true)
        transport.sendControllerState(ControllerInputState(buttons = setOf(XboxButton.START)))

        assertEquals(0L, transport.status.value.packetsSent)
        assertEquals("Network unreachable", transport.status.value.lastError)
        transport.release()
    }
}

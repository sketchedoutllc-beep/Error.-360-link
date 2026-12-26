package com.example

import com.example.model.ControllerInputState
import com.example.model.UsbBridgeFrameAccumulator
import com.example.model.UsbBridgeProtocol
import com.example.model.UsbInputBridgeCodec
import com.example.model.XInputPacketCodec
import com.example.model.XboxButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbInputBridgeCodecTest {

    private fun sampleState(): ControllerInputState = ControllerInputState(
        buttons = setOf(XboxButton.A, XboxButton.RB, XboxButton.DPAD_UP),
        leftStickX = 0.5f,
        leftStickY = -0.25f,
        rightStickX = -0.75f,
        rightStickY = 0.5f,
        leftTrigger = 0.4f,
        rightTrigger = 0.9f,
        playerSlot = 2
    )

    @Test
    fun encodeOutgoingFrameMatchesSelectedWireProtocol() {
        val state = sampleState()

        val framed = UsbInputBridgeCodec.encodeOutgoingFrame(state, UsbBridgeProtocol.FRAMED_XINPUT_23B)
        assertEquals(23, framed.size)
        assertEquals(0xAA.toByte(), framed[0])
        assertEquals(0x55.toByte(), framed[1])
        assertEquals(UsbInputBridgeCodec.computeXorChecksum(framed, offset = 2), framed[22])

        val rawXInput = UsbInputBridgeCodec.encodeOutgoingFrame(state, UsbBridgeProtocol.RAW_XINPUT_20B)
        assertEquals(20, rawXInput.size)
        assertEquals(0x00.toByte(), rawXInput[0])
        assertEquals(0x14.toByte(), rawXInput[1])

        val hid13 = UsbInputBridgeCodec.encodeOutgoingFrame(state, UsbBridgeProtocol.HID_GAMEPAD_13B)
        assertEquals(13, hid13.size)
    }

    @Test
    fun accumulatorReassemblesSplitAndCoalescedFramedPackets() {
        val state1 = sampleState()
        val state2 = ControllerInputState(
            buttons = setOf(XboxButton.Y, XboxButton.START),
            leftTrigger = 1f
        )
        val frame1 = UsbInputBridgeCodec.encodeOutgoingFrame(state1, UsbBridgeProtocol.FRAMED_XINPUT_23B)
        val frame2 = UsbInputBridgeCodec.encodeOutgoingFrame(state2, UsbBridgeProtocol.FRAMED_XINPUT_23B)

        val accumulator = UsbBridgeFrameAccumulator()

        // Split frame1 into 3 partial transfers
        val r1 = accumulator.feed(frame1.copyOfRange(0, 7))
        assertTrue(r1.packets.isEmpty())
        assertEquals(0, r1.checksumErrors)

        val r2 = accumulator.feed(frame1.copyOfRange(7, 18))
        assertTrue(r2.packets.isEmpty())
        assertEquals(0, r2.checksumErrors)

        // Final chunk contains remainder of frame1 + entire frame2 coalesced
        val tailAndFrame2 = frame1.copyOfRange(18, 23) + frame2
        val r3 = accumulator.feed(tailAndFrame2)
        assertEquals(2, r3.packets.size)
        assertEquals(0, r3.checksumErrors)
        assertEquals(state1.buttons, r3.packets[0].state.buttons)
        assertEquals(state2.buttons, r3.packets[1].state.buttons)
    }

    @Test
    fun accumulatorCountsBadChecksumAndResyncsOnNextValidFrame() {
        val validState = ControllerInputState(buttons = setOf(XboxButton.X, XboxButton.LB))
        val validFrame = UsbInputBridgeCodec.encodeOutgoingFrame(validState, UsbBridgeProtocol.FRAMED_XINPUT_23B)
        val corruptedFrame = validFrame.copyOf().apply {
            this[22] = (this[22].toInt() xor 0xFF).toByte()
        }
        val noise = byteArrayOf(0x12, 0x34, 0xAA.toByte(), 0x00)

        val accumulator = UsbBridgeFrameAccumulator()
        val result = accumulator.feed(noise + corruptedFrame + validFrame)

        assertTrue(result.checksumErrors >= 1)
        assertEquals(1, result.packets.size)
        assertEquals(UsbBridgeProtocol.FRAMED_XINPUT_23B, result.packets[0].protocol)
        assertEquals(validState.buttons, result.packets[0].state.buttons)
    }

    @Test
    fun accumulatorReassemblesRawXInputAndHidStreams() {
        val state = ControllerInputState(buttons = setOf(XboxButton.B, XboxButton.DPAD_LEFT))

        val rawAcc = UsbBridgeFrameAccumulator()
        val rawFrame = UsbInputBridgeCodec.encodeOutgoingFrame(state, UsbBridgeProtocol.RAW_XINPUT_20B)
        assertTrue(rawAcc.feed(rawFrame.copyOfRange(0, 9), expectedProtocol = UsbBridgeProtocol.RAW_XINPUT_20B).packets.isEmpty())
        val rawRes = rawAcc.feed(rawFrame.copyOfRange(9, 20), expectedProtocol = UsbBridgeProtocol.RAW_XINPUT_20B)
        assertEquals(1, rawRes.packets.size)
        assertEquals(UsbBridgeProtocol.RAW_XINPUT_20B, rawRes.packets[0].protocol)
        assertEquals(state.buttons, rawRes.packets[0].state.buttons)

        val hidAcc = UsbBridgeFrameAccumulator()
        val hidFrame = UsbInputBridgeCodec.encodeOutgoingFrame(state, UsbBridgeProtocol.HID_GAMEPAD_13B)
        assertTrue(hidAcc.feed(hidFrame.copyOfRange(0, 5), expectedProtocol = UsbBridgeProtocol.HID_GAMEPAD_13B).packets.isEmpty())
        val hidRes = hidAcc.feed(hidFrame.copyOfRange(5, 13), expectedProtocol = UsbBridgeProtocol.HID_GAMEPAD_13B)
        assertEquals(1, hidRes.packets.size)
        assertEquals(UsbBridgeProtocol.HID_GAMEPAD_13B, hidRes.packets[0].protocol)
        assertEquals(state.buttons, hidRes.packets[0].state.buttons)
    }

    @Test
    fun decodeDiscreteUsbPacketHandlesWirelessReceiverAndHidReportIdPackets() {
        val state = ControllerInputState(buttons = setOf(XboxButton.A, XboxButton.GUIDE))
        val xinput20 = XInputPacketCodec.encodeXInput20ByteReport(state)
        val wirelessHeader = byteArrayOf(0x08, 0x00, 0x00, 0xF0.toByte())
        val wirelessPacket = wirelessHeader + xinput20

        val decodedWireless = UsbInputBridgeCodec.decodeDiscreteUsbPacket(
            bytes = wirelessPacket,
            isWirelessReceiver = true
        )
        assertNotNull(decodedWireless)
        assertEquals(UsbBridgeProtocol.RAW_XINPUT_20B, decodedWireless!!.protocol)
        assertEquals(state.buttons, decodedWireless.state.buttons)

        val hid13 = XInputPacketCodec.encodeHidGamepadReport(state)
        val hid14WithReportId = byteArrayOf(XInputPacketCodec.HID_REPORT_ID_GAMEPAD.toByte()) + hid13
        val decodedHid = UsbInputBridgeCodec.decodeDiscreteUsbPacket(bytes = hid14WithReportId)
        assertNotNull(decodedHid)
        assertEquals(UsbBridgeProtocol.HID_GAMEPAD_13B, decodedHid!!.protocol)
        assertEquals(state.buttons, decodedHid.state.buttons)
    }
}

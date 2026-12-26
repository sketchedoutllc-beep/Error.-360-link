package com.example

import com.example.model.ControllerInputState
import com.example.model.ControllerProfile
import com.example.model.ControllerTuningEngine
import com.example.model.ResponseCurve
import com.example.model.XInputPacketCodec
import com.example.model.XboxButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerCodecAndTuningTest {

    @Test
    fun xinput20ByteRoundTripPreservesButtonsAndAxes() {
        val input = ControllerInputState(
            buttons = setOf(XboxButton.A, XboxButton.RB, XboxButton.START, XboxButton.DPAD_UP),
            leftStickX = 0.75f,
            leftStickY = -0.50f,
            rightStickX = -0.25f,
            rightStickY = 1.0f,
            leftTrigger = 0.5f,
            rightTrigger = 1.0f
        )

        val packet = XInputPacketCodec.encodeXInput20ByteReport(input)
        assertEquals(20, packet.size)
        assertEquals(0x00.toByte(), packet[0])
        assertEquals(0x14.toByte(), packet[1])

        val decoded = XInputPacketCodec.decodeXInput20ByteReport(packet)
        assertNotNull(decoded)
        assertEquals(input.buttons, decoded!!.buttons)
        assertEquals(0.75f, decoded.leftStickX, 0.01f)
        assertEquals(-0.50f, decoded.leftStickY, 0.01f)
        assertEquals(-0.25f, decoded.rightStickX, 0.01f)
        assertEquals(1.0f, decoded.rightStickY, 0.01f)
        assertEquals(0.5f, decoded.leftTrigger, 0.01f)
        assertEquals(1.0f, decoded.rightTrigger, 0.01f)
    }

    @Test
    fun hidGamepadReportEncodesButtonsHatSticksAndTriggers() {
        val input = ControllerInputState(
            buttons = setOf(XboxButton.A, XboxButton.Y, XboxButton.DPAD_UP, XboxButton.DPAD_RIGHT),
            leftStickX = 1.0f,
            leftStickY = 0.0f,
            rightTrigger = 1.0f
        )

        val hid = XInputPacketCodec.encodeHidGamepadReport(input)
        assertEquals(13, hid.size)
        // A = bit 0, Y = bit 3 -> 0x09
        assertEquals(0x09.toByte(), hid[0])
        // Hat switch UP+RIGHT = 2 (NE)
        assertEquals(0x02.toByte(), hid[2])
        // Right trigger = 255
        assertEquals(0xFF.toByte(), hid[12])
    }

    @Test
    fun tuningEngineAppliesDeadzoneHairlineRemapAndTurbo() {
        val profile = ControllerProfile(
            id = "test",
            name = "Test",
            deadzone = 0.15f,
            triggerHairline = 0.50f,
            curve = ResponseCurve.PRECISION,
            turboButtons = setOf(XboxButton.X),
            buttonRemap = mapOf(XboxButton.A to XboxButton.B)
        )

        val raw = ControllerInputState(
            buttons = setOf(XboxButton.A, XboxButton.X),
            leftStickX = 0.10f, // inside 0.15 deadzone
            leftStickY = 0.05f,
            rightTrigger = 0.60f // exceeds 1 - 0.50 hairline
        )

        val tunedOn = ControllerTuningEngine.applyTuning(raw, profile, turboPulseOn = true)
        assertEquals(0f, tunedOn.leftStickX, 0.001f)
        assertEquals(0f, tunedOn.leftStickY, 0.001f)
        assertEquals(1.0f, tunedOn.rightTrigger, 0.001f)
        assertTrue(XboxButton.B in tunedOn.buttons)
        assertFalse(XboxButton.A in tunedOn.buttons)
        assertTrue(XboxButton.X in tunedOn.buttons)

        val tunedOff = ControllerTuningEngine.applyTuning(raw, profile, turboPulseOn = false)
        assertFalse(XboxButton.X in tunedOff.buttons)
        assertTrue(XboxButton.B in tunedOff.buttons)
    }

    @Test
    fun switchingGameProfilesChangesButtonRemapBehavior() {
        val shooterPreset = ControllerProfile.Presets.first { it.id == "fps_bumper_jumper" }
        val racingPreset = ControllerProfile.Presets.first { it.id == "racing_clutch" }

        val rawInput = ControllerInputState(buttons = setOf(XboxButton.LB, XboxButton.A))

        // In shooter bumper-jumper: LB -> A and A -> LB
        val tunedShooter = ControllerTuningEngine.applyTuning(rawInput, shooterPreset, turboPulseOn = true)
        assertTrue(XboxButton.A in tunedShooter.buttons)
        assertTrue(XboxButton.LB in tunedShooter.buttons)

        // In racing clutch: A -> LB
        val tunedRacing = ControllerTuningEngine.applyTuning(ControllerInputState(buttons = setOf(XboxButton.A)), racingPreset, turboPulseOn = true)
        assertTrue(XboxButton.LB in tunedRacing.buttons)
        assertFalse(XboxButton.A in tunedRacing.buttons)
    }
}

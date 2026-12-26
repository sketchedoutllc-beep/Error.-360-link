package com.example

import android.view.InputDevice
import android.view.KeyEvent
import com.example.model.AndroidKeyEventFactory
import com.example.model.ControllerInputState
import com.example.model.InputTransportSource
import com.example.model.XInputPacketCodec
import com.example.model.Xbox360KeyEventMapper
import com.example.model.Xbox360KeyEventStreamTranslator
import com.example.model.XboxButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Xbox360KeyEventMapperTest {

    private val jvmNoOpFactory: AndroidKeyEventFactory = { _, _, _, _, _, _, _ -> null }

    @Test
    fun mapsAllXbox360ButtonsBidirectionallyToAndroidKeyCodes() {
        for (button in XboxButton.entries) {
            val code = Xbox360KeyEventMapper.toAndroidKeyCode(button)
            assertTrue("Expected valid keycode for $button", code != KeyEvent.KEYCODE_UNKNOWN)
            assertEquals(button, Xbox360KeyEventMapper.fromAndroidKeyCode(code))
        }
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, Xbox360KeyEventMapper.toAndroidKeyCode(XboxButton.A))
        assertEquals(KeyEvent.KEYCODE_BUTTON_L1, Xbox360KeyEventMapper.toAndroidKeyCode(XboxButton.LB))
        assertEquals(KeyEvent.KEYCODE_BUTTON_R1, Xbox360KeyEventMapper.toAndroidKeyCode(XboxButton.RB))
        assertEquals(KeyEvent.KEYCODE_BUTTON_SELECT, Xbox360KeyEventMapper.toAndroidKeyCode(XboxButton.BACK))
        assertEquals(KeyEvent.KEYCODE_BUTTON_MODE, Xbox360KeyEventMapper.toAndroidKeyCode(XboxButton.GUIDE))
        assertEquals(KeyEvent.KEYCODE_BUTTON_THUMBL, Xbox360KeyEventMapper.toAndroidKeyCode(XboxButton.L3))
        assertEquals(KeyEvent.KEYCODE_BUTTON_THUMBR, Xbox360KeyEventMapper.toAndroidKeyCode(XboxButton.R3))
    }

    @Test
    fun translatesRawUsbXInputPacketsToAndroidKeyEvents() {
        val idleUsb = XInputPacketCodec.encodeXInput20ByteReport(ControllerInputState())
        val pressedUsb = XInputPacketCodec.encodeXInput20ByteReport(
            ControllerInputState(
                buttons = setOf(XboxButton.A, XboxButton.DPAD_RIGHT, XboxButton.START),
                rightTrigger = 0.85f
            )
        )

        val downEvents = Xbox360KeyEventMapper.translateRawUsbXInput(
            previousPacket = idleUsb,
            currentPacket = pressedUsb,
            eventTimeMs = 1000L,
            keyEventFactory = jvmNoOpFactory
        )

        assertEquals(4, downEvents.size)
        assertTrue(downEvents.all { it.action == KeyEvent.ACTION_DOWN })
        assertTrue(downEvents.all { it.sourceTransport == InputTransportSource.USB_XINPUT })

        val keyCodes = downEvents.map { it.androidKeyCode }.toSet()
        assertEquals(
            setOf(
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_BUTTON_START,
                KeyEvent.KEYCODE_BUTTON_R2
            ),
            keyCodes
        )

        val dpadMapped = downEvents.first { it.androidKeyCode == KeyEvent.KEYCODE_DPAD_RIGHT }
        assertTrue((dpadMapped.inputSource and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD)
        assertTrue((dpadMapped.inputSource and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD)

        // Release all
        val upEvents = Xbox360KeyEventMapper.translateRawUsbXInput(
            previousPacket = pressedUsb,
            currentPacket = idleUsb,
            eventTimeMs = 1120L,
            keyEventFactory = jvmNoOpFactory
        )
        assertEquals(4, upEvents.size)
        assertTrue(upEvents.all { it.action == KeyEvent.ACTION_UP })
    }

    @Test
    fun translatesRawBleHidReportsAndPreservesDownTimeInStream() {
        val translator = Xbox360KeyEventStreamTranslator(keyEventFactory = jvmNoOpFactory)

        val blePressX = XInputPacketCodec.encodeHidGamepadReport(
            ControllerInputState(buttons = setOf(XboxButton.X), leftTrigger = 0.75f)
        )
        val firstBatch = translator.onRawBleHid(blePressX, eventTimeMs = 500L)
        assertEquals(2, firstBatch.size)
        assertTrue(firstBatch.all { it.sourceTransport == InputTransportSource.BLE_HID })
        assertEquals(
            setOf(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_L2),
            firstBatch.map { it.androidKeyCode }.toSet()
        )
        assertTrue(firstBatch.all { it.downTimeMs == 500L && it.eventTimeMs == 500L })

        val bleReleaseAll = XInputPacketCodec.encodeHidGamepadReport(ControllerInputState())
        val releaseBatch = translator.onRawBleHid(bleReleaseAll, eventTimeMs = 680L)
        assertEquals(2, releaseBatch.size)
        assertTrue(releaseBatch.all { it.action == KeyEvent.ACTION_UP })
        assertTrue(releaseBatch.all { it.downTimeMs == 500L && it.eventTimeMs == 680L })
    }

    @Test
    fun appliesCustomButtonRemappingWhenTranslating() {
        val translator = Xbox360KeyEventStreamTranslator(
            digitalTriggersEnabled = false,
            keyEventFactory = jvmNoOpFactory
        )
        val remap = mapOf(XboxButton.A to XboxButton.Y)

        val rawA = XInputPacketCodec.encodeXInput20ByteReport(
            ControllerInputState(buttons = setOf(XboxButton.A))
        )
        val mapped = translator.onRawUsbXInput(rawA, buttonRemap = remap, eventTimeMs = 200L)
        assertEquals(1, mapped.size)
        assertEquals(KeyEvent.KEYCODE_BUTTON_Y, mapped.first().androidKeyCode)
        assertEquals(XboxButton.Y, mapped.first().sourceButton)
    }

    @Test
    fun appliesCustomAndroidKeyCodeRemappingToArbitraryKeys() {
        val translator = Xbox360KeyEventStreamTranslator(
            digitalTriggersEnabled = false,
            keyEventFactory = jvmNoOpFactory
        )
        // Remap A -> KEYCODE_SPACE (62) and X -> KEYCODE_BUTTON_2 (189)
        val customKeys = mapOf(
            XboxButton.A to KeyEvent.KEYCODE_SPACE,
            XboxButton.X to 189
        )

        val rawState = XInputPacketCodec.encodeXInput20ByteReport(
            ControllerInputState(buttons = setOf(XboxButton.A, XboxButton.X))
        )
        val downEvents = translator.onRawUsbXInput(
            packet = rawState,
            customKeyRemap = customKeys,
            eventTimeMs = 300L
        )

        assertEquals(2, downEvents.size)
        val keyCodes = downEvents.map { it.androidKeyCode }.toSet()
        assertEquals(setOf(KeyEvent.KEYCODE_SPACE, 189), keyCodes)
        assertTrue(downEvents.all { it.action == KeyEvent.ACTION_DOWN })

        // Release
        val idleState = XInputPacketCodec.encodeXInput20ByteReport(ControllerInputState())
        val upEvents = translator.onRawUsbXInput(
            packet = idleState,
            customKeyRemap = customKeys,
            eventTimeMs = 450L
        )
        assertEquals(2, upEvents.size)
        assertTrue(upEvents.all { it.action == KeyEvent.ACTION_UP })
        assertEquals(setOf(KeyEvent.KEYCODE_SPACE, 189), upEvents.map { it.androidKeyCode }.toSet())
    }
}

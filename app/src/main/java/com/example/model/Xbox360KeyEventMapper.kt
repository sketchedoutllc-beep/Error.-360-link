package com.example.model

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent

enum class InputTransportSource(val tag: String) {
    USB_XINPUT("USB"),
    BLE_HID("BLE"),
    TOUCH_DECK("TOUCH"),
    PHYSICAL_PAD("PAD")
}

typealias AndroidKeyEventFactory = (
    action: Int,
    keyCode: Int,
    downTimeMs: Long,
    eventTimeMs: Long,
    deviceId: Int,
    scanCode: Int,
    source: Int
) -> KeyEvent?

data class MappedAndroidKeyEvent(
    val sourceButton: XboxButton?,
    val androidKeyCode: Int,
    val keyCodeName: String,
    val action: Int,
    val downTimeMs: Long,
    val eventTimeMs: Long,
    val inputSource: Int,
    val sourceTransport: InputTransportSource,
    val keyEvent: KeyEvent?
) {
    fun formatSummary(): String {
        val verb = if (action == KeyEvent.ACTION_DOWN) "DOWN" else "UP"
        return "$verb $keyCodeName [${sourceTransport.tag}]"
    }
}

/**
 * Translates raw Xbox 360 S controller button & trigger events (from USB XInput packets,
 * BLE/Classic HID reports, or controller state snapshots) into standard Android [KeyEvent]s
 * compatible with Android games, emulators, and [android.view.View.dispatchKeyEvent].
 */
object Xbox360KeyEventMapper {

    const val DEFAULT_DIGITAL_TRIGGER_THRESHOLD = 0.50f

    private val xboxToAndroidKeyCode: Map<XboxButton, Int> = mapOf(
        XboxButton.A to KeyEvent.KEYCODE_BUTTON_A,
        XboxButton.B to KeyEvent.KEYCODE_BUTTON_B,
        XboxButton.X to KeyEvent.KEYCODE_BUTTON_X,
        XboxButton.Y to KeyEvent.KEYCODE_BUTTON_Y,
        XboxButton.LB to KeyEvent.KEYCODE_BUTTON_L1,
        XboxButton.RB to KeyEvent.KEYCODE_BUTTON_R1,
        XboxButton.BACK to KeyEvent.KEYCODE_BUTTON_SELECT,
        XboxButton.START to KeyEvent.KEYCODE_BUTTON_START,
        XboxButton.GUIDE to KeyEvent.KEYCODE_BUTTON_MODE,
        XboxButton.L3 to KeyEvent.KEYCODE_BUTTON_THUMBL,
        XboxButton.R3 to KeyEvent.KEYCODE_BUTTON_THUMBR,
        XboxButton.DPAD_UP to KeyEvent.KEYCODE_DPAD_UP,
        XboxButton.DPAD_DOWN to KeyEvent.KEYCODE_DPAD_DOWN,
        XboxButton.DPAD_LEFT to KeyEvent.KEYCODE_DPAD_LEFT,
        XboxButton.DPAD_RIGHT to KeyEvent.KEYCODE_DPAD_RIGHT
    )

    private val androidKeyCodeToXbox: Map<Int, XboxButton> =
        xboxToAndroidKeyCode.entries.associate { (k, v) -> v to k }

    private val keyCodeLabels: Map<Int, String> = mapOf(
        KeyEvent.KEYCODE_BUTTON_A to "KEYCODE_BUTTON_A",
        KeyEvent.KEYCODE_BUTTON_B to "KEYCODE_BUTTON_B",
        KeyEvent.KEYCODE_BUTTON_X to "KEYCODE_BUTTON_X",
        KeyEvent.KEYCODE_BUTTON_Y to "KEYCODE_BUTTON_Y",
        KeyEvent.KEYCODE_BUTTON_L1 to "KEYCODE_BUTTON_L1",
        KeyEvent.KEYCODE_BUTTON_R1 to "KEYCODE_BUTTON_R1",
        KeyEvent.KEYCODE_BUTTON_L2 to "KEYCODE_BUTTON_L2",
        KeyEvent.KEYCODE_BUTTON_R2 to "KEYCODE_BUTTON_R2",
        KeyEvent.KEYCODE_BUTTON_SELECT to "KEYCODE_BUTTON_SELECT",
        KeyEvent.KEYCODE_BUTTON_START to "KEYCODE_BUTTON_START",
        KeyEvent.KEYCODE_BUTTON_MODE to "KEYCODE_BUTTON_MODE",
        KeyEvent.KEYCODE_BUTTON_THUMBL to "KEYCODE_BUTTON_THUMBL",
        KeyEvent.KEYCODE_BUTTON_THUMBR to "KEYCODE_BUTTON_THUMBR",
        KeyEvent.KEYCODE_DPAD_UP to "KEYCODE_DPAD_UP",
        KeyEvent.KEYCODE_DPAD_DOWN to "KEYCODE_DPAD_DOWN",
        KeyEvent.KEYCODE_DPAD_LEFT to "KEYCODE_DPAD_LEFT",
        KeyEvent.KEYCODE_DPAD_RIGHT to "KEYCODE_DPAD_RIGHT"
    )

    val defaultKeyEventFactory: AndroidKeyEventFactory = { action, keyCode, downTimeMs, eventTimeMs, deviceId, scanCode, source ->
        KeyEvent(
            downTimeMs,
            eventTimeMs,
            action,
            keyCode,
            0,
            0,
            deviceId,
            scanCode,
            KeyEvent.FLAG_FROM_SYSTEM,
            source
        )
    }

    fun toAndroidKeyCode(button: XboxButton): Int =
        xboxToAndroidKeyCode[button] ?: KeyEvent.KEYCODE_UNKNOWN

    fun fromAndroidKeyCode(keyCode: Int): XboxButton? =
        androidKeyCodeToXbox[keyCode]

    fun keyCodeLabel(keyCode: Int): String =
        keyCodeLabels[keyCode] ?: "KEYCODE_$keyCode"

    fun resolveInputSource(keyCode: Int): Int =
        if (keyCode in setOf(
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT
            )
        ) {
            InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_DPAD
        } else {
            InputDevice.SOURCE_GAMEPAD
        }

    /**
     * Builds a standard Android [KeyEvent] with [InputDevice.SOURCE_GAMEPAD] (and
     * [InputDevice.SOURCE_DPAD] for D-Pad keys) for game compatibility.
     */
    fun createAndroidKeyEvent(
        action: Int,
        keyCode: Int,
        downTimeMs: Long,
        eventTimeMs: Long,
        deviceId: Int = -1,
        scanCode: Int = 0
    ): KeyEvent? = defaultKeyEventFactory(
        action,
        keyCode,
        downTimeMs,
        eventTimeMs,
        deviceId,
        scanCode,
        resolveInputSource(keyCode)
    )

    /**
     * Computes button and optional digital trigger (L2/R2) transitions between [previous]
     * and [current] states and returns ordered Android [MappedAndroidKeyEvent] items.
     */
    fun translateStateDiff(
        previous: ControllerInputState,
        current: ControllerInputState,
        source: InputTransportSource,
        buttonRemap: Map<XboxButton, XboxButton> = emptyMap(),
        customKeyRemap: Map<XboxButton, Int> = emptyMap(),
        digitalTriggersEnabled: Boolean = true,
        triggerThreshold: Float = DEFAULT_DIGITAL_TRIGGER_THRESHOLD,
        deviceId: Int = -1,
        eventTimeMs: Long = SystemClock.uptimeMillis(),
        downTimesByKeyCode: MutableMap<Int, Long>? = null,
        keyEventFactory: AndroidKeyEventFactory = defaultKeyEventFactory
    ): List<MappedAndroidKeyEvent> {
        val prevEffective = previous.buttons.map { buttonRemap[it] ?: it }.toSet()
        val currEffective = current.buttons.map { buttonRemap[it] ?: it }.toSet()

        val released = prevEffective - currEffective
        val pressed = currEffective - prevEffective

        val result = mutableListOf<MappedAndroidKeyEvent>()

        // Emit UP events first so clean key release precedes simultaneous presses
        for (btn in released) {
            val keyCode = customKeyRemap[btn] ?: toAndroidKeyCode(btn)
            val downTime = downTimesByKeyCode?.remove(keyCode) ?: eventTimeMs
            val inputSource = resolveInputSource(keyCode)
            result += MappedAndroidKeyEvent(
                sourceButton = btn,
                androidKeyCode = keyCode,
                keyCodeName = keyCodeLabel(keyCode),
                action = KeyEvent.ACTION_UP,
                downTimeMs = downTime,
                eventTimeMs = eventTimeMs,
                inputSource = inputSource,
                sourceTransport = source,
                keyEvent = keyEventFactory(
                    KeyEvent.ACTION_UP,
                    keyCode,
                    downTime,
                    eventTimeMs,
                    deviceId,
                    0,
                    inputSource
                )
            )
        }

        for (btn in pressed) {
            val keyCode = customKeyRemap[btn] ?: toAndroidKeyCode(btn)
            downTimesByKeyCode?.put(keyCode, eventTimeMs)
            val inputSource = resolveInputSource(keyCode)
            result += MappedAndroidKeyEvent(
                sourceButton = btn,
                androidKeyCode = keyCode,
                keyCodeName = keyCodeLabel(keyCode),
                action = KeyEvent.ACTION_DOWN,
                downTimeMs = eventTimeMs,
                eventTimeMs = eventTimeMs,
                inputSource = inputSource,
                sourceTransport = source,
                keyEvent = keyEventFactory(
                    KeyEvent.ACTION_DOWN,
                    keyCode,
                    eventTimeMs,
                    eventTimeMs,
                    deviceId,
                    0,
                    inputSource
                )
            )
        }

        if (digitalTriggersEnabled) {
            appendDigitalTriggerDiff(
                prevValue = previous.leftTrigger,
                currValue = current.leftTrigger,
                threshold = triggerThreshold,
                keyCode = KeyEvent.KEYCODE_BUTTON_L2,
                source = source,
                deviceId = deviceId,
                eventTimeMs = eventTimeMs,
                downTimesByKeyCode = downTimesByKeyCode,
                keyEventFactory = keyEventFactory,
                out = result
            )
            appendDigitalTriggerDiff(
                prevValue = previous.rightTrigger,
                currValue = current.rightTrigger,
                threshold = triggerThreshold,
                keyCode = KeyEvent.KEYCODE_BUTTON_R2,
                source = source,
                deviceId = deviceId,
                eventTimeMs = eventTimeMs,
                downTimesByKeyCode = downTimesByKeyCode,
                keyEventFactory = keyEventFactory,
                out = result
            )
        }

        return result
    }

    /**
     * Translates raw USB XInput 20-byte (or 24-byte Xbox 360 wireless receiver) packets
     * directly into standard Android [KeyEvent]s.
     */
    fun translateRawUsbXInput(
        previousPacket: ByteArray?,
        currentPacket: ByteArray,
        buttonRemap: Map<XboxButton, XboxButton> = emptyMap(),
        customKeyRemap: Map<XboxButton, Int> = emptyMap(),
        digitalTriggersEnabled: Boolean = true,
        triggerThreshold: Float = DEFAULT_DIGITAL_TRIGGER_THRESHOLD,
        deviceId: Int = -1,
        eventTimeMs: Long = SystemClock.uptimeMillis(),
        keyEventFactory: AndroidKeyEventFactory = defaultKeyEventFactory
    ): List<MappedAndroidKeyEvent> {
        val prevState = previousPacket?.let(::decodeRawUsbXInputPayload) ?: ControllerInputState()
        val currState = decodeRawUsbXInputPayload(currentPacket) ?: return emptyList()
        return translateStateDiff(
            previous = prevState,
            current = currState,
            source = InputTransportSource.USB_XINPUT,
            buttonRemap = buttonRemap,
            customKeyRemap = customKeyRemap,
            digitalTriggersEnabled = digitalTriggersEnabled,
            triggerThreshold = triggerThreshold,
            deviceId = deviceId,
            eventTimeMs = eventTimeMs,
            keyEventFactory = keyEventFactory
        )
    }

    /**
     * Translates raw BLE/Classic HID 13-byte (or 14-byte Report-ID-prefixed) packets
     * directly into standard Android [KeyEvent]s.
     */
    fun translateRawBleHid(
        previousHidReport: ByteArray?,
        currentHidReport: ByteArray,
        buttonRemap: Map<XboxButton, XboxButton> = emptyMap(),
        customKeyRemap: Map<XboxButton, Int> = emptyMap(),
        digitalTriggersEnabled: Boolean = true,
        triggerThreshold: Float = DEFAULT_DIGITAL_TRIGGER_THRESHOLD,
        deviceId: Int = -1,
        eventTimeMs: Long = SystemClock.uptimeMillis(),
        keyEventFactory: AndroidKeyEventFactory = defaultKeyEventFactory
    ): List<MappedAndroidKeyEvent> {
        val prevState = previousHidReport?.let(XInputPacketCodec::decodeHidGamepadReport)
            ?: ControllerInputState()
        val currState = XInputPacketCodec.decodeHidGamepadReport(currentHidReport) ?: return emptyList()
        return translateStateDiff(
            previous = prevState,
            current = currState,
            source = InputTransportSource.BLE_HID,
            buttonRemap = buttonRemap,
            customKeyRemap = customKeyRemap,
            digitalTriggersEnabled = digitalTriggersEnabled,
            triggerThreshold = triggerThreshold,
            deviceId = deviceId,
            eventTimeMs = eventTimeMs,
            keyEventFactory = keyEventFactory
        )
    }

    internal fun decodeRawUsbXInputPayload(packet: ByteArray): ControllerInputState? {
        val payload = if (packet.size >= 24 &&
            (packet[0].toInt() and 0x08) != 0 &&
            packet[4] == 0x00.toByte() &&
            packet[5] == 0x14.toByte()
        ) {
            packet.copyOfRange(4, packet.size)
        } else {
            packet
        }
        return XInputPacketCodec.decodeXInput20ByteReport(payload)
    }

    private fun appendDigitalTriggerDiff(
        prevValue: Float,
        currValue: Float,
        threshold: Float,
        keyCode: Int,
        source: InputTransportSource,
        deviceId: Int,
        eventTimeMs: Long,
        downTimesByKeyCode: MutableMap<Int, Long>?,
        keyEventFactory: AndroidKeyEventFactory,
        out: MutableList<MappedAndroidKeyEvent>
    ) {
        val wasDown = prevValue >= threshold
        val isDown = currValue >= threshold
        if (wasDown == isDown) return

        val action = if (isDown) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        val downTime = if (isDown) {
            downTimesByKeyCode?.put(keyCode, eventTimeMs)
            eventTimeMs
        } else {
            downTimesByKeyCode?.remove(keyCode) ?: eventTimeMs
        }
        val inputSource = resolveInputSource(keyCode)
        out += MappedAndroidKeyEvent(
            sourceButton = null,
            androidKeyCode = keyCode,
            keyCodeName = keyCodeLabel(keyCode),
            action = action,
            downTimeMs = downTime,
            eventTimeMs = eventTimeMs,
            inputSource = inputSource,
            sourceTransport = source,
            keyEvent = keyEventFactory(
                action,
                keyCode,
                downTime,
                eventTimeMs,
                deviceId,
                0,
                inputSource
            )
        )
    }
}

/**
 * Stateful stream translator that remembers the last [ControllerInputState] and key-down
 * timestamps across sequential USB XInput, BLE HID, or controller state updates.
 */
class Xbox360KeyEventStreamTranslator(
    private val digitalTriggersEnabled: Boolean = true,
    private val triggerThreshold: Float = Xbox360KeyEventMapper.DEFAULT_DIGITAL_TRIGGER_THRESHOLD,
    private val keyEventFactory: AndroidKeyEventFactory = Xbox360KeyEventMapper.defaultKeyEventFactory
) {
    private var lastState = ControllerInputState()
    private val downTimes = mutableMapOf<Int, Long>()

    fun onControllerState(
        newState: ControllerInputState,
        source: InputTransportSource,
        buttonRemap: Map<XboxButton, XboxButton> = emptyMap(),
        customKeyRemap: Map<XboxButton, Int> = emptyMap(),
        deviceId: Int = -1,
        eventTimeMs: Long = SystemClock.uptimeMillis()
    ): List<MappedAndroidKeyEvent> {
        val events = Xbox360KeyEventMapper.translateStateDiff(
            previous = lastState,
            current = newState,
            source = source,
            buttonRemap = buttonRemap,
            customKeyRemap = customKeyRemap,
            digitalTriggersEnabled = digitalTriggersEnabled,
            triggerThreshold = triggerThreshold,
            deviceId = deviceId,
            eventTimeMs = eventTimeMs,
            downTimesByKeyCode = downTimes,
            keyEventFactory = keyEventFactory
        )
        lastState = newState
        return events
    }

    fun onRawUsbXInput(
        packet: ByteArray,
        buttonRemap: Map<XboxButton, XboxButton> = emptyMap(),
        customKeyRemap: Map<XboxButton, Int> = emptyMap(),
        deviceId: Int = -1,
        eventTimeMs: Long = SystemClock.uptimeMillis()
    ): List<MappedAndroidKeyEvent> {
        val decoded = Xbox360KeyEventMapper.decodeRawUsbXInputPayload(packet) ?: return emptyList()
        return onControllerState(
            decoded,
            InputTransportSource.USB_XINPUT,
            buttonRemap,
            customKeyRemap,
            deviceId,
            eventTimeMs
        )
    }

    fun onRawBleHid(
        hidReport: ByteArray,
        buttonRemap: Map<XboxButton, XboxButton> = emptyMap(),
        customKeyRemap: Map<XboxButton, Int> = emptyMap(),
        deviceId: Int = -1,
        eventTimeMs: Long = SystemClock.uptimeMillis()
    ): List<MappedAndroidKeyEvent> {
        val decoded = XInputPacketCodec.decodeHidGamepadReport(hidReport) ?: return emptyList()
        return onControllerState(
            decoded,
            InputTransportSource.BLE_HID,
            buttonRemap,
            customKeyRemap,
            deviceId,
            eventTimeMs
        )
    }

    fun reset() {
        lastState = ControllerInputState()
        downTimes.clear()
    }
}

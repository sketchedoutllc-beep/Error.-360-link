package com.example.model

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

enum class XboxButton(val label: String, val shortLabel: String) {
    A("A Button", "A"),
    B("B Button", "B"),
    X("X Button", "X"),
    Y("Y Button", "Y"),
    LB("Left Bumper", "LB"),
    RB("Right Bumper", "RB"),
    BACK("Back", "BACK"),
    START("Start", "START"),
    GUIDE("Xbox Guide", "360"),
    L3("Left Stick Click", "L3"),
    R3("Right Stick Click", "R3"),
    DPAD_UP("D-Pad Up", "UP"),
    DPAD_DOWN("D-Pad Down", "DN"),
    DPAD_LEFT("D-Pad Left", "LT"),
    DPAD_RIGHT("D-Pad Right", "RT")
}

enum class ResponseCurve(val label: String, val description: String) {
    LINEAR("Linear 1:1", "Raw proportional thumbstick response"),
    PRECISION("Precision", "Finer micro-aim near center, full throw at edge"),
    AGGRESSIVE("Aggressive", "Fast ramp-up for arcade & fighting games")
}

enum class HapticStrength(val label: String, val amplitude: Int, val durationMs: Long) {
    OFF("Off", 0, 0L),
    CRISP("Crisp", 110, 14L),
    HEAVY("Heavy", 210, 26L)
}

enum class BluetoothTransportMode(val label: String, val subtitle: String) {
    DUAL_AUTO("Dual BT 5.0 Auto", "HID Gamepad + BLE 5.0 2M PHY HOGP"),
    CLASSIC_HID("Classic BT HID", "Maximum PC, Steam, Android & adapter compatibility"),
    BLE_5_HOGP("BLE 5.0 2M PHY", "Low-energy HID-over-GATT peripheral")
}

data class ControllerInputState(
    val buttons: Set<XboxButton> = emptySet(),
    val leftStickX: Float = 0f,
    val leftStickY: Float = 0f,
    val rightStickX: Float = 0f,
    val rightStickY: Float = 0f,
    val leftTrigger: Float = 0f,
    val rightTrigger: Float = 0f,
    val playerSlot: Int = 1
)

data class CustomAndroidKeyOption(
    val keyCode: Int,
    val label: String,
    val category: String
)

data class ControllerProfile(
    val id: String,
    val name: String,
    val gameGenre: String = "General",
    val deadzone: Float = 0.08f,
    val triggerHairline: Float = 0.10f,
    val curve: ResponseCurve = ResponseCurve.LINEAR,
    val hapticStrength: HapticStrength = HapticStrength.CRISP,
    val turboButtons: Set<XboxButton> = emptySet(),
    val turboRateHz: Int = 12,
    val buttonRemap: Map<XboxButton, XboxButton> = emptyMap(),
    val customKeyRemap: Map<XboxButton, Int> = emptyMap(),
    val updatedAtMs: Long = 0L
) {
    fun hasSameConfigAs(other: ControllerProfile): Boolean {
        return id == other.id &&
            name == other.name &&
            gameGenre == other.gameGenre &&
            abs(deadzone - other.deadzone) < 0.0005f &&
            abs(triggerHairline - other.triggerHairline) < 0.0005f &&
            curve == other.curve &&
            hapticStrength == other.hapticStrength &&
            turboButtons == other.turboButtons &&
            turboRateHz == other.turboRateHz &&
            buttonRemap == other.buttonRemap &&
            customKeyRemap == other.customKeyRemap
    }

    companion object {
        val CustomAndroidKeyOptions: List<CustomAndroidKeyOption> = listOf(
            // Gamepad Primary
            CustomAndroidKeyOption(96, "BUTTON_A (96)", "Gamepad"),
            CustomAndroidKeyOption(97, "BUTTON_B (97)", "Gamepad"),
            CustomAndroidKeyOption(99, "BUTTON_X (99)", "Gamepad"),
            CustomAndroidKeyOption(100, "BUTTON_Y (100)", "Gamepad"),
            CustomAndroidKeyOption(102, "BUTTON_L1 (102)", "Gamepad"),
            CustomAndroidKeyOption(103, "BUTTON_R1 (103)", "Gamepad"),
            CustomAndroidKeyOption(104, "BUTTON_L2 (104)", "Gamepad"),
            CustomAndroidKeyOption(105, "BUTTON_R2 (105)", "Gamepad"),
            CustomAndroidKeyOption(106, "THUMBL / L3 (106)", "Gamepad"),
            CustomAndroidKeyOption(107, "THUMBR / R3 (107)", "Gamepad"),
            CustomAndroidKeyOption(109, "BUTTON_SELECT (109)", "Gamepad"),
            CustomAndroidKeyOption(108, "BUTTON_START (108)", "Gamepad"),
            CustomAndroidKeyOption(110, "BUTTON_MODE / GUIDE (110)", "Gamepad"),
            CustomAndroidKeyOption(188, "BUTTON_1 (188)", "Gamepad"),
            CustomAndroidKeyOption(189, "BUTTON_2 (189)", "Gamepad"),
            CustomAndroidKeyOption(190, "BUTTON_3 (190)", "Gamepad"),
            CustomAndroidKeyOption(191, "BUTTON_4 (191)", "Gamepad"),
            // D-Pad / Navigation
            CustomAndroidKeyOption(19, "DPAD_UP (19)", "Navigation"),
            CustomAndroidKeyOption(20, "DPAD_DOWN (20)", "Navigation"),
            CustomAndroidKeyOption(21, "DPAD_LEFT (21)", "Navigation"),
            CustomAndroidKeyOption(22, "DPAD_RIGHT (22)", "Navigation"),
            CustomAndroidKeyOption(23, "DPAD_CENTER (23)", "Navigation"),
            CustomAndroidKeyOption(4, "BACK (4)", "System"),
            CustomAndroidKeyOption(3, "HOME (3)", "System"),
            CustomAndroidKeyOption(82, "MENU (82)", "System"),
            // Media & Volume
            CustomAndroidKeyOption(24, "VOLUME_UP (24)", "Media"),
            CustomAndroidKeyOption(25, "VOLUME_DOWN (25)", "Media"),
            CustomAndroidKeyOption(164, "VOLUME_MUTE (164)", "Media"),
            CustomAndroidKeyOption(85, "MEDIA_PLAY_PAUSE (85)", "Media"),
            CustomAndroidKeyOption(87, "MEDIA_NEXT (87)", "Media"),
            CustomAndroidKeyOption(88, "MEDIA_PREVIOUS (88)", "Media"),
            // Keyboard / Emulator Keys
            CustomAndroidKeyOption(62, "SPACE (62)", "Keyboard"),
            CustomAndroidKeyOption(66, "ENTER (66)", "Keyboard"),
            CustomAndroidKeyOption(111, "ESCAPE (111)", "Keyboard"),
            CustomAndroidKeyOption(67, "DEL / BACKSPACE (67)", "Keyboard"),
            CustomAndroidKeyOption(59, "SHIFT_LEFT (59)", "Keyboard"),
            CustomAndroidKeyOption(113, "CTRL_LEFT (113)", "Keyboard"),
            CustomAndroidKeyOption(57, "ALT_LEFT (57)", "Keyboard"),
            CustomAndroidKeyOption(61, "TAB (61)", "Keyboard"),
            CustomAndroidKeyOption(29, "KEY_A (29)", "Keyboard"),
            CustomAndroidKeyOption(30, "KEY_B (30)", "Keyboard"),
            CustomAndroidKeyOption(31, "KEY_C (31)", "Keyboard"),
            CustomAndroidKeyOption(52, "KEY_X (52)", "Keyboard"),
            CustomAndroidKeyOption(53, "KEY_Y (53)", "Keyboard"),
            CustomAndroidKeyOption(54, "KEY_Z (54)", "Keyboard"),
            CustomAndroidKeyOption(51, "KEY_W (51)", "Keyboard"),
            CustomAndroidKeyOption(47, "KEY_S (47)", "Keyboard")
        )

        fun keyLabelForCode(code: Int): String {
            return CustomAndroidKeyOptions.firstOrNull { it.keyCode == code }?.label
                ?: "KEYCODE_$code ($code)"
        }

        val Presets: List<ControllerProfile> = listOf(
            ControllerProfile(
                id = "default_360s",
                name = "Default 360 S",
                gameGenre = "All Games",
                deadzone = 0.08f,
                triggerHairline = 0.05f,
                curve = ResponseCurve.LINEAR,
                hapticStrength = HapticStrength.CRISP
            ),
            ControllerProfile(
                id = "fps_bumper_jumper",
                name = "FPS Bumper Jumper (Halo / CoD)",
                gameGenre = "Shooter",
                deadzone = 0.05f,
                triggerHairline = 0.50f,
                curve = ResponseCurve.PRECISION,
                hapticStrength = HapticStrength.CRISP,
                buttonRemap = mapOf(XboxButton.LB to XboxButton.A, XboxButton.A to XboxButton.LB)
            ),
            ControllerProfile(
                id = "racing_clutch",
                name = "Forza Sim Racing",
                gameGenre = "Racing",
                deadzone = 0.03f,
                triggerHairline = 0.02f,
                curve = ResponseCurve.PRECISION,
                hapticStrength = HapticStrength.HEAVY,
                buttonRemap = mapOf(XboxButton.A to XboxButton.LB)
            ),
            ControllerProfile(
                id = "fighting_arcade",
                name = "Arcade Fighter (Tekken / SF)",
                gameGenre = "Fighting",
                deadzone = 0.12f,
                triggerHairline = 0.35f,
                curve = ResponseCurve.AGGRESSIVE,
                hapticStrength = HapticStrength.CRISP,
                turboButtons = setOf(XboxButton.X, XboxButton.Y),
                turboRateHz = 16,
                buttonRemap = mapOf(XboxButton.RB to XboxButton.Y, XboxButton.R3 to XboxButton.B)
            ),
            ControllerProfile(
                id = "retro_keyboard",
                name = "RetroArch Emulator",
                gameGenre = "Retro / Emulation",
                deadzone = 0.06f,
                triggerHairline = 0.10f,
                curve = ResponseCurve.LINEAR,
                hapticStrength = HapticStrength.CRISP,
                customKeyRemap = mapOf(
                    XboxButton.A to 62,   // KEYCODE_SPACE
                    XboxButton.B to 67,   // KEYCODE_DEL
                    XboxButton.X to 29,   // KEYCODE_A
                    XboxButton.Y to 47,   // KEYCODE_S
                    XboxButton.START to 66, // KEYCODE_ENTER
                    XboxButton.BACK to 111  // KEYCODE_ESCAPE
                )
            ),
            ControllerProfile(
                id = "southpaw_tactical",
                name = "Southpaw Inverted",
                gameGenre = "Accessibility",
                deadzone = 0.07f,
                triggerHairline = 0.20f,
                curve = ResponseCurve.LINEAR,
                hapticStrength = HapticStrength.CRISP,
                buttonRemap = mapOf(
                    XboxButton.LB to XboxButton.RB,
                    XboxButton.RB to XboxButton.LB,
                    XboxButton.L3 to XboxButton.R3,
                    XboxButton.R3 to XboxButton.L3
                )
            )
        )
    }
}

object ControllerTuningEngine {
    fun applyTuning(
        raw: ControllerInputState,
        profile: ControllerProfile,
        turboPulseOn: Boolean
    ): ControllerInputState {
        val remappedButtons = mutableSetOf<XboxButton>()
        for (btn in raw.buttons) {
            if (btn in profile.turboButtons && !turboPulseOn) {
                continue
            }
            remappedButtons.add(profile.buttonRemap[btn] ?: btn)
        }

        val (lx, ly) = shapeStick(raw.leftStickX, raw.leftStickY, profile.deadzone, profile.curve)
        val (rx, ry) = shapeStick(raw.rightStickX, raw.rightStickY, profile.deadzone, profile.curve)

        val lt = shapeTrigger(raw.leftTrigger, profile.triggerHairline)
        val rt = shapeTrigger(raw.rightTrigger, profile.triggerHairline)

        return raw.copy(
            buttons = remappedButtons,
            leftStickX = lx,
            leftStickY = ly,
            rightStickX = rx,
            rightStickY = ry,
            leftTrigger = lt,
            rightTrigger = rt
        )
    }

    fun shapeStick(
        x: Float,
        y: Float,
        deadzone: Float,
        curve: ResponseCurve
    ): Pair<Float, Float> {
        val mag = hypot(x.toDouble(), y.toDouble()).toFloat()
        if (mag <= deadzone || mag < 1e-4f) return 0f to 0f

        val clampedMag = mag.coerceAtMost(1f)
        val normalizedMag = ((clampedMag - deadzone) / (1f - deadzone).coerceAtLeast(0.05f))
            .coerceIn(0f, 1f)
        val curvedMag = applyCurve(normalizedMag, curve)
        val scale = curvedMag / mag
        return (x * scale).coerceIn(-1f, 1f) to (y * scale).coerceIn(-1f, 1f)
    }

    fun applyCurve(value: Float, curve: ResponseCurve): Float {
        val v = value.coerceIn(0f, 1f)
        return when (curve) {
            ResponseCurve.LINEAR -> v
            ResponseCurve.PRECISION -> v.pow(1.65f)
            ResponseCurve.AGGRESSIVE -> v.pow(0.65f)
        }
    }

    private fun shapeTrigger(raw: Float, hairline: Float): Float {
        val clamped = raw.coerceIn(0f, 1f)
        if (clamped < 0.02f) return 0f
        if (hairline >= 0.25f && clamped >= (1f - hairline)) return 1f
        return clamped
    }
}

/**
 * Encodes and decodes authentic 20-byte Microsoft XInput USB reports
 * as well as standard 11-byte Bluetooth HID / BLE HOGP gamepad reports.
 */
object XInputPacketCodec {

    const val HID_REPORT_ID_GAMEPAD = 0x01
    const val HID_REPORT_ID_RUMBLE = 0x02

    /**
     * Standard Bluetooth HID / BLE HOGP Gamepad Report Descriptor.
     * Compatible with Windows 10/11, macOS, Linux, Android, SteamOS, and BT-to-360 adapters.
     *
     * Input Report (ID 1, 11 bytes payload):
     * - Bytes 0..1: 16 buttons (A, B, X, Y, LB, RB, Back, Start, L3, R3, Guide, unused x5)
     * - Byte 2: D-Pad Hat Switch (0 = centered, 1..8 = N..NW)
     * - Bytes 3..4: Left Stick X (int16 LE, -32767..32767)
     * - Bytes 5..6: Left Stick Y (int16 LE, -32767..32767)
     * - Bytes 7..8: Right Stick X (int16 LE, -32767..32767)
     * - Bytes 9..10: Right Stick Y (int16 LE, -32767..32767)
     * - Byte 11: Left Trigger (uint8 0..255)
     * - Byte 12: Right Trigger (uint8 0..255)
     *
     * Output Report (ID 2, 2 bytes payload):
     * - Byte 0: Left Heavy Rumble (0..255)
     * - Byte 1: Right Light Rumble (0..255)
     */
    val HID_GAMEPAD_REPORT_DESCRIPTOR: ByteArray = byteArrayOf(
        0x05.toByte(), 0x01.toByte(),       // Usage Page (Generic Desktop)
        0x09.toByte(), 0x05.toByte(),       // Usage (Game Pad)
        0xA1.toByte(), 0x01.toByte(),       // Collection (Application)
        0x85.toByte(), HID_REPORT_ID_GAMEPAD.toByte(), // Report ID (1)
        // 16 Buttons
        0x05.toByte(), 0x09.toByte(),       // Usage Page (Button)
        0x19.toByte(), 0x01.toByte(),       // Usage Minimum (Button 1)
        0x29.toByte(), 0x10.toByte(),       // Usage Maximum (Button 16)
        0x15.toByte(), 0x00.toByte(),       // Logical Minimum (0)
        0x25.toByte(), 0x01.toByte(),       // Logical Maximum (1)
        0x75.toByte(), 0x01.toByte(),       // Report Size (1)
        0x95.toByte(), 0x10.toByte(),       // Report Count (16)
        0x81.toByte(), 0x02.toByte(),       // Input (Data, Var, Abs)
        // Hat switch (D-Pad, 4 bits) + 4 bits padding
        0x05.toByte(), 0x01.toByte(),       // Usage Page (Generic Desktop)
        0x09.toByte(), 0x39.toByte(),       // Usage (Hat switch)
        0x15.toByte(), 0x01.toByte(),       // Logical Minimum (1)
        0x25.toByte(), 0x08.toByte(),       // Logical Maximum (8)
        0x35.toByte(), 0x00.toByte(),       // Physical Minimum (0)
        0x46.toByte(), 0x3B.toByte(), 0x01.toByte(), // Physical Maximum (315)
        0x65.toByte(), 0x14.toByte(),       // Unit (Eng Rot: Degree)
        0x75.toByte(), 0x04.toByte(),       // Report Size (4)
        0x95.toByte(), 0x01.toByte(),       // Report Count (1)
        0x81.toByte(), 0x42.toByte(),       // Input (Data, Var, Abs, Null)
        0x75.toByte(), 0x04.toByte(),       // Report Size (4) padding
        0x95.toByte(), 0x01.toByte(),       // Report Count (1)
        0x81.toByte(), 0x03.toByte(),       // Input (Const, Var, Abs)
        // 4 Thumbstick Axes (X, Y, Z, Rz) 16-bit signed (-32767..32767)
        0x05.toByte(), 0x01.toByte(),       // Usage Page (Generic Desktop)
        0x09.toByte(), 0x30.toByte(),       // Usage (X)
        0x09.toByte(), 0x31.toByte(),       // Usage (Y)
        0x09.toByte(), 0x32.toByte(),       // Usage (Z - Right X)
        0x09.toByte(), 0x35.toByte(),       // Usage (Rz - Right Y)
        0x16.toByte(), 0x01.toByte(), 0x80.toByte(), // Logical Minimum (-32767)
        0x26.toByte(), 0xFF.toByte(), 0x7F.toByte(), // Logical Maximum (32767)
        0x75.toByte(), 0x10.toByte(),       // Report Size (16)
        0x95.toByte(), 0x04.toByte(),       // Report Count (4)
        0x81.toByte(), 0x02.toByte(),       // Input (Data, Var, Abs)
        // 2 Analog Triggers (Brake=LT, Accelerator=RT) 8-bit unsigned (0..255)
        0x05.toByte(), 0x02.toByte(),       // Usage Page (Simulation Controls)
        0x09.toByte(), 0xC5.toByte(),       // Usage (Brake - LT)
        0x09.toByte(), 0xC4.toByte(),       // Usage (Accelerator - RT)
        0x15.toByte(), 0x00.toByte(),       // Logical Minimum (0)
        0x26.toByte(), 0xFF.toByte(), 0x00.toByte(), // Logical Maximum (255)
        0x75.toByte(), 0x08.toByte(),       // Report Size (8)
        0x95.toByte(), 0x02.toByte(),       // Report Count (2)
        0x81.toByte(), 0x02.toByte(),       // Input (Data, Var, Abs)
        // Output Report for Rumble Feedback (Report ID 2)
        0x85.toByte(), HID_REPORT_ID_RUMBLE.toByte(), // Report ID (2)
        0x05.toByte(), 0x0F.toByte(),       // Usage Page (Physical Interface)
        0x09.toByte(), 0x50.toByte(),       // Usage (Duration / Magnitude)
        0x15.toByte(), 0x00.toByte(),       // Logical Minimum (0)
        0x26.toByte(), 0xFF.toByte(), 0x00.toByte(), // Logical Maximum (255)
        0x75.toByte(), 0x08.toByte(),       // Report Size (8)
        0x95.toByte(), 0x02.toByte(),       // Report Count (2)
        0x91.toByte(), 0x02.toByte(),       // Output (Data, Var, Abs)
        0xC0.toByte()                       // End Collection
    )

    fun encodeHidGamepadReport(state: ControllerInputState): ByteArray {
        var btnMask = 0
        if (XboxButton.A in state.buttons) btnMask = btnMask or (1 shl 0)
        if (XboxButton.B in state.buttons) btnMask = btnMask or (1 shl 1)
        if (XboxButton.X in state.buttons) btnMask = btnMask or (1 shl 2)
        if (XboxButton.Y in state.buttons) btnMask = btnMask or (1 shl 3)
        if (XboxButton.LB in state.buttons) btnMask = btnMask or (1 shl 4)
        if (XboxButton.RB in state.buttons) btnMask = btnMask or (1 shl 5)
        if (XboxButton.BACK in state.buttons) btnMask = btnMask or (1 shl 6)
        if (XboxButton.START in state.buttons) btnMask = btnMask or (1 shl 7)
        if (XboxButton.L3 in state.buttons) btnMask = btnMask or (1 shl 8)
        if (XboxButton.R3 in state.buttons) btnMask = btnMask or (1 shl 9)
        if (XboxButton.GUIDE in state.buttons) btnMask = btnMask or (1 shl 10)

        val hat = encodeHatSwitch(state.buttons)
        val lx = floatToSigned16(state.leftStickX)
        val ly = floatToSigned16(state.leftStickY)
        val rx = floatToSigned16(state.rightStickX)
        val ry = floatToSigned16(state.rightStickY)
        val lt = (state.leftTrigger.coerceIn(0f, 1f) * 255f).roundToInt().toByte()
        val rt = (state.rightTrigger.coerceIn(0f, 1f) * 255f).roundToInt().toByte()

        return byteArrayOf(
            (btnMask and 0xFF).toByte(),
            ((btnMask ushr 8) and 0xFF).toByte(),
            (hat and 0x0F).toByte(),
            (lx and 0xFF).toByte(),
            ((lx ushr 8) and 0xFF).toByte(),
            (ly and 0xFF).toByte(),
            ((ly ushr 8) and 0xFF).toByte(),
            (rx and 0xFF).toByte(),
            ((rx ushr 8) and 0xFF).toByte(),
            (ry and 0xFF).toByte(),
            ((ry ushr 8) and 0xFF).toByte(),
            lt,
            rt
        )
    }

    /**
     * Encodes the exact 20-byte Microsoft Xbox 360 wired XInput report packet.
     */
    fun encodeXInput20ByteReport(state: ControllerInputState): ByteArray {
        var b2 = 0
        if (XboxButton.DPAD_UP in state.buttons) b2 = b2 or 0x01
        if (XboxButton.DPAD_DOWN in state.buttons) b2 = b2 or 0x02
        if (XboxButton.DPAD_LEFT in state.buttons) b2 = b2 or 0x04
        if (XboxButton.DPAD_RIGHT in state.buttons) b2 = b2 or 0x08
        if (XboxButton.START in state.buttons) b2 = b2 or 0x10
        if (XboxButton.BACK in state.buttons) b2 = b2 or 0x20
        if (XboxButton.L3 in state.buttons) b2 = b2 or 0x40
        if (XboxButton.R3 in state.buttons) b2 = b2 or 0x80

        var b3 = 0
        if (XboxButton.LB in state.buttons) b3 = b3 or 0x01
        if (XboxButton.RB in state.buttons) b3 = b3 or 0x02
        if (XboxButton.GUIDE in state.buttons) b3 = b3 or 0x04
        if (XboxButton.A in state.buttons) b3 = b3 or 0x10
        if (XboxButton.B in state.buttons) b3 = b3 or 0x20
        if (XboxButton.X in state.buttons) b3 = b3 or 0x40
        if (XboxButton.Y in state.buttons) b3 = b3 or 0x80

        val lt = (state.leftTrigger.coerceIn(0f, 1f) * 255f).roundToInt().toByte()
        val rt = (state.rightTrigger.coerceIn(0f, 1f) * 255f).roundToInt().toByte()
        val lx = floatToSigned16(state.leftStickX)
        val ly = floatToSigned16(-state.leftStickY) // XInput Y+ is up
        val rx = floatToSigned16(state.rightStickX)
        val ry = floatToSigned16(-state.rightStickY)

        return byteArrayOf(
            0x00, 0x14,
            b2.toByte(), b3.toByte(),
            lt, rt,
            (lx and 0xFF).toByte(), ((lx ushr 8) and 0xFF).toByte(),
            (ly and 0xFF).toByte(), ((ly ushr 8) and 0xFF).toByte(),
            (rx and 0xFF).toByte(), ((rx ushr 8) and 0xFF).toByte(),
            (ry and 0xFF).toByte(), ((ry ushr 8) and 0xFF).toByte(),
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00
        )
    }

    fun decodeXInput20ByteReport(bytes: ByteArray): ControllerInputState? {
        if (bytes.size < 14) return null
        if (bytes[0] != 0x00.toByte() || bytes[1] != 0x14.toByte()) return null
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        val buttons = mutableSetOf<XboxButton>()
        if ((b2 and 0x01) != 0) buttons += XboxButton.DPAD_UP
        if ((b2 and 0x02) != 0) buttons += XboxButton.DPAD_DOWN
        if ((b2 and 0x04) != 0) buttons += XboxButton.DPAD_LEFT
        if ((b2 and 0x08) != 0) buttons += XboxButton.DPAD_RIGHT
        if ((b2 and 0x10) != 0) buttons += XboxButton.START
        if ((b2 and 0x20) != 0) buttons += XboxButton.BACK
        if ((b2 and 0x40) != 0) buttons += XboxButton.L3
        if ((b2 and 0x80) != 0) buttons += XboxButton.R3

        if ((b3 and 0x01) != 0) buttons += XboxButton.LB
        if ((b3 and 0x02) != 0) buttons += XboxButton.RB
        if ((b3 and 0x04) != 0) buttons += XboxButton.GUIDE
        if ((b3 and 0x10) != 0) buttons += XboxButton.A
        if ((b3 and 0x20) != 0) buttons += XboxButton.B
        if ((b3 and 0x40) != 0) buttons += XboxButton.X
        if ((b3 and 0x80) != 0) buttons += XboxButton.Y

        val lt = (bytes[4].toInt() and 0xFF) / 255f
        val rt = (bytes[5].toInt() and 0xFF) / 255f
        val lx = signed16ToFloat(bytes[6], bytes[7])
        val ly = -signed16ToFloat(bytes[8], bytes[9])
        val rx = signed16ToFloat(bytes[10], bytes[11])
        val ry = -signed16ToFloat(bytes[12], bytes[13])

        return ControllerInputState(
            buttons = buttons,
            leftStickX = lx,
            leftStickY = ly,
            rightStickX = rx,
            rightStickY = ry,
            leftTrigger = lt,
            rightTrigger = rt
        )
    }

    fun decodeHidGamepadReport(bytes: ByteArray): ControllerInputState? {
        val offset = if (bytes.size >= 14 && bytes[0] == HID_REPORT_ID_GAMEPAD.toByte()) 1 else 0
        if (bytes.size - offset < 13) return null

        val btnLo = bytes[offset].toInt() and 0xFF
        val btnHi = bytes[offset + 1].toInt() and 0xFF
        val btnMask = btnLo or (btnHi shl 8)
        val buttons = mutableSetOf<XboxButton>()
        if ((btnMask and (1 shl 0)) != 0) buttons += XboxButton.A
        if ((btnMask and (1 shl 1)) != 0) buttons += XboxButton.B
        if ((btnMask and (1 shl 2)) != 0) buttons += XboxButton.X
        if ((btnMask and (1 shl 3)) != 0) buttons += XboxButton.Y
        if ((btnMask and (1 shl 4)) != 0) buttons += XboxButton.LB
        if ((btnMask and (1 shl 5)) != 0) buttons += XboxButton.RB
        if ((btnMask and (1 shl 6)) != 0) buttons += XboxButton.BACK
        if ((btnMask and (1 shl 7)) != 0) buttons += XboxButton.START
        if ((btnMask and (1 shl 8)) != 0) buttons += XboxButton.L3
        if ((btnMask and (1 shl 9)) != 0) buttons += XboxButton.R3
        if ((btnMask and (1 shl 10)) != 0) buttons += XboxButton.GUIDE

        decodeHatSwitch(bytes[offset + 2].toInt() and 0x0F, buttons)

        val lx = signed16ToFloat(bytes[offset + 3], bytes[offset + 4])
        val ly = signed16ToFloat(bytes[offset + 5], bytes[offset + 6])
        val rx = signed16ToFloat(bytes[offset + 7], bytes[offset + 8])
        val ry = signed16ToFloat(bytes[offset + 9], bytes[offset + 10])
        val lt = (bytes[offset + 11].toInt() and 0xFF) / 255f
        val rt = (bytes[offset + 12].toInt() and 0xFF) / 255f

        return ControllerInputState(
            buttons = buttons,
            leftStickX = lx,
            leftStickY = ly,
            rightStickX = rx,
            rightStickY = ry,
            leftTrigger = lt,
            rightTrigger = rt
        )
    }

    fun wrapBridgeFrame(xinput20: ByteArray): ByteArray {
        val frame = ByteArray(23)
        frame[0] = 0xAA.toByte()
        frame[1] = 0x55.toByte()
        xinput20.copyInto(frame, destinationOffset = 2, startIndex = 0, endIndex = 20)
        var xor = 0
        for (i in 0 until 20) {
            xor = xor xor (xinput20[i].toInt() and 0xFF)
        }
        frame[22] = xor.toByte()
        return frame
    }

    fun formatHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    private fun encodeHatSwitch(buttons: Set<XboxButton>): Int {
        val up = XboxButton.DPAD_UP in buttons
        val down = XboxButton.DPAD_DOWN in buttons
        val left = XboxButton.DPAD_LEFT in buttons
        val right = XboxButton.DPAD_RIGHT in buttons
        return when {
            up && right -> 2
            down && right -> 4
            down && left -> 6
            up && left -> 8
            up -> 1
            right -> 3
            down -> 5
            left -> 7
            else -> 0
        }
    }

    private fun decodeHatSwitch(hat: Int, out: MutableSet<XboxButton>) {
        when (hat) {
            1 -> out += XboxButton.DPAD_UP
            2 -> { out += XboxButton.DPAD_UP; out += XboxButton.DPAD_RIGHT }
            3 -> out += XboxButton.DPAD_RIGHT
            4 -> { out += XboxButton.DPAD_RIGHT; out += XboxButton.DPAD_DOWN }
            5 -> out += XboxButton.DPAD_DOWN
            6 -> { out += XboxButton.DPAD_DOWN; out += XboxButton.DPAD_LEFT }
            7 -> out += XboxButton.DPAD_LEFT
            8 -> { out += XboxButton.DPAD_LEFT; out += XboxButton.DPAD_UP }
        }
    }

    private fun floatToSigned16(v: Float): Int {
        val clamped = v.coerceIn(-1f, 1f)
        return if (abs(clamped) < 0.005f) 0 else (clamped * 32767f).roundToInt()
    }

    private fun signed16ToFloat(lo: Byte, hi: Byte): Float {
        val raw = ((hi.toInt() shl 8) or (lo.toInt() and 0xFF)).toShort().toInt()
        return (raw / 32767f).coerceIn(-1f, 1f)
    }
}

package com.example.model

enum class UsbBridgeDirection(val label: String, val description: String) {
    BIDIRECTIONAL("Full-Duplex", "Read USB controller/bridge RX and stream tuned TX out"),
    USB_INPUT_TO_WIRELESS("USB In -> Wireless", "Capture USB OTG controller/bridge and forward to BT & Relay"),
    APP_TO_USB_OUTPUT("App -> USB Out", "Stream deck, gamepad & cloud inputs out over USB bridge")
}

enum class UsbBridgeProtocol(val label: String, val byteSizeLabel: String) {
    FRAMED_XINPUT_23B("23B Framed (AA 55 + XOR)", "23 bytes"),
    RAW_XINPUT_20B("20B Raw XInput", "20 bytes"),
    HID_GAMEPAD_13B("13B HID Gamepad", "13 bytes")
}

data class UsbBridgeDecodedPacket(
    val state: ControllerInputState,
    val rawFrame: ByteArray,
    val protocol: UsbBridgeProtocol
)

data class UsbBridgeParseResult(
    val packets: List<UsbBridgeDecodedPacket>,
    val checksumErrors: Int
)

/**
 * Encodes outgoing USB bridge packets and reassembles/validates incoming
 * USB host / serial / accessory streams (including split transfers).
 */
object UsbInputBridgeCodec {

    fun encodeOutgoingFrame(
        state: ControllerInputState,
        protocol: UsbBridgeProtocol
    ): ByteArray {
        return when (protocol) {
            UsbBridgeProtocol.FRAMED_XINPUT_23B ->
                XInputPacketCodec.wrapBridgeFrame(XInputPacketCodec.encodeXInput20ByteReport(state))
            UsbBridgeProtocol.RAW_XINPUT_20B ->
                XInputPacketCodec.encodeXInput20ByteReport(state)
            UsbBridgeProtocol.HID_GAMEPAD_13B ->
                XInputPacketCodec.encodeHidGamepadReport(state)
        }
    }

    fun computeXorChecksum(payload20: ByteArray, offset: Int = 0): Byte {
        var xor = 0
        for (i in 0 until 20) {
            xor = xor xor (payload20[offset + i].toInt() and 0xFF)
        }
        return xor.toByte()
    }

    /**
     * Decodes an individual complete USB interrupt/bulk packet from an Xbox 360 controller,
     * Xbox 360 Wireless Receiver, or generic HID gamepad.
     */
    fun decodeDiscreteUsbPacket(
        bytes: ByteArray,
        length: Int = bytes.size,
        isWirelessReceiver: Boolean = false
    ): UsbBridgeDecodedPacket? {
        if (length <= 0 || length > bytes.size) return null

        // Wireless receiver prepends 4-byte header before 20-byte XInput report
        if (isWirelessReceiver &&
            length >= 24 &&
            (bytes[0].toInt() and 0x08) != 0 &&
            bytes[4] == 0x00.toByte() &&
            bytes[5] == 0x14.toByte()
        ) {
            val slice = bytes.copyOfRange(4, 24)
            val decoded = XInputPacketCodec.decodeXInput20ByteReport(slice) ?: return null
            return UsbBridgeDecodedPacket(decoded, slice, UsbBridgeProtocol.RAW_XINPUT_20B)
        }

        // Framed 23-byte AA 55 <20B XInput> <XOR>
        if (length >= 23 && bytes[0] == 0xAA.toByte() && bytes[1] == 0x55.toByte()) {
            val expectedXor = computeXorChecksum(bytes, offset = 2)
            if (bytes[22] == expectedXor) {
                val payload = bytes.copyOfRange(2, 22)
                val decoded = XInputPacketCodec.decodeXInput20ByteReport(payload) ?: return null
                return UsbBridgeDecodedPacket(decoded, bytes.copyOfRange(0, 23), UsbBridgeProtocol.FRAMED_XINPUT_23B)
            }
        }

        // Raw 20-byte XInput report (0x00 0x14 ...)
        if (length >= 14 && bytes[0] == 0x00.toByte() && bytes[1] == 0x14.toByte()) {
            val copyLen = minOf(length, 20)
            val raw = bytes.copyOfRange(0, copyLen)
            val decoded = XInputPacketCodec.decodeXInput20ByteReport(raw) ?: return null
            return UsbBridgeDecodedPacket(decoded, raw, UsbBridgeProtocol.RAW_XINPUT_20B)
        }

        // Standard 13B or 14B (with Report ID 0x01) HID Gamepad report
        if (length == 13 || (length == 14 && bytes[0] == XInputPacketCodec.HID_REPORT_ID_GAMEPAD.toByte())) {
            val raw = bytes.copyOfRange(0, length)
            val decoded = XInputPacketCodec.decodeHidGamepadReport(raw) ?: return null
            return UsbBridgeDecodedPacket(decoded, raw, UsbBridgeProtocol.HID_GAMEPAD_13B)
        }

        return null
    }
}

/**
 * Stateful byte-stream accumulator for USB-Serial (CDC-ACM, CP210x, CH340, FTDI) and AOA
 * bridges where USB transfers can split or coalesce frames.
 */
class UsbBridgeFrameAccumulator(
    private val maxBufferBytes: Int = 512
) {
    private val buffer = ArrayList<Byte>(128)

    fun reset() {
        buffer.clear()
    }

    fun feed(
        chunk: ByteArray,
        length: Int = chunk.size,
        expectedProtocol: UsbBridgeProtocol = UsbBridgeProtocol.FRAMED_XINPUT_23B
    ): UsbBridgeParseResult {
        val count = length.coerceIn(0, chunk.size)
        for (i in 0 until count) {
            buffer.add(chunk[i])
        }
        if (buffer.size > maxBufferBytes) {
            val trimCount = buffer.size - maxBufferBytes
            repeat(trimCount) { buffer.removeAt(0) }
        }

        val decodedPackets = mutableListOf<UsbBridgeDecodedPacket>()
        var checksumErrors = 0

        while (buffer.isNotEmpty()) {
            val first = buffer[0]

            // 1. Check AA 55 framed packet (23 bytes)
            if (first == 0xAA.toByte()) {
                if (buffer.size < 2) break
                if (buffer[1] == 0x55.toByte()) {
                    if (buffer.size < 23) break
                    val frame = ByteArray(23) { idx -> buffer[idx] }
                    val expectedXor = UsbInputBridgeCodec.computeXorChecksum(frame, offset = 2)
                    if (frame[22] == expectedXor) {
                        val payload = frame.copyOfRange(2, 22)
                        val state = XInputPacketCodec.decodeXInput20ByteReport(payload)
                        if (state != null) {
                            decodedPackets += UsbBridgeDecodedPacket(
                                state = state,
                                rawFrame = frame,
                                protocol = UsbBridgeProtocol.FRAMED_XINPUT_23B
                            )
                            repeat(23) { buffer.removeAt(0) }
                            continue
                        }
                    }
                    // Bad checksum or malformed header: count error and advance past 0xAA to resync
                    checksumErrors++
                    buffer.removeAt(0)
                    continue
                }
            }

            // 2. Check raw 20-byte XInput packet (0x00 0x14 ...) when configured or unambiguous
            if (expectedProtocol == UsbBridgeProtocol.RAW_XINPUT_20B && first == 0x00.toByte()) {
                if (buffer.size < 2) break
                if (buffer[1] == 0x14.toByte()) {
                    if (buffer.size < 20) break
                    val frame = ByteArray(20) { idx -> buffer[idx] }
                    val state = XInputPacketCodec.decodeXInput20ByteReport(frame)
                    if (state != null) {
                        decodedPackets += UsbBridgeDecodedPacket(
                            state = state,
                            rawFrame = frame,
                            protocol = UsbBridgeProtocol.RAW_XINPUT_20B
                        )
                        repeat(20) { buffer.removeAt(0) }
                        continue
                    }
                }
            }

            // 3. Check 13B HID gamepad packet when configured
            if (expectedProtocol == UsbBridgeProtocol.HID_GAMEPAD_13B) {
                if (buffer.size < 13) break
                val frame = ByteArray(13) { idx -> buffer[idx] }
                val state = XInputPacketCodec.decodeHidGamepadReport(frame)
                if (state != null) {
                    decodedPackets += UsbBridgeDecodedPacket(
                        state = state,
                        rawFrame = frame,
                        protocol = UsbBridgeProtocol.HID_GAMEPAD_13B
                    )
                    repeat(13) { buffer.removeAt(0) }
                    continue
                }
            }

            // Resync: discard leading noise byte
            buffer.removeAt(0)
        }

        return UsbBridgeParseResult(
            packets = decodedPackets,
            checksumErrors = checksumErrors
        )
    }
}

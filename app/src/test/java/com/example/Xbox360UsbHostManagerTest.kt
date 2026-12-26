package com.example

import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConfiguration
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.test.core.app.ApplicationProvider
import com.example.hardware.UsbDriverKind
import com.example.hardware.UsbPermissionState
import com.example.hardware.UsbReconnectionState
import com.example.hardware.Xbox360UsbHostManager
import com.example.hardware.Xbox360UsbHostService
import com.example.model.ControllerInputState
import com.example.model.UsbBridgeDirection
import com.example.model.UsbBridgeProtocol
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Xbox360UsbHostManagerTest {

    private fun createUsbDevice(
        deviceName: String,
        productName: String,
        vendorId: Int,
        productId: Int
    ): UsbDevice {
        val dev = ReflectionHelpers.callConstructor(UsbDevice::class.java)
        ReflectionHelpers.setField(dev, "mName", deviceName)
        ReflectionHelpers.setField(dev, "mProductName", productName)
        ReflectionHelpers.setField(dev, "mVendorId", vendorId)
        ReflectionHelpers.setField(dev, "mProductId", productId)
        ReflectionHelpers.setField(dev, "mConfigurations", emptyArray<UsbConfiguration>())
        return dev
    }

    @Test
    fun detectsXbox360ControllerAndWirelessReceiverAndBridge() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val shadowUsb = shadowOf(usbManager)

        val wired360 = createUsbDevice("/dev/bus/usb/001/002", "Xbox 360 Controller", 0x045E, 0x028E)
        val wireless360 = createUsbDevice("/dev/bus/usb/001/003", "Xbox 360 Wireless Receiver", 0x045E, 0x0719)
        val picoBridge = createUsbDevice("/dev/bus/usb/001/004", "RP2040 XInput Bridge", 0x2E8A, 0x000A)

        shadowUsb.addOrUpdateUsbDevice(wired360, false)
        shadowUsb.addOrUpdateUsbDevice(wireless360, true)
        shadowUsb.addOrUpdateUsbDevice(picoBridge, false)

        val hostMgr = Xbox360UsbHostManager(context, onXInputPacketReceived = {})
        hostMgr.startMonitoring()

        val devices = hostMgr.status.value.devices
        assertEquals(3, devices.size)

        val wiredInfo = devices.first { it.deviceName == wired360.deviceName }
        assertEquals(UsbDriverKind.XBOX_360_XINPUT, wiredInfo.driverKind)
        assertFalse(wiredInfo.hasPermission)

        val wirelessInfo = devices.first { it.deviceName == wireless360.deviceName }
        assertEquals(UsbDriverKind.XBOX_360_WIRELESS_RECEIVER, wirelessInfo.driverKind)
        assertTrue(wirelessInfo.hasPermission)

        val bridgeInfo = devices.first { it.deviceName == picoBridge.deviceName }
        assertEquals(UsbDriverKind.CDC_ACM_BRIDGE, bridgeInfo.driverKind)

        hostMgr.stopAll()
    }

    @Test
    fun handlesPermissionRequestDeniedAndDetachedEvents() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val shadowUsb = shadowOf(usbManager)

        val wired360 = createUsbDevice("/dev/bus/usb/001/009", "Xbox 360 S Pad", 0x045E, 0x028E)
        shadowUsb.addOrUpdateUsbDevice(wired360, false)

        val hostMgr = Xbox360UsbHostManager(context, onXInputPacketReceived = {})
        hostMgr.startMonitoring()

        // Request permission when not yet granted
        hostMgr.linkDeviceByName(wired360.deviceName)
        assertEquals(UsbPermissionState.REQUESTING, hostMgr.status.value.permissionState)

        // Simulate user denying USB permission dialog
        val deniedIntent = Intent(Xbox360UsbHostManager.ACTION_USB_PERMISSION).apply {
            putExtra(UsbManager.EXTRA_DEVICE, wired360)
            putExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
        }
        hostMgr.handleIntent(deniedIntent)
        assertEquals(UsbPermissionState.DENIED, hostMgr.status.value.permissionState)

        // Simulate OTG unplug
        shadowUsb.removeUsbDevice(wired360)
        val detachIntent = Intent(UsbManager.ACTION_USB_DEVICE_DETACHED).apply {
            putExtra(UsbManager.EXTRA_DEVICE, wired360)
        }
        hostMgr.handleIntent(detachIntent)
        assertTrue(hostMgr.status.value.devices.isEmpty())

        hostMgr.stopAll()
    }

    @Test
    fun usbHostServiceBindsAndExposesManager() {
        val controller = Robolectric.buildService(Xbox360UsbHostService::class.java).create().bind()
        val service = controller.get()
        assertNotNull(service.getManager())
        assertNotNull(service.status)
        controller.unbind().destroy()
    }

    @Test
    fun unexpectedDetachStartsReconnectListenerAndPromptsUserWhileManualUnlinkDoesNot() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val shadowUsb = shadowOf(usbManager)

        val wired360 = createUsbDevice("/dev/bus/usb/001/011", "Xbox 360 S Wired Pad", 0x045E, 0x028E)
        shadowUsb.addOrUpdateUsbDevice(wired360, true)

        var disconnectCallbacks = 0
        val hostMgr = Xbox360UsbHostManager(
            context = context,
            onXInputPacketReceived = {},
            ioDispatcher = Dispatchers.Unconfined,
            reconnectionPollIntervalMs = 50L,
            onUnexpectedDisconnect = { disconnectCallbacks++ }
        )
        hostMgr.startMonitoring()

        // Mark as linked session and verify manual unlink does not trigger reconnect prompt
        hostMgr.markDeviceLinkedForTesting(wired360)
        hostMgr.unlinkActiveDevice()
        assertEquals(UsbReconnectionState.NONE, hostMgr.status.value.reconnectionState)
        assertNull(hostMgr.status.value.disconnectedSession)
        assertEquals(0, disconnectCallbacks)

        // Re-mark as active linked session, then detach unexpectedly
        hostMgr.markDeviceLinkedForTesting(wired360)
        shadowUsb.removeUsbDevice(wired360)
        val detachIntent = Intent(UsbManager.ACTION_USB_DEVICE_DETACHED).apply {
            putExtra(UsbManager.EXTRA_DEVICE, wired360)
        }
        hostMgr.handleIntent(detachIntent)

        assertEquals(1, disconnectCallbacks)
        assertEquals(
            UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT,
            hostMgr.status.value.reconnectionState
        )
        assertNotNull(hostMgr.status.value.disconnectedSession)
        assertEquals("Xbox 360 S Wired Pad", hostMgr.status.value.disconnectedSession?.productName)

        // Manual retry while unplugged should increment attempt counter and remain awaiting
        hostMgr.retryReconnectNow()
        assertEquals(1, hostMgr.status.value.disconnectedSession?.attemptCount)
        assertEquals(
            UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT,
            hostMgr.status.value.reconnectionState
        )

        // Dismiss clears prompt and stops listener
        hostMgr.dismissDisconnectPrompt()
        assertEquals(UsbReconnectionState.NONE, hostMgr.status.value.reconnectionState)
        assertNull(hostMgr.status.value.disconnectedSession)

        hostMgr.stopAll()
    }

    @Test
    fun reattachMatchingVidPidTransitionsToReconnectingEvenWhenAutoLinkDisabled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val shadowUsb = shadowOf(usbManager)

        val wired360 = createUsbDevice("/dev/bus/usb/001/015", "Xbox 360 Controller", 0x045E, 0x028E)
        shadowUsb.addOrUpdateUsbDevice(wired360, false)

        val hostMgr = Xbox360UsbHostManager(
            context = context,
            onXInputPacketReceived = {},
            ioDispatcher = Dispatchers.Unconfined,
            reconnectionPollIntervalMs = 5_000L
        )
        hostMgr.startMonitoring()
        hostMgr.setAutoLink(false)
        hostMgr.markDeviceLinkedForTesting(wired360)

        // Simulate unexpected unplug
        shadowUsb.removeUsbDevice(wired360)
        hostMgr.handleIntent(
            Intent(UsbManager.ACTION_USB_DEVICE_DETACHED).apply {
                putExtra(UsbManager.EXTRA_DEVICE, wired360)
            }
        )
        assertEquals(
            UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT,
            hostMgr.status.value.reconnectionState
        )

        // Re-plug under a re-enumerated device path with same VID/PID
        val reEnumerated360 = createUsbDevice("/dev/bus/usb/001/016", "Xbox 360 Controller", 0x045E, 0x028E)
        shadowUsb.addOrUpdateUsbDevice(reEnumerated360, false)
        hostMgr.handleIntent(
            Intent(UsbManager.ACTION_USB_DEVICE_ATTACHED).apply {
                putExtra(UsbManager.EXTRA_DEVICE, reEnumerated360)
            }
        )

        // Auto-reconnect listener should request permission automatically despite autoLink=false
        assertEquals(UsbPermissionState.REQUESTING, hostMgr.status.value.permissionState)
        assertEquals(UsbReconnectionState.RECONNECTING, hostMgr.status.value.reconnectionState)

        hostMgr.stopAll()
    }

    @Test
    fun bridgeDirectionProtocolPauseAndResetCountersUpdateStatus() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hostMgr = Xbox360UsbHostManager(context, onXInputPacketReceived = {})

        hostMgr.setBridgeDirection(UsbBridgeDirection.USB_INPUT_TO_WIRELESS)
        assertEquals(UsbBridgeDirection.USB_INPUT_TO_WIRELESS, hostMgr.status.value.bridgeDirection)

        // Sending controller state in USB_INPUT_TO_WIRELESS mode is suppressed
        assertFalse(hostMgr.sendControllerState(ControllerInputState()))

        hostMgr.setBridgeProtocol(UsbBridgeProtocol.HID_GAMEPAD_13B)
        assertEquals(UsbBridgeProtocol.HID_GAMEPAD_13B, hostMgr.status.value.bridgeProtocol)

        hostMgr.setBridgePaused(true)
        assertTrue(hostMgr.status.value.bridgePaused)
        assertFalse(hostMgr.sendControllerState(ControllerInputState()))

        hostMgr.resetBridgeCounters()
        assertEquals(0L, hostMgr.status.value.rxValidFrames)
        assertEquals(0L, hostMgr.status.value.rxChecksumErrors)
        assertEquals(0L, hostMgr.status.value.txPacketCount)
        assertEquals("", hostMgr.status.value.lastTxHex)
        assertEquals("", hostMgr.status.value.lastRxHex)

        hostMgr.stopAll()
    }
}

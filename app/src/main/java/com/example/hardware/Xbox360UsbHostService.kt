package com.example.hardware

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import com.example.model.ControllerInputState
import kotlinx.coroutines.flow.StateFlow

/**
 * Bound Android [Service] managing the [Xbox360UsbHostManager] lifecycle for
 * OTG USB Host communication with Xbox 360 controllers and XInput bridges.
 */
class Xbox360UsbHostService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): Xbox360UsbHostService = this@Xbox360UsbHostService
    }

    private val binder = LocalBinder()
    private var usbHostManager: Xbox360UsbHostManager? = null
    private var packetListener: ((ControllerInputState) -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        usbHostManager = Xbox360UsbHostManager(
            context = applicationContext,
            onXInputPacketReceived = { state ->
                packetListener?.invoke(state)
            }
        ).also { it.startMonitoring() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null) {
            usbHostManager?.handleIntent(intent)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    fun setPacketListener(listener: ((ControllerInputState) -> Unit)?) {
        packetListener = listener
    }

    fun getManager(): Xbox360UsbHostManager? = usbHostManager

    val status: StateFlow<UsbLinkStatus>?
        get() = usbHostManager?.status

    override fun onDestroy() {
        packetListener = null
        usbHostManager?.stopAll()
        usbHostManager = null
        super.onDestroy()
    }
}

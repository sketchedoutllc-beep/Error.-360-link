package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ControllerPreferencesRepository
import com.example.data.PersistedControllerSettings
import com.example.hardware.BleCentralInspectorManager
import com.example.hardware.Bluetooth5ControllerManager
import com.example.hardware.Bluetooth5Status
import com.example.hardware.BtLinkPhase
import com.example.hardware.PhysicalGamepadInfo
import com.example.hardware.PhysicalInputAndHapticManager
import com.example.hardware.UsbLinkStatus
import com.example.hardware.WifiUdpRelayTransport
import com.example.hardware.WifiUdpStatus
import com.example.hardware.Xbox360UsbHostManager
import com.example.model.BleGattInspectorState
import com.example.model.BleScanFilter
import com.example.model.BluetoothPairingStateMachine
import com.example.model.BluetoothTransportMode
import com.example.model.ControllerInputState
import com.example.model.ControllerProfile
import com.example.model.ControllerTuningEngine
import com.example.model.HapticConfirmationInfo
import com.example.model.HapticStrength
import com.example.model.InputLatencyStats
import com.example.model.InputLatencyTracker
import com.example.model.InputTransportSource
import com.example.model.LatencySource
import com.example.model.PairingPulseState
import com.example.model.ResponseCurve
import com.example.model.UsbBridgeDirection
import com.example.model.UsbBridgeProtocol
import com.example.model.XInputPacketCodec
import com.example.model.Xbox360KeyEventMapper
import com.example.model.Xbox360KeyEventStreamTranslator
import com.example.model.XboxButton
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ActiveLinkBadge {
    BLUETOOTH_CONNECTED,
    BLUETOOTH_ADVERTISING,
    USB_LINKED,
    STANDBY_OFFLINE
}

data class DiagnosticEvent(
    val id: Long,
    val timestamp: String,
    val source: String,
    val rawSummary: String,
    val mappedSummary: String,
    val wasTransformed: Boolean,
    val latencyMs: Double? = null
)

data class ControllerDashboardUiState(
    val rawInput: ControllerInputState = ControllerInputState(),
    val tunedInput: ControllerInputState = ControllerInputState(),
    val settings: PersistedControllerSettings = PersistedControllerSettings(),
    val bluetoothStatus: Bluetooth5Status = Bluetooth5Status(),
    val usbStatus: UsbLinkStatus = UsbLinkStatus(),
    val physicalGamepads: List<PhysicalGamepadInfo> = emptyList(),
    val lastRumble: Pair<Int, Int> = 0 to 0,
    val xinputHexPreview: String = "",
    val hidHexPreview: String = "",
    val lastAndroidKeySummary: String = "KEY: IDLE",
    val pollingHz: Int = 125,
    val activeLinkBadge: ActiveLinkBadge = ActiveLinkBadge.STANDBY_OFFLINE,
    val diagnosticLog: List<DiagnosticEvent> = emptyList(),
    val latencyStats: InputLatencyStats = InputLatencyStats(),
    val lastHapticConfirmation: HapticConfirmationInfo? = null,
    val hasDeviceVibrator: Boolean = true,
    val wifiUdpStatus: WifiUdpStatus = WifiUdpStatus(),
    val bleInspectorState: BleGattInspectorState = BleGattInspectorState()
)

class ControllerViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = ControllerPreferencesRepository(application)
    private val hapticAndInput = PhysicalInputAndHapticManager(application)

    private val _rawInput = MutableStateFlow(ControllerInputState())
    private val _turboPulseOn = MutableStateFlow(true)
    private val _pollingHz = MutableStateFlow(125)
    private val _diagnosticLog = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    private val _lastAndroidKeySummary = MutableStateFlow("KEY: IDLE")
    private val latencyTracker = InputLatencyTracker(
        uptimeMillisProvider = SystemClock::uptimeMillis,
        nanoTimeProvider = System::nanoTime
    )
    private val _latencyStats = MutableStateFlow(InputLatencyStats())
    private val keyEventTranslator = Xbox360KeyEventStreamTranslator()
    private var nextEventId = 1L
    private var lastStickLogMs = 0L

    private lateinit var btManager: Bluetooth5ControllerManager
    private lateinit var usbManager: Xbox360UsbHostManager
    private val bleCentralManager = BleCentralInspectorManager(application)
    private val wifiUdpTransport = WifiUdpRelayTransport()
    private val pairingStateMachine = BluetoothPairingStateMachine()
    private var pairingCountdownJob: Job? = null
    @Volatile
    private var remoteRelaySink: ((ControllerInputState) -> Unit)? = null

    val uiState: StateFlow<ControllerDashboardUiState>

    init {
        btManager = Bluetooth5ControllerManager(application) { left, right ->
            hapticAndInput.triggerHostRumble(left, right)
            appendDiagnostic(
                source = "HOST_RUMBLE",
                rawSummary = "Motors L:$left R:$right",
                mappedSummary = "Haptic feedback triggered",
                wasTransformed = false
            )
        }
        usbManager = Xbox360UsbHostManager(
            context = application,
            onXInputPacketReceived = {},
            onUnexpectedDisconnect = { session ->
                appendDiagnostic(
                    source = "USB_OTG",
                    rawSummary = "${session.productName} detached",
                    mappedSummary = "Auto-reconnect listener active",
                    wasTransformed = true
                )
            },
            onSessionReconnected = { driver, name ->
                val slot = uiState.value.settings.playerSlot
                if (driver.isXbox360Controller) {
                    usbManager.sendXbox360LedRing(slot)
                }
                appendDiagnostic(
                    source = "USB_OTG",
                    rawSummary = "$name re-attached",
                    mappedSummary = "Session restored (${driver.label})",
                    wasTransformed = false
                )
            },
            onXInputPacketWithTimestampNs = { incomingXInput, packetArrivalNs ->
                // When a wired Xbox 360 S controller is attached via USB OTG, mirror its live inputs,
                // emit tactile haptic confirmation on the Android device for newly pressed buttons,
                // and measure USB arrival-to-software latency.
                val prev = _rawInput.value
                val next = incomingXInput.copy(playerSlot = prev.playerSlot)
                val newlyPressed = next.buttons - prev.buttons
                _rawInput.value = next
                val settings = uiState.value.settings
                hapticAndInput.confirmControllerButtonPress(
                    prev = prev,
                    next = next,
                    strength = settings.activeProfile.hapticStrength,
                    enabled = settings.controllerButtonHapticsEnabled
                )
                if (settings.bridgeUsbToBluetooth) {
                    dispatchCurrentFrame(skipUsb = true)
                }
                val translated = translateButtons(next, InputTransportSource.USB_XINPUT)
                val measuredLatencyMs = if (newlyPressed.isNotEmpty()) {
                    val finishedNs = latencyTracker.currentNanoTime()
                    val stats = latencyTracker.recordStartToFinishLatency(
                        buttonLabel = newlyPressed.joinToString("+") { it.shortLabel },
                        source = LatencySource.USB_XINPUT,
                        startNs = packetArrivalNs,
                        finishNs = finishedNs,
                        mappedKeyLabel = resolveMappedKeySummary(newlyPressed, translated),
                        timestampLabel = currentTimestampString()
                    )
                    _latencyStats.value = stats
                    stats.lastLatencyMs
                } else {
                    null
                }
                recordTransition(
                    source = "USB_360S",
                    prev = prev,
                    next = next,
                    transportSource = InputTransportSource.USB_XINPUT,
                    alreadyTranslated = true,
                    measuredPressLatencyMs = measuredLatencyMs
                )
            }
        )

        hapticAndInput.start()
        btManager.startMonitoring()
        usbManager.startMonitoring()
        bleCentralManager.refreshCapabilities()

        val baseStateFlow = combine(
            _rawInput,
            _turboPulseOn,
            prefsRepo.settingsFlow,
            btManager.status,
            usbManager.status
        ) { raw, turboOn, settings, bt, usb ->
            val withSlot = raw.copy(playerSlot = settings.playerSlot)
            val tuned = ControllerTuningEngine.applyTuning(withSlot, settings.activeProfile, turboOn)
            val xinputBytes = XInputPacketCodec.encodeXInput20ByteReport(tuned)
            val hidBytes = XInputPacketCodec.encodeHidGamepadReport(tuned)
            val badge = when {
                bt.phase == BtLinkPhase.CONNECTED -> ActiveLinkBadge.BLUETOOTH_CONNECTED
                bt.isPairingDiscoverable || bt.phase == BtLinkPhase.READY_ADVERTISING -> ActiveLinkBadge.BLUETOOTH_ADVERTISING
                usb.linkedDeviceName != null -> ActiveLinkBadge.USB_LINKED
                else -> ActiveLinkBadge.STANDBY_OFFLINE
            }
            ControllerDashboardUiState(
                rawInput = withSlot,
                tunedInput = tuned,
                settings = settings,
                bluetoothStatus = bt,
                usbStatus = usb,
                physicalGamepads = hapticAndInput.connectedGamepads.value,
                lastRumble = hapticAndInput.lastRumbleLevels.value,
                xinputHexPreview = XInputPacketCodec.formatHex(xinputBytes),
                hidHexPreview = XInputPacketCodec.formatHex(hidBytes),
                pollingHz = _pollingHz.value,
                activeLinkBadge = badge
            )
        }

        val baseWithDiagnostics = combine(
            baseStateFlow,
            _diagnosticLog,
            _lastAndroidKeySummary,
            _latencyStats,
            hapticAndInput.lastHapticConfirmation
        ) { base, log, keySummary, latency, hapticInfo ->
            base.copy(
                diagnosticLog = log,
                lastAndroidKeySummary = keySummary,
                latencyStats = latency,
                lastHapticConfirmation = hapticInfo,
                hasDeviceVibrator = hapticAndInput.hasHardwareVibrator
            )
        }

        uiState = combine(
            baseWithDiagnostics,
            wifiUdpTransport.status,
            bleCentralManager.state
        ) { state, udpStatus, bleInspector ->
            state.copy(
                wifiUdpStatus = udpStatus,
                bleInspectorState = bleInspector
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ControllerDashboardUiState(hasDeviceVibrator = hapticAndInput.hasHardwareVibrator)
        )

        // Sync persisted USB preferences to hardware managers
        viewModelScope.launch {
            prefsRepo.settingsFlow.collect { settings ->
                usbManager.setAutoLink(settings.autoLinkUsb)
                usbManager.setBaudRate(settings.usbBaudRate)
                usbManager.setBridgeDirection(settings.usbBridgeDirection)
                usbManager.setBridgeProtocol(settings.usbBridgeProtocol)
            }
        }

        // Auto-stop the pairing LED chase countdown as soon as a Bluetooth host connects
        viewModelScope.launch {
            btManager.status.collect { bt ->
                if (bt.phase == BtLinkPhase.CONNECTED && pairingStateMachine.state.isActive) {
                    pairingCountdownJob?.cancel()
                    pairingCountdownJob = null
                    val cleared = pairingStateMachine.onHostConnected(bt.connectedHostName)
                    btManager.updatePairingState(cleared)
                    hapticAndInput.triggerButtonHaptic(
                        uiState.value.settings.activeProfile.hapticStrength
                            .let { if (it == HapticStrength.OFF) HapticStrength.CRISP else it },
                        label = "BT_PAIRED"
                    )
                    appendDiagnostic(
                        source = "BT_PAIR",
                        rawSummary = "Host connected",
                        mappedSummary = bt.connectedHostName ?: "Bluetooth link active",
                        wasTransformed = false
                    )
                }
            }
        }

        // Turbo rapid-fire & active link keep-alive loop (runs only while inputs or turbo are active)
        viewModelScope.launch {
            while (isActive) {
                val currentSettings = uiState.value.settings
                val turboBtns = currentSettings.activeProfile.turboButtons
                val hasActiveTurbo = turboBtns.isNotEmpty() &&
                    _rawInput.value.buttons.any { it in turboBtns }

                if (hasActiveTurbo) {
                    _turboPulseOn.value = !_turboPulseOn.value
                    dispatchCurrentFrame()
                    val halfPeriodMs = (500L / currentSettings.activeProfile.turboRateHz.coerceIn(4, 24)).coerceAtLeast(18L)
                    delay(halfPeriodMs)
                } else {
                    if (!_turboPulseOn.value) _turboPulseOn.value = true
                    delay(32L)
                }
            }
        }
    }

    fun setButtonPressed(button: XboxButton, pressed: Boolean) {
        val pipelineStartNs = latencyTracker.currentNanoTime()
        val current = _rawInput.value
        val alreadyPressed = button in current.buttons
        if (alreadyPressed == pressed) return

        val updated = current.buttons.toMutableSet()
        if (pressed) {
            updated.add(button)
            hapticAndInput.triggerButtonHaptic(uiState.value.settings.activeProfile.hapticStrength)
        } else {
            updated.remove(button)
        }
        val next = current.copy(buttons = updated)
        _rawInput.value = next
        dispatchCurrentFrame()
        val translated = translateButtons(next, InputTransportSource.TOUCH_DECK)
        val measuredLatencyMs = if (pressed) {
            val pipelineEndNs = latencyTracker.currentNanoTime()
            val stats = latencyTracker.recordStartToFinishLatency(
                buttonLabel = button.shortLabel,
                source = LatencySource.TOUCH_PIPELINE,
                startNs = pipelineStartNs,
                finishNs = pipelineEndNs,
                mappedKeyLabel = resolveMappedKeySummary(setOf(button), translated),
                timestampLabel = currentTimestampString()
            )
            _latencyStats.value = stats
            stats.lastLatencyMs
        } else {
            null
        }
        recordTransition(
            source = "TOUCH",
            prev = current,
            next = next,
            transportSource = InputTransportSource.TOUCH_DECK,
            alreadyTranslated = true,
            measuredPressLatencyMs = measuredLatencyMs
        )
    }

    fun toggleStickyButton(button: XboxButton) {
        val pressed = button !in _rawInput.value.buttons
        setButtonPressed(button, pressed)
    }

    fun updateLeftStick(x: Float, y: Float) {
        val cur = _rawInput.value
        if (cur.leftStickX == x && cur.leftStickY == y) return
        val next = cur.copy(leftStickX = x.coerceIn(-1f, 1f), leftStickY = y.coerceIn(-1f, 1f))
        _rawInput.value = next
        maybeLogStick("LS", next.leftStickX, next.leftStickY, isLeft = true)
        dispatchCurrentFrame()
    }

    fun updateRightStick(x: Float, y: Float) {
        val cur = _rawInput.value
        if (cur.rightStickX == x && cur.rightStickY == y) return
        val next = cur.copy(rightStickX = x.coerceIn(-1f, 1f), rightStickY = y.coerceIn(-1f, 1f))
        _rawInput.value = next
        maybeLogStick("RS", next.rightStickX, next.rightStickY, isLeft = false)
        dispatchCurrentFrame()
    }

    fun updateTriggers(left: Float? = null, right: Float? = null) {
        val cur = _rawInput.value
        val newLt = left?.coerceIn(0f, 1f) ?: cur.leftTrigger
        val newRt = right?.coerceIn(0f, 1f) ?: cur.rightTrigger
        if (newLt == cur.leftTrigger && newRt == cur.rightTrigger) return
        if ((newLt > 0.2f && cur.leftTrigger <= 0.2f) || (newRt > 0.2f && cur.rightTrigger <= 0.2f)) {
            hapticAndInput.triggerButtonHaptic(uiState.value.settings.activeProfile.hapticStrength)
        }
        val next = cur.copy(leftTrigger = newLt, rightTrigger = newRt)
        _rawInput.value = next
        recordTransition("TOUCH", cur, next, InputTransportSource.TOUCH_DECK)
        dispatchCurrentFrame()
    }

    fun setDpadDirections(up: Boolean, down: Boolean, left: Boolean, right: Boolean) {
        val cur = _rawInput.value
        val next = cur.buttons.toMutableSet()
        val prevDpad = setOf(
            XboxButton.DPAD_UP in cur.buttons,
            XboxButton.DPAD_DOWN in cur.buttons,
            XboxButton.DPAD_LEFT in cur.buttons,
            XboxButton.DPAD_RIGHT in cur.buttons
        )
        next.removeAll(
            setOf(XboxButton.DPAD_UP, XboxButton.DPAD_DOWN, XboxButton.DPAD_LEFT, XboxButton.DPAD_RIGHT)
        )
        if (up) next += XboxButton.DPAD_UP
        if (down) next += XboxButton.DPAD_DOWN
        if (left) next += XboxButton.DPAD_LEFT
        if (right) next += XboxButton.DPAD_RIGHT

        if (next != cur.buttons) {
            if (listOf(up, down, left, right).any { it } && prevDpad.size <= 1) {
                hapticAndInput.triggerButtonHaptic(uiState.value.settings.activeProfile.hapticStrength)
            }
            val updated = cur.copy(buttons = next)
            _rawInput.value = updated
            recordTransition("TOUCH", cur, updated, InputTransportSource.TOUCH_DECK)
            dispatchCurrentFrame()
        }
    }

    fun resetAllInputs() {
        _rawInput.value = ControllerInputState(playerSlot = uiState.value.settings.playerSlot)
        keyEventTranslator.reset()
        _lastAndroidKeySummary.value = "KEY: IDLE"
        appendDiagnostic(
            source = "SYSTEM",
            rawSummary = "All inputs cleared",
            mappedSummary = "Neutral frame sent",
            wasTransformed = false
        )
        dispatchCurrentFrame()
    }

    fun clearDiagnosticLog() {
        _diagnosticLog.value = emptyList()
    }

    fun resetLatencyStats() {
        _latencyStats.value = latencyTracker.reset()
    }

    fun runSoftwareLatencyProbe() {
        val pipelineStartNs = latencyTracker.currentNanoTime()
        val settings = uiState.value.settings
        val probeState = _rawInput.value.copy(
            playerSlot = settings.playerSlot,
            buttons = _rawInput.value.buttons + XboxButton.A
        )
        val tuned = ControllerTuningEngine.applyTuning(probeState, settings.activeProfile, _turboPulseOn.value)
        val xinputReport = XInputPacketCodec.encodeXInput20ByteReport(tuned)
        val hidReport = XInputPacketCodec.encodeHidGamepadReport(tuned)
        val effectiveA = settings.activeProfile.buttonRemap[XboxButton.A] ?: XboxButton.A
        val keyCode = settings.activeProfile.customKeyRemap[effectiveA]
            ?: Xbox360KeyEventMapper.toAndroidKeyCode(effectiveA)
        val pipelineEndNs = latencyTracker.currentNanoTime()
        val keyLabel = "${ControllerProfile.keyLabelForCode(keyCode)} (${xinputReport.size}B/${hidReport.size}B)"
        val stats = latencyTracker.recordStartToFinishLatency(
            buttonLabel = "A (Probe)",
            source = LatencySource.TOUCH_PIPELINE,
            startNs = pipelineStartNs,
            finishNs = pipelineEndNs,
            mappedKeyLabel = keyLabel,
            timestampLabel = currentTimestampString()
        )
        _latencyStats.value = stats
        appendDiagnostic(
            source = "PROBE",
            rawSummary = "Pipeline Probe (A)",
            mappedSummary = keyLabel,
            wasTransformed = false,
            latencyMs = stats.lastLatencyMs
        )
    }

    fun handlePhysicalKeyEvent(event: KeyEvent): Boolean {
        val pipelineStartNs = latencyTracker.currentNanoTime()
        val prev = _rawInput.value
        val next = hapticAndInput.decodeKeyEvent(event, prev) ?: return false
        if (next != prev) {
            _rawInput.value = next
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val settings = uiState.value.settings
                hapticAndInput.confirmControllerButtonPress(
                    prev = prev,
                    next = next,
                    strength = settings.activeProfile.hapticStrength,
                    enabled = settings.controllerButtonHapticsEnabled
                )
            }
            dispatchCurrentFrame()
            val translated = translateButtons(next, InputTransportSource.PHYSICAL_PAD)
            val newlyPressed = next.buttons - prev.buttons
            val measuredLatencyMs = if (event.action == KeyEvent.ACTION_DOWN &&
                event.repeatCount == 0 &&
                newlyPressed.isNotEmpty()
            ) {
                val pipelineEndNs = latencyTracker.currentNanoTime()
                val stats = latencyTracker.recordOsEventLatency(
                    buttonLabel = newlyPressed.joinToString("+") { it.shortLabel },
                    source = LatencySource.PHYSICAL_GAMEPAD,
                    hardwareEventTimeMs = event.eventTime,
                    pipelineStartNs = pipelineStartNs,
                    pipelineEndNs = pipelineEndNs,
                    mappedKeyLabel = resolveMappedKeySummary(newlyPressed, translated),
                    timestampLabel = currentTimestampString()
                )
                _latencyStats.value = stats
                stats.lastLatencyMs
            } else {
                null
            }
            recordTransition(
                source = "GAMEPAD",
                prev = prev,
                next = next,
                transportSource = InputTransportSource.PHYSICAL_PAD,
                alreadyTranslated = true,
                measuredPressLatencyMs = measuredLatencyMs
            )
        }
        return true
    }

    fun handlePhysicalMotionEvent(event: MotionEvent): Boolean {
        val pipelineStartNs = latencyTracker.currentNanoTime()
        val prev = _rawInput.value
        val next = hapticAndInput.decodeMotionEvent(event, prev) ?: return false
        if (next != prev) {
            _rawInput.value = next
            val settings = uiState.value.settings
            hapticAndInput.confirmControllerButtonPress(
                prev = prev,
                next = next,
                strength = settings.activeProfile.hapticStrength,
                enabled = settings.controllerButtonHapticsEnabled
            )
            dispatchCurrentFrame()
            val newlyPressed = next.buttons - prev.buttons
            if (newlyPressed.isNotEmpty() || next.buttons != prev.buttons) {
                val translated = translateButtons(next, InputTransportSource.PHYSICAL_PAD)
                val measuredLatencyMs = if (newlyPressed.isNotEmpty()) {
                    val pipelineEndNs = latencyTracker.currentNanoTime()
                    val stats = latencyTracker.recordOsEventLatency(
                        buttonLabel = newlyPressed.joinToString("+") { it.shortLabel },
                        source = LatencySource.PHYSICAL_GAMEPAD,
                        hardwareEventTimeMs = event.eventTime,
                        pipelineStartNs = pipelineStartNs,
                        pipelineEndNs = pipelineEndNs,
                        mappedKeyLabel = resolveMappedKeySummary(newlyPressed, translated),
                        timestampLabel = currentTimestampString()
                    )
                    _latencyStats.value = stats
                    stats.lastLatencyMs
                } else {
                    null
                }
                recordTransition(
                    source = "GAMEPAD",
                    prev = prev,
                    next = next,
                    transportSource = InputTransportSource.PHYSICAL_PAD,
                    alreadyTranslated = true,
                    measuredPressLatencyMs = measuredLatencyMs
                )
            }
            maybeLogStick("PAD_LS", next.leftStickX, next.leftStickY, isLeft = true)
        }
        return true
    }

    // --- Bluetooth 5.0 & USB Actions ---

    fun requiredBluetoothPermissions(): Array<String> = btManager.requiredPermissions()

    fun requiredBleScanPermissions(): Array<String> = bleCentralManager.requiredScanPermissions()

    fun refreshHardwareStatus() {
        btManager.refreshState()
        bleCentralManager.refreshCapabilities()
        usbManager.refreshDevices()
        hapticAndInput.refreshGamepads()
    }

    fun enableBluetooth5Link() {
        btManager.enableWirelessLink(uiState.value.settings.bluetoothMode)
    }

    fun stopBluetooth5Link() {
        pairingCountdownJob?.cancel()
        pairingCountdownJob = null
        btManager.updatePairingState(pairingStateMachine.cancel())
        btManager.stopLinkServices()
    }

    fun startControllerPairing(
        durationSeconds: Int = PairingPulseState.DEFAULT_PAIRING_DURATION_SECONDS,
        discoverableGranted: Boolean = true
    ) {
        pairingCountdownJob?.cancel()
        val strength = uiState.value.settings.activeProfile.hapticStrength
            .let { if (it == HapticStrength.OFF) HapticStrength.CRISP else it }
        hapticAndInput.triggerButtonHaptic(strength, label = "BT_PAIR_START")

        // Ensure HID & BLE 5.0 HOGP advertising is active
        btManager.enableWirelessLink(uiState.value.settings.bluetoothMode)

        val started = pairingStateMachine.start(
            durationSeconds = durationSeconds,
            discoverableGranted = discoverableGranted
        )
        btManager.updatePairingState(started)
        appendDiagnostic(
            source = "BT_PAIR",
            rawSummary = "Pair pulse started (${started.durationSeconds}s)",
            mappedSummary = "Discoverable & BLE HOGP advertising active",
            wasTransformed = false
        )

        pairingCountdownJob = viewModelScope.launch {
            while (isActive && pairingStateMachine.state.isActive) {
                delay(1000L)
                if (btManager.status.value.phase == BtLinkPhase.CONNECTED) {
                    val connected = pairingStateMachine.onHostConnected(btManager.status.value.connectedHostName)
                    btManager.updatePairingState(connected)
                    break
                }
                val ticked = pairingStateMachine.tick()
                btManager.updatePairingState(ticked)
                if (!ticked.isActive) {
                    appendDiagnostic(
                        source = "BT_PAIR",
                        rawSummary = "Pair window ended",
                        mappedSummary = "Tap Pair to re-open discoverability",
                        wasTransformed = false
                    )
                    break
                }
            }
        }
    }

    fun handleDiscoverablePromptResult(grantedDurationSeconds: Int) {
        if (!pairingStateMachine.state.isActive) return
        val updated = pairingStateMachine.applyDiscoverableResult(grantedDurationSeconds)
        btManager.updatePairingState(updated)
        appendDiagnostic(
            source = "BT_PAIR",
            rawSummary = if (grantedDurationSeconds > 0) {
                "Discoverable ${grantedDurationSeconds}s"
            } else {
                "Discoverable declined"
            },
            mappedSummary = if (grantedDurationSeconds > 0) {
                "Ready for PC/console/phone pairing"
            } else {
                "BLE advertising remains active"
            },
            wasTransformed = grantedDurationSeconds <= 0
        )
    }

    fun cancelControllerPairing() {
        pairingCountdownJob?.cancel()
        pairingCountdownJob = null
        val cancelled = pairingStateMachine.cancel()
        btManager.updatePairingState(cancelled)
        if (btManager.status.value.phase != BtLinkPhase.CONNECTED) {
            btManager.stopLinkServices()
        }
        hapticAndInput.triggerButtonHaptic(
            uiState.value.settings.activeProfile.hapticStrength,
            label = "BT_PAIR_STOP"
        )
        appendDiagnostic(
            source = "BT_PAIR",
            rawSummary = "Pair pulse stopped",
            mappedSummary = "Returned to standby",
            wasTransformed = false
        )
    }

    fun setBluetoothTransportMode(mode: BluetoothTransportMode) {
        viewModelScope.launch { prefsRepo.setBluetoothMode(mode) }
        btManager.setTransportMode(mode)
    }

    fun connectBondedBluetoothHost(address: String) {
        btManager.connectToBondedHost(address)
    }

    fun disconnectBluetoothHost() {
        btManager.disconnectHost()
    }

    fun refreshBlePeripheralPhy() {
        btManager.refreshPeripheralPhy()
    }

    fun notifyBlePeripheralBattery() {
        btManager.notifyBatteryLevel()
    }

    fun startBleScan() {
        bleCentralManager.startScan()
    }

    fun stopBleScan() {
        bleCentralManager.stopScan()
    }

    fun setBleScanFilter(filter: BleScanFilter) {
        bleCentralManager.setScanFilter(filter)
    }

    fun inspectBleDevice(address: String) {
        bleCentralManager.connectAndInspect(address)
        appendDiagnostic(
            source = "BLE_GATT",
            rawSummary = "Inspect $address",
            mappedSummary = "Discovering GATT services & HID reports",
            wasTransformed = false
        )
    }

    fun disconnectBleInspector() {
        bleCentralManager.disconnectGatt()
    }

    fun refreshBleGattRssi() {
        bleCentralManager.refreshRemoteRssi()
    }

    fun readBleCharacteristic(serviceUuid: String, charUuid: String, instanceId: Int) {
        bleCentralManager.readCharacteristic(serviceUuid, charUuid, instanceId)
    }

    fun toggleBleCharacteristicNotify(
        serviceUuid: String,
        charUuid: String,
        instanceId: Int,
        enable: Boolean
    ) {
        bleCentralManager.setCharacteristicNotification(serviceUuid, charUuid, instanceId, enable)
    }

    fun setBleAutoSubscribeHid(enabled: Boolean) {
        bleCentralManager.setAutoSubscribeHid(enabled)
    }

    fun clearBleHidReportStream() {
        bleCentralManager.clearHidReportStream()
    }

    fun linkUsbDevice(deviceName: String) {
        usbManager.linkDeviceByName(deviceName)
    }

    fun unlinkUsbDevice() {
        usbManager.unlinkActiveDevice()
    }

    fun retryUsbReconnect() {
        usbManager.retryReconnectNow()
    }

    fun dismissUsbDisconnectPrompt() {
        usbManager.dismissDisconnectPrompt()
    }

    fun acknowledgeUsbReconnected() {
        usbManager.acknowledgeReconnected()
    }

    fun setUsbBaudRate(baud: Int) {
        viewModelScope.launch { prefsRepo.setUsbBaudRate(baud) }
        usbManager.setBaudRate(baud)
    }

    fun setAutoLinkUsb(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoLinkUsb(enabled) }
        usbManager.setAutoLink(enabled)
    }

    fun setBridgeUsbToBluetooth(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBridgeUsbToBluetooth(enabled) }
    }

    fun setUsbBridgeDirection(direction: UsbBridgeDirection) {
        viewModelScope.launch { prefsRepo.setUsbBridgeDirection(direction) }
        usbManager.setBridgeDirection(direction)
        appendDiagnostic(
            source = "USB_BRIDGE",
            rawSummary = "Direction -> ${direction.label}",
            mappedSummary = direction.description,
            wasTransformed = false
        )
    }

    fun setUsbBridgeProtocol(protocol: UsbBridgeProtocol) {
        viewModelScope.launch { prefsRepo.setUsbBridgeProtocol(protocol) }
        usbManager.setBridgeProtocol(protocol)
        appendDiagnostic(
            source = "USB_BRIDGE",
            rawSummary = "Protocol -> ${protocol.label}",
            mappedSummary = "${protocol.byteSizeLabel} bridge wire format",
            wasTransformed = false
        )
    }

    fun setUsbBridgePaused(paused: Boolean) {
        usbManager.setBridgePaused(paused)
        appendDiagnostic(
            source = "USB_BRIDGE",
            rawSummary = if (paused) "Bridge Paused" else "Bridge Resumed",
            mappedSummary = if (paused) "USB RX/TX forwarding halted" else "USB bridge live",
            wasTransformed = paused
        )
    }

    fun sendUsbBridgeTestFrame() {
        val settings = uiState.value.settings
        val withSlot = _rawInput.value.copy(playerSlot = settings.playerSlot)
        val tuned = ControllerTuningEngine.applyTuning(withSlot, settings.activeProfile, _turboPulseOn.value)
        val sent = usbManager.sendBridgeTestFrame(tuned)
        appendDiagnostic(
            source = "USB_BRIDGE",
            rawSummary = "Probe TX (${settings.usbBridgeProtocol.byteSizeLabel})",
            mappedSummary = if (sent) "Frame written over USB OUT endpoint" else "Link a USB bridge or controller first",
            wasTransformed = false
        )
    }

    fun resetUsbBridgeCounters() {
        usbManager.resetBridgeCounters()
    }

    fun handleUsbIntent(intent: Intent?) {
        if (intent != null) {
            usbManager.handleIntent(intent)
        }
    }

    fun triggerRumbleTest() {
        hapticAndInput.triggerHostRumble(180, 220)
        if (usbManager.status.value.linkedDriver?.isXbox360Controller == true) {
            usbManager.sendXbox360Rumble(180, 220)
            viewModelScope.launch {
                delay(280)
                usbManager.sendXbox360Rumble(0, 0)
            }
        }
    }

    // --- Profile & Tuning Actions ---


    fun updateDeadzone(deadzone: Float) {
        val p = uiState.value.settings.activeProfile.copy(deadzone = deadzone.coerceIn(0f, 0.30f))
        viewModelScope.launch { prefsRepo.saveProfile(p) }
    }

    fun updateTriggerHairline(hairline: Float) {
        val p = uiState.value.settings.activeProfile.copy(triggerHairline = hairline.coerceIn(0f, 0.85f))
        viewModelScope.launch { prefsRepo.saveProfile(p) }
    }

    fun updateCurve(curve: ResponseCurve) {
        val p = uiState.value.settings.activeProfile.copy(curve = curve)
        viewModelScope.launch { prefsRepo.saveProfile(p) }
    }

    fun updateHapticStrength(strength: HapticStrength) {
        val p = uiState.value.settings.activeProfile.copy(hapticStrength = strength)
        viewModelScope.launch { prefsRepo.saveProfile(p) }
        hapticAndInput.triggerButtonHaptic(strength, label = "TEST_${strength.name}")
    }

    fun setControllerButtonHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setControllerButtonHapticsEnabled(enabled)
            if (enabled) {
                val profile = uiState.value.settings.activeProfile
                val effectiveStrength = if (profile.hapticStrength == HapticStrength.OFF) {
                    prefsRepo.saveProfile(profile.copy(hapticStrength = HapticStrength.CRISP))
                    HapticStrength.CRISP
                } else {
                    profile.hapticStrength
                }
                hapticAndInput.triggerButtonHaptic(effectiveStrength, label = "PAD_CONFIRM_ON")
            }
        }
    }

    fun testDeviceHapticPulse() {
        val strength = uiState.value.settings.activeProfile.hapticStrength
            .let { if (it == HapticStrength.OFF) HapticStrength.CRISP else it }
        hapticAndInput.triggerButtonHaptic(strength, label = "TEST_PULSE")
    }

    fun toggleTurboButton(button: XboxButton) {
        val current = uiState.value.settings.activeProfile
        val nextSet = current.turboButtons.toMutableSet()
        if (button in nextSet) nextSet.remove(button) else nextSet.add(button)
        viewModelScope.launch { prefsRepo.saveProfile(current.copy(turboButtons = nextSet)) }
    }

    fun updateTurboRate(hz: Int) {
        val current = uiState.value.settings.activeProfile
        viewModelScope.launch { prefsRepo.saveProfile(current.copy(turboRateHz = hz.coerceIn(4, 24))) }
    }

    fun setButtonRemap(source: XboxButton, target: XboxButton) {
        val current = uiState.value.settings.activeProfile
        val nextMap = current.buttonRemap.toMutableMap()
        if (source == target) {
            nextMap.remove(source)
        } else {
            nextMap[source] = target
        }
        viewModelScope.launch { prefsRepo.saveProfile(current.copy(buttonRemap = nextMap)) }
    }

    fun clearButtonRemaps() {
        val current = uiState.value.settings.activeProfile
        viewModelScope.launch { prefsRepo.saveProfile(current.copy(buttonRemap = emptyMap())) }
    }

    fun setCustomKeyRemap(button: XboxButton, keyCode: Int?) {
        val current = uiState.value.settings.activeProfile
        val nextMap = current.customKeyRemap.toMutableMap()
        if (keyCode == null) {
            nextMap.remove(button)
        } else {
            nextMap[button] = keyCode
        }
        viewModelScope.launch { prefsRepo.saveProfile(current.copy(customKeyRemap = nextMap)) }
    }

    fun clearCustomKeyRemaps() {
        val current = uiState.value.settings.activeProfile
        viewModelScope.launch { prefsRepo.saveProfile(current.copy(customKeyRemap = emptyMap())) }
    }

    fun selectPreset(preset: ControllerProfile) {
        viewModelScope.launch {
            prefsRepo.selectActivePreset(preset)
            appendDiagnostic(
                source = "PRESET_SWITCH",
                rawSummary = preset.name,
                mappedSummary = "Active profile [${preset.gameGenre}]",
                wasTransformed = false
            )
        }
    }

    fun saveAsCustomPreset(name: String, genre: String = "Custom Game") {
        val now = System.currentTimeMillis()
        val trimmed = name.trim().ifBlank { "Custom Preset" }
        val id = "custom_$now"
        val current = uiState.value.settings.activeProfile
        val newPreset = current.copy(
            id = id,
            name = trimmed,
            gameGenre = genre.trim().ifBlank { "Custom Game" },
            updatedAtMs = now
        )
        viewModelScope.launch {
            prefsRepo.saveCustomPreset(newPreset)
            appendDiagnostic(
                source = "PRESET_SAVED",
                rawSummary = trimmed,
                mappedSummary = "Saved locally in $genre with ${newPreset.customKeyRemap.size} key(s)",
                wasTransformed = false
            )
        }
    }

    fun deleteCustomPreset(presetId: String) {
        viewModelScope.launch { prefsRepo.deleteCustomPreset(presetId) }
    }

    fun setPlayerSlot(slot: Int) {
        val clamped = slot.coerceIn(1, 4)
        viewModelScope.launch { prefsRepo.setPlayerSlot(clamped) }
        _rawInput.value = _rawInput.value.copy(playerSlot = clamped)
        if (usbManager.status.value.linkedDriver?.isXbox360Controller == true) {
            usbManager.sendXbox360LedRing(clamped)
        }
    }

    fun setShowHexTelemetry(show: Boolean) {
        viewModelScope.launch { prefsRepo.setShowHexTelemetry(show) }
    }

    // --- Wallpaper Skin Controls ---

    fun selectWallpaperSkin(skinId: String) {
        viewModelScope.launch {
            prefsRepo.setWallpaperSkinId(skinId)
            appendDiagnostic(
                source = "SKIN",
                rawSummary = "Wallpaper -> $skinId",
                mappedSummary = "Controller skin updated",
                wasTransformed = false
            )
        }
    }

    fun updateWallpaperDim(dim: Float) {
        viewModelScope.launch { prefsRepo.setWallpaperDim(dim) }
    }

    fun updateChassisOpacity(opacity: Float) {
        viewModelScope.launch { prefsRepo.setChassisOpacity(opacity) }
    }

    fun setWallpaperAppWide(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setWallpaperAppWide(enabled) }
    }

    fun importCustomWallpaperFromUri(uri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val targetFile = File(app.filesDir, "custom_wallpaper_skin.jpg")
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    }
                    val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                    var sampleSize = 1
                    while (maxDim / sampleSize > 1920) {
                        sampleSize *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val bitmap = app.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: return@runCatching null

                    FileOutputStream(targetFile).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    bitmap.recycle()
                    targetFile.absolutePath
                }.getOrNull()
            }
            if (savedPath != null) {
                prefsRepo.setCustomWallpaperPhoto(savedPath, System.currentTimeMillis())
                appendDiagnostic(
                    source = "SKIN",
                    rawSummary = "Custom gallery wallpaper",
                    mappedSummary = "Imported & activated",
                    wasTransformed = false
                )
            }
        }
    }

    fun clearCustomWallpaper() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val file = File(getApplication<Application>().filesDir, "custom_wallpaper_skin.jpg")
                if (file.exists()) {
                    file.delete()
                }
            }
            prefsRepo.clearCustomWallpaperPhoto()
        }
    }

    // --- Wi-Fi LAN UDP & Cloud Remote Relay Hooks ---

    fun startWifiUdpRelay(host: String, port: Int, useFramedPacket: Boolean): Result<Unit> {
        val result = wifiUdpTransport.start(host, port, useFramedPacket)
        if (result.isSuccess) {
            appendDiagnostic(
                source = "WIFI_UDP",
                rawSummary = "Target $host:$port",
                mappedSummary = if (useFramedPacket) "23-byte framed stream active" else "20-byte XInput stream active",
                wasTransformed = false
            )
        }
        return result
    }

    fun stopWifiUdpRelay() {
        wifiUdpTransport.stop()
        appendDiagnostic(
            source = "WIFI_UDP",
            rawSummary = "LAN UDP stopped",
            mappedSummary = "Transmitter closed",
            wasTransformed = false
        )
    }

    fun setWifiUdpFramed(framed: Boolean) {
        wifiUdpTransport.setFramedMode(framed)
    }

    fun setRemoteRelaySink(sink: ((ControllerInputState) -> Unit)?) {
        remoteRelaySink = sink
    }

    fun applyRemoteRelayInput(incoming: ControllerInputState) {
        val prev = _rawInput.value
        if (prev == incoming) return
        _rawInput.value = incoming
        val settings = uiState.value.settings
        hapticAndInput.confirmControllerButtonPress(
            prev = prev,
            next = incoming,
            strength = settings.activeProfile.hapticStrength,
            enabled = settings.controllerButtonHapticsEnabled
        )
        dispatchCurrentFrame(skipRemoteRelay = true)
        recordTransition(
            source = "CLOUD_RX",
            prev = prev,
            next = incoming,
            transportSource = InputTransportSource.PHYSICAL_PAD
        )
    }

    private fun dispatchCurrentFrame(
        skipUsb: Boolean = false,
        skipRemoteRelay: Boolean = false
    ) {
        val settings = uiState.value.settings
        val withSlot = _rawInput.value.copy(playerSlot = settings.playerSlot)
        val tuned = ControllerTuningEngine.applyTuning(withSlot, settings.activeProfile, _turboPulseOn.value)

        // Send over Bluetooth 5.0 (Classic HID &/or BLE 5.0 HOGP)
        btManager.sendGamepadState(tuned)

        // Send over USB OTG XInput Bridge or USB Accessory (Phone -> Xbox 360 S)
        if (!skipUsb) {
            usbManager.sendControllerState(tuned)
        }

        // Send over local Wi-Fi LAN UDP if active
        wifiUdpTransport.sendControllerState(tuned)

        // Forward to Cloud Relay Room host stream when active
        if (!skipRemoteRelay) {
            remoteRelaySink?.invoke(tuned)
        }
    }

    private fun translateButtons(
        state: ControllerInputState,
        transportSource: InputTransportSource
    ): List<com.example.model.MappedAndroidKeyEvent> {
        val profile = uiState.value.settings.activeProfile
        val translatedEvents = keyEventTranslator.onControllerState(
            newState = state,
            source = transportSource,
            buttonRemap = profile.buttonRemap,
            customKeyRemap = profile.customKeyRemap
        )
        translatedEvents.lastOrNull()?.let { latest ->
            _lastAndroidKeySummary.value = latest.formatSummary()
        }
        return translatedEvents
    }

    private fun resolveMappedKeySummary(
        buttons: Set<XboxButton>,
        translatedEvents: List<com.example.model.MappedAndroidKeyEvent>
    ): String {
        val fromTranslated = translatedEvents.lastOrNull()?.keyCodeName
        if (!fromTranslated.isNullOrBlank()) return fromTranslated
        val profile = uiState.value.settings.activeProfile
        val btn = buttons.firstOrNull() ?: return "KEY"
        val effectiveBtn = profile.buttonRemap[btn] ?: btn
        val keyCode = profile.customKeyRemap[effectiveBtn]
            ?: Xbox360KeyEventMapper.toAndroidKeyCode(effectiveBtn)
        return ControllerProfile.keyLabelForCode(keyCode)
    }

    private fun recordTransition(
        source: String,
        prev: ControllerInputState,
        next: ControllerInputState,
        transportSource: InputTransportSource = InputTransportSource.TOUCH_DECK,
        alreadyTranslated: Boolean = false,
        measuredPressLatencyMs: Double? = null
    ) {
        val profile = uiState.value.settings.activeProfile
        if (!alreadyTranslated) {
            translateButtons(next, transportSource)
        }
        val added = next.buttons - prev.buttons
        val removed = prev.buttons - next.buttons
        for (btn in added) {
            val mapped = profile.buttonRemap[btn] ?: btn
            val customCode = profile.customKeyRemap[btn]
            val isRemapped = mapped != btn || customCode != null
            val isTurbo = btn in profile.turboButtons
            val tags = buildList {
                if (customCode != null) add("Key: ${ControllerProfile.keyLabelForCode(customCode)}")
                else if (mapped != btn) add("Remapped -> ${mapped.shortLabel}")
                if (isTurbo) add("Turbo ${profile.turboRateHz}Hz")
            }.joinToString(", ")
            appendDiagnostic(
                source = source,
                rawSummary = "${btn.shortLabel} DOWN",
                mappedSummary = if (tags.isEmpty()) "${mapped.shortLabel} ACTIVE" else "${mapped.shortLabel} ($tags)",
                wasTransformed = isRemapped || isTurbo,
                latencyMs = measuredPressLatencyMs
            )
        }
        for (btn in removed) {
            val mapped = profile.buttonRemap[btn] ?: btn
            val customCode = profile.customKeyRemap[btn]
            val codeLabel = customCode?.let { " [${ControllerProfile.keyLabelForCode(it)} UP]" } ?: ""
            appendDiagnostic(
                source = source,
                rawSummary = "${btn.shortLabel} UP",
                mappedSummary = "${mapped.shortLabel} RELEASED$codeLabel",
                wasTransformed = mapped != btn || customCode != null
            )
        }

        val tunedNext = ControllerTuningEngine.applyTuning(next, profile, _turboPulseOn.value)
        if (kotlin.math.abs(next.leftTrigger - prev.leftTrigger) >= 0.25f) {
            val snapped = tunedNext.leftTrigger >= 0.99f && next.leftTrigger < 0.98f
            appendDiagnostic(
                source = source,
                rawSummary = "LT ${(next.leftTrigger * 100).toInt()}%",
                mappedSummary = "LT ${(tunedNext.leftTrigger * 100).toInt()}%${if (snapped) " [Hair-Snap]" else ""}",
                wasTransformed = snapped
            )
        }
        if (kotlin.math.abs(next.rightTrigger - prev.rightTrigger) >= 0.25f) {
            val snapped = tunedNext.rightTrigger >= 0.99f && next.rightTrigger < 0.98f
            appendDiagnostic(
                source = source,
                rawSummary = "RT ${(next.rightTrigger * 100).toInt()}%",
                mappedSummary = "RT ${(tunedNext.rightTrigger * 100).toInt()}%${if (snapped) " [Hair-Snap]" else ""}",
                wasTransformed = snapped
            )
        }
    }

    private fun maybeLogStick(label: String, rawX: Float, rawY: Float, isLeft: Boolean) {
        val now = System.currentTimeMillis()
        val isZero = kotlin.math.abs(rawX) < 0.01f && kotlin.math.abs(rawY) < 0.01f
        if (!isZero && now - lastStickLogMs < 180L) return
        lastStickLogMs = now

        val profile = uiState.value.settings.activeProfile
        val (mx, my) = ControllerTuningEngine.shapeStick(rawX, rawY, profile.deadzone, profile.curve)
        val suppressed = !isZero && mx == 0f && my == 0f
        appendDiagnostic(
            source = if (isLeft) "STICK_L" else "STICK_R",
            rawSummary = "$label (%.2f, %.2f)".format(rawX, rawY),
            mappedSummary = when {
                suppressed -> "(0.00, 0.00) [Deadzone]"
                isZero -> "(0.00, 0.00) Centered"
                else -> "(%.2f, %.2f) [%s]".format(mx, my, profile.curve.name)
            },
            wasTransformed = suppressed || profile.curve != ResponseCurve.LINEAR
        )
    }

    private fun currentTimestampString(): String {
        val now = java.util.Calendar.getInstance()
        return "%02d:%02d:%02d.%03d".format(
            now.get(java.util.Calendar.HOUR_OF_DAY),
            now.get(java.util.Calendar.MINUTE),
            now.get(java.util.Calendar.SECOND),
            now.get(java.util.Calendar.MILLISECOND)
        )
    }

    private fun appendDiagnostic(
        source: String,
        rawSummary: String,
        mappedSummary: String,
        wasTransformed: Boolean,
        latencyMs: Double? = null
    ) {
        val entry = DiagnosticEvent(
            id = nextEventId++,
            timestamp = currentTimestampString(),
            source = source,
            rawSummary = rawSummary,
            mappedSummary = mappedSummary,
            wasTransformed = wasTransformed,
            latencyMs = latencyMs
        )
        _diagnosticLog.value = (listOf(entry) + _diagnosticLog.value).take(24)
    }

    override fun onCleared() {
        super.onCleared()
        pairingCountdownJob?.cancel()
        remoteRelaySink = null
        wifiUdpTransport.release()
        hapticAndInput.stop()
        btManager.stopAll()
        bleCentralManager.stopAll()
        usbManager.stopAll()
    }
}

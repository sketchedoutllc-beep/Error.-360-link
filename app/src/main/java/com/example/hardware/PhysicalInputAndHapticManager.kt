package com.example.hardware

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.example.model.ButtonPressHapticCoordinator
import com.example.model.ControllerInputState
import com.example.model.HapticConfirmationInfo
import com.example.model.HapticStrength
import com.example.model.Xbox360KeyEventMapper
import com.example.model.XboxButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class PhysicalGamepadInfo(
    val id: Int,
    val name: String,
    val vendorId: Int,
    val productId: Int
)

class PhysicalInputAndHapticManager(context: Context) {

    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    val hasHardwareVibrator: Boolean = vibrator?.hasVibrator() == true

    private val hapticLock = Any()

    private val buttonHapticCoordinator = ButtonPressHapticCoordinator(
        onTriggerPulse = { strength -> vibrateButtonClick(strength) }
    )

    private val _connectedGamepads = MutableStateFlow<List<PhysicalGamepadInfo>>(emptyList())
    val connectedGamepads: StateFlow<List<PhysicalGamepadInfo>> = _connectedGamepads.asStateFlow()

    private val _lastRumbleLevels = MutableStateFlow(0 to 0)
    val lastRumbleLevels: StateFlow<Pair<Int, Int>> = _lastRumbleLevels.asStateFlow()

    private val _lastHapticConfirmation = MutableStateFlow<HapticConfirmationInfo?>(null)
    val lastHapticConfirmation: StateFlow<HapticConfirmationInfo?> = _lastHapticConfirmation.asStateFlow()

    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refreshGamepads()
        override fun onInputDeviceRemoved(deviceId: Int) = refreshGamepads()
        override fun onInputDeviceChanged(deviceId: Int) = refreshGamepads()
    }

    fun start() {
        refreshGamepads()
        inputManager.registerInputDeviceListener(inputDeviceListener, null)
    }

    fun stop() {
        inputManager.unregisterInputDeviceListener(inputDeviceListener)
    }

    fun refreshGamepads() {
        val devices = inputManager.inputDeviceIds.toList().mapNotNull { id ->
            val dev = inputManager.getInputDevice(id) ?: return@mapNotNull null
            val sources = dev.sources
            val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (!isGamepad) return@mapNotNull null
            PhysicalGamepadInfo(
                id = dev.id,
                name = dev.name.ifBlank { "External Gamepad" },
                vendorId = dev.vendorId,
                productId = dev.productId
            )
        }
        _connectedGamepads.value = devices
    }

    /**
     * Triggers Android device haptic confirmation when a physical Xbox 360 controller transition
     * contains a newly pressed button or trigger pull.
     */
    fun confirmControllerButtonPress(
        prev: ControllerInputState,
        next: ControllerInputState,
        strength: HapticStrength,
        enabled: Boolean
    ): HapticConfirmationInfo? {
        val info = buttonHapticCoordinator.onInputTransition(
            prev = prev,
            next = next,
            strength = strength,
            enabled = enabled
        )
        if (info != null) {
            _lastHapticConfirmation.value = info
        }
        return info
    }

    /**
     * Triggers tactile Android device haptic confirmation for an on-screen or test button pulse.
     */
    fun triggerButtonHaptic(strength: HapticStrength, label: String = "TOUCH"): HapticConfirmationInfo? {
        val info = buttonHapticCoordinator.triggerForLabel(label, strength)
        if (info != null) {
            _lastHapticConfirmation.value = info
        }
        return info
    }

    fun triggerHostRumble(leftMotor: Int, rightMotor: Int) {
        val left = leftMotor.coerceIn(0, 255)
        val right = rightMotor.coerceIn(0, 255)
        _lastRumbleLevels.value = left to right
        val peak = maxOf(left, right)
        if (peak <= 4) return
        val duration = (40L + (peak * 140L / 255L)).coerceIn(40L, 180L)
        vibrateOneShot(duration, peak.coerceIn(40, 255))
    }

    private fun vibrateButtonClick(strength: HapticStrength) {
        if (strength == HapticStrength.OFF) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        synchronized(hapticLock) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effectId = if (strength == HapticStrength.HEAVY) {
                    VibrationEffect.EFFECT_HEAVY_CLICK
                } else {
                    VibrationEffect.EFFECT_CLICK
                }
                val canUsePredefined = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    vib.areAllEffectsSupported(effectId) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
                } else {
                    true
                }
                val effect = if (canUsePredefined) {
                    VibrationEffect.createPredefined(effectId)
                } else {
                    val amp = if (vib.hasAmplitudeControl()) {
                        strength.amplitude.coerceIn(1, 255)
                    } else {
                        VibrationEffect.DEFAULT_AMPLITUDE
                    }
                    VibrationEffect.createOneShot(strength.durationMs, amp)
                }
                vibrateWithHardwareFeedbackAttributes(vib, effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (vib.hasAmplitudeControl()) {
                    strength.amplitude.coerceIn(1, 255)
                } else {
                    VibrationEffect.DEFAULT_AMPLITUDE
                }
                vib.vibrate(VibrationEffect.createOneShot(strength.durationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(strength.durationMs)
            }
        }
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        synchronized(hapticLock) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (vib.hasAmplitudeControl()) {
                    amplitude.coerceIn(1, 255)
                } else {
                    VibrationEffect.DEFAULT_AMPLITUDE
                }
                val effect = VibrationEffect.createOneShot(durationMs, amp)
                vibrateWithHardwareFeedbackAttributes(vib, effect)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun vibrateWithHardwareFeedbackAttributes(vib: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK)
                .build()
            vib.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(effect)
        }
    }

    fun decodeKeyEvent(event: KeyEvent, current: ControllerInputState): ControllerInputState? {
        val source = event.source
        val deviceSources = event.device?.sources ?: 0
        val fromGamepad = (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD ||
            (deviceSources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (deviceSources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (!fromGamepad) return null

        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L2) {
            return when (event.action) {
                KeyEvent.ACTION_DOWN -> current.copy(leftTrigger = 1f)
                KeyEvent.ACTION_UP -> current.copy(leftTrigger = 0f)
                else -> null
            }
        }
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_R2) {
            return when (event.action) {
                KeyEvent.ACTION_DOWN -> current.copy(rightTrigger = 1f)
                KeyEvent.ACTION_UP -> current.copy(rightTrigger = 0f)
                else -> null
            }
        }

        val button = Xbox360KeyEventMapper.fromAndroidKeyCode(event.keyCode) ?: return null

        val updated = current.buttons.toMutableSet()
        when (event.action) {
            KeyEvent.ACTION_DOWN -> updated.add(button)
            KeyEvent.ACTION_UP -> updated.remove(button)
            else -> return null
        }
        return current.copy(buttons = updated)
    }

    fun decodeMotionEvent(event: MotionEvent, current: ControllerInputState): ControllerInputState? {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK &&
            (event.source and InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD
        ) {
            return null
        }
        val lx = cleanAxis(event.getAxisValue(MotionEvent.AXIS_X))
        val ly = cleanAxis(event.getAxisValue(MotionEvent.AXIS_Y))
        val rx = cleanAxis(event.getAxisValue(MotionEvent.AXIS_Z))
        val ry = cleanAxis(event.getAxisValue(MotionEvent.AXIS_RZ))
        val lt = maxOf(
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE)
        ).coerceIn(0f, 1f)
        val rt = maxOf(
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS)
        ).coerceIn(0f, 1f)

        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val updatedButtons = current.buttons.toMutableSet()
        updatedButtons.removeAll(
            setOf(XboxButton.DPAD_UP, XboxButton.DPAD_DOWN, XboxButton.DPAD_LEFT, XboxButton.DPAD_RIGHT)
        )
        if (hatY < -0.5f) updatedButtons += XboxButton.DPAD_UP
        if (hatY > 0.5f) updatedButtons += XboxButton.DPAD_DOWN
        if (hatX < -0.5f) updatedButtons += XboxButton.DPAD_LEFT
        if (hatX > 0.5f) updatedButtons += XboxButton.DPAD_RIGHT

        return current.copy(
            buttons = updatedButtons,
            leftStickX = lx,
            leftStickY = ly,
            rightStickX = rx,
            rightStickY = ry,
            leftTrigger = lt,
            rightTrigger = rt
        )
    }

    private fun cleanAxis(v: Float): Float = if (abs(v) < 0.04f) 0f else v.coerceIn(-1f, 1f)
}

package com.example.model

data class HapticConfirmationInfo(
    val buttonSummary: String,
    val strength: HapticStrength,
    val pulseCount: Long,
    val timestampMs: Long
)

/**
 * Pure-Kotlin coordinator that inspects input state transitions from any Xbox 360 controller
 * transport (USB OTG XInput, Bluetooth HID, Android Gamepad KeyEvent/MotionEvent) and triggers
 * debounced Android device haptic confirmation whenever a new button or trigger press is detected.
 */
class ButtonPressHapticCoordinator(
    private val timeMsProvider: () -> Long = { System.currentTimeMillis() },
    private val minIntervalMs: Long = 16L,
    private val triggerPressThreshold: Float = 0.35f,
    private val onTriggerPulse: (HapticStrength) -> Unit
) {
    private val lock = Any()
    private var lastPulseAtMs = 0L
    private var pulseCounter = 0L

    fun onInputTransition(
        prev: ControllerInputState,
        next: ControllerInputState,
        strength: HapticStrength,
        enabled: Boolean
    ): HapticConfirmationInfo? {
        if (!enabled || strength == HapticStrength.OFF) return null

        val newlyPressedButtons = next.buttons - prev.buttons
        val ltPressed = next.leftTrigger >= triggerPressThreshold && prev.leftTrigger < triggerPressThreshold
        val rtPressed = next.rightTrigger >= triggerPressThreshold && prev.rightTrigger < triggerPressThreshold

        if (newlyPressedButtons.isEmpty() && !ltPressed && !rtPressed) {
            return null
        }

        val labels = buildList {
            newlyPressedButtons.sortedBy { it.ordinal }.forEach { add(it.shortLabel) }
            if (ltPressed) add("LT")
            if (rtPressed) add("RT")
        }

        return triggerForLabel(labels.joinToString("+"), strength)
    }

    fun triggerForLabel(
        buttonSummary: String,
        strength: HapticStrength
    ): HapticConfirmationInfo? {
        if (strength == HapticStrength.OFF) return null

        val info: HapticConfirmationInfo
        synchronized(lock) {
            val nowMs = timeMsProvider()
            if (nowMs - lastPulseAtMs < minIntervalMs) {
                return null
            }
            lastPulseAtMs = nowMs
            pulseCounter++
            info = HapticConfirmationInfo(
                buttonSummary = buttonSummary,
                strength = strength,
                pulseCount = pulseCounter,
                timestampMs = nowMs
            )
        }
        onTriggerPulse(strength)
        return info
    }

    fun resetCounter() {
        synchronized(lock) {
            lastPulseAtMs = 0L
            pulseCounter = 0L
        }
    }
}

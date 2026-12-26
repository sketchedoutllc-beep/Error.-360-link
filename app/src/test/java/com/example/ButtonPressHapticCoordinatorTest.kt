package com.example

import com.example.model.ButtonPressHapticCoordinator
import com.example.model.ControllerInputState
import com.example.model.HapticStrength
import com.example.model.XboxButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ButtonPressHapticCoordinatorTest {

    @Test
    fun newlyPressedButtons_triggerHapticConfirmation_whileHeldAndReleasedDoNot() {
        var nowMs = 100L
        val triggered = mutableListOf<HapticStrength>()
        val coordinator = ButtonPressHapticCoordinator(
            timeMsProvider = { nowMs },
            minIntervalMs = 16L,
            onTriggerPulse = { triggered += it }
        )

        val idle = ControllerInputState()
        val pressA = ControllerInputState(buttons = setOf(XboxButton.A))
        val first = coordinator.onInputTransition(idle, pressA, HapticStrength.CRISP, enabled = true)
        assertNotNull(first)
        assertEquals("A", first?.buttonSummary)
        assertEquals(1L, first?.pulseCount)
        assertEquals(listOf(HapticStrength.CRISP), triggered)

        // Holding A across another packet or repeat event should not trigger a new pulse
        nowMs = 200L
        val held = coordinator.onInputTransition(pressA, pressA, HapticStrength.CRISP, enabled = true)
        assertNull(held)
        assertEquals(1, triggered.size)

        // Releasing A should not trigger a button-press confirmation pulse
        nowMs = 300L
        val released = coordinator.onInputTransition(pressA, idle, HapticStrength.CRISP, enabled = true)
        assertNull(released)
        assertEquals(1, triggered.size)

        // Pressing a chord (LB + RB) triggers a single combined confirmation
        nowMs = 400L
        val chord = ControllerInputState(buttons = setOf(XboxButton.LB, XboxButton.RB))
        val second = coordinator.onInputTransition(idle, chord, HapticStrength.HEAVY, enabled = true)
        assertNotNull(second)
        assertEquals("LB+RB", second?.buttonSummary)
        assertEquals(2L, second?.pulseCount)
        assertEquals(listOf(HapticStrength.CRISP, HapticStrength.HEAVY), triggered)
    }

    @Test
    fun analogTriggerCrossings_triggerSingleConfirmationUntilReleased() {
        var nowMs = 100L
        val triggered = mutableListOf<HapticStrength>()
        val coordinator = ButtonPressHapticCoordinator(
            timeMsProvider = { nowMs },
            minIntervalMs = 16L,
            triggerPressThreshold = 0.35f,
            onTriggerPulse = { triggered += it }
        )

        val slightPull = ControllerInputState(rightTrigger = 0.20f)
        assertNull(
            coordinator.onInputTransition(ControllerInputState(), slightPull, HapticStrength.CRISP, enabled = true)
        )

        nowMs = 150L
        val fullPull = ControllerInputState(rightTrigger = 0.72f)
        val confirm = coordinator.onInputTransition(slightPull, fullPull, HapticStrength.CRISP, enabled = true)
        assertNotNull(confirm)
        assertEquals("RT", confirm?.buttonSummary)
        assertEquals(1, triggered.size)

        // Pulling further to 1.0f while already past threshold does not re-buzz
        nowMs = 200L
        val deeperPull = ControllerInputState(rightTrigger = 1.0f)
        assertNull(
            coordinator.onInputTransition(fullPull, deeperPull, HapticStrength.CRISP, enabled = true)
        )
        assertEquals(1, triggered.size)
    }

    @Test
    fun debounceAndDisabledStates_behaveCorrectly() {
        var nowMs = 100L
        val triggered = mutableListOf<HapticStrength>()
        val coordinator = ButtonPressHapticCoordinator(
            timeMsProvider = { nowMs },
            minIntervalMs = 16L,
            onTriggerPulse = { triggered += it }
        )

        val idle = ControllerInputState()
        val pressX = ControllerInputState(buttons = setOf(XboxButton.X))
        val pressY = ControllerInputState(buttons = setOf(XboxButton.Y))

        assertNotNull(coordinator.onInputTransition(idle, pressX, HapticStrength.CRISP, enabled = true))
        // 5 ms later (< 16ms debounce): suppressed
        nowMs = 105L
        assertNull(coordinator.onInputTransition(idle, pressY, HapticStrength.CRISP, enabled = true))
        assertEquals(1, triggered.size)

        // Disabled or OFF: suppressed
        nowMs = 200L
        assertNull(coordinator.onInputTransition(idle, pressY, HapticStrength.CRISP, enabled = false))
        assertNull(coordinator.onInputTransition(idle, pressY, HapticStrength.OFF, enabled = true))
        assertEquals(1, triggered.size)

        // Enabled after debounce: fires cleanly
        assertNotNull(coordinator.onInputTransition(idle, pressY, HapticStrength.HEAVY, enabled = true))
        assertEquals(2, triggered.size)
    }
}

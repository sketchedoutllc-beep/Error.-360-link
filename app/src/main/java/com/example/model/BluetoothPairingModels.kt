package com.example.model

/**
 * Snapshot of the controller deck's one-tap Bluetooth pairing / discoverability pulse.
 */
data class PairingPulseState(
    val isActive: Boolean = false,
    val isDiscoverableGranted: Boolean = false,
    val secondsRemaining: Int = 0,
    val durationSeconds: Int = DEFAULT_PAIRING_DURATION_SECONDS,
    val statusMessage: String? = null
) {
    companion object {
        const val DEFAULT_PAIRING_DURATION_SECONDS = 180
    }
}

/**
 * Pure state machine governing the Xbox 360 S Pair button countdown and auto-completion.
 */
class BluetoothPairingStateMachine {
    var state: PairingPulseState = PairingPulseState()
        private set

    fun start(
        durationSeconds: Int = PairingPulseState.DEFAULT_PAIRING_DURATION_SECONDS,
        discoverableGranted: Boolean = true
    ): PairingPulseState {
        val clamped = durationSeconds.coerceAtLeast(1)
        state = PairingPulseState(
            isActive = true,
            isDiscoverableGranted = discoverableGranted,
            secondsRemaining = clamped,
            durationSeconds = clamped,
            statusMessage = if (discoverableGranted) {
                "Discoverable & advertising for ${clamped}s — select this phone on your host"
            } else {
                "BLE advertising active (classic discoverability skipped)"
            }
        )
        return state
    }

    fun applyDiscoverableResult(grantedDurationSeconds: Int): PairingPulseState {
        if (!state.isActive) return state
        state = if (grantedDurationSeconds > 0) {
            state.copy(
                isDiscoverableGranted = true,
                secondsRemaining = grantedDurationSeconds,
                durationSeconds = grantedDurationSeconds,
                statusMessage = "Discoverable & advertising for ${grantedDurationSeconds}s — select this phone on your host"
            )
        } else {
            state.copy(
                isDiscoverableGranted = false,
                statusMessage = "BLE advertising active — classic discoverability was declined"
            )
        }
        return state
    }

    fun tick(): PairingPulseState {
        if (!state.isActive) return state
        val next = (state.secondsRemaining - 1).coerceAtLeast(0)
        state = if (next == 0) {
            PairingPulseState(
                isActive = false,
                isDiscoverableGranted = false,
                secondsRemaining = 0,
                durationSeconds = state.durationSeconds,
                statusMessage = "Pairing window ended — tap Pair to re-open"
            )
        } else {
            state.copy(secondsRemaining = next)
        }
        return state
    }

    fun onHostConnected(hostName: String? = null): PairingPulseState {
        if (!state.isActive && state.secondsRemaining == 0) return state
        state = PairingPulseState(
            isActive = false,
            isDiscoverableGranted = false,
            secondsRemaining = 0,
            durationSeconds = state.durationSeconds,
            statusMessage = if (!hostName.isNullOrBlank()) "Paired with $hostName" else "Host connected"
        )
        return state
    }

    fun cancel(): PairingPulseState {
        state = PairingPulseState(
            isActive = false,
            isDiscoverableGranted = false,
            secondsRemaining = 0,
            durationSeconds = state.durationSeconds,
            statusMessage = "Pairing pulse stopped"
        )
        return state
    }
}

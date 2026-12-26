package com.example.data.cloud

import com.example.base.FirestoreEmulatorTestBase
import com.example.model.ControllerInputState
import com.example.model.ControllerProfile
import com.example.model.HapticStrength
import com.example.model.ResponseCurve
import com.example.model.XboxButton
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CloudSyncRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun userProfiles_ownerCanCreateReadUpdateAndDelete() = runBlocking {
        val uid = signInTestUser(ALICE_EMAIL)
        val repo = CloudSyncRepository(firestore, auth)
        val presetId = "rule_test_${UUID.randomUUID().toString().take(8)}"
        val profile = ControllerProfile(
            id = presetId,
            name = "Emulator Shooter",
            gameGenre = "Shooter",
            deadzone = 0.06f,
            triggerHairline = 0.40f,
            curve = ResponseCurve.PRECISION,
            hapticStrength = HapticStrength.CRISP,
            turboButtons = setOf(XboxButton.X),
            turboRateHz = 14,
            buttonRemap = mapOf(XboxButton.LB to XboxButton.A),
            customKeyRemap = mapOf(XboxButton.START to 66)
        )

        val upsertRes = withTimeout(DEFAULT_TIMEOUT_MS) { repo.upsertUserProfile(profile) }
        assertTrue("Upsert failed: ${upsertRes.exceptionOrNull()}", upsertRes.isSuccess)

        val fetched = withTimeout(DEFAULT_TIMEOUT_MS) { repo.getUserProfiles(uid).getOrThrow() }
        val match = fetched.firstOrNull { it.id == presetId }
        assertNotNull(match)
        assertEquals("Emulator Shooter", match?.name)
        assertEquals(66L, match?.customKeyRemap?.get("START"))

        // Update existing profile preserving createdAt
        val updatedRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.upsertUserProfile(profile.copy(name = "Emulator Shooter v2", deadzone = 0.09f))
        }
        assertTrue("Update failed: ${updatedRes.exceptionOrNull()}", updatedRes.isSuccess)

        val observed = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeUserProfiles(uid).first { list ->
                list.any { it.id == presetId && it.name == "Emulator Shooter v2" }
            }
        }
        assertTrue(observed.any { it.id == presetId })

        val delRes = withTimeout(DEFAULT_TIMEOUT_MS) { repo.deleteUserProfile(presetId) }
        assertTrue(delRes.isSuccess)
    }

    @Test
    fun userProfiles_crossUserReadDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = CloudSyncRepository(firestore, auth)
        val presetId = "private_${UUID.randomUUID().toString().take(8)}"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.upsertUserProfile(
                ControllerProfile(id = presetId, name = "Alice Secret")
            ).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val bobRepo = CloudSyncRepository(firestore, auth)
        val bobResult = withTimeout(DEFAULT_TIMEOUT_MS) { bobRepo.getUserProfiles(aliceUid) }
        assertTrue("Bob should not list Alice's profiles", bobResult.isFailure)
        val fsEx = bobResult.exceptionOrNull()?.unwrapFirestoreException()
        assertNotNull(fsEx)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
    }

    @Test
    fun communityPresets_publishObserveAndIncrementDownloads() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val aliceRepo = CloudSyncRepository(firestore, auth)
        val profile = ControllerProfile(
            id = "comm_src_${UUID.randomUUID().toString().take(8)}",
            name = "Pro Halo Community",
            gameGenre = "Shooter",
            buttonRemap = mapOf(XboxButton.LB to XboxButton.A)
        )

        val docId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.publishCommunityPreset(
                profile = profile,
                authorName = "Alice360",
                description = "Tournament bumper jumper config"
            ).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val bobRepo = CloudSyncRepository(firestore, auth)
        val visible = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeCommunityPresets().first { list -> list.any { it.id == docId } }
        }
        assertEquals(0L, visible.first { it.id == docId }.downloads)

        val dlRes = withTimeout(DEFAULT_TIMEOUT_MS) { bobRepo.incrementPresetDownloads(docId) }
        assertTrue("Increment downloads failed: ${dlRes.exceptionOrNull()}", dlRes.isSuccess)

        val afterDl = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeCommunityPresets().first { list ->
                list.any { it.id == docId && it.downloads == 1L }
            }
        }
        assertEquals(1L, afterDl.first { it.id == docId }.downloads)
    }

    @Test
    fun relayRooms_hostCreateGuestJoinStreamAndClose() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val aliceRepo = CloudSyncRepository(firestore, auth)
        val roomCode = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.createRelayRoom(hostName = "HostPhone", playerSlot = 2).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val bobRepo = CloudSyncRepository(firestore, auth)
        val joined = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.joinRelayRoom(roomCode).getOrThrow()
        }
        assertEquals("active", joined.status)

        signInTestUser(ALICE_EMAIL)
        val pushRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.pushRelayControllerState(
                rawRoomCode = roomCode,
                state = ControllerInputState(
                    buttons = setOf(XboxButton.A, XboxButton.RB),
                    leftStickX = 0.8f,
                    rightTrigger = 0.9f,
                    playerSlot = 2
                ),
                seq = 1L
            )
        }
        assertTrue("Stream update failed: ${pushRes.exceptionOrNull()}", pushRes.isSuccess)

        signInTestUser(BOB_EMAIL)
        val observed = withTimeout(FLOW_TIMEOUT_MS) {
            bobRepo.observeRelayRoom(roomCode).first { it != null && it.seq == 1L }
        }
        val mappedState = observed!!.toControllerInputState()
        assertTrue(XboxButton.A in mappedState.buttons)
        assertTrue(XboxButton.RB in mappedState.buttons)

        val closeRes = withTimeout(DEFAULT_TIMEOUT_MS) { bobRepo.closeRelayRoom(roomCode) }
        assertTrue("Close room failed: ${closeRes.exceptionOrNull()}", closeRes.isSuccess)
    }

    @Test
    fun unauthenticatedCaller_observeCommunityPresetsFailsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repo = CloudSyncRepository(firestore, auth)
        try {
            withTimeout(FLOW_TIMEOUT_MS) { repo.observeCommunityPresets().first() }
            fail("Expected PERMISSION_DENIED when unauthenticated")
        } catch (e: Exception) {
            val fsEx = e.unwrapFirestoreException()
            assertNotNull("Expected nested FirebaseFirestoreException, got $e", fsEx)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
        }
    }

    @Test
    fun userSyncState_ownerCanPersistAndObserve_crossUserDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = CloudSyncRepository(firestore, auth)
        val upsertRes = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.upsertUserSyncState(
                activeProfileId = "fps_bumper_jumper",
                playerSlot = 2,
                deviceName = "Pixel 9 Pro",
                clientUpdatedAtMs = System.currentTimeMillis(),
                deletedPresetTombstones = mapOf("old_custom_1" to 1_700_000_000_000L)
            )
        }
        assertTrue("Sync state upsert failed: ${upsertRes.exceptionOrNull()}", upsertRes.isSuccess)

        val observed = withTimeout(FLOW_TIMEOUT_MS) {
            aliceRepo.observeUserSyncState(aliceUid).first { it?.activeProfileId == "fps_bumper_jumper" }
        }
        assertEquals(2L, observed?.playerSlot)
        assertEquals(1_700_000_000_000L, observed?.deletedPresetTombstones?.get("old_custom_1"))

        signInTestUser(BOB_EMAIL)
        val bobRepo = CloudSyncRepository(firestore, auth)
        val crossRead = withTimeout(DEFAULT_TIMEOUT_MS) { bobRepo.getUserSyncState(aliceUid) }
        assertTrue("Bob must not read Alice's sync_state", crossRead.isFailure)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            crossRead.exceptionOrNull()?.unwrapFirestoreException()?.code
        )
    }

    private companion object {
        const val ALICE_EMAIL = "alice@test.com"
        const val BOB_EMAIL = "bob@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}

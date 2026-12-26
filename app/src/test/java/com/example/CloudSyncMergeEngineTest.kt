package com.example

import com.example.data.PersistedControllerSettings
import com.example.model.CloudControllerProfile
import com.example.model.CloudSyncMergeEngine
import com.example.model.CloudUserSyncState
import com.example.model.ControllerProfile
import com.example.model.ResponseCurve
import com.example.model.XboxButton
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncMergeEngineTest {

    @Test
    fun remoteNewerProfile_winsConflictAndUpdatesActiveProfile() {
        val localProfile = ControllerProfile(
            id = "custom_halo",
            name = "Halo Remap",
            gameGenre = "Shooter",
            deadzone = 0.08f,
            buttonRemap = mapOf(XboxButton.LB to XboxButton.A),
            updatedAtMs = 1_000L
        )
        val localSettings = PersistedControllerSettings(
            activeProfile = localProfile,
            savedPresets = listOf(localProfile),
            activeConfigUpdatedAtMs = 1_000L
        )

        val remoteCloud = CloudControllerProfile(
            id = "custom_halo",
            userId = "uid_1",
            name = "Halo Remap Pro",
            gameGenre = "Shooter",
            deadzone = 0.05,
            curve = ResponseCurve.PRECISION.name,
            buttonRemap = mapOf("LB" to "RB", "A" to "LB"),
            customKeyRemap = mapOf("START" to 66L),
            clientUpdatedAtMs = 5_000L,
            updatedAt = Timestamp(Date(5_000L))
        )

        val plan = CloudSyncMergeEngine.computeMergePlan(
            localSettings = localSettings,
            remoteProfiles = listOf(remoteCloud),
            remoteSyncState = CloudUserSyncState(
                userId = "uid_1",
                activeProfileId = "custom_halo",
                playerSlot = 2L,
                clientUpdatedAtMs = 5_000L,
                updatedAt = Timestamp(Date(5_000L))
            )
        )

        assertTrue(plan.hasLocalChangesToApply)
        assertTrue(plan.profilesToUpload.isEmpty())
        assertEquals(1, plan.mergedLocalPresets.size)
        val merged = plan.mergedLocalPresets.first()
        assertEquals("Halo Remap Pro", merged.name)
        assertEquals(XboxButton.RB, merged.buttonRemap[XboxButton.LB])
        assertEquals(66, merged.customKeyRemap[XboxButton.START])
        assertNotNull(plan.newActiveProfile)
        assertEquals("Halo Remap Pro", plan.newActiveProfile?.name)
        assertEquals(2, plan.newPlayerSlot)
    }

    @Test
    fun localNewerProfile_queuesUploadWithoutClobbering() {
        val localNewer = ControllerProfile(
            id = "custom_retro",
            name = "Retro Keyboard",
            customKeyRemap = mapOf(XboxButton.A to 62, XboxButton.B to 67),
            updatedAtMs = 9_000L
        )
        val localSettings = PersistedControllerSettings(
            activeProfile = localNewer,
            savedPresets = listOf(localNewer),
            activeConfigUpdatedAtMs = 9_000L
        )

        val remoteOlder = CloudControllerProfile(
            id = "custom_retro",
            userId = "uid_1",
            name = "Retro Old",
            customKeyRemap = mapOf("A" to 66L),
            clientUpdatedAtMs = 3_000L,
            updatedAt = Timestamp(Date(3_000L))
        )

        val plan = CloudSyncMergeEngine.computeMergePlan(
            localSettings = localSettings,
            remoteProfiles = listOf(remoteOlder),
            remoteSyncState = null
        )

        assertEquals(1, plan.profilesToUpload.size)
        assertEquals("Retro Keyboard", plan.profilesToUpload.first().name)
        assertNull(plan.newActiveProfile)
        assertTrue(plan.shouldUpdateRemoteSyncState)
    }

    @Test
    fun deletionTombstone_suppressesStaleCloudPresetAndSchedulesCloudDelete() {
        val localSettings = PersistedControllerSettings(
            activeProfile = ControllerProfile.Presets.first(),
            savedPresets = emptyList(),
            deletedPresetTombstones = mapOf("custom_stale" to 8_000L),
            activeConfigUpdatedAtMs = 8_000L
        )

        val staleRemote = CloudControllerProfile(
            id = "custom_stale",
            userId = "uid_1",
            name = "Deleted Everywhere",
            clientUpdatedAtMs = 4_000L,
            updatedAt = Timestamp(Date(4_000L))
        )

        val plan = CloudSyncMergeEngine.computeMergePlan(
            localSettings = localSettings,
            remoteProfiles = listOf(staleRemote),
            remoteSyncState = null
        )

        assertTrue(plan.mergedLocalPresets.isEmpty())
        assertTrue(plan.profilesToUpload.isEmpty())
        assertEquals(listOf("custom_stale"), plan.profileIdsToDeleteInCloud)
    }

    @Test
    fun identicalConfigs_produceZeroRedundantWritesOrChanges() {
        val synced = ControllerProfile(
            id = "custom_same",
            name = "Same Setup",
            gameGenre = "Shooter",
            deadzone = 0.06f,
            triggerHairline = 0.40f,
            curve = ResponseCurve.PRECISION,
            buttonRemap = mapOf(XboxButton.LB to XboxButton.A),
            updatedAtMs = 5_000L
        )
        val localSettings = PersistedControllerSettings(
            activeProfile = synced,
            savedPresets = listOf(synced),
            playerSlot = 1,
            activeConfigUpdatedAtMs = 5_000L
        )
        val remoteSame = CloudControllerProfile(
            id = "custom_same",
            userId = "uid_1",
            name = "Same Setup",
            gameGenre = "Shooter",
            deadzone = 0.06,
            triggerHairline = 0.40,
            curve = ResponseCurve.PRECISION.name,
            buttonRemap = mapOf("LB" to "A"),
            clientUpdatedAtMs = 5_000L,
            updatedAt = Timestamp(Date(5_200L))
        )
        val remoteSyncState = CloudUserSyncState(
            userId = "uid_1",
            activeProfileId = "custom_same",
            playerSlot = 1L,
            clientUpdatedAtMs = 5_000L,
            updatedAt = Timestamp(Date(5_200L))
        )

        val plan = CloudSyncMergeEngine.computeMergePlan(
            localSettings = localSettings,
            remoteProfiles = listOf(remoteSame),
            remoteSyncState = remoteSyncState
        )

        assertTrue(plan.profilesToUpload.isEmpty())
        assertTrue(plan.profileIdsToDeleteInCloud.isEmpty())
        assertNull(plan.newActiveProfile)
        assertFalse(plan.shouldUpdateRemoteSyncState)
    }
}

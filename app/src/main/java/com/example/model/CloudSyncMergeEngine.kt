package com.example.model

import com.example.data.PersistedControllerSettings

data class SyncMergePlan(
    val mergedLocalPresets: List<ControllerProfile>,
    val mergedTombstones: Map<String, Long>,
    val profilesToUpload: List<ControllerProfile>,
    val profileIdsToDeleteInCloud: List<String>,
    val newActiveProfile: ControllerProfile?,
    val newActiveConfigUpdatedAtMs: Long,
    val newPlayerSlot: Int?,
    val shouldUpdateRemoteSyncState: Boolean,
    val hasLocalChangesToApply: Boolean
)

object CloudSyncMergeEngine {

    fun computeMergePlan(
        localSettings: PersistedControllerSettings,
        remoteProfiles: List<CloudControllerProfile>,
        remoteSyncState: CloudUserSyncState?,
        builtInPresets: List<ControllerProfile> = ControllerProfile.Presets
    ): SyncMergePlan {
        val builtInById = builtInPresets.associateBy { it.id }

        val localCustomMap = LinkedHashMap<String, ControllerProfile>()
        localSettings.savedPresets.forEach { preset ->
            val cleanId = CloudControllerProfile.sanitizeId(preset.id)
            localCustomMap[cleanId] = if (preset.id == cleanId) preset else preset.copy(id = cleanId)
        }

        // Also include the active profile as a candidate if it is customized or differs from built-in defaults
        val localActiveCleanId = CloudControllerProfile.sanitizeId(localSettings.activeProfile.id)
        val localActiveNormalized = if (localSettings.activeProfile.id == localActiveCleanId) {
            localSettings.activeProfile
        } else {
            localSettings.activeProfile.copy(id = localActiveCleanId)
        }
        val builtInForActive = builtInById[localActiveCleanId]
        val activeIsCustomized = builtInForActive == null || !localActiveNormalized.hasSameConfigAs(builtInForActive)

        val remoteMap = LinkedHashMap<String, ControllerProfile>()
        remoteProfiles.forEach { cloud ->
            val cleanId = CloudControllerProfile.sanitizeId(cloud.id)
            remoteMap[cleanId] = cloud.toControllerProfile().copy(id = cleanId)
        }

        // Merge deletion tombstones (max timestamp per ID), clearing tombstones only if recreated later
        val rawTombstones = LinkedHashMap<String, Long>()
        localSettings.deletedPresetTombstones.forEach { (id, ts) ->
            val cleanId = CloudControllerProfile.sanitizeId(id)
            if (ts > 0L) rawTombstones[cleanId] = maxOf(rawTombstones[cleanId] ?: 0L, ts)
        }
        remoteSyncState?.deletedPresetTombstones?.forEach { (id, ts) ->
            val cleanId = CloudControllerProfile.sanitizeId(id)
            if (ts > 0L) rawTombstones[cleanId] = maxOf(rawTombstones[cleanId] ?: 0L, ts)
        }

        val allCandidateIds = linkedSetOf<String>().apply {
            addAll(localCustomMap.keys)
            addAll(remoteMap.keys)
            if (activeIsCustomized && localActiveNormalized.updatedAtMs > 0L) {
                add(localActiveCleanId)
            }
        }

        val mergedMap = LinkedHashMap<String, ControllerProfile>()
        val profilesToUpload = mutableListOf<ControllerProfile>()
        val profileIdsToDeleteInCloud = mutableListOf<String>()

        for (id in allCandidateIds) {
            val localCandidate = localCustomMap[id] ?: if (id == localActiveCleanId && activeIsCustomized) {
                localActiveNormalized
            } else {
                null
            }
            val remoteCandidate = remoteMap[id]
            val tombstoneTs = rawTombstones[id] ?: 0L

            val localAlive = localCandidate != null && (tombstoneTs == 0L || localCandidate.updatedAtMs > tombstoneTs)
            val remoteAlive = remoteCandidate != null && (tombstoneTs == 0L || remoteCandidate.updatedAtMs > tombstoneTs)

            if (!localAlive && !remoteAlive) {
                if (remoteCandidate != null && tombstoneTs > 0L) {
                    profileIdsToDeleteInCloud += id
                }
                continue
            }

            if (tombstoneTs > 0L && (localAlive || remoteAlive)) {
                rawTombstones.remove(id)
            }

            when {
                localAlive && remoteAlive -> {
                    val localP = localCandidate!!
                    val remoteP = remoteCandidate!!
                    if (localP.hasSameConfigAs(remoteP)) {
                        // Identical configuration; keep newer timestamp cleanly without redundant writes
                        mergedMap[id] = if (remoteP.updatedAtMs >= localP.updatedAtMs) remoteP else localP
                    } else if (remoteP.updatedAtMs > localP.updatedAtMs) {
                        mergedMap[id] = remoteP
                    } else {
                        mergedMap[id] = localP
                        profilesToUpload += localP
                    }
                }

                localAlive -> {
                    val localP = localCandidate!!
                    mergedMap[id] = localP
                    profilesToUpload += localP
                }

                remoteAlive -> {
                    mergedMap[id] = remoteCandidate!!
                }
            }
        }

        // Only keep built-in IDs in savedPresets when they differ from built-in defaults
        val mergedLocalPresets = mergedMap.values.filter { profile ->
            val builtIn = builtInById[profile.id]
            builtIn == null || !profile.hasSameConfigAs(builtIn)
        }

        val mergedTombstones = CloudUserSyncState.sanitizeTombstones(rawTombstones)

        // Resolve active profile & player slot consistency across devices
        val remoteSyncMs = remoteSyncState?.effectiveUpdatedAtMs() ?: 0L
        val localSyncMs = localSettings.activeConfigUpdatedAtMs

        var newActiveProfile: ControllerProfile? = null
        var newPlayerSlot: Int? = null
        var resultingActiveConfigUpdatedAtMs = maxOf(localSyncMs, remoteSyncMs)

        val activeTombstone = mergedTombstones[localActiveCleanId] ?: 0L
        if (activeTombstone > 0L && localActiveNormalized.updatedAtMs <= activeTombstone) {
            newActiveProfile = mergedLocalPresets.firstOrNull() ?: builtInPresets.first()
        }

        if (remoteSyncState != null && remoteSyncMs > localSyncMs) {
            val targetId = CloudControllerProfile.sanitizeId(remoteSyncState.activeProfileId)
            val resolvedTarget = mergedMap[targetId] ?: builtInById[targetId]
            if (resolvedTarget != null && !localActiveNormalized.hasSameConfigAs(resolvedTarget)) {
                newActiveProfile = resolvedTarget
            }
            val remoteSlot = remoteSyncState.playerSlot.toInt().coerceIn(1, 4)
            if (remoteSlot != localSettings.playerSlot) {
                newPlayerSlot = remoteSlot
            }
        } else {
            // Even if activeProfileId stayed on this device, check if the active profile itself got newer tuning remotely
            val remoteForActive = mergedMap[localActiveCleanId]
            if (newActiveProfile == null &&
                remoteForActive != null &&
                remoteForActive.updatedAtMs > localActiveNormalized.updatedAtMs &&
                !localActiveNormalized.hasSameConfigAs(remoteForActive)
            ) {
                newActiveProfile = remoteForActive
            }
        }

        val localPresetsChanged = !listsHaveSameConfigs(localSettings.savedPresets, mergedLocalPresets)
        val tombstonesChangedLocally = localSettings.deletedPresetTombstones != mergedTombstones
        val hasLocalChangesToApply = localPresetsChanged ||
            tombstonesChangedLocally ||
            newActiveProfile != null ||
            newPlayerSlot != null

        val remoteTargetActiveId = remoteSyncState?.activeProfileId
        val desiredActiveId = CloudControllerProfile.sanitizeId((newActiveProfile ?: localActiveNormalized).id)
        val desiredSlot = newPlayerSlot ?: localSettings.playerSlot
        val remoteTombstones = remoteSyncState?.deletedPresetTombstones.orEmpty()

        val shouldUpdateRemoteSyncState = remoteSyncState == null ||
            (localSyncMs > remoteSyncMs && (remoteTargetActiveId != desiredActiveId || remoteSyncState.playerSlot.toInt() != desiredSlot)) ||
            remoteTombstones != mergedTombstones ||
            profileIdsToDeleteInCloud.isNotEmpty()

        return SyncMergePlan(
            mergedLocalPresets = mergedLocalPresets,
            mergedTombstones = mergedTombstones,
            profilesToUpload = profilesToUpload,
            profileIdsToDeleteInCloud = profileIdsToDeleteInCloud,
            newActiveProfile = newActiveProfile,
            newActiveConfigUpdatedAtMs = resultingActiveConfigUpdatedAtMs,
            newPlayerSlot = newPlayerSlot,
            shouldUpdateRemoteSyncState = shouldUpdateRemoteSyncState,
            hasLocalChangesToApply = hasLocalChangesToApply
        )
    }

    private fun listsHaveSameConfigs(a: List<ControllerProfile>, b: List<ControllerProfile>): Boolean {
        if (a.size != b.size) return false
        val aById = a.associateBy { it.id }
        val bById = b.associateBy { it.id }
        if (aById.keys != bById.keys) return false
        return aById.all { (id, profA) ->
            val profB = bById[id] ?: return@all false
            profA.hasSameConfigAs(profB) && profA.updatedAtMs == profB.updatedAtMs
        }
    }
}

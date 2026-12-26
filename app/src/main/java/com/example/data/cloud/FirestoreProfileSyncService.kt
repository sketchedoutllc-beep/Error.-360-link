package com.example.data.cloud

import android.os.Build
import android.util.Log
import com.example.data.ControllerPreferencesRepository
import com.example.data.PersistedControllerSettings
import com.example.model.CloudControllerProfile
import com.example.model.CloudSyncMergeEngine
import com.example.model.CloudUserSyncState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class CrossDeviceSyncPhase(val label: String) {
    STANDBY("Standby"),
    SYNCING("Syncing..."),
    SYNCED("Synced"),
    ERROR("Sync Warning")
}

data class CrossDeviceSyncStatus(
    val phase: CrossDeviceSyncPhase = CrossDeviceSyncPhase.STANDBY,
    val lastSyncedAtMs: Long = 0L,
    val syncedProfileCount: Int = 0,
    val deviceName: String = resolveDeviceLabel(),
    val statusDetail: String = "Initializing cloud sync",
    val errorMessage: String? = null
) {
    companion object {
        fun resolveDeviceLabel(): String {
            val model = Build.MODEL.orEmpty().trim()
            return model.ifBlank { "Android Device" }.take(60)
        }
    }
}

@OptIn(FlowPreview::class)
class FirestoreProfileSyncService(
    private val cloudRepo: CloudSyncRepository,
    private val prefsRepo: ControllerPreferencesRepository,
    private val userId: String,
    private val scope: CoroutineScope
) {
    private val syncMutex = Mutex()
    private val _syncStatus = MutableStateFlow(CrossDeviceSyncStatus())
    val syncStatus: StateFlow<CrossDeviceSyncStatus> = _syncStatus.asStateFlow()

    @Volatile
    private var latestRemoteProfiles: List<CloudControllerProfile> = emptyList()
    @Volatile
    private var latestRemoteSyncState: CloudUserSyncState? = null
    @Volatile
    private var hasReceivedRemoteSnapshot = false
    @Volatile
    private var started = false
    @Volatile
    private var lastSyncedLocalFingerprint: String? = null

    fun start() {
        if (started) return
        started = true

        // 1. Initial full bidirectional reconciliation upon sign-in
        scope.launch {
            syncNow(reason = "Account sign-in reconcile")
        }

        // 2. Real-time Firestore listener on private profiles & active sync state
        scope.launch {
            combine(
                cloudRepo.observeUserProfiles(userId),
                cloudRepo.observeUserSyncState(userId)
            ) { profiles, syncState ->
                profiles to syncState
            }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Cross-device snapshot listener error", root)
                    _syncStatus.value = _syncStatus.value.copy(
                        phase = CrossDeviceSyncPhase.ERROR,
                        errorMessage = root.localizedMessage ?: "Real-time sync interrupted",
                        statusDetail = "Offline fallback active; tap Sync to retry"
                    )
                }
                .collect { (remoteProfiles, remoteSyncState) ->
                    latestRemoteProfiles = remoteProfiles
                    latestRemoteSyncState = remoteSyncState
                    hasReceivedRemoteSnapshot = true
                    reconcileLocked(
                        remoteProfiles = remoteProfiles,
                        remoteSyncState = remoteSyncState,
                        reason = "Cloud update received"
                    )
                }
        }

        // 3. Debounced local settings observer so tuning/remap edits auto-push while signed in
        scope.launch {
            prefsRepo.settingsFlow
                .map { it to localFingerprint(it) }
                .distinctUntilChanged { a, b -> a.second == b.second }
                .debounce(LOCAL_EDIT_DEBOUNCE_MS)
                .collect { (settings, fingerprint) ->
                    if (!hasReceivedRemoteSnapshot) return@collect
                    if (fingerprint == lastSyncedLocalFingerprint) return@collect
                    reconcileLocked(
                        remoteProfiles = latestRemoteProfiles,
                        remoteSyncState = latestRemoteSyncState,
                        reason = "Local profile edit synced",
                        settingsOverride = settings
                    )
                }
        }
    }

    suspend fun syncNow(reason: String = "Manual sync"): Result<String> {
        return syncMutex.withLock {
            _syncStatus.value = _syncStatus.value.copy(
                phase = CrossDeviceSyncPhase.SYNCING,
                errorMessage = null,
                statusDetail = reason
            )
            val remoteProfilesRes = cloudRepo.getUserProfiles(userId)
            val remoteSyncStateRes = cloudRepo.getUserSyncState(userId)

            val firstFailure = remoteProfilesRes.exceptionOrNull() ?: remoteSyncStateRes.exceptionOrNull()
            if (firstFailure != null) {
                val msg = firstFailure.localizedMessage ?: "Cloud sync failed"
                _syncStatus.value = _syncStatus.value.copy(
                    phase = CrossDeviceSyncPhase.ERROR,
                    errorMessage = msg,
                    statusDetail = "Using local DataStore cache"
                )
                return@withLock Result.failure(firstFailure)
            }

            val profiles = remoteProfilesRes.getOrThrow()
            val syncState = remoteSyncStateRes.getOrThrow()
            latestRemoteProfiles = profiles
            latestRemoteSyncState = syncState
            hasReceivedRemoteSnapshot = true

            executeMerge(
                remoteProfiles = profiles,
                remoteSyncState = syncState,
                reason = reason
            )
        }
    }

    private suspend fun reconcileLocked(
        remoteProfiles: List<CloudControllerProfile>,
        remoteSyncState: CloudUserSyncState?,
        reason: String,
        settingsOverride: PersistedControllerSettings? = null
    ) {
        syncMutex.withLock {
            executeMerge(
                remoteProfiles = remoteProfiles,
                remoteSyncState = remoteSyncState,
                reason = reason,
                settingsOverride = settingsOverride
            )
        }
    }

    private suspend fun executeMerge(
        remoteProfiles: List<CloudControllerProfile>,
        remoteSyncState: CloudUserSyncState?,
        reason: String,
        settingsOverride: PersistedControllerSettings? = null
    ): Result<String> {
        val localSettings = settingsOverride ?: prefsRepo.settingsFlow.first()
        val plan = CloudSyncMergeEngine.computeMergePlan(
            localSettings = localSettings,
            remoteProfiles = remoteProfiles,
            remoteSyncState = remoteSyncState
        )

        val needsCloudWrite = plan.profilesToUpload.isNotEmpty() ||
            plan.profileIdsToDeleteInCloud.isNotEmpty() ||
            plan.shouldUpdateRemoteSyncState

        if (!plan.hasLocalChangesToApply && !needsCloudWrite) {
            val syncedCount = plan.mergedLocalPresets.size
            val ts = localSettings.lastCloudSyncMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            lastSyncedLocalFingerprint = localFingerprint(localSettings)
            _syncStatus.value = _syncStatus.value.copy(
                phase = CrossDeviceSyncPhase.SYNCED,
                lastSyncedAtMs = ts,
                syncedProfileCount = syncedCount,
                errorMessage = null,
                statusDetail = "Consistent across devices ($syncedCount custom preset(s))"
            )
            return Result.success("Profiles up to date ($syncedCount custom)")
        }

        _syncStatus.value = _syncStatus.value.copy(
            phase = CrossDeviceSyncPhase.SYNCING,
            errorMessage = null,
            statusDetail = reason
        )

        var uploaded = 0
        for (profile in plan.profilesToUpload) {
            val res = cloudRepo.upsertUserProfile(profile)
            if (res.isSuccess) uploaded++
        }

        var deletedInCloud = 0
        for (deleteId in plan.profileIdsToDeleteInCloud) {
            val res = cloudRepo.deleteUserProfile(deleteId)
            if (res.isSuccess) deletedInCloud++
        }

        val now = System.currentTimeMillis()
        if (plan.hasLocalChangesToApply) {
            prefsRepo.applyRemoteSyncResult(
                mergedPresets = plan.mergedLocalPresets,
                mergedTombstones = plan.mergedTombstones,
                newActiveProfile = plan.newActiveProfile,
                newPlayerSlot = plan.newPlayerSlot,
                newActiveConfigUpdatedAtMs = plan.newActiveConfigUpdatedAtMs,
                syncedAtMs = now
            )
        } else {
            prefsRepo.markCloudSyncedAt(now)
        }

        val effectiveSettingsAfterMerge = prefsRepo.settingsFlow.first()
        lastSyncedLocalFingerprint = localFingerprint(effectiveSettingsAfterMerge)

        if (plan.shouldUpdateRemoteSyncState) {
            val syncStateRes = cloudRepo.upsertUserSyncState(
                activeProfileId = effectiveSettingsAfterMerge.activeProfile.id,
                playerSlot = effectiveSettingsAfterMerge.playerSlot,
                deviceName = _syncStatus.value.deviceName,
                clientUpdatedAtMs = maxOf(
                    plan.newActiveConfigUpdatedAtMs,
                    effectiveSettingsAfterMerge.activeConfigUpdatedAtMs
                ),
                deletedPresetTombstones = plan.mergedTombstones
            )
            if (syncStateRes.isFailure) {
                val err = syncStateRes.exceptionOrNull()
                _syncStatus.value = _syncStatus.value.copy(
                    phase = CrossDeviceSyncPhase.ERROR,
                    errorMessage = err?.localizedMessage ?: "Failed updating sync metadata",
                    statusDetail = "Partial sync; local remaps saved"
                )
                return Result.failure(err ?: IllegalStateException("Sync state write failed"))
            }
        }

        val totalCloudCount = plan.mergedLocalPresets.size
        val summary = buildString {
            append("Synced: $uploaded uploaded")
            if (deletedInCloud > 0) append(", $deletedInCloud pruned")
            if (plan.hasLocalChangesToApply) append(", device config updated")
        }
        _syncStatus.value = _syncStatus.value.copy(
            phase = CrossDeviceSyncPhase.SYNCED,
            lastSyncedAtMs = now,
            syncedProfileCount = totalCloudCount,
            errorMessage = null,
            statusDetail = summary
        )
        return Result.success(summary)
    }

    private fun localFingerprint(settings: PersistedControllerSettings): String {
        val active = settings.activeProfile
        val presetsPart = settings.savedPresets
            .sortedBy { it.id }
            .joinToString("|") { p ->
                "${p.id}:${p.name}:${p.gameGenre}:${p.deadzone}:${p.triggerHairline}:${p.curve.name}:${p.hapticStrength.name}:${p.turboRateHz}:${p.turboButtons.joinToString(",")}:${p.buttonRemap.entries.sortedBy { it.key.name }.joinToString(",")}:${p.customKeyRemap.entries.sortedBy { it.key.name }.joinToString(",")}:${p.updatedAtMs}"
            }
        val tombPart = settings.deletedPresetTombstones.entries
            .sortedBy { it.key }
            .joinToString(",") { "${it.key}=${it.value}" }
        return "${active.id}:${active.updatedAtMs}:${settings.playerSlot}:${settings.activeConfigUpdatedAtMs}:$presetsPart:$tombPart"
    }

    private companion object {
        const val TAG = "FirestoreProfileSync"
        const val LOCAL_EDIT_DEBOUNCE_MS = 650L
    }
}

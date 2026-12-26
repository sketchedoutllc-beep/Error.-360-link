package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ControllerPreferencesRepository
import com.example.data.cloud.CloudSyncRepository
import com.example.data.cloud.CrossDeviceSyncStatus
import com.example.data.cloud.FirestoreProfileSyncService
import com.example.model.CloudControllerProfile
import com.example.model.CommunityPreset
import com.example.model.ControllerInputState
import com.example.model.ControllerProfile
import com.example.model.RelayRoomState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

enum class CloudRelayRole {
    NONE,
    HOST,
    GUEST
}

data class OnlineActionStatus(
    val isBusy: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null,
    val relayRole: CloudRelayRole = CloudRelayRole.NONE,
    val activeRoomCode: String? = null,
    val relayFramesSent: Long = 0L,
    val relayFramesReceived: Long = 0L
)

@OptIn(ExperimentalCoroutinesApi::class)
class OnlineHubViewModel(
    private val cloudRepo: CloudSyncRepository,
    private val prefsRepo: ControllerPreferencesRepository,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String,
    private val onRemoteInputReceived: (ControllerInputState) -> Unit
) : ViewModel() {

    private val _actionStatus = MutableStateFlow(OnlineActionStatus())
    val actionStatus: StateFlow<OnlineActionStatus> = _actionStatus.asStateFlow()

    private val profileSyncService = FirestoreProfileSyncService(
        cloudRepo = cloudRepo,
        prefsRepo = prefsRepo,
        userId = currentUserId,
        scope = viewModelScope
    )
    val crossDeviceSyncStatus: StateFlow<CrossDeviceSyncStatus> = profileSyncService.syncStatus

    private val _activeRelayCode = MutableStateFlow<String?>(null)
    private var lastRelayPushMs = 0L
    private var lastPushedButtonsMask = -1L
    private var relaySeq = 0L
    private var lastRxSeq = -1L

    val cloudProfilesState: StateFlow<CloudUiState<List<CloudControllerProfile>>> =
        cloudRepo.observeUserProfiles(currentUserId)
            .map<List<CloudControllerProfile>, CloudUiState<List<CloudControllerProfile>>> { list ->
                CloudUiState.Success(list.sortedBy { it.name.lowercase() })
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing cloud profiles", root)
                emit(CloudUiState.Error(root.message ?: "Failed to load synced profiles"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = CloudUiState.Loading
            )

    val communityPresetsState: StateFlow<CloudUiState<List<CommunityPreset>>> =
        cloudRepo.observeCommunityPresets()
            .map<List<CommunityPreset>, CloudUiState<List<CommunityPreset>>> { list ->
                CloudUiState.Success(list)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing community presets", root)
                emit(CloudUiState.Error(root.message ?: "Failed to load community presets"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = CloudUiState.Loading
            )

    val relayRoomState: StateFlow<RelayRoomState?> =
        _activeRelayCode.flatMapLatest { code ->
            if (code == null) {
                flowOf(null)
            } else {
                cloudRepo.observeRelayRoom(code).catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Relay room stream error", root)
                    _actionStatus.value = _actionStatus.value.copy(
                        errorMessage = root.message ?: "Relay room disconnected"
                    )
                    emit(null)
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null
        )

    init {
        profileSyncService.start()
        viewModelScope.launch {
            relayRoomState.collect { room ->
                val status = _actionStatus.value
                if (room != null && status.relayRole == CloudRelayRole.GUEST && room.status != "closed") {
                    if (room.seq > lastRxSeq) {
                        lastRxSeq = room.seq
                        onRemoteInputReceived(room.toControllerInputState())
                        _actionStatus.value = _actionStatus.value.copy(
                            relayFramesReceived = _actionStatus.value.relayFramesReceived + 1L
                        )
                    }
                } else if (room != null && room.status == "closed" && status.activeRoomCode == room.roomCode) {
                    _activeRelayCode.value = null
                    _actionStatus.value = _actionStatus.value.copy(
                        relayRole = CloudRelayRole.NONE,
                        activeRoomCode = null,
                        bannerMessage = "Relay room ${room.roomCode} closed"
                    )
                }
            }
        }
    }

    fun clearBanner() {
        _actionStatus.value = _actionStatus.value.copy(bannerMessage = null, errorMessage = null)
    }

    fun syncProfilesBidirectional(
        @Suppress("UNUSED_PARAMETER") activeProfile: ControllerProfile? = null,
        @Suppress("UNUSED_PARAMETER") savedLocalPresets: List<ControllerProfile> = emptyList()
    ) {
        viewModelScope.launch {
            _actionStatus.value = _actionStatus.value.copy(isBusy = true, bannerMessage = null, errorMessage = null)
            profileSyncService.syncNow("Manual bidirectional sync").fold(
                onSuccess = { summary ->
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        bannerMessage = summary
                    )
                },
                onFailure = { err ->
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Cloud profile sync failed"
                    )
                }
            )
        }
    }

    fun uploadSingleProfile(profile: ControllerProfile) {
        viewModelScope.launch {
            _actionStatus.value = _actionStatus.value.copy(isBusy = true, bannerMessage = null, errorMessage = null)
            val stamped = profile.copy(updatedAtMs = System.currentTimeMillis())
            prefsRepo.saveCustomPreset(stamped, makeActive = true, stampUpdatedAt = false)
            cloudRepo.upsertUserProfile(stamped).fold(
                onSuccess = {
                    profileSyncService.syncNow("Uploaded '${stamped.name}'")
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        bannerMessage = "Backed up '${stamped.name}' to your Google cloud vault"
                    )
                },
                onFailure = { err ->
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Failed to upload preset"
                    )
                }
            )
        }
    }

    fun applyCloudProfileToDevice(cloudProfile: CloudControllerProfile) {
        viewModelScope.launch {
            val local = cloudProfile.toControllerProfile()
            prefsRepo.saveCustomPreset(local, makeActive = true, stampUpdatedAt = false)
            profileSyncService.syncNow("Activated '${local.name}'")
            _actionStatus.value = _actionStatus.value.copy(
                bannerMessage = "Loaded '${local.name}' & synced active preset across devices"
            )
        }
    }

    fun deleteCloudProfile(profileId: String) {
        viewModelScope.launch {
            prefsRepo.deleteCustomPreset(profileId)
            cloudRepo.deleteUserProfile(profileId).fold(
                onSuccess = {
                    profileSyncService.syncNow("Removed preset across devices")
                    _actionStatus.value = _actionStatus.value.copy(
                        bannerMessage = "Removed preset from cloud sync"
                    )
                },
                onFailure = { err ->
                    _actionStatus.value = _actionStatus.value.copy(
                        errorMessage = err.localizedMessage ?: "Failed to delete cloud preset"
                    )
                }
            )
        }
    }

    fun publishToCommunity(
        profile: ControllerProfile,
        description: String
    ) {
        viewModelScope.launch {
            _actionStatus.value = _actionStatus.value.copy(isBusy = true, bannerMessage = null, errorMessage = null)
            val handle = currentUserName.ifBlank {
                currentUserEmail.substringBefore("@").ifBlank { "360Player" }
            }
            cloudRepo.publishCommunityPreset(
                profile = profile,
                authorName = handle,
                description = description
            ).fold(
                onSuccess = {
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        bannerMessage = "Published '${profile.name}' to Community Preset Hub"
                    )
                },
                onFailure = { err ->
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Failed to publish preset"
                    )
                }
            )
        }
    }

    fun refreshCommunityPresets() {
        viewModelScope.launch {
            _actionStatus.value = _actionStatus.value.copy(isBusy = true, bannerMessage = null, errorMessage = null)
            cloudRepo.getCommunityPresetsOnce().fold(
                onSuccess = { list ->
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        bannerMessage = "Loaded ${list.size} public preset(s) from Community Hub"
                    )
                },
                onFailure = { err ->
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Failed to refresh Community Hub"
                    )
                }
            )
        }
    }

    fun importCommunityPreset(preset: CommunityPreset, activateImmediately: Boolean = true) {
        viewModelScope.launch {
            val imported = preset.toControllerProfile().copy(updatedAtMs = System.currentTimeMillis())
            prefsRepo.saveCustomPreset(imported, makeActive = activateImmediately, stampUpdatedAt = false)
            cloudRepo.incrementPresetDownloads(preset.id)
            profileSyncService.syncNow("Imported '${imported.name}'")
            _actionStatus.value = _actionStatus.value.copy(
                bannerMessage = if (activateImmediately) {
                    "Imported '${imported.name}' & set as active controller profile"
                } else {
                    "Saved '${imported.name}' to your synced profile library"
                }
            )
        }
    }

    fun deleteCommunityPreset(presetId: String) {
        viewModelScope.launch {
            cloudRepo.deleteCommunityPreset(presetId).fold(
                onSuccess = {
                    _actionStatus.value = _actionStatus.value.copy(
                        bannerMessage = "Removed community preset"
                    )
                },
                onFailure = { err ->
                    _actionStatus.value = _actionStatus.value.copy(
                        errorMessage = err.localizedMessage ?: "Could not delete preset"
                    )
                }
            )
        }
    }

    fun hostRelayRoom(playerSlot: Int) {
        viewModelScope.launch {
            _actionStatus.value = _actionStatus.value.copy(isBusy = true, bannerMessage = null, errorMessage = null)
            val hostLabel = currentUserName.ifBlank { "360 Link Host" }
            cloudRepo.createRelayRoom(hostName = hostLabel, playerSlot = playerSlot).fold(
                onSuccess = { code ->
                    relaySeq = 0L
                    lastPushedButtonsMask = -1L
                    _activeRelayCode.value = code
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        relayRole = CloudRelayRole.HOST,
                        activeRoomCode = code,
                        relayFramesSent = 0L,
                        relayFramesReceived = 0L,
                        bannerMessage = "Hosting Cloud Relay Room $code"
                    )
                },
                onFailure = { err ->
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Failed to create relay room"
                    )
                }
            )
        }
    }

    fun joinRelayRoom(roomCode: String) {
        viewModelScope.launch {
            _actionStatus.value = _actionStatus.value.copy(isBusy = true, bannerMessage = null, errorMessage = null)
            cloudRepo.joinRelayRoom(roomCode).fold(
                onSuccess = { room ->
                    lastRxSeq = room.seq - 1L
                    _activeRelayCode.value = room.roomCode
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        relayRole = CloudRelayRole.GUEST,
                        activeRoomCode = room.roomCode,
                        relayFramesSent = 0L,
                        relayFramesReceived = 0L,
                        bannerMessage = "Linked to Cloud Relay Room ${room.roomCode}"
                    )
                },
                onFailure = { err ->
                    _actionStatus.value = _actionStatus.value.copy(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Failed to join relay room"
                    )
                }
            )
        }
    }

    fun pushControllerFrameIfHosting(state: ControllerInputState) {
        val status = _actionStatus.value
        val code = status.activeRoomCode ?: return
        if (status.relayRole != CloudRelayRole.HOST) return

        val now = System.currentTimeMillis()
        val mask = com.example.model.RelayInputCodec.encodeButtonMask(state.buttons)
        val buttonsChanged = mask != lastPushedButtonsMask
        if (!buttonsChanged && now - lastRelayPushMs < RELAY_MIN_INTERVAL_MS) return

        lastRelayPushMs = now
        lastPushedButtonsMask = mask
        val nextSeq = ++relaySeq

        viewModelScope.launch {
            cloudRepo.pushRelayControllerState(code, state, nextSeq).onSuccess {
                _actionStatus.value = _actionStatus.value.copy(
                    relayFramesSent = _actionStatus.value.relayFramesSent + 1L
                )
            }
        }
    }

    fun stopRelaySession() {
        val code = _actionStatus.value.activeRoomCode
        _activeRelayCode.value = null
        _actionStatus.value = _actionStatus.value.copy(
            relayRole = CloudRelayRole.NONE,
            activeRoomCode = null
        )
        if (code != null) {
            viewModelScope.launch {
                cloudRepo.closeRelayRoom(code)
            }
        }
    }

    private companion object {
        const val TAG = "OnlineHubVM"
        const val STOP_TIMEOUT_MS = 5000L
        const val RELAY_MIN_INTERVAL_MS = 50L
    }
}

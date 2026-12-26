package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.model.CloudControllerProfile
import com.example.model.CloudUserSyncState
import com.example.model.CommunityPreset
import com.example.model.ControllerInputState
import com.example.model.ControllerProfile
import com.example.model.RelayRoomState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In is required before accessing cloud features.")
    }

    // --- 1. Private User-Scoped Profiles (/users/{userId}/profiles/{profileId}) ---

    fun observeUserProfiles(userId: String): Flow<List<CloudControllerProfile>> = flow {
        val path = "users/$userId/profiles"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("profiles")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudControllerProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getUserProfiles(userId: String): Result<List<CloudControllerProfile>> {
        val colRef = db.collection("users").document(userId).collection("profiles")
        return try {
            val snap = colRef.get().await()
            val list = snap.toObjects(
                CloudControllerProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colRef.path)
            Result.failure(e)
        }
    }

    suspend fun upsertUserProfile(profile: ControllerProfile): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val docId = CloudControllerProfile.sanitizeId(profile.id)
        val docRef = db.collection("users").document(uid).collection("profiles").document(docId)
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(CloudControllerProfile.toUpdateMap(profile)).await()
            } else {
                docRef.set(CloudControllerProfile.toCreateMap(uid, profile)).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserProfile(profileId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val docId = CloudControllerProfile.sanitizeId(profileId)
        val docRef = db.collection("users").document(uid).collection("profiles").document(docId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 1b. Cross-Device Sync State (/users/{userId}/sync_state/current) ---

    fun observeUserSyncState(userId: String): Flow<CloudUserSyncState?> = flow {
        val docRef = db.collection("users")
            .document(userId)
            .collection("sync_state")
            .document(CloudUserSyncState.DOCUMENT_ID)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            CloudUserSyncState::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun getUserSyncState(userId: String): Result<CloudUserSyncState?> {
        val docRef = db.collection("users")
            .document(userId)
            .collection("sync_state")
            .document(CloudUserSyncState.DOCUMENT_ID)
        return try {
            val snap = docRef.get().await()
            val state = if (snap.exists()) {
                snap.toObject(
                    CloudUserSyncState::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }
            Result.success(state)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun upsertUserSyncState(
        activeProfileId: String,
        playerSlot: Int,
        deviceName: String,
        clientUpdatedAtMs: Long,
        deletedPresetTombstones: Map<String, Long>
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val docRef = db.collection("users")
            .document(uid)
            .collection("sync_state")
            .document(CloudUserSyncState.DOCUMENT_ID)
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    CloudUserSyncState.toUpdateMap(
                        activeProfileId = activeProfileId,
                        playerSlot = playerSlot,
                        deviceName = deviceName,
                        clientUpdatedAtMs = clientUpdatedAtMs,
                        deletedPresetTombstones = deletedPresetTombstones
                    )
                ).await()
            } else {
                docRef.set(
                    CloudUserSyncState.toCreateMap(
                        userId = uid,
                        activeProfileId = activeProfileId,
                        playerSlot = playerSlot,
                        deviceName = deviceName,
                        clientUpdatedAtMs = clientUpdatedAtMs,
                        deletedPresetTombstones = deletedPresetTombstones
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 2. Community Preset Hub (/community_presets/{presetId}) ---

    fun observeCommunityPresets(): Flow<List<CommunityPreset>> = flow {
        val path = "community_presets"
        emitAll(
            db.collection(path)
                .whereEqualTo("isPublic", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CommunityPreset::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.downloads }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getCommunityPresetsOnce(): Result<List<CommunityPreset>> {
        try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val path = "community_presets"
        return try {
            val snap = db.collection(path)
                .whereEqualTo("isPublic", true)
                .get()
                .await()
            val list = snap.toObjects(
                CommunityPreset::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.downloads }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun publishCommunityPreset(
        profile: ControllerProfile,
        authorName: String,
        description: String
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val docId = "comm_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val docRef = db.collection("community_presets").document(docId)
        return try {
            val payload = CommunityPreset.toCreateMap(
                authorUid = uid,
                authorName = authorName,
                profile = profile,
                description = description
            )
            docRef.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun incrementPresetDownloads(presetId: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val docRef = db.collection("community_presets").document(presetId)
        return try {
            docRef.update(
                mapOf(
                    "downloads" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteCommunityPreset(presetId: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val docRef = db.collection("community_presets").document(presetId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- 3. Cloud Relay Rooms (/relay_rooms/{roomCode}) ---

    suspend fun createRelayRoom(
        hostName: String,
        playerSlot: Int,
        explicitCode: String? = null
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val code = explicitCode?.uppercase()?.trim()?.takeIf { it.matches(ROOM_CODE_REGEX) }
            ?: generateRoomCode()
        val docRef = db.collection("relay_rooms").document(code)
        return try {
            docRef.set(RelayRoomState.toCreateMap(uid, hostName, playerSlot)).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun joinRelayRoom(rawRoomCode: String): Result<RelayRoomState> {
        val uid = try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val code = rawRoomCode.trim().uppercase()
        if (!code.matches(ROOM_CODE_REGEX)) {
            return Result.failure(IllegalArgumentException("Room code must be 6 alphanumeric characters"))
        }
        val docRef = db.collection("relay_rooms").document(code)
        return try {
            val snap = docRef.get().await()
            val room = snap.toObject(
                RelayRoomState::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Relay room $code not found"))

            if (room.hostUid != uid && room.guestUid == null && room.status == "waiting") {
                docRef.update(
                    mapOf(
                        "guestUid" to uid,
                        "status" to "active",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val updated = docRef.get().await().toObject(
                    RelayRoomState::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: room.copy(guestUid = uid, status = "active")
                Result.success(updated)
            } else {
                Result.success(room)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeRelayRoom(rawRoomCode: String): Flow<RelayRoomState?> = flow {
        val code = rawRoomCode.trim().uppercase()
        require(code.matches(ROOM_CODE_REGEX)) { "Invalid room code: $code" }
        val docRef = db.collection("relay_rooms").document(code)
        emitAll(
            docRef.snapshots()
                .map { snap ->
                    snap.toObject(
                        RelayRoomState::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun pushRelayControllerState(
        rawRoomCode: String,
        state: ControllerInputState,
        seq: Long
    ): Result<Unit> {
        try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val code = rawRoomCode.trim().uppercase()
        val docRef = db.collection("relay_rooms").document(code)
        return try {
            docRef.update(RelayRoomState.toStreamUpdateMap(state, seq)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun closeRelayRoom(rawRoomCode: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: IllegalStateException) {
            return Result.failure(e)
        }
        val code = rawRoomCode.trim().uppercase()
        val docRef = db.collection("relay_rooms").document(code)
        return try {
            docRef.update(
                mapOf(
                    "status" to "closed",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    private fun generateRoomCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return buildString(6) {
            repeat(6) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    companion object {
        val ROOM_CODE_REGEX = Regex("^[A-Z0-9]{6}$")
    }
}

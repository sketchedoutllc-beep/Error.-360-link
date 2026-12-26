package com.example.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class CloudControllerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val gameGenre: String = "General",
    val deadzone: Double = 0.08,
    val triggerHairline: Double = 0.10,
    val curve: String = ResponseCurve.LINEAR.name,
    val hapticStrength: String = HapticStrength.CRISP.name,
    val turboButtons: List<String> = emptyList(),
    val turboRateHz: Long = 12L,
    val buttonRemap: Map<String, String> = emptyMap(),
    val customKeyRemap: Map<String, Long> = emptyMap(),
    val clientUpdatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveUpdatedAtMs(): Long {
        val serverMs = updatedAt?.toDate()?.time ?: 0L
        return maxOf(serverMs, clientUpdatedAtMs)
    }

    fun toControllerProfile(): ControllerProfile {
        val parsedCurve = ResponseCurve.entries.firstOrNull { it.name == curve } ?: ResponseCurve.LINEAR
        val parsedHaptic = HapticStrength.entries.firstOrNull { it.name == hapticStrength } ?: HapticStrength.CRISP
        val parsedTurbos = turboButtons.mapNotNull { token ->
            XboxButton.entries.firstOrNull { it.name == token }
        }.toSet()
        val parsedRemap = buildMap {
            buttonRemap.forEach { (k, v) ->
                val src = XboxButton.entries.firstOrNull { it.name == k }
                val dst = XboxButton.entries.firstOrNull { it.name == v }
                if (src != null && dst != null) put(src, dst)
            }
        }
        val parsedCustomKeys = buildMap {
            customKeyRemap.forEach { (k, v) ->
                val src = XboxButton.entries.firstOrNull { it.name == k }
                if (src != null) put(src, v.toInt())
            }
        }
        return ControllerProfile(
            id = id.ifBlank { "cloud_${System.currentTimeMillis()}" },
            name = name.ifBlank { "Cloud Preset" },
            gameGenre = gameGenre.ifBlank { "General" },
            deadzone = deadzone.toFloat().coerceIn(0f, 0.30f),
            triggerHairline = triggerHairline.toFloat().coerceIn(0f, 0.85f),
            curve = parsedCurve,
            hapticStrength = parsedHaptic,
            turboButtons = parsedTurbos,
            turboRateHz = turboRateHz.toInt().coerceIn(4, 24),
            buttonRemap = parsedRemap,
            customKeyRemap = parsedCustomKeys,
            updatedAtMs = effectiveUpdatedAtMs()
        )
    }

    companion object {
        fun sanitizeId(rawId: String): String {
            val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            return cleaned.ifBlank { "preset_${System.currentTimeMillis()}" }
        }

        fun toCreateMap(userId: String, profile: ControllerProfile): Map<String, Any> {
            val timestampMs = profile.updatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            return mapOf(
                "userId" to userId,
                "name" to profile.name.trim().ifBlank { "Preset" }.take(60),
                "gameGenre" to profile.gameGenre.trim().ifBlank { "General" }.take(40),
                "deadzone" to profile.deadzone.toDouble().coerceIn(0.0, 0.30),
                "triggerHairline" to profile.triggerHairline.toDouble().coerceIn(0.0, 0.85),
                "curve" to profile.curve.name,
                "hapticStrength" to profile.hapticStrength.name,
                "turboButtons" to profile.turboButtons.take(15).map { it.name },
                "turboRateHz" to profile.turboRateHz.toLong().coerceIn(4L, 24L),
                "buttonRemap" to profile.buttonRemap.entries.take(15).associate { it.key.name to it.value.name },
                "customKeyRemap" to profile.customKeyRemap.entries.take(15).associate { it.key.name to it.value.toLong() },
                "clientUpdatedAtMs" to timestampMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        fun toUpdateMap(profile: ControllerProfile): Map<String, Any> {
            val timestampMs = profile.updatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            return mapOf(
                "name" to profile.name.trim().ifBlank { "Preset" }.take(60),
                "gameGenre" to profile.gameGenre.trim().ifBlank { "General" }.take(40),
                "deadzone" to profile.deadzone.toDouble().coerceIn(0.0, 0.30),
                "triggerHairline" to profile.triggerHairline.toDouble().coerceIn(0.0, 0.85),
                "curve" to profile.curve.name,
                "hapticStrength" to profile.hapticStrength.name,
                "turboButtons" to profile.turboButtons.take(15).map { it.name },
                "turboRateHz" to profile.turboRateHz.toLong().coerceIn(4L, 24L),
                "buttonRemap" to profile.buttonRemap.entries.take(15).associate { it.key.name to it.value.name },
                "customKeyRemap" to profile.customKeyRemap.entries.take(15).associate { it.key.name to it.value.toLong() },
                "clientUpdatedAtMs" to timestampMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

@IgnoreExtraProperties
data class CloudUserSyncState(
    @DocumentId val id: String = "current",
    val userId: String = "",
    val activeProfileId: String = ControllerProfile.Presets.first().id,
    val playerSlot: Long = 1L,
    val deviceName: String = "Android",
    val clientUpdatedAtMs: Long = 0L,
    val deletedPresetTombstones: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveUpdatedAtMs(): Long {
        val serverMs = updatedAt?.toDate()?.time ?: 0L
        return maxOf(serverMs, clientUpdatedAtMs)
    }

    companion object {
        const val DOCUMENT_ID = "current"
        const val MAX_TOMBSTONES = 40

        fun sanitizeTombstones(raw: Map<String, Long>): Map<String, Long> {
            return raw.entries
                .filter { (id, ts) -> id.isNotBlank() && ts > 0L }
                .sortedByDescending { it.value }
                .take(MAX_TOMBSTONES)
                .associate { CloudControllerProfile.sanitizeId(it.key) to it.value }
        }

        fun toCreateMap(
            userId: String,
            activeProfileId: String,
            playerSlot: Int,
            deviceName: String,
            clientUpdatedAtMs: Long,
            deletedPresetTombstones: Map<String, Long>
        ): Map<String, Any> {
            return mapOf(
                "userId" to userId,
                "activeProfileId" to CloudControllerProfile.sanitizeId(activeProfileId),
                "playerSlot" to playerSlot.toLong().coerceIn(1L, 4L),
                "deviceName" to deviceName.trim().ifBlank { "Android" }.take(60),
                "clientUpdatedAtMs" to clientUpdatedAtMs.coerceAtLeast(0L),
                "deletedPresetTombstones" to sanitizeTombstones(deletedPresetTombstones),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        fun toUpdateMap(
            activeProfileId: String,
            playerSlot: Int,
            deviceName: String,
            clientUpdatedAtMs: Long,
            deletedPresetTombstones: Map<String, Long>
        ): Map<String, Any> {
            return mapOf(
                "activeProfileId" to CloudControllerProfile.sanitizeId(activeProfileId),
                "playerSlot" to playerSlot.toLong().coerceIn(1L, 4L),
                "deviceName" to deviceName.trim().ifBlank { "Android" }.take(60),
                "clientUpdatedAtMs" to clientUpdatedAtMs.coerceAtLeast(0L),
                "deletedPresetTombstones" to sanitizeTombstones(deletedPresetTombstones),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

@IgnoreExtraProperties
data class CommunityPreset(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val name: String = "",
    val gameGenre: String = "General",
    val description: String = "",
    val deadzone: Double = 0.08,
    val triggerHairline: Double = 0.10,
    val curve: String = ResponseCurve.LINEAR.name,
    val hapticStrength: String = HapticStrength.CRISP.name,
    val turboButtons: List<String> = emptyList(),
    val turboRateHz: Long = 12L,
    val buttonRemap: Map<String, String> = emptyMap(),
    val customKeyRemap: Map<String, Long> = emptyMap(),
    val downloads: Long = 0L,
    val isPublic: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toControllerProfile(): ControllerProfile {
        val parsedCurve = ResponseCurve.entries.firstOrNull { it.name == curve } ?: ResponseCurve.LINEAR
        val parsedHaptic = HapticStrength.entries.firstOrNull { it.name == hapticStrength } ?: HapticStrength.CRISP
        val parsedTurbos = turboButtons.mapNotNull { token ->
            XboxButton.entries.firstOrNull { it.name == token }
        }.toSet()
        val parsedRemap = buildMap {
            buttonRemap.forEach { (k, v) ->
                val src = XboxButton.entries.firstOrNull { it.name == k }
                val dst = XboxButton.entries.firstOrNull { it.name == v }
                if (src != null && dst != null) put(src, dst)
            }
        }
        val parsedCustomKeys = buildMap {
            customKeyRemap.forEach { (k, v) ->
                val src = XboxButton.entries.firstOrNull { it.name == k }
                if (src != null) put(src, v.toInt())
            }
        }
        return ControllerProfile(
            id = "community_${CloudControllerProfile.sanitizeId(id)}",
            name = name.ifBlank { "Community Preset" },
            gameGenre = gameGenre.ifBlank { "General" },
            deadzone = deadzone.toFloat().coerceIn(0f, 0.30f),
            triggerHairline = triggerHairline.toFloat().coerceIn(0f, 0.85f),
            curve = parsedCurve,
            hapticStrength = parsedHaptic,
            turboButtons = parsedTurbos,
            turboRateHz = turboRateHz.toInt().coerceIn(4, 24),
            buttonRemap = parsedRemap,
            customKeyRemap = parsedCustomKeys
        )
    }

    companion object {
        fun toCreateMap(
            authorUid: String,
            authorName: String,
            profile: ControllerProfile,
            description: String
        ): Map<String, Any> {
            return mapOf(
                "authorUid" to authorUid,
                "authorName" to authorName.trim().ifBlank { "360 Player" }.take(50),
                "name" to profile.name.trim().ifBlank { "Community Preset" }.take(60),
                "gameGenre" to profile.gameGenre.trim().ifBlank { "General" }.take(40),
                "description" to description.trim().take(200),
                "deadzone" to profile.deadzone.toDouble().coerceIn(0.0, 0.30),
                "triggerHairline" to profile.triggerHairline.toDouble().coerceIn(0.0, 0.85),
                "curve" to profile.curve.name,
                "hapticStrength" to profile.hapticStrength.name,
                "turboButtons" to profile.turboButtons.take(15).map { it.name },
                "turboRateHz" to profile.turboRateHz.toLong().coerceIn(4L, 24L),
                "buttonRemap" to profile.buttonRemap.entries.take(15).associate { it.key.name to it.value.name },
                "customKeyRemap" to profile.customKeyRemap.entries.take(15).associate { it.key.name to it.value.toLong() },
                "downloads" to 0L,
                "isPublic" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

@IgnoreExtraProperties
data class RelayRoomState(
    @DocumentId val roomCode: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val guestUid: String? = null,
    val status: String = "waiting",
    val playerSlot: Long = 1L,
    val buttonMask: Long = 0L,
    val lx: Double = 0.0,
    val ly: Double = 0.0,
    val rx: Double = 0.0,
    val ry: Double = 0.0,
    val lt: Double = 0.0,
    val rt: Double = 0.0,
    val seq: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toControllerInputState(): ControllerInputState {
        return ControllerInputState(
            buttons = RelayInputCodec.decodeButtonMask(buttonMask),
            leftStickX = lx.toFloat().coerceIn(-1f, 1f),
            leftStickY = ly.toFloat().coerceIn(-1f, 1f),
            rightStickX = rx.toFloat().coerceIn(-1f, 1f),
            rightStickY = ry.toFloat().coerceIn(-1f, 1f),
            leftTrigger = lt.toFloat().coerceIn(0f, 1f),
            rightTrigger = rt.toFloat().coerceIn(0f, 1f),
            playerSlot = playerSlot.toInt().coerceIn(1, 4)
        )
    }

    companion object {
        fun toCreateMap(
            hostUid: String,
            hostName: String,
            playerSlot: Int
        ): Map<String, Any> {
            return mapOf(
                "hostUid" to hostUid,
                "hostName" to hostName.trim().ifBlank { "360 Link Host" }.take(50),
                "status" to "waiting",
                "playerSlot" to playerSlot.toLong().coerceIn(1L, 4L),
                "buttonMask" to 0L,
                "lx" to 0.0,
                "ly" to 0.0,
                "rx" to 0.0,
                "ry" to 0.0,
                "lt" to 0.0,
                "rt" to 0.0,
                "seq" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        fun toStreamUpdateMap(state: ControllerInputState, seq: Long): Map<String, Any> {
            return mapOf(
                "playerSlot" to state.playerSlot.toLong().coerceIn(1L, 4L),
                "buttonMask" to RelayInputCodec.encodeButtonMask(state.buttons),
                "lx" to state.leftStickX.toDouble().coerceIn(-1.0, 1.0),
                "ly" to state.leftStickY.toDouble().coerceIn(-1.0, 1.0),
                "rx" to state.rightStickX.toDouble().coerceIn(-1.0, 1.0),
                "ry" to state.rightStickY.toDouble().coerceIn(-1.0, 1.0),
                "lt" to state.leftTrigger.toDouble().coerceIn(0.0, 1.0),
                "rt" to state.rightTrigger.toDouble().coerceIn(0.0, 1.0),
                "seq" to seq.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

object RelayInputCodec {
    private val orderedButtons = XboxButton.entries

    fun encodeButtonMask(buttons: Set<XboxButton>): Long {
        var mask = 0L
        orderedButtons.forEachIndexed { index, btn ->
            if (btn in buttons && index < 16) {
                mask = mask or (1L shl index)
            }
        }
        return mask
    }

    fun decodeButtonMask(mask: Long): Set<XboxButton> {
        val result = mutableSetOf<XboxButton>()
        orderedButtons.forEachIndexed { index, btn ->
            if (index < 16 && (mask and (1L shl index)) != 0L) {
                result += btn
            }
        }
        return result
    }
}

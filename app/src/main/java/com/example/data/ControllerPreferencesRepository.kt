package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BluetoothTransportMode
import com.example.model.CloudUserSyncState
import com.example.model.ControllerProfile
import com.example.model.HapticStrength
import com.example.model.ResponseCurve
import com.example.model.UsbBridgeDirection
import com.example.model.UsbBridgeProtocol
import com.example.model.WallpaperSkinCatalog
import com.example.model.WallpaperSkinSettings
import com.example.model.XboxButton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.controllerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "xbox360_link_prefs"
)

data class PersistedControllerSettings(
    val activeProfile: ControllerProfile = ControllerProfile.Presets.first(),
    val savedPresets: List<ControllerProfile> = emptyList(),
    val playerSlot: Int = 1,
    val bluetoothMode: BluetoothTransportMode = BluetoothTransportMode.DUAL_AUTO,
    val autoLinkUsb: Boolean = true,
    val usbBaudRate: Int = 921600,
    val bridgeUsbToBluetooth: Boolean = true,
    val usbBridgeDirection: UsbBridgeDirection = UsbBridgeDirection.BIDIRECTIONAL,
    val usbBridgeProtocol: UsbBridgeProtocol = UsbBridgeProtocol.FRAMED_XINPUT_23B,
    val showHexTelemetry: Boolean = true,
    val controllerButtonHapticsEnabled: Boolean = true,
    val deletedPresetTombstones: Map<String, Long> = emptyMap(),
    val activeConfigUpdatedAtMs: Long = 0L,
    val lastCloudSyncMs: Long = 0L,
    val wallpaperSkin: WallpaperSkinSettings = WallpaperSkinSettings()
)

class ControllerPreferencesRepository(private val context: Context) {

    private object Keys {
        val PROFILE_ID = stringPreferencesKey("profile_id")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val GAME_GENRE = stringPreferencesKey("game_genre")
        val DEADZONE = floatPreferencesKey("deadzone")
        val TRIGGER_HAIRLINE = floatPreferencesKey("trigger_hairline")
        val CURVE = stringPreferencesKey("response_curve")
        val HAPTIC = stringPreferencesKey("haptic_strength")
        val TURBO_BUTTONS = stringPreferencesKey("turbo_buttons")
        val TURBO_RATE_HZ = intPreferencesKey("turbo_rate_hz")
        val REMAP_SPEC = stringPreferencesKey("button_remap")
        val CUSTOM_KEY_REMAP = stringPreferencesKey("custom_key_remap")
        val PROFILE_UPDATED_AT_MS = longPreferencesKey("profile_updated_at_ms")
        val SAVED_PRESETS_JSON = stringPreferencesKey("saved_presets_json")
        val DELETED_TOMBSTONES = stringPreferencesKey("deleted_preset_tombstones")
        val ACTIVE_CONFIG_UPDATED_AT_MS = longPreferencesKey("active_config_updated_at_ms")
        val LAST_CLOUD_SYNC_MS = longPreferencesKey("last_cloud_sync_ms")
        val PLAYER_SLOT = intPreferencesKey("player_slot")
        val BT_MODE = stringPreferencesKey("bt_mode")
        val AUTO_LINK_USB = booleanPreferencesKey("auto_link_usb")
        val USB_BAUD = intPreferencesKey("usb_baud_rate")
        val BRIDGE_USB_BT = booleanPreferencesKey("bridge_usb_to_bt")
        val USB_BRIDGE_DIRECTION = stringPreferencesKey("usb_bridge_direction")
        val USB_BRIDGE_PROTOCOL = stringPreferencesKey("usb_bridge_protocol")
        val SHOW_HEX = booleanPreferencesKey("show_hex_telemetry")
        val CONTROLLER_BUTTON_HAPTICS = booleanPreferencesKey("controller_button_haptics")
        val WALLPAPER_SKIN_ID = stringPreferencesKey("wallpaper_skin_id")
        val WALLPAPER_CUSTOM_PATH = stringPreferencesKey("wallpaper_custom_path")
        val WALLPAPER_CUSTOM_TS = longPreferencesKey("wallpaper_custom_ts")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim")
        val WALLPAPER_CHASSIS_OPACITY = floatPreferencesKey("wallpaper_chassis_opacity")
        val WALLPAPER_APP_WIDE = booleanPreferencesKey("wallpaper_app_wide")
    }

    val settingsFlow: Flow<PersistedControllerSettings> = context.controllerDataStore.data.map { prefs ->
        val defaultPreset = ControllerProfile.Presets.first()
        val profileId = prefs[Keys.PROFILE_ID] ?: defaultPreset.id
        val profileName = prefs[Keys.PROFILE_NAME] ?: defaultPreset.name
        val gameGenre = prefs[Keys.GAME_GENRE] ?: defaultPreset.gameGenre
        val deadzone = (prefs[Keys.DEADZONE] ?: defaultPreset.deadzone).coerceIn(0f, 0.30f)
        val hairline = (prefs[Keys.TRIGGER_HAIRLINE] ?: defaultPreset.triggerHairline).coerceIn(0f, 0.85f)
        val curve = prefs[Keys.CURVE]?.let { name ->
            ResponseCurve.entries.firstOrNull { it.name == name }
        } ?: defaultPreset.curve
        val haptic = prefs[Keys.HAPTIC]?.let { name ->
            HapticStrength.entries.firstOrNull { it.name == name }
        } ?: defaultPreset.hapticStrength
        val turboButtons = prefs[Keys.TURBO_BUTTONS]
            ?.split(",")
            ?.mapNotNull { token -> XboxButton.entries.firstOrNull { it.name == token } }
            ?.toSet()
            ?: defaultPreset.turboButtons
        val turboHz = (prefs[Keys.TURBO_RATE_HZ] ?: defaultPreset.turboRateHz).coerceIn(4, 24)
        val remap = decodeRemap(prefs[Keys.REMAP_SPEC].orEmpty())
        val customKeyRemap = decodeCustomKeyRemap(prefs[Keys.CUSTOM_KEY_REMAP].orEmpty())
        val profileUpdatedAtMs = prefs[Keys.PROFILE_UPDATED_AT_MS] ?: 0L
        val savedPresets = decodeSavedPresets(prefs[Keys.SAVED_PRESETS_JSON].orEmpty())
        val deletedTombstones = decodeTombstones(prefs[Keys.DELETED_TOMBSTONES].orEmpty())

        val btMode = prefs[Keys.BT_MODE]?.let { name ->
            BluetoothTransportMode.entries.firstOrNull { it.name == name }
        } ?: BluetoothTransportMode.DUAL_AUTO

        PersistedControllerSettings(
            activeProfile = ControllerProfile(
                id = profileId,
                name = profileName,
                gameGenre = gameGenre,
                deadzone = deadzone,
                triggerHairline = hairline,
                curve = curve,
                hapticStrength = haptic,
                turboButtons = turboButtons,
                turboRateHz = turboHz,
                buttonRemap = remap,
                customKeyRemap = customKeyRemap,
                updatedAtMs = profileUpdatedAtMs
            ),
            savedPresets = savedPresets,
            playerSlot = (prefs[Keys.PLAYER_SLOT] ?: 1).coerceIn(1, 4),
            bluetoothMode = btMode,
            autoLinkUsb = prefs[Keys.AUTO_LINK_USB] ?: true,
            usbBaudRate = prefs[Keys.USB_BAUD] ?: 921600,
            bridgeUsbToBluetooth = prefs[Keys.BRIDGE_USB_BT] ?: true,
            usbBridgeDirection = prefs[Keys.USB_BRIDGE_DIRECTION]?.let { token ->
                UsbBridgeDirection.entries.firstOrNull { it.name == token }
            } ?: UsbBridgeDirection.BIDIRECTIONAL,
            usbBridgeProtocol = prefs[Keys.USB_BRIDGE_PROTOCOL]?.let { token ->
                UsbBridgeProtocol.entries.firstOrNull { it.name == token }
            } ?: UsbBridgeProtocol.FRAMED_XINPUT_23B,
            showHexTelemetry = prefs[Keys.SHOW_HEX] ?: true,
            controllerButtonHapticsEnabled = prefs[Keys.CONTROLLER_BUTTON_HAPTICS] ?: true,
            deletedPresetTombstones = deletedTombstones,
            activeConfigUpdatedAtMs = prefs[Keys.ACTIVE_CONFIG_UPDATED_AT_MS] ?: 0L,
            lastCloudSyncMs = prefs[Keys.LAST_CLOUD_SYNC_MS] ?: 0L,
            wallpaperSkin = WallpaperSkinSettings(
                skinId = prefs[Keys.WALLPAPER_SKIN_ID] ?: WallpaperSkinCatalog.DEFAULT_SKIN_ID,
                customPhotoPath = prefs[Keys.WALLPAPER_CUSTOM_PATH]?.takeIf { it.isNotBlank() },
                customPhotoUpdatedAtMs = prefs[Keys.WALLPAPER_CUSTOM_TS] ?: 0L,
                wallpaperDim = (prefs[Keys.WALLPAPER_DIM] ?: 0.40f).coerceIn(0.10f, 0.80f),
                chassisOpacity = (prefs[Keys.WALLPAPER_CHASSIS_OPACITY] ?: 0.72f).coerceIn(0.35f, 0.94f),
                applyAppWide = prefs[Keys.WALLPAPER_APP_WIDE] ?: false
            )
        )
    }

    suspend fun saveProfile(profile: ControllerProfile, stampUpdatedAt: Boolean = true) {
        val now = System.currentTimeMillis()
        val effective = if (stampUpdatedAt) {
            profile.copy(updatedAtMs = now)
        } else {
            profile
        }
        context.controllerDataStore.edit { prefs ->
            writeActiveProfile(prefs, effective)
            prefs[Keys.ACTIVE_CONFIG_UPDATED_AT_MS] = maxOf(
                prefs[Keys.ACTIVE_CONFIG_UPDATED_AT_MS] ?: 0L,
                if (stampUpdatedAt) now else effective.updatedAtMs
            )

            // Keep savedPresets entry in sync if the active profile is a saved custom/synced preset
            val existing = decodeSavedPresets(prefs[Keys.SAVED_PRESETS_JSON].orEmpty()).toMutableList()
            val idx = existing.indexOfFirst { it.id == effective.id }
            if (idx >= 0) {
                existing[idx] = effective
                prefs[Keys.SAVED_PRESETS_JSON] = encodeSavedPresets(existing)
            }
        }
    }

    suspend fun selectActivePreset(preset: ControllerProfile) {
        val now = System.currentTimeMillis()
        context.controllerDataStore.edit { prefs ->
            val existing = decodeSavedPresets(prefs[Keys.SAVED_PRESETS_JSON].orEmpty())
            val resolved = existing.firstOrNull { it.id == preset.id } ?: preset
            writeActiveProfile(prefs, resolved)
            prefs[Keys.ACTIVE_CONFIG_UPDATED_AT_MS] = now
        }
    }

    suspend fun saveCustomPreset(
        preset: ControllerProfile,
        makeActive: Boolean = true,
        stampUpdatedAt: Boolean = true
    ) {
        val now = System.currentTimeMillis()
        val effective = if (stampUpdatedAt && preset.updatedAtMs <= 0L) {
            preset.copy(updatedAtMs = now)
        } else if (stampUpdatedAt) {
            preset.copy(updatedAtMs = maxOf(preset.updatedAtMs, now))
        } else {
            preset
        }
        context.controllerDataStore.edit { prefs ->
            val existing = decodeSavedPresets(prefs[Keys.SAVED_PRESETS_JSON].orEmpty()).toMutableList()
            existing.removeAll { it.id == effective.id }
            existing.add(effective)
            prefs[Keys.SAVED_PRESETS_JSON] = encodeSavedPresets(existing)

            val tombstones = decodeTombstones(prefs[Keys.DELETED_TOMBSTONES].orEmpty()).toMutableMap()
            if (tombstones.remove(effective.id) != null) {
                prefs[Keys.DELETED_TOMBSTONES] = encodeTombstones(tombstones)
            }

            if (makeActive) {
                writeActiveProfile(prefs, effective)
                prefs[Keys.ACTIVE_CONFIG_UPDATED_AT_MS] = now
            }
        }
    }

    suspend fun mergeCloudPresets(cloudPresets: List<ControllerProfile>): Int {
        if (cloudPresets.isEmpty()) return 0
        var importedCount = 0
        context.controllerDataStore.edit { prefs ->
            val existing = decodeSavedPresets(prefs[Keys.SAVED_PRESETS_JSON].orEmpty()).toMutableList()
            cloudPresets.forEach { cloud ->
                val local = existing.firstOrNull { it.id == cloud.id }
                if (local == null) {
                    existing.add(cloud)
                    importedCount++
                } else if (cloud.updatedAtMs >= local.updatedAtMs) {
                    existing.removeAll { it.id == cloud.id }
                    existing.add(cloud)
                }
            }
            prefs[Keys.SAVED_PRESETS_JSON] = encodeSavedPresets(existing)
        }
        return importedCount
    }

    suspend fun applyRemoteSyncResult(
        mergedPresets: List<ControllerProfile>,
        mergedTombstones: Map<String, Long>,
        newActiveProfile: ControllerProfile?,
        newPlayerSlot: Int?,
        newActiveConfigUpdatedAtMs: Long,
        syncedAtMs: Long
    ) {
        context.controllerDataStore.edit { prefs ->
            prefs[Keys.SAVED_PRESETS_JSON] = encodeSavedPresets(mergedPresets)
            prefs[Keys.DELETED_TOMBSTONES] = encodeTombstones(CloudUserSyncState.sanitizeTombstones(mergedTombstones))
            if (newActiveProfile != null) {
                writeActiveProfile(prefs, newActiveProfile)
            }
            if (newPlayerSlot != null) {
                prefs[Keys.PLAYER_SLOT] = newPlayerSlot.coerceIn(1, 4)
            }
            if (newActiveConfigUpdatedAtMs > (prefs[Keys.ACTIVE_CONFIG_UPDATED_AT_MS] ?: 0L)) {
                prefs[Keys.ACTIVE_CONFIG_UPDATED_AT_MS] = newActiveConfigUpdatedAtMs
            }
            prefs[Keys.LAST_CLOUD_SYNC_MS] = syncedAtMs
        }
    }

    suspend fun markCloudSyncedAt(syncedAtMs: Long) {
        context.controllerDataStore.edit { prefs ->
            prefs[Keys.LAST_CLOUD_SYNC_MS] = syncedAtMs
        }
    }

    suspend fun deleteCustomPreset(presetId: String, deletedAtMs: Long = System.currentTimeMillis()) {
        context.controllerDataStore.edit { prefs ->
            val existing = decodeSavedPresets(prefs[Keys.SAVED_PRESETS_JSON].orEmpty()).toMutableList()
            existing.removeAll { it.id == presetId }
            prefs[Keys.SAVED_PRESETS_JSON] = encodeSavedPresets(existing)

            val tombstones = decodeTombstones(prefs[Keys.DELETED_TOMBSTONES].orEmpty()).toMutableMap()
            tombstones[presetId] = maxOf(tombstones[presetId] ?: 0L, deletedAtMs)
            prefs[Keys.DELETED_TOMBSTONES] = encodeTombstones(CloudUserSyncState.sanitizeTombstones(tombstones))

            if (prefs[Keys.PROFILE_ID] == presetId) {
                val fallback = ControllerProfile.Presets.first()
                writeActiveProfile(prefs, fallback)
                prefs[Keys.ACTIVE_CONFIG_UPDATED_AT_MS] = deletedAtMs
            }
        }
    }

    suspend fun setPlayerSlot(slot: Int) {
        val now = System.currentTimeMillis()
        context.controllerDataStore.edit { prefs ->
            prefs[Keys.PLAYER_SLOT] = slot.coerceIn(1, 4)
            prefs[Keys.ACTIVE_CONFIG_UPDATED_AT_MS] = now
        }
    }

    suspend fun setBluetoothMode(mode: BluetoothTransportMode) {
        context.controllerDataStore.edit { it[Keys.BT_MODE] = mode.name }
    }

    suspend fun setAutoLinkUsb(enabled: Boolean) {
        context.controllerDataStore.edit { it[Keys.AUTO_LINK_USB] = enabled }
    }

    suspend fun setUsbBaudRate(baud: Int) {
        context.controllerDataStore.edit { it[Keys.USB_BAUD] = baud }
    }

    suspend fun setBridgeUsbToBluetooth(enabled: Boolean) {
        context.controllerDataStore.edit { it[Keys.BRIDGE_USB_BT] = enabled }
    }

    suspend fun setUsbBridgeDirection(direction: UsbBridgeDirection) {
        context.controllerDataStore.edit { it[Keys.USB_BRIDGE_DIRECTION] = direction.name }
    }

    suspend fun setUsbBridgeProtocol(protocol: UsbBridgeProtocol) {
        context.controllerDataStore.edit { it[Keys.USB_BRIDGE_PROTOCOL] = protocol.name }
    }

    suspend fun setShowHexTelemetry(show: Boolean) {
        context.controllerDataStore.edit { it[Keys.SHOW_HEX] = show }
    }

    suspend fun setControllerButtonHapticsEnabled(enabled: Boolean) {
        context.controllerDataStore.edit { it[Keys.CONTROLLER_BUTTON_HAPTICS] = enabled }
    }

    suspend fun setWallpaperSkinId(skinId: String) {
        val skin = WallpaperSkinCatalog.findById(skinId)
        context.controllerDataStore.edit { prefs ->
            prefs[Keys.WALLPAPER_SKIN_ID] = skin.id
            if (prefs[Keys.WALLPAPER_DIM] == null) {
                prefs[Keys.WALLPAPER_DIM] = skin.defaultDim
            }
        }
    }

    suspend fun setCustomWallpaperPhoto(path: String, updatedAtMs: Long) {
        context.controllerDataStore.edit { prefs ->
            prefs[Keys.WALLPAPER_CUSTOM_PATH] = path
            prefs[Keys.WALLPAPER_CUSTOM_TS] = updatedAtMs
            prefs[Keys.WALLPAPER_SKIN_ID] = WallpaperSkinCatalog.CUSTOM_PHOTO_SKIN_ID
        }
    }

    suspend fun clearCustomWallpaperPhoto() {
        context.controllerDataStore.edit { prefs ->
            prefs.remove(Keys.WALLPAPER_CUSTOM_PATH)
            prefs.remove(Keys.WALLPAPER_CUSTOM_TS)
            if (prefs[Keys.WALLPAPER_SKIN_ID] == WallpaperSkinCatalog.CUSTOM_PHOTO_SKIN_ID) {
                prefs[Keys.WALLPAPER_SKIN_ID] = WallpaperSkinCatalog.DEFAULT_SKIN_ID
            }
        }
    }

    suspend fun setWallpaperDim(dim: Float) {
        context.controllerDataStore.edit { it[Keys.WALLPAPER_DIM] = dim.coerceIn(0.10f, 0.80f) }
    }

    suspend fun setChassisOpacity(opacity: Float) {
        context.controllerDataStore.edit { it[Keys.WALLPAPER_CHASSIS_OPACITY] = opacity.coerceIn(0.35f, 0.94f) }
    }

    suspend fun setWallpaperAppWide(enabled: Boolean) {
        context.controllerDataStore.edit { it[Keys.WALLPAPER_APP_WIDE] = enabled }
    }

    private fun writeActiveProfile(prefs: MutablePreferences, profile: ControllerProfile) {
        prefs[Keys.PROFILE_ID] = profile.id
        prefs[Keys.PROFILE_NAME] = profile.name
        prefs[Keys.GAME_GENRE] = profile.gameGenre
        prefs[Keys.DEADZONE] = profile.deadzone
        prefs[Keys.TRIGGER_HAIRLINE] = profile.triggerHairline
        prefs[Keys.CURVE] = profile.curve.name
        prefs[Keys.HAPTIC] = profile.hapticStrength.name
        prefs[Keys.TURBO_BUTTONS] = profile.turboButtons.joinToString(",") { it.name }
        prefs[Keys.TURBO_RATE_HZ] = profile.turboRateHz
        prefs[Keys.REMAP_SPEC] = encodeRemap(profile.buttonRemap)
        prefs[Keys.CUSTOM_KEY_REMAP] = encodeCustomKeyRemap(profile.customKeyRemap)
        prefs[Keys.PROFILE_UPDATED_AT_MS] = profile.updatedAtMs
    }

    private fun encodeTombstones(map: Map<String, Long>): String =
        map.entries.joinToString(";") { "${it.key}:${it.value}" }

    private fun decodeTombstones(raw: String): Map<String, Long> {
        if (raw.isBlank()) return emptyMap()
        val out = linkedMapOf<String, Long>()
        raw.split(";").forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                val id = parts[0]
                val ts = parts[1].toLongOrNull()
                if (id.isNotBlank() && ts != null && ts > 0L) {
                    out[id] = ts
                }
            }
        }
        return out
    }

    private fun encodeRemap(map: Map<XboxButton, XboxButton>): String =
        map.entries.joinToString(";") { "${it.key.name}:${it.value.name}" }

    private fun decodeRemap(raw: String): Map<XboxButton, XboxButton> {
        if (raw.isBlank()) return emptyMap()
        val out = mutableMapOf<XboxButton, XboxButton>()
        raw.split(";").forEach { pair ->
            val parts = pair.split(":")
            if (parts.size == 2) {
                val src = XboxButton.entries.firstOrNull { it.name == parts[0] }
                val dst = XboxButton.entries.firstOrNull { it.name == parts[1] }
                if (src != null && dst != null) out[src] = dst
            }
        }
        return out
    }

    private fun encodeCustomKeyRemap(map: Map<XboxButton, Int>): String =
        map.entries.joinToString(";") { "${it.key.name}:${it.value}" }

    private fun decodeCustomKeyRemap(raw: String): Map<XboxButton, Int> {
        if (raw.isBlank()) return emptyMap()
        val out = mutableMapOf<XboxButton, Int>()
        raw.split(";").forEach { pair ->
            val parts = pair.split(":")
            if (parts.size == 2) {
                val btn = XboxButton.entries.firstOrNull { it.name == parts[0] }
                val code = parts[1].toIntOrNull()
                if (btn != null && code != null) {
                    out[btn] = code
                }
            }
        }
        return out
    }

    private fun encodeSavedPresets(presets: List<ControllerProfile>): String {
        return presets.joinToString("|||") { p ->
            listOf(
                p.id,
                p.name,
                p.gameGenre,
                p.deadzone.toString(),
                p.triggerHairline.toString(),
                p.curve.name,
                p.hapticStrength.name,
                p.turboButtons.joinToString(",") { it.name },
                p.turboRateHz.toString(),
                encodeRemap(p.buttonRemap),
                encodeCustomKeyRemap(p.customKeyRemap),
                p.updatedAtMs.toString()
            ).joinToString("###")
        }
    }

    private fun decodeSavedPresets(raw: String): List<ControllerProfile> {
        if (raw.isBlank()) return emptyList()
        val list = mutableListOf<ControllerProfile>()
        raw.split("|||").forEach { block ->
            val fields = block.split("###")
            if (fields.size >= 8) {
                val id = fields[0]
                val name = fields[1]
                // Handle backwards-compatibility with records stored with 8, 10, 11, or 12 fields
                val hasGenre = fields.size >= 11
                val genre = if (hasGenre) fields[2] else "Custom Game"
                val offset = if (hasGenre) 1 else 0

                val deadzone = fields[2 + offset].toFloatOrNull() ?: 0.08f
                val hairline = fields[3 + offset].toFloatOrNull() ?: 0.10f
                val curve = ResponseCurve.entries.firstOrNull { it.name == fields[4 + offset] } ?: ResponseCurve.LINEAR
                val haptic = HapticStrength.entries.firstOrNull { it.name == fields[5 + offset] } ?: HapticStrength.CRISP
                val turbos = fields[6 + offset].split(",").mapNotNull { t -> XboxButton.entries.firstOrNull { it.name == t } }.toSet()
                val rate = fields[7 + offset].toIntOrNull() ?: 12
                val remap = if (fields.size > 8 + offset) decodeRemap(fields[8 + offset]) else emptyMap()
                val customKeys = if (fields.size > 9 + offset) decodeCustomKeyRemap(fields[9 + offset]) else emptyMap()
                val updatedAtMs = if (fields.size > 10 + offset) fields[10 + offset].toLongOrNull() ?: 0L else 0L
                list.add(
                    ControllerProfile(
                        id = id,
                        name = name,
                        gameGenre = genre,
                        deadzone = deadzone,
                        triggerHairline = hairline,
                        curve = curve,
                        hapticStrength = haptic,
                        turboButtons = turbos,
                        turboRateHz = rate,
                        buttonRemap = remap,
                        customKeyRemap = customKeys,
                        updatedAtMs = updatedAtMs
                    )
                )
            }
        }
        return list
    }
}

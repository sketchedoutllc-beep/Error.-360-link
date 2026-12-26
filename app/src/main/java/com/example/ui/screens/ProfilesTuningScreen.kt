package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CrossDeviceSyncPhase
import com.example.data.cloud.CrossDeviceSyncStatus
import com.example.model.ControllerProfile
import com.example.model.ControllerTuningEngine
import com.example.model.HapticStrength
import com.example.model.ResponseCurve
import com.example.model.XboxButton
import com.example.ui.components.WallpaperSkinsSectionCard
import com.example.ui.theme.AcidLime
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.BluetoothCyan
import com.example.ui.theme.ChassisDark
import com.example.ui.theme.ChassisElevated
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TitaniumBorder
import com.example.ui.theme.XboxEmeraldDeep
import com.example.viewmodel.ControllerDashboardUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesTuningScreen(
    state: ControllerDashboardUiState,
    onSelectPreset: (ControllerProfile) -> Unit,
    onSaveCustomPreset: (String, String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onUpdateDeadzone: (Float) -> Unit,
    onUpdateHairline: (Float) -> Unit,
    onSelectCurve: (ResponseCurve) -> Unit,
    onSelectHaptic: (HapticStrength) -> Unit,
    onToggleTurboButton: (XboxButton) -> Unit,
    onUpdateTurboRate: (Int) -> Unit,
    onSetPlayerSlot: (Int) -> Unit,
    onSetButtonRemap: (XboxButton, XboxButton) -> Unit,
    onClearRemaps: () -> Unit,
    onSetCustomKeyRemap: (XboxButton, Int?) -> Unit,
    onClearCustomKeyRemaps: () -> Unit,
    onToggleHexTelemetry: (Boolean) -> Unit,
    onToggleControllerButtonHaptics: (Boolean) -> Unit = {},
    onTestHapticPulse: () -> Unit = {},
    isSignedIn: Boolean = false,
    isAuthLoading: Boolean = false,
    userEmail: String = "",
    crossDeviceSyncStatus: CrossDeviceSyncStatus? = null,
    onSignInWithGoogle: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    onOpenCommunityHub: () -> Unit = {},
    onSelectWallpaperSkin: (String) -> Unit = {},
    onImportCustomWallpaperUri: (Uri) -> Unit = {},
    onClearCustomWallpaper: () -> Unit = {},
    onUpdateWallpaperDim: (Float) -> Unit = {},
    onUpdateChassisOpacity: (Float) -> Unit = {},
    onSetWallpaperAppWide: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val profile = state.settings.activeProfile
    val savedPresets = state.settings.savedPresets
    var selectedGenreFilter by remember { mutableStateOf("All") }
    var selectedSourceForRemap by remember { mutableStateOf<XboxButton?>(null) }
    var selectedButtonForCustomKey by remember { mutableStateOf<XboxButton?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var newPresetName by remember { mutableStateOf("") }
    var newPresetGenre by remember { mutableStateOf("Custom Game") }
    var customKeySearchQuery by remember { mutableStateOf("") }
    var selectedKeyCategory by remember { mutableStateOf("All") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (state.settings.wallpaperSkin.applyAppWide) Color.Transparent else ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Cross-Device Cloud Sync Strip
            item {
                val phase = crossDeviceSyncStatus?.phase ?: CrossDeviceSyncPhase.STANDBY
                val borderAccent = when {
                    !isSignedIn -> TitaniumBorder
                    phase == CrossDeviceSyncPhase.ERROR -> CrimsonAlert.copy(alpha = 0.65f)
                    else -> AcidLime.copy(alpha = 0.55f)
                }
                Card(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, borderAccent),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val iconTint = when {
                            !isSignedIn -> BluetoothCyan
                            phase == CrossDeviceSyncPhase.ERROR -> CrimsonAlert
                            phase == CrossDeviceSyncPhase.SYNCING -> BluetoothCyan
                            else -> AcidLime
                        }
                        Icon(
                            imageVector = when {
                                !isSignedIn -> Icons.Rounded.CloudOff
                                phase == CrossDeviceSyncPhase.SYNCING -> Icons.Rounded.CloudSync
                                else -> Icons.Rounded.CloudDone
                            },
                            contentDescription = "Cloud Sync Status",
                            tint = iconTint,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSignedIn) {
                                    "Cross-Device Sync • ${phase.label}"
                                } else {
                                    "Offline Local Profiles"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            val subText = if (isSignedIn) {
                                val acct = userEmail.ifBlank { "Google Account" }
                                val ts = crossDeviceSyncStatus?.lastSyncedAtMs?.takeIf { it > 0L }
                                    ?.let { " • " + SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it)) }
                                    ?: ""
                                "$acct (${crossDeviceSyncStatus?.syncedProfileCount ?: savedPresets.size} synced)$ts"
                            } else {
                                "Sign in with Google to auto-sync custom remaps across devices"
                            }
                            Text(
                                text = subText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (phase == CrossDeviceSyncPhase.ERROR && isSignedIn) CrimsonAlert else TextSecondary
                            )
                        }
                        if (!isSignedIn) {
                            Button(
                                onClick = onSignInWithGoogle,
                                enabled = !isAuthLoading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AcidLime,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("profiles_signin_sync_button")
                            ) {
                                if (isAuthLoading) {
                                    CircularProgressIndicator(
                                        color = ObsidianBg,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Text("Sign In", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = onSyncNow,
                                enabled = phase != CrossDeviceSyncPhase.SYNCING,
                                border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("profiles_sync_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Sync Profiles Now",
                                    tint = AcidLime,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.size(4.dp))
                                Text("Sync", color = AcidLime)
                            }
                        }
                    }
                }
            }

            // Wallpaper Skins & Chassis Glassmorphism
            item {
                WallpaperSkinsSectionCard(
                    skinSettings = state.settings.wallpaperSkin,
                    onSelectSkin = onSelectWallpaperSkin,
                    onPickCustomPhotoUri = onImportCustomWallpaperUri,
                    onClearCustomPhoto = onClearCustomWallpaper,
                    onUpdateWallpaperDim = onUpdateWallpaperDim,
                    onUpdateChassisOpacity = onUpdateChassisOpacity,
                    onSetWallpaperAppWide = onSetWallpaperAppWide
                )
            }

            // Preset Profile Selector
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Controller Profiles",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (isSignedIn) {
                                        "Saved locally & auto-synced via Firestore"
                                    } else {
                                        "Saved locally on device — ready instantly offline."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            Button(
                                onClick = {
                                    newPresetName = "${profile.name} (Custom)"
                                    showSavePresetDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AcidLime,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("btn_save_preset_dialog")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.size(6.dp))
                                Text("Save Preset")
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenCommunityHub,
                            border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("profiles_open_community_hub_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Explore,
                                contentDescription = null,
                                tint = BluetoothCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text("Browse Community Preset Hub", color = BluetoothCyan)
                        }

                        Text(
                            text = "FILTER BY GAME GENRE",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        val genreCategories = listOf("All", "Shooter", "Racing", "Fighting", "Retro / Emulation", "Accessibility", "Custom Game")
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(genreCategories) { genre ->
                                FilterChip(
                                    selected = selectedGenreFilter == genre,
                                    onClick = { selectedGenreFilter = genre },
                                    label = { Text(genre, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = XboxEmeraldDeep,
                                        selectedLabelColor = AcidLime
                                    ),
                                    modifier = Modifier.testTag("genre_filter_${genre.lowercase().replace(" ", "_").replace("/", "_")}")
                                )
                            }
                        }

                        val filteredBuiltIn = ControllerProfile.Presets.filter {
                            selectedGenreFilter == "All" || it.gameGenre == selectedGenreFilter || (selectedGenreFilter == "Shooter" && it.gameGenre == "Shooter")
                        }

                        if (filteredBuiltIn.isNotEmpty()) {
                            Text(
                                text = "BUILT-IN GAME PRESETS",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                filteredBuiltIn.forEach { preset ->
                                    val selected = profile.id == preset.id
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectPreset(preset) },
                                        label = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(preset.name)
                                                if (preset.buttonRemap.isNotEmpty() || preset.customKeyRemap.isNotEmpty()) {
                                                    Surface(
                                                        color = if (selected) AcidLime else ChassisElevated,
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text(
                                                            text = preset.gameGenre,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (selected) ObsidianBg else TextSecondary,
                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = XboxEmeraldDeep,
                                            selectedLabelColor = AcidLime
                                        ),
                                        modifier = Modifier.testTag("preset_${preset.id}")
                                    )
                                }
                            }
                        }

                        val filteredSaved = savedPresets.filter {
                            selectedGenreFilter == "All" || it.gameGenre == selectedGenreFilter
                        }

                        if (filteredSaved.isNotEmpty()) {
                            Text(
                                text = "SAVED LOCAL PRESETS (${filteredSaved.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = AcidLime
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                filteredSaved.forEach { saved ->
                                    val isSelected = profile.id == saved.id
                                    Surface(
                                        color = if (isSelected) XboxEmeraldDeep.copy(alpha = 0.5f) else ObsidianSurface,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) AcidLime else TitaniumBorder
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = saved.name,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TextPrimary
                                                    )
                                                    Surface(
                                                        color = ChassisElevated,
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = saved.gameGenre,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = BluetoothCyan,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                val detail = buildList {
                                                    if (saved.buttonRemap.isNotEmpty()) {
                                                        val remapSample = saved.buttonRemap.entries.take(3).joinToString(", ") { "${it.key.shortLabel}->${it.value.shortLabel}" }
                                                        add("Remap: $remapSample${if (saved.buttonRemap.size > 3) "..." else ""}")
                                                    }
                                                    if (saved.customKeyRemap.isNotEmpty()) {
                                                        add("${saved.customKeyRemap.size} Custom Key(s)")
                                                    }
                                                    add(saved.curve.name)
                                                }.joinToString(" • ")
                                                Text(
                                                    text = detail,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedButton(
                                                    onClick = { onSelectPreset(saved) },
                                                    border = BorderStroke(1.dp, if (isSelected) AcidLime else TitaniumBorder),
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                ) {
                                                    Text(
                                                        text = if (isSelected) "Active" else "Switch",
                                                        color = if (isSelected) AcidLime else TextPrimary
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onDeleteCustomPreset(saved.id) },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("delete_preset_${saved.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Delete,
                                                        contentDescription = "Delete preset",
                                                        tint = TextMuted
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Live Stick Curve Visualizer & Sliders
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Thumbstick Curve & Trigger Tuning",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ResponseCurveVisualizer(
                                deadzone = profile.deadzone,
                                curve = profile.curve,
                                liveMagnitude = hypot(
                                    state.rawInput.leftStickX,
                                    state.rawInput.leftStickY
                                ).coerceIn(0f, 1f),
                                modifier = Modifier.size(120.dp)
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ResponseCurve.entries.forEach { curve ->
                                    val selected = profile.curve == curve
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectCurve(curve) },
                                        label = { Text(curve.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = XboxEmeraldDeep,
                                            selectedLabelColor = AcidLime
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        // Deadzone Slider
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Inner Stick Deadzone", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                                Text(
                                    "${(profile.deadzone * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AcidLime
                                )
                            }
                            Slider(
                                value = profile.deadzone,
                                onValueChange = onUpdateDeadzone,
                                valueRange = 0f..0.28f,
                                colors = SliderDefaults.colors(
                                    thumbColor = AcidLime,
                                    activeTrackColor = AcidLime
                                ),
                                modifier = Modifier.testTag("slider_deadzone")
                            )
                        }

                        // Hair Trigger Slider
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("LT/RT Hair-Trigger Snap", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                                Text(
                                    "${(profile.triggerHairline * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BluetoothCyan
                                )
                            }
                            Slider(
                                value = profile.triggerHairline,
                                onValueChange = onUpdateHairline,
                                valueRange = 0f..0.80f,
                                colors = SliderDefaults.colors(
                                    thumbColor = BluetoothCyan,
                                    activeTrackColor = BluetoothCyan
                                ),
                                modifier = Modifier.testTag("slider_hair_trigger")
                            )
                        }
                    }
                }
            }

            // Player Ring Slot, Haptics & Telemetry
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Player Ring & Tactile Haptics",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )

                        Text("PLAYER QUADRANT LED (P1–P4)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (1..4).forEach { slot ->
                                FilterChip(
                                    selected = state.settings.playerSlot == slot,
                                    onClick = { onSetPlayerSlot(slot) },
                                    label = { Text("Player $slot") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = XboxEmeraldDeep,
                                        selectedLabelColor = AcidLime
                                    ),
                                    modifier = Modifier.testTag("player_slot_$slot")
                                )
                            }
                        }

                        Text("BUTTON HAPTIC INTENSITY (CONTROLLER & TOUCH)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HapticStrength.entries.forEach { strength ->
                                FilterChip(
                                    selected = profile.hapticStrength == strength,
                                    onClick = { onSelectHaptic(strength) },
                                    label = { Text(strength.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = XboxEmeraldDeep,
                                        selectedLabelColor = AcidLime
                                    ),
                                    modifier = Modifier.testTag("haptic_strength_${strength.name.lowercase()}")
                                )
                            }
                            OutlinedButton(
                                onClick = onTestHapticPulse,
                                border = BorderStroke(1.dp, TitaniumBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("btn_test_haptic_pulse")
                            ) {
                                Text("Test Pulse", color = AcidLime)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Xbox 360 Button Press Haptics",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (!state.hasDeviceVibrator) {
                                        "No vibration motor detected on this device"
                                    } else {
                                        val lastInfo = state.lastHapticConfirmation
                                        if (lastInfo != null) {
                                            "Confirmed ${lastInfo.buttonSummary} • ${lastInfo.pulseCount} pulse(s)"
                                        } else {
                                            "Vibrate device on every physical Xbox 360 button press"
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (state.lastHapticConfirmation != null) AcidLime else TextMuted
                                )
                            }
                            Switch(
                                checked = state.settings.controllerButtonHapticsEnabled &&
                                    profile.hapticStrength != HapticStrength.OFF,
                                onCheckedChange = onToggleControllerButtonHaptics,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianBg,
                                    checkedTrackColor = AcidLime
                                ),
                                modifier = Modifier.testTag("switch_controller_button_haptics")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Show Live XInput/HID Hex Ticker", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                                Text("Displays live 20-byte XInput & 13-byte HID reports", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                            }
                            Switch(
                                checked = state.settings.showHexTelemetry,
                                onCheckedChange = onToggleHexTelemetry,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianBg,
                                    checkedTrackColor = AcidLime
                                )
                            )
                        }
                    }
                }
            }

            // Turbo Rapid-Fire Configurator
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Turbo Rapid-Fire", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("${profile.turboRateHz} Hz", style = MaterialTheme.typography.labelMedium, color = AmberSignal)
                        }

                        Slider(
                            value = profile.turboRateHz.toFloat(),
                            onValueChange = { onUpdateTurboRate(it.roundToInt()) },
                            valueRange = 4f..24f,
                            colors = SliderDefaults.colors(
                                thumbColor = AmberSignal,
                                activeTrackColor = AmberSignal
                            )
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                XboxButton.A,
                                XboxButton.B,
                                XboxButton.X,
                                XboxButton.Y,
                                XboxButton.LB,
                                XboxButton.RB
                            ).forEach { btn ->
                                val active = btn in profile.turboButtons
                                FilterChip(
                                    selected = active,
                                    onClick = { onToggleTurboButton(btn) },
                                    label = { Text(btn.shortLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF3A2807),
                                        selectedLabelColor = AmberSignal
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Custom Button Remapping
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Button Remapping", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = selectedSourceForRemap?.let {
                                        "Tap target action for ${it.label}"
                                    } ?: "Tap a button below to remap its output",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            if (profile.buttonRemap.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        selectedSourceForRemap = null
                                        onClearRemaps()
                                    },
                                    border = BorderStroke(1.dp, TitaniumBorder),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Reset", color = TextPrimary)
                                }
                            }
                        }

                        val remappable = listOf(
                            XboxButton.A,
                            XboxButton.B,
                            XboxButton.X,
                            XboxButton.Y,
                            XboxButton.LB,
                            XboxButton.RB,
                            XboxButton.L3,
                            XboxButton.R3
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            remappable.forEach { btn ->
                                val mappedTo = profile.buttonRemap[btn]
                                val isSelectingTarget = selectedSourceForRemap != null
                                val isSelectedSource = selectedSourceForRemap == btn

                                Surface(
                                    onClick = {
                                        val src = selectedSourceForRemap
                                        if (src == null) {
                                            selectedSourceForRemap = btn
                                        } else {
                                            onSetButtonRemap(src, btn)
                                            selectedSourceForRemap = null
                                        }
                                    },
                                    color = when {
                                        isSelectedSource -> XboxEmeraldDeep
                                        mappedTo != null -> ChassisElevated
                                        else -> ObsidianSurface
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            isSelectedSource -> AcidLime
                                            isSelectingTarget -> BluetoothCyan
                                            mappedTo != null -> AcidLime.copy(alpha = 0.5f)
                                            else -> TitaniumBorder
                                        }
                                    ),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = btn.shortLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        if (mappedTo != null) {
                                            Text(
                                                text = "-> ${mappedTo.shortLabel}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = AcidLime
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Custom Android Key Code Remapping Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Custom Android Key Codes",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Remap any Xbox 360 button to custom Android key codes (gamepad, keyboard, media, or navigation)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            if (profile.customKeyRemap.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onClearCustomKeyRemaps,
                                    border = BorderStroke(1.dp, TitaniumBorder),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_clear_custom_keys")
                                ) {
                                    Text("Reset Keys", color = TextPrimary)
                                }
                            }
                        }

                        // Button selector matrix
                        Text(
                            text = "CHOOSE XBOX 360 BUTTON TO REMAP KEYCODE",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            XboxButton.entries.forEach { btn ->
                                val customKey = profile.customKeyRemap[btn]
                                val isSelected = selectedButtonForCustomKey == btn

                                Surface(
                                    onClick = {
                                        selectedButtonForCustomKey = if (selectedButtonForCustomKey == btn) null else btn
                                    },
                                    color = when {
                                        isSelected -> XboxEmeraldDeep
                                        customKey != null -> ChassisElevated
                                        else -> ObsidianSurface
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            isSelected -> AcidLime
                                            customKey != null -> BluetoothCyan
                                            else -> TitaniumBorder
                                        }
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("custom_key_btn_${btn.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = btn.shortLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = if (customKey != null) {
                                                ControllerProfile.keyLabelForCode(customKey).substringBefore(" ")
                                            } else {
                                                "Default"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (customKey != null) BluetoothCyan else TextMuted
                                        )
                                    }
                                }
                            }
                        }

                        // Android Key Code Catalog Picker when a button is selected
                        selectedButtonForCustomKey?.let { targetBtn ->
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Assign Key for ${targetBtn.label}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = AcidLime
                                        )
                                        TextButton(
                                            onClick = {
                                                onSetCustomKeyRemap(targetBtn, null)
                                                selectedButtonForCustomKey = null
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("Restore Default", color = AmberSignal)
                                        }
                                    }

                                    // Category tabs
                                    val categories = listOf("All", "Gamepad", "Keyboard", "Navigation", "Media", "System")
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(categories) { cat ->
                                            FilterChip(
                                                selected = selectedKeyCategory == cat,
                                                onClick = { selectedKeyCategory = cat },
                                                label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = XboxEmeraldDeep,
                                                    selectedLabelColor = AcidLime
                                                )
                                            )
                                        }
                                    }

                                    // Search text field
                                    OutlinedTextField(
                                        value = customKeySearchQuery,
                                        onValueChange = { customKeySearchQuery = it },
                                        label = { Text("Filter key codes (e.g. SPACE, BUTTON, ENTER, 62)") },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = AcidLime,
                                            unfocusedBorderColor = TitaniumBorder,
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("input_filter_key_codes")
                                    )

                                    // Filtered keycode chips
                                    val filteredOptions = ControllerProfile.CustomAndroidKeyOptions.filter { opt ->
                                        val matchesCat = selectedKeyCategory == "All" || opt.category == selectedKeyCategory
                                        val query = customKeySearchQuery.trim()
                                        val matchesQuery = query.isBlank() ||
                                            opt.label.contains(query, ignoreCase = true) ||
                                            opt.keyCode.toString().contains(query)
                                        matchesCat && matchesQuery
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        filteredOptions.forEach { opt ->
                                            val isAssigned = profile.customKeyRemap[targetBtn] == opt.keyCode
                                            FilterChip(
                                                selected = isAssigned,
                                                onClick = {
                                                    onSetCustomKeyRemap(targetBtn, opt.keyCode)
                                                    selectedButtonForCustomKey = null
                                                },
                                                label = { Text(opt.label, style = MaterialTheme.typography.labelSmall) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = BluetoothCyan,
                                                    selectedLabelColor = ObsidianBg
                                                ),
                                                modifier = Modifier.testTag("opt_key_${opt.keyCode}")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        if (showSavePresetDialog) {
            AlertDialog(
                onDismissRequest = { showSavePresetDialog = false },
                containerColor = ChassisDark,
                titleContentColor = TextPrimary,
                textContentColor = TextSecondary,
                title = { Text("Save Preset to Storage") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Save your current tuning, thumbstick curve, and custom Android key codes as a preset stored locally on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = newPresetName,
                            onValueChange = { newPresetName = it },
                            label = { Text("Preset Name (e.g. Halo Bumper Jumper)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AcidLime,
                                unfocusedBorderColor = TitaniumBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_preset_name")
                        )

                        Text("Select Game Genre:", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Shooter", "Racing", "Fighting", "Retro / Emulation", "Custom Game").forEach { g ->
                                FilterChip(
                                    selected = newPresetGenre == g,
                                    onClick = { newPresetGenre = g },
                                    label = { Text(g, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = XboxEmeraldDeep,
                                        selectedLabelColor = AcidLime
                                    )
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newPresetName.isNotBlank()) {
                                onSaveCustomPreset(newPresetName.trim(), newPresetGenre)
                                showSavePresetDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AcidLime,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier.testTag("btn_confirm_save_preset")
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showSavePresetDialog = false },
                        modifier = Modifier.testTag("btn_cancel_save_preset")
                    ) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            )
        }
    }
}

@Composable
private fun ResponseCurveVisualizer(
    deadzone: Float,
    curve: ResponseCurve,
    liveMagnitude: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
        ) {
            val w = size.width
            val h = size.height

            // Subtle grid
            drawLine(TitaniumBorder, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.dp.toPx())
            drawLine(TitaniumBorder, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.dp.toPx())

            // Deadzone shaded band
            val dzWidth = w * deadzone.coerceIn(0f, 0.4f)
            drawRect(
                color = AcidLime.copy(alpha = 0.12f),
                size = androidx.compose.ui.geometry.Size(dzWidth, h)
            )

            // Curve path
            val path = Path()
            val steps = 40
            for (i in 0..steps) {
                val input = i / steps.toFloat()
                val (_, _) = ControllerTuningEngine.shapeStick(input, 0f, deadzone, curve)
                val out = ControllerTuningEngine.shapeStick(input, 0f, deadzone, curve).first
                val px = input * w
                val py = h - (out * h)
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(
                path = path,
                color = AcidLime,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Live stick point
            val liveOut = ControllerTuningEngine.shapeStick(liveMagnitude, 0f, deadzone, curve).first
            drawCircle(
                color = BluetoothCyan,
                radius = 4.5.dp.toPx(),
                center = Offset(liveMagnitude * w, h - (liveOut * h))
            )
        }
    }
}

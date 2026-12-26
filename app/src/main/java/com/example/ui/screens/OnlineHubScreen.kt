package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wifi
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.cloud.CrossDeviceSyncPhase
import com.example.data.cloud.CrossDeviceSyncStatus
import com.example.model.CloudControllerProfile
import com.example.model.CommunityHubFilterEngine
import com.example.model.CommunityPreset
import com.example.model.ControllerProfile
import com.example.model.RelayRoomState
import com.example.ui.theme.AcidLime
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.BluetoothCyan
import com.example.ui.theme.BluetoothCyanDeep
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
import com.example.viewmodel.CloudRelayRole
import com.example.viewmodel.CloudUiState
import com.example.viewmodel.ControllerDashboardUiState
import com.example.viewmodel.OnlineActionStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RemoteRelayMode(val label: String) {
    WIFI_UDP("Wi-Fi LAN UDP"),
    CLOUD_ROOM("Cloud Relay Room")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnlineHubScreen(
    isSignedIn: Boolean,
    isAuthLoading: Boolean,
    authErrorMessage: String?,
    currentUserId: String?,
    userName: String,
    userEmail: String,
    dashboardState: ControllerDashboardUiState,
    cloudProfilesState: CloudUiState<List<CloudControllerProfile>>?,
    communityPresetsState: CloudUiState<List<CommunityPreset>>?,
    actionStatus: OnlineActionStatus,
    relayRoom: RelayRoomState?,
    crossDeviceSyncStatus: CrossDeviceSyncStatus? = null,
    onSignInWithGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onDismissAuthError: () -> Unit,
    onClearBanner: () -> Unit,
    onSyncNow: () -> Unit,
    onUploadActive: () -> Unit,
    onApplyCloudProfile: (CloudControllerProfile) -> Unit,
    onDeleteCloudProfile: (String) -> Unit,
    onPublishPreset: (ControllerProfile, String) -> Unit,
    onImportCommunityPreset: (CommunityPreset) -> Unit,
    onDeleteCommunityPreset: (String) -> Unit,
    onHostRelay: (Int) -> Unit,
    onJoinRelay: (String) -> Unit,
    onStopRelay: () -> Unit,
    onStartUdp: (String, Int, Boolean) -> Result<Unit>,
    onStopUdp: () -> Unit,
    onSetUdpFramed: (Boolean) -> Unit,
    onOpenCommunityHub: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedGenre by rememberSaveable { mutableStateOf("All") }
    var showPublishDialog by remember { mutableStateOf(false) }
    var publishDescription by rememberSaveable { mutableStateOf("") }

    var remoteMode by rememberSaveable { mutableStateOf(RemoteRelayMode.WIFI_UDP) }
    var udpHostIp by rememberSaveable { mutableStateOf(dashboardState.wifiUdpStatus.targetHost) }
    var udpPortText by rememberSaveable { mutableStateOf(dashboardState.wifiUdpStatus.targetPort.toString()) }
    var udpLocalError by remember { mutableStateOf<String?>(null) }

    var roomCodeInput by rememberSaveable { mutableStateOf("") }

    val activeProfile = dashboardState.settings.activeProfile

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (dashboardState.settings.wallpaperSkin.applyAppWide) Color.Transparent else ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Online Hero Banner
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, TitaniumBorder),
                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_online_cloud_hub),
                            contentDescription = "360 Link Online Cloud Sync and Remote Relay Hub",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            ObsidianBg.copy(alpha = 0.25f),
                                            ObsidianBg.copy(alpha = 0.94f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = if (isSignedIn) XboxEmeraldDeep.copy(alpha = 0.92f) else BluetoothCyanDeep.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    1.dp,
                                    (if (isSignedIn) AcidLime else BluetoothCyan).copy(alpha = 0.55f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSignedIn) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        tint = if (isSignedIn) AcidLime else BluetoothCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isSignedIn) "CLOUD CONNECTED • OFFLINE FALLBACK READY" else "OFFLINE-FIRST • OPTIONAL CLOUD SYNC",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSignedIn) AcidLime else BluetoothCyan
                                    )
                                }
                            }
                            Text(
                                text = "360 Link Online",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Sync remaps across devices, import Community presets, and stream inputs over Wi-Fi LAN or Cloud Relay.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Status / Feedback Banners
            val displayError = authErrorMessage ?: actionStatus.errorMessage
            if (displayError != null) {
                item {
                    StatusBanner(
                        message = displayError,
                        isError = true,
                        onDismiss = {
                            if (authErrorMessage != null) onDismissAuthError()
                            if (actionStatus.errorMessage != null) onClearBanner()
                        }
                    )
                }
            } else if (actionStatus.bannerMessage != null) {
                item {
                    StatusBanner(
                        message = actionStatus.bannerMessage,
                        isError = false,
                        onDismiss = onClearBanner
                    )
                }
            }

            // 2. Account & Cloud Profile Sync Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isSignedIn) AcidLime.copy(alpha = 0.55f) else TitaniumBorder
                    ),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = if (isSignedIn) XboxEmeraldDeep else ChassisElevated,
                                    shape = CircleShape,
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isSignedIn) Icons.Rounded.AccountCircle else Icons.Rounded.CloudOff,
                                            contentDescription = null,
                                            tint = if (isSignedIn) AcidLime else TextSecondary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = if (isSignedIn) {
                                            userName.ifBlank { "Signed-In Player" }
                                        } else {
                                            "Cloud Account Sync"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (isSignedIn) {
                                            userEmail.ifBlank { "Google Cloud Vault Active" }
                                        } else {
                                            "Sign in optionally to back up remaps & join Cloud Relay"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            if (isSignedIn) {
                                OutlinedButton(
                                    onClick = onSignOut,
                                    border = BorderStroke(1.dp, TitaniumBorder),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("online_signout_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sign Out", color = TextPrimary)
                                }
                            }
                        }

                        if (!isSignedIn) {
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, TitaniumBorder)
                            ) {
                                Text(
                                    text = "Plug & Play controller mode, BT 5.0 HID, USB OTG, local DataStore presets, and Wi-Fi LAN UDP work 100% offline without an account.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }

                            Button(
                                onClick = onSignInWithGoogle,
                                enabled = !isAuthLoading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AcidLime,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("online_google_signin_button")
                            ) {
                                if (isAuthLoading) {
                                    CircularProgressIndicator(
                                        color = ObsidianBg,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Connecting to Google...", fontWeight = FontWeight.SemiBold)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Sign in with Google", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            if (crossDeviceSyncStatus != null) {
                                val syncPhase = crossDeviceSyncStatus.phase
                                val formattedTime = crossDeviceSyncStatus.lastSyncedAtMs
                                    .takeIf { it > 0L }
                                    ?.let { SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it)) }
                                    ?: "Pending"
                                Surface(
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        when (syncPhase) {
                                            CrossDeviceSyncPhase.ERROR -> CrimsonAlert.copy(alpha = 0.5f)
                                            CrossDeviceSyncPhase.SYNCING -> BluetoothCyan.copy(alpha = 0.6f)
                                            else -> AcidLime.copy(alpha = 0.45f)
                                        }
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "AUTO-SYNC ${syncPhase.label.uppercase()} • ${crossDeviceSyncStatus.deviceName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when (syncPhase) {
                                                    CrossDeviceSyncPhase.ERROR -> CrimsonAlert
                                                    CrossDeviceSyncPhase.SYNCING -> BluetoothCyan
                                                    else -> AcidLime
                                                }
                                            )
                                            Text(
                                                text = "${crossDeviceSyncStatus.statusDetail} • Last sync $formattedTime",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onSyncNow,
                                    enabled = !actionStatus.isBusy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AcidLime,
                                        contentColor = ObsidianBg
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("online_sync_now_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync All", fontWeight = FontWeight.SemiBold)
                                }

                                OutlinedButton(
                                    onClick = onUploadActive,
                                    enabled = !actionStatus.isBusy,
                                    border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("online_upload_active_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = null,
                                        tint = BluetoothCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Upload Active", color = BluetoothCyan)
                                }
                            }

                            when (cloudProfilesState) {
                                null, is CloudUiState.Loading -> {
                                    LinearProgressIndicator(
                                        color = AcidLime,
                                        trackColor = TitaniumBorder,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                is CloudUiState.Error -> {
                                    Surface(
                                        color = CrimsonAlert.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = cloudProfilesState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }

                                is CloudUiState.Success -> {
                                    val profiles = cloudProfilesState.data
                                    if (profiles.isEmpty()) {
                                        Surface(
                                            color = ObsidianSurface,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, TitaniumBorder)
                                        ) {
                                            Text(
                                                text = "No cloud backups yet. Tap 'Sync All' or 'Upload Active' to save '${activeProfile.name}' to your Google vault.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "SYNCED PROFILES (${profiles.size})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            profiles.forEach { cloudProfile ->
                                                CloudProfileRow(
                                                    profile = cloudProfile,
                                                    isActive = cloudProfile.id == activeProfile.id,
                                                    onApply = { onApplyCloudProfile(cloudProfile) },
                                                    onDelete = { onDeleteCloudProfile(cloudProfile.id) }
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

            // 3. Remote Controller Link Card (Wi-Fi LAN UDP + Cloud Relay Room)
            item {
                val udp = dashboardState.wifiUdpStatus
                Card(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (udp.isActive || actionStatus.relayRole != CloudRelayRole.NONE) {
                            BluetoothCyan
                        } else {
                            TitaniumBorder
                        }
                    ),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = BluetoothCyanDeep,
                                    shape = CircleShape,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (remoteMode == RemoteRelayMode.WIFI_UDP) Icons.Rounded.Wifi else Icons.Rounded.Hub,
                                            contentDescription = null,
                                            tint = BluetoothCyan,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Remote Controller Link",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Low-latency Wi-Fi LAN UDP or internet Cloud Relay",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RemoteRelayMode.entries.forEach { mode ->
                                val selected = remoteMode == mode
                                FilterChip(
                                    selected = selected,
                                    onClick = { remoteMode = mode },
                                    label = { Text(mode.label) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (mode == RemoteRelayMode.WIFI_UDP) Icons.Rounded.Wifi else Icons.Rounded.Public,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BluetoothCyanDeep,
                                        selectedLabelColor = BluetoothCyan,
                                        selectedLeadingIconColor = BluetoothCyan,
                                        containerColor = ObsidianSurface,
                                        labelColor = TextSecondary
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag(
                                            if (mode == RemoteRelayMode.WIFI_UDP) {
                                                "relay_mode_wifi_udp"
                                            } else {
                                                "relay_mode_cloud_room"
                                            }
                                        )
                                )
                            }
                        }

                        if (remoteMode == RemoteRelayMode.WIFI_UDP) {
                            // Wi-Fi LAN UDP Relay (100% offline/LAN capable)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = udpHostIp,
                                    onValueChange = {
                                        udpHostIp = it
                                        udpLocalError = null
                                    },
                                    label = { Text("Receiver LAN IP") },
                                    placeholder = { Text("192.168.1.100") },
                                    singleLine = true,
                                    colors = onlineTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1.7f)
                                        .testTag("udp_target_ip_input")
                                )
                                OutlinedTextField(
                                    value = udpPortText,
                                    onValueChange = { raw ->
                                        udpPortText = raw.filter { it.isDigit() }.take(5)
                                        udpLocalError = null
                                    },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = onlineTextFieldColors(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("udp_target_port_input")
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = udp.useFramedPacket,
                                    onClick = { onSetUdpFramed(true) },
                                    label = { Text("23B Framed (AA 55 + XOR)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = XboxEmeraldDeep,
                                        selectedLabelColor = AcidLime,
                                        containerColor = ObsidianSurface,
                                        labelColor = TextSecondary
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("udp_format_framed_chip")
                                )
                                FilterChip(
                                    selected = !udp.useFramedPacket,
                                    onClick = { onSetUdpFramed(false) },
                                    label = { Text("20B Raw XInput") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = XboxEmeraldDeep,
                                        selectedLabelColor = AcidLime,
                                        containerColor = ObsidianSurface,
                                        labelColor = TextSecondary
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("udp_format_raw_chip")
                                )
                            }

                            val shownUdpError = udpLocalError ?: udp.lastError
                            if (shownUdpError != null) {
                                Text(
                                    text = shownUdpError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonAlert
                                )
                            }

                            Button(
                                onClick = {
                                    if (udp.isActive) {
                                        onStopUdp()
                                    } else {
                                        val port = udpPortText.toIntOrNull()
                                        if (port == null || port !in 1..65535) {
                                            udpLocalError = "Port must be between 1 and 65535"
                                        } else {
                                            onStartUdp(udpHostIp.trim(), port, udp.useFramedPacket)
                                                .onFailure { err -> udpLocalError = err.message }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (udp.isActive) CrimsonAlert else BluetoothCyan,
                                    contentColor = if (udp.isActive) TextPrimary else ObsidianBg
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("udp_toggle_stream_button")
                            ) {
                                Icon(
                                    imageVector = if (udp.isActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (udp.isActive) "Stop Wi-Fi UDP Stream" else "Start Wi-Fi UDP Stream",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, TitaniumBorder)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (udp.isActive) {
                                            "STREAMING -> ${udp.targetHost}:${udp.targetPort} • ${udp.packetsSent} pkts"
                                        } else {
                                            "STANDBY • ${udp.packetsSent} pkts sent"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (udp.isActive) AcidLime else TextSecondary
                                    )
                                    if (udp.lastPacketHex.isNotBlank()) {
                                        Text(
                                            text = "TX: ${udp.lastPacketHex}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = BluetoothCyan
                                        )
                                    }
                                }
                            }
                        } else {
                            // Internet Cloud Relay Room (requires Google Sign-In)
                            if (!isSignedIn) {
                                Surface(
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, TitaniumBorder)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Internet Cloud Relay Rooms require a Google account so only room participants can exchange encrypted XInput state.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                        OutlinedButton(
                                            onClick = onSignInWithGoogle,
                                            border = BorderStroke(1.dp, AcidLime),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("cloud_relay_signin_gate_button")
                                        ) {
                                            Text("Sign in with Google", color = AcidLime)
                                        }
                                    }
                                }
                            } else if (actionStatus.relayRole != CloudRelayRole.NONE && actionStatus.activeRoomCode != null) {
                                val code = actionStatus.activeRoomCode
                                val roomStateLabel = relayRoom?.status?.uppercase() ?: "CONNECTING"
                                Surface(
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.65f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = if (actionStatus.relayRole == CloudRelayRole.HOST) {
                                                        "HOSTING CLOUD ROOM"
                                                    } else {
                                                        "LINKED AS RECEIVER"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = AcidLime
                                                )
                                                Text(
                                                    text = code,
                                                    style = MaterialTheme.typography.headlineMedium.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = TextPrimary,
                                                    modifier = Modifier.testTag("cloud_relay_active_code")
                                                )
                                            }
                                            Surface(
                                                color = BluetoothCyanDeep,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = roomStateLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = BluetoothCyan,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = if (actionStatus.relayRole == CloudRelayRole.HOST) {
                                                "TX Frames: ${actionStatus.relayFramesSent} • Switch to Controller or plug USB/BT to stream live inputs."
                                            } else {
                                                "RX Frames: ${actionStatus.relayFramesReceived} • Incoming inputs forward live to your connected BT/USB receiver."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )

                                        Button(
                                            onClick = onStopRelay,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = CrimsonAlert,
                                                contentColor = TextPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("cloud_relay_stop_button")
                                        ) {
                                            Icon(Icons.Rounded.Stop, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Close Relay Session", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            } else {
                                Button(
                                    onClick = { onHostRelay(dashboardState.settings.playerSlot) },
                                    enabled = !actionStatus.isBusy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AcidLime,
                                        contentColor = ObsidianBg
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("cloud_relay_host_button")
                                ) {
                                    Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Host Cloud Relay Room (Slot P${dashboardState.settings.playerSlot})",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = roomCodeInput,
                                        onValueChange = { raw ->
                                            roomCodeInput = raw.uppercase().filter { it.isLetterOrDigit() }.take(6)
                                        },
                                        label = { Text("6-Char Room Code") },
                                        placeholder = { Text("A7K3P9") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                        colors = onlineTextFieldColors(),
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .testTag("cloud_relay_join_code_input")
                                    )
                                    Button(
                                        onClick = { onJoinRelay(roomCodeInput) },
                                        enabled = !actionStatus.isBusy && roomCodeInput.length == 6,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = BluetoothCyan,
                                            contentColor = ObsidianBg
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("cloud_relay_join_button")
                                    ) {
                                        Text("Join Room", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Community Preset Hub Card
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
                                    text = "Community Preset Hub",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Share tuned deadzones, curves & key remaps or import setups",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    publishDescription = ""
                                    showPublishDialog = true
                                },
                                enabled = isSignedIn && !actionStatus.isBusy,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSignedIn) AcidLime.copy(alpha = 0.7f) else TitaniumBorder
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("community_publish_open_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Upload,
                                    contentDescription = null,
                                    tint = if (isSignedIn) AcidLime else TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Publish Active",
                                    color = if (isSignedIn) AcidLime else TextMuted
                                )
                            }
                        }

                        Button(
                            onClick = onOpenCommunityHub,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BluetoothCyan,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("open_community_hub_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Explore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Browse Community Hub (Search, Preview & Filter)", fontWeight = FontWeight.SemiBold)
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CommunityHubFilterEngine.Genres.forEach { genre ->
                                FilterChip(
                                    selected = selectedGenre == genre,
                                    onClick = { selectedGenre = genre },
                                    label = { Text(genre) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = XboxEmeraldDeep,
                                        selectedLabelColor = AcidLime,
                                        containerColor = ObsidianSurface,
                                        labelColor = TextSecondary
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("community_genre_${genre.lowercase().replace(Regex("[^a-z0-9]"), "_")}")
                                )
                            }
                        }

                        if (!isSignedIn) {
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, TitaniumBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Sign in with Google to browse, import, or publish Community controller presets.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(
                                        onClick = onSignInWithGoogle,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("community_signin_gate_button")
                                    ) {
                                        Text("Sign In", color = AcidLime)
                                    }
                                }
                            }
                        } else {
                            when (communityPresetsState) {
                                null, is CloudUiState.Loading -> {
                                    LinearProgressIndicator(
                                        color = AcidLime,
                                        trackColor = TitaniumBorder,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                is CloudUiState.Error -> {
                                    Surface(
                                        color = CrimsonAlert.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = communityPresetsState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }

                                is CloudUiState.Success -> {
                                    val filtered = communityPresetsState.data.filter { preset ->
                                        selectedGenre == "All" ||
                                            preset.gameGenre.equals(selectedGenre, ignoreCase = true)
                                    }
                                    if (filtered.isEmpty()) {
                                        Surface(
                                            color = ObsidianSurface,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, TitaniumBorder)
                                        ) {
                                            Text(
                                                text = "No presets published under '$selectedGenre' yet. Tap 'Publish Active' to share your tuning!",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            filtered.forEach { preset ->
                                                CommunityPresetCard(
                                                    preset = preset,
                                                    canDelete = preset.authorUid == currentUserId,
                                                    onImport = { onImportCommunityPreset(preset) },
                                                    onDelete = { onDeleteCommunityPreset(preset.id) }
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

            // 5. Google Play Release & Data Safety Card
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = AcidLime,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Google Play Release & Data Safety",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }

                        PlayCheckRow("R8 Minify, shrinkResources & Keep Rules active for Release AAB")
                        PlayCheckRow("Least-privilege permissions: No Storage or Location tracking (BT uses neverForLocation)")
                        PlayCheckRow("Optional Google Sign-In via Jetpack Credential Manager; local mode never requires network")
                        PlayCheckRow("Zero-Trust Firestore rules isolate private /users/{uid}/profiles and enforce TLS")
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showPublishDialog) {
        AlertDialog(
            onDismissRequest = { showPublishDialog = false },
            containerColor = ChassisDark,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Publish '${activeProfile.name}'") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Genre: ${activeProfile.gameGenre} • Curve: ${activeProfile.curve.label} • Deadzone ${(activeProfile.deadzone * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = AcidLime
                    )
                    OutlinedTextField(
                        value = publishDescription,
                        onValueChange = { publishDescription = it.take(200) },
                        label = { Text("Setup Notes (optional)") },
                        placeholder = { Text("e.g., Zero-drift sniper tuning with RB jump") },
                        maxLines = 3,
                        colors = onlineTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("publish_preset_description_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPublishDialog = false
                        onPublishPreset(activeProfile, publishDescription)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AcidLime,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier.testTag("publish_preset_confirm_button")
                ) {
                    Text("Publish Publicly", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPublishDialog = false },
                    modifier = Modifier.testTag("publish_preset_cancel_button")
                ) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun StatusBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    Surface(
        color = if (isError) CrimsonAlert.copy(alpha = 0.14f) else XboxEmeraldDeep.copy(alpha = 0.7f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (isError) CrimsonAlert.copy(alpha = 0.6f) else AcidLime.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (isError) CrimsonAlert else AcidLime,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss banner",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CloudProfileRow(
    profile: CloudControllerProfile,
    isActive: Boolean,
    onApply: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isActive) AcidLime.copy(alpha = 0.65f) else TitaniumBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isActive) AcidLime else TextPrimary
                )
                val remapCount = profile.buttonRemap.size + profile.customKeyRemap.size
                Text(
                    text = "${profile.gameGenre} • DZ ${(profile.deadzone * 100).toInt()}% • ${profile.curve} • $remapCount remap(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            OutlinedButton(
                onClick = onApply,
                border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.6f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cloud_profile_load_${profile.id}")
            ) {
                Text(
                    text = if (isActive) "Active" else "Load",
                    color = AcidLime
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cloud_profile_delete_${profile.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete cloud profile ${profile.name}",
                    tint = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun CommunityPresetCard(
    preset: CommunityPreset,
    canDelete: Boolean,
    onImport: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "by ${preset.authorName} • ${preset.gameGenre} • ${preset.downloads} imports",
                        style = MaterialTheme.typography.labelSmall,
                        color = BluetoothCyan
                    )
                }
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("community_delete_${preset.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete community preset ${preset.name}",
                            tint = CrimsonAlert
                        )
                    }
                }
            }

            if (preset.description.isNotBlank()) {
                Text(
                    text = preset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val remapTotal = preset.buttonRemap.size + preset.customKeyRemap.size
                Text(
                    text = "DZ ${(preset.deadzone * 100).toInt()}% • ${preset.curve} • $remapTotal remap(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
                Button(
                    onClick = onImport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AcidLime,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("community_import_${preset.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Import", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PlayCheckRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = AcidLime,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun onlineTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AcidLime,
    unfocusedBorderColor = TitaniumBorder,
    focusedLabelColor = AcidLime,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = AcidLime
)

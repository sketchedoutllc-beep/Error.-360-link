package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CommunityFilterState
import com.example.model.CommunityHubFilterEngine
import com.example.model.CommunityOwnershipFilter
import com.example.model.CommunityPreset
import com.example.model.CommunitySortOption
import com.example.model.ControllerProfile
import com.example.model.ControllerTuningEngine
import com.example.model.ResponseCurve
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
import com.example.viewmodel.CloudUiState
import com.example.viewmodel.ControllerDashboardUiState
import com.example.viewmodel.OnlineActionStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommunityHubScreen(
    isSignedIn: Boolean,
    isAuthLoading: Boolean,
    authErrorMessage: String?,
    currentUserId: String?,
    dashboardState: ControllerDashboardUiState,
    communityPresetsState: CloudUiState<List<CommunityPreset>>?,
    actionStatus: OnlineActionStatus,
    onBack: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onDismissAuthError: () -> Unit,
    onClearBanner: () -> Unit,
    onRefreshPresets: () -> Unit,
    onImportPreset: (CommunityPreset, Boolean) -> Unit,
    onPublishPreset: (ControllerProfile, String) -> Unit,
    onDeleteCommunityPreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedGenre by rememberSaveable { mutableStateOf("All") }
    var selectedSortName by rememberSaveable { mutableStateOf(CommunitySortOption.MOST_DOWNLOADED.name) }
    var selectedOwnershipName by rememberSaveable { mutableStateOf(CommunityOwnershipFilter.ALL.name) }

    var previewPreset by remember { mutableStateOf<CommunityPreset?>(null) }
    var showPublishDialog by remember { mutableStateOf(false) }
    var publishDescription by rememberSaveable { mutableStateOf("") }

    val sortOption = CommunitySortOption.entries.firstOrNull { it.name == selectedSortName }
        ?: CommunitySortOption.MOST_DOWNLOADED
    val ownershipFilter = CommunityOwnershipFilter.entries.firstOrNull { it.name == selectedOwnershipName }
        ?: CommunityOwnershipFilter.ALL

    val filterState = remember(searchQuery, selectedGenre, sortOption, ownershipFilter) {
        CommunityFilterState(
            query = searchQuery,
            genre = selectedGenre,
            sortBy = sortOption,
            ownership = ownershipFilter
        )
    }

    val activeProfile = dashboardState.settings.activeProfile
    val savedPresets = dashboardState.settings.savedPresets
    val allPublicPresets = (communityPresetsState as? CloudUiState.Success)?.data ?: emptyList()
    val filteredPresets = remember(allPublicPresets, filterState, currentUserId) {
        CommunityHubFilterEngine.filterAndSort(allPublicPresets, filterState, currentUserId)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (dashboardState.settings.wallpaperSkin.applyAppWide) Color.Transparent else ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            // Top App Header
            Surface(
                color = ObsidianSurface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("community_hub_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.community_hub_back),
                            tint = TextPrimary
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.community_hub_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val countLabel = when (communityPresetsState) {
                            is CloudUiState.Success -> "${communityPresetsState.data.size} public presets in Firestore"
                            CloudUiState.Loading -> "Syncing public presets..."
                            else -> stringResource(R.string.community_hub_subtitle)
                        }
                        Text(
                            text = countLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isSignedIn) {
                        IconButton(
                            onClick = onRefreshPresets,
                            enabled = !actionStatus.isBusy,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("community_hub_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.community_hub_refresh),
                                tint = BluetoothCyan
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                publishDescription = ""
                                showPublishDialog = true
                            },
                            enabled = !actionStatus.isBusy,
                            border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("community_hub_publish_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Upload,
                                contentDescription = null,
                                tint = AcidLime,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Share", color = AcidLime)
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero card
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, TitaniumBorder),
                        colors = CardDefaults.cardColors(containerColor = ChassisDark)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_online_cloud_hub),
                                contentDescription = "360 Link Community Preset Hub banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                ObsidianBg.copy(alpha = 0.2f),
                                                ObsidianBg.copy(alpha = 0.94f)
                                            )
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    color = BluetoothCyanDeep.copy(alpha = 0.9f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.5f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Public,
                                            contentDescription = null,
                                            tint = BluetoothCyan,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "FIRESTORE COMMUNITY REMAPS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BluetoothCyan
                                        )
                                    }
                                }
                                Text(
                                    text = "Browse, Preview & Import Controller Setups",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Inspect response curves, deadzones, turbo bursts, and custom Android key bindings before applying.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                // Feedback Banners
                val displayError = authErrorMessage ?: actionStatus.errorMessage
                if (displayError != null) {
                    item {
                        CommunityStatusBanner(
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
                        CommunityStatusBanner(
                            message = actionStatus.bannerMessage,
                            isError = false,
                            onDismiss = onClearBanner
                        )
                    }
                }

                if (!isSignedIn) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, TitaniumBorder),
                            colors = CardDefaults.cardColors(containerColor = ChassisDark)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Sign in to access Community Hub",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "360 Link stays 100% plug-and-play offline for USB OTG and Bluetooth HID. Sign in with Google to browse public presets shared by other players, preview their deadzone/curve setups, and import them into your synced vault.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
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
                                        .testTag("community_hub_signin_button")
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
                            }
                        }
                    }
                } else {
                    // Search & Filters Card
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
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    label = { Text("Search presets, authors, buttons, or keys") },
                                    placeholder = { Text("e.g. Bumper Jumper, PRECISION, SPACE, RB") },
                                    singleLine = true,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = TextSecondary
                                        )
                                    },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(
                                                onClick = { searchQuery = "" },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("community_search_clear")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear search",
                                                    tint = TextSecondary
                                                )
                                            }
                                        }
                                    },
                                    colors = hubTextFieldColors(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("community_search_input")
                                )

                                Text(
                                    text = "CREATOR & SORT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CommunityOwnershipFilter.entries.forEach { opt ->
                                        FilterChip(
                                            selected = ownershipFilter == opt,
                                            onClick = { selectedOwnershipName = opt.name },
                                            label = { Text(opt.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = BluetoothCyanDeep,
                                                selectedLabelColor = BluetoothCyan,
                                                containerColor = ObsidianSurface,
                                                labelColor = TextSecondary
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("community_owner_${opt.name.lowercase()}")
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CommunitySortOption.entries.forEach { sort ->
                                        FilterChip(
                                            selected = sortOption == sort,
                                            onClick = { selectedSortName = sort.name },
                                            label = { Text(sort.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = XboxEmeraldDeep,
                                                selectedLabelColor = AcidLime,
                                                containerColor = ObsidianSurface,
                                                labelColor = TextSecondary
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("community_sort_${sort.name.lowercase()}")
                                        )
                                    }
                                }

                                Text(
                                    text = "GAME GENRE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(CommunityHubFilterEngine.Genres) { genre ->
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
                                                .testTag(
                                                    "community_hub_genre_${genre.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (communityPresetsState) {
                        null, is CloudUiState.Loading -> {
                            item {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, TitaniumBorder),
                                    colors = CardDefaults.cardColors(containerColor = ChassisDark)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Fetching public controller presets...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary
                                        )
                                        LinearProgressIndicator(
                                            color = AcidLime,
                                            trackColor = TitaniumBorder,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        is CloudUiState.Error -> {
                            item {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.55f)),
                                    colors = CardDefaults.cardColors(containerColor = CrimsonAlert.copy(alpha = 0.12f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = communityPresetsState.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary
                                        )
                                        OutlinedButton(
                                            onClick = onRefreshPresets,
                                            border = BorderStroke(1.dp, AcidLime),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("Retry", color = AcidLime)
                                        }
                                    }
                                }
                            }
                        }

                        is CloudUiState.Success -> {
                            val allPublic = allPublicPresets
                            val filtered = filteredPresets
                            val hasActiveFilter = searchQuery.isNotBlank() ||
                                selectedGenre != "All" ||
                                ownershipFilter != CommunityOwnershipFilter.ALL

                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "SHOWING ${filtered.size} OF ${allPublic.size} PUBLIC PRESET(S)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    if (hasActiveFilter) {
                                        TextButton(
                                            onClick = {
                                                searchQuery = ""
                                                selectedGenre = "All"
                                                selectedOwnershipName = CommunityOwnershipFilter.ALL.name
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("community_reset_filters_button")
                                        ) {
                                            Text("Reset Filters", color = BluetoothCyan)
                                        }
                                    }
                                }
                            }

                            if (filtered.isEmpty()) {
                                item {
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        border = BorderStroke(1.dp, TitaniumBorder),
                                        colors = CardDefaults.cardColors(containerColor = ChassisDark)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = if (allPublic.isEmpty()) {
                                                    "No community presets published yet"
                                                } else {
                                                    "No presets match your current filters"
                                                },
                                                style = MaterialTheme.typography.titleMedium,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = if (allPublic.isEmpty()) {
                                                    "Be the first player to publish your active Xbox 360 curve, deadzone, and button remapping."
                                                } else {
                                                    "Try clearing your search query, switching genre filters, or showing all public presets."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                            if (hasActiveFilter) {
                                                OutlinedButton(
                                                    onClick = {
                                                        searchQuery = ""
                                                        selectedGenre = "All"
                                                        selectedOwnershipName = CommunityOwnershipFilter.ALL.name
                                                    },
                                                    border = BorderStroke(1.dp, BluetoothCyan),
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                ) {
                                                    Text("Reset Filters", color = BluetoothCyan)
                                                }
                                            } else {
                                                Button(
                                                    onClick = {
                                                        publishDescription = ""
                                                        showPublishDialog = true
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = AcidLime,
                                                        contentColor = ObsidianBg
                                                    ),
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                ) {
                                                    Text("Publish '${activeProfile.name}'", fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                items(filtered, key = { it.id }) { preset ->
                                    val isAuthor = preset.authorUid == currentUserId
                                    val isImported = CommunityHubFilterEngine.isAlreadyImported(preset, savedPresets)
                                    CommunityHubPresetCard(
                                        preset = preset,
                                        isAuthor = isAuthor,
                                        isAlreadyImported = isImported,
                                        onPreview = { previewPreset = preset },
                                        onImport = { onImportPreset(preset, true) },
                                        onDelete = { onDeleteCommunityPreset(preset.id) }
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    previewPreset?.let { preset ->
        CommunityPresetPreviewDialog(
            preset = preset,
            activeProfile = activeProfile,
            isAuthor = preset.authorUid == currentUserId,
            isAlreadyImported = CommunityHubFilterEngine.isAlreadyImported(preset, savedPresets),
            onDismiss = { previewPreset = null },
            onImportAndActivate = {
                previewPreset = null
                onImportPreset(preset, true)
            },
            onSaveToVault = {
                previewPreset = null
                onImportPreset(preset, false)
            },
            onDelete = {
                previewPreset = null
                onDeleteCommunityPreset(preset.id)
            }
        )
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
                        text = "Genre: ${activeProfile.gameGenre} • Curve: ${activeProfile.curve.label} • Deadzone ${(activeProfile.deadzone * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = AcidLime
                    )
                    OutlinedTextField(
                        value = publishDescription,
                        onValueChange = { publishDescription = it.take(200) },
                        label = { Text("Setup Notes (optional)") },
                        placeholder = { Text("e.g. Zero-drift sniper tuning with RB jump") },
                        maxLines = 3,
                        colors = hubTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("community_hub_publish_notes_input")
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
                    modifier = Modifier.testTag("community_hub_publish_confirm")
                ) {
                    Text("Publish Publicly", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPublishDialog = false },
                    modifier = Modifier.testTag("community_hub_publish_cancel")
                ) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommunityHubPresetCard(
    preset: CommunityPreset,
    isAuthor: Boolean,
    isAlreadyImported: Boolean,
    onPreview: () -> Unit,
    onImport: () -> Unit,
    onDelete: () -> Unit
) {
    val remaps = remember(preset) { CommunityHubFilterEngine.extractRemapEntries(preset) }

    Card(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            when {
                isAlreadyImported -> AcidLime.copy(alpha = 0.5f)
                isAuthor -> BluetoothCyan.copy(alpha = 0.45f)
                else -> TitaniumBorder
            }
        ),
        colors = CardDefaults.cardColors(containerColor = ChassisDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PresetTagChip(
                            text = "by ${preset.authorName.ifBlank { "360 Player" }}",
                            containerColor = ChassisElevated,
                            textColor = TextSecondary
                        )
                        PresetTagChip(
                            text = preset.gameGenre,
                            containerColor = BluetoothCyanDeep,
                            textColor = BluetoothCyan
                        )
                        if (isAuthor) {
                            PresetTagChip(
                                text = "Your Share",
                                containerColor = BluetoothCyan.copy(alpha = 0.18f),
                                textColor = BluetoothCyan
                            )
                        }
                        if (isAlreadyImported) {
                            PresetTagChip(
                                text = "In Vault",
                                containerColor = XboxEmeraldDeep,
                                textColor = AcidLime
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, TitaniumBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = AcidLime,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${preset.downloads}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                    }

                    if (isAuthor) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("community_hub_delete_${preset.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete preset ${preset.name}",
                                tint = CrimsonAlert
                            )
                        }
                    }
                }
            }

            if (preset.description.isNotBlank()) {
                Text(
                    text = preset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Tuning summary pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PresetTagChip(
                    text = "DZ ${(preset.deadzone * 100).roundToInt()}%",
                    containerColor = ObsidianSurface,
                    textColor = TextPrimary
                )
                PresetTagChip(
                    text = preset.curve,
                    containerColor = ObsidianSurface,
                    textColor = AcidLime
                )
                PresetTagChip(
                    text = "Hair ${(preset.triggerHairline * 100).roundToInt()}%",
                    containerColor = ObsidianSurface,
                    textColor = BluetoothCyan
                )
                PresetTagChip(
                    text = "Haptic ${preset.hapticStrength}",
                    containerColor = ObsidianSurface,
                    textColor = TextSecondary
                )
                if (preset.turboButtons.isNotEmpty()) {
                    PresetTagChip(
                        text = "Turbo ${preset.turboButtons.size} @ ${preset.turboRateHz}Hz",
                        containerColor = Color(0xFF3A2807),
                        textColor = AmberSignal
                    )
                }
            }

            // Visual button/key remap preview chips
            if (remaps.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    remaps.take(5).forEach { entry ->
                        PresetTagChip(
                            text = if (entry.isCustomKeyCode) {
                                "${entry.sourceLabel} -> Key:${entry.targetLabel}"
                            } else {
                                "${entry.sourceLabel} -> ${entry.targetLabel}"
                            },
                            containerColor = if (entry.isCustomKeyCode) {
                                BluetoothCyanDeep.copy(alpha = 0.7f)
                            } else {
                                XboxEmeraldDeep.copy(alpha = 0.65f)
                            },
                            textColor = if (entry.isCustomKeyCode) BluetoothCyan else AcidLime
                        )
                    }
                    if (remaps.size > 5) {
                        PresetTagChip(
                            text = "+${remaps.size - 5} more",
                            containerColor = ChassisElevated,
                            textColor = TextSecondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onPreview,
                    border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("community_hub_preview_${preset.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = BluetoothCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Preview", color = BluetoothCyan)
                }

                Button(
                    onClick = onImport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AcidLime,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("community_hub_import_${preset.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isAlreadyImported) "Re-Import" else "Import",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommunityPresetPreviewDialog(
    preset: CommunityPreset,
    activeProfile: ControllerProfile,
    isAuthor: Boolean,
    isAlreadyImported: Boolean,
    onDismiss: () -> Unit,
    onImportAndActivate: () -> Unit,
    onSaveToVault: () -> Unit,
    onDelete: () -> Unit
) {
    val parsedProfile = remember(preset) { preset.toControllerProfile() }
    val remaps = remember(preset) { CommunityHubFilterEngine.extractRemapEntries(preset) }
    val dateLabel = remember(preset.updatedAt, preset.createdAt) {
        val ts = preset.updatedAt?.toDate() ?: preset.createdAt?.toDate()
        if (ts != null) {
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(ts)
        } else {
            "Just now"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChassisDark,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "by ${preset.authorName.ifBlank { "360 Player" }} • ${preset.gameGenre} • $dateLabel • ${preset.downloads} imports",
                    style = MaterialTheme.typography.labelSmall,
                    color = BluetoothCyan
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (preset.description.isNotBlank()) {
                    Text(
                        text = preset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                }

                // Curve Canvas + Specs Side-by-Side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PresetCurvePreviewCanvas(
                        deadzone = parsedProfile.deadzone,
                        curve = parsedProfile.curve,
                        modifier = Modifier.size(110.dp)
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "TUNING SPECS",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = "Curve: ${parsedProfile.curve.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AcidLime
                        )
                        Text(
                            text = "Deadzone: ${(parsedProfile.deadzone * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Hair-Trigger: ${(parsedProfile.triggerHairline * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = BluetoothCyan
                        )
                        Text(
                            text = "Haptics: ${parsedProfile.hapticStrength.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                if (parsedProfile.turboButtons.isNotEmpty()) {
                    Surface(
                        color = Color(0xFF3A2807).copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AmberSignal.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "Turbo (${parsedProfile.turboRateHz} Hz): ${parsedProfile.turboButtons.joinToString(", ") { it.shortLabel }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberSignal,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                HorizontalDivider(color = TitaniumBorder)

                // Remapping Matrix
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "BUTTON & KEY REMAPPINGS (${remaps.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    if (remaps.isEmpty()) {
                        Text(
                            text = "Standard Xbox 360 layout (no button or Android key overrides).",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            remaps.forEach { entry ->
                                PresetTagChip(
                                    text = if (entry.isCustomKeyCode) {
                                        "${entry.sourceLabel} -> Key:${entry.targetLabel}"
                                    } else {
                                        "${entry.sourceLabel} -> ${entry.targetLabel}"
                                    },
                                    containerColor = if (entry.isCustomKeyCode) {
                                        BluetoothCyanDeep
                                    } else {
                                        XboxEmeraldDeep
                                    },
                                    textColor = if (entry.isCustomKeyCode) BluetoothCyan else AcidLime
                                )
                            }
                        }
                    }
                }

                // Quick Comparison vs Active Profile
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TitaniumBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "VS ACTIVE ('${activeProfile.name}')",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        val activeRemaps = activeProfile.buttonRemap.size + activeProfile.customKeyRemap.size
                        Text(
                            text = "DZ ${(activeProfile.deadzone * 100).roundToInt()}% -> ${(parsedProfile.deadzone * 100).roundToInt()}% • Curve ${activeProfile.curve.name} -> ${parsedProfile.curve.name} • Remaps $activeRemaps -> ${remaps.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                // Secondary actions row (Save without switching + Author Delete)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveToVault,
                        border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("preview_save_vault_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            tint = BluetoothCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Save to Vault", color = BluetoothCyan)
                    }

                    if (isAuthor) {
                        OutlinedButton(
                            onClick = onDelete,
                            border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("preview_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete preset",
                                tint = CrimsonAlert,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", color = CrimsonAlert)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onImportAndActivate,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AcidLime,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("preview_import_activate_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isAlreadyImported) "Re-Import & Activate" else "Import & Activate",
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("preview_close_button")
            ) {
                Text("Close", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun PresetCurvePreviewCanvas(
    deadzone: Float,
    curve: ResponseCurve,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TitaniumBorder)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            val w = size.width
            val h = size.height

            drawLine(TitaniumBorder, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.dp.toPx())
            drawLine(TitaniumBorder, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.dp.toPx())

            val dzWidth = w * deadzone.coerceIn(0f, 0.4f)
            drawRect(
                color = AcidLime.copy(alpha = 0.14f),
                size = Size(dzWidth, h)
            )

            val path = Path()
            val steps = 36
            for (i in 0..steps) {
                val input = i / steps.toFloat()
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
        }
    }
}

@Composable
private fun PresetTagChip(
    text: String,
    containerColor: Color,
    textColor: Color
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CommunityStatusBanner(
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
private fun hubTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AcidLime,
    unfocusedBorderColor = TitaniumBorder,
    focusedLabelColor = AcidLime,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = AcidLime
)

package com.example

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ControllerPreferencesRepository
import com.example.data.cloud.CloudSyncRepository
import com.example.data.cloud.attemptAutoSignIn
import com.example.data.cloud.authStateFlow
import com.example.data.cloud.onGoogleSignInClicked
import com.example.data.cloud.signOutGoogle
import com.example.hardware.UsbReconnectionState
import com.example.ui.components.WallpaperSkinBackdrop
import com.example.ui.components.Xbox360ControllerDeck
import com.example.ui.screens.CommunityHubScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.LinkHubScreen
import com.example.ui.screens.OnlineHubScreen
import com.example.ui.screens.ProfilesTuningScreen
import com.example.ui.theme.AcidLime
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.ChassisDark
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TitaniumBorder
import com.example.ui.theme.Xbox360LinkTheme
import com.example.ui.theme.XboxEmeraldDeep
import com.example.viewmodel.ControllerViewModel
import com.example.viewmodel.OnlineActionStatus
import com.example.viewmodel.OnlineHubViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_CONTROLLER = "controller"
const val ROUTE_LINK_HUB = "link_hub"
const val ROUTE_PROFILES = "profiles"
const val ROUTE_DIAGNOSTICS = "diagnostics"
const val ROUTE_ONLINE = "online"
const val ROUTE_COMMUNITY_HUB = "community_hub"

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopDestinations = listOf(
    NavDestination(
        route = ROUTE_CONTROLLER,
        label = "Controller",
        selectedIcon = Icons.Rounded.SportsEsports,
        unselectedIcon = Icons.Outlined.SportsEsports,
        testTag = "nav_controller"
    ),
    NavDestination(
        route = ROUTE_LINK_HUB,
        label = "BT & USB",
        selectedIcon = Icons.Rounded.Bluetooth,
        unselectedIcon = Icons.Outlined.Bluetooth,
        testTag = "nav_link_hub"
    ),
    NavDestination(
        route = ROUTE_PROFILES,
        label = "Profiles",
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_profiles"
    ),
    NavDestination(
        route = ROUTE_DIAGNOSTICS,
        label = "Monitor",
        selectedIcon = Icons.Rounded.Analytics,
        unselectedIcon = Icons.Outlined.Analytics,
        testTag = "nav_diagnostics"
    ),
    NavDestination(
        route = ROUTE_ONLINE,
        label = "Online",
        selectedIcon = Icons.Rounded.CloudSync,
        unselectedIcon = Icons.Outlined.CloudSync,
        testTag = "nav_online"
    )
)

class MainActivity : ComponentActivity() {

    private val controllerViewModel: ControllerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        controllerViewModel.handleUsbIntent(intent)

        setContent {
            Xbox360LinkTheme {
                var isLandscapeLocked by remember { mutableStateOf(false) }

                Xbox360LinkApp(
                    viewModel = controllerViewModel,
                    isLandscapeLocked = isLandscapeLocked,
                    onToggleLandscape = {
                        isLandscapeLocked = !isLandscapeLocked
                        requestedOrientation = if (isLandscapeLocked) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        controllerViewModel.handleUsbIntent(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (controllerViewModel.handlePhysicalKeyEvent(event)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (controllerViewModel.handlePhysicalKeyEvent(event)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (controllerViewModel.handlePhysicalMotionEvent(event)) {
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }
}

@Composable
private fun Xbox360LinkApp(
    viewModel: ControllerViewModel,
    isLandscapeLocked: Boolean,
    onToggleLandscape: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_CONTROLLER
    val snackbarHostState = remember { SnackbarHostState() }
    var suppressedDialogAtMs by remember { mutableStateOf<Long?>(null) }
    val reconnectedMessage = stringResource(R.string.usb_reconnected_snackbar)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var isAuthLoading by remember { mutableStateOf(false) }
    var authErrorMessage by remember { mutableStateOf<String?>(null) }

    // Low-friction optional auto sign-in; falls back silently to offline-first mode if unavailable.
    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { authErrorMessage = null },
            onUnauthenticated = {},
            scope = scope
        )
    }

    // Strict auth gate: OnlineHubViewModel (and all Firestore listeners) only exist when signed in.
    val onlineViewModel: OnlineHubViewModel? = currentUser?.let { user ->
        key(user.uid) {
            viewModel(
                key = "online_${user.uid}",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        OnlineHubViewModel(
                            cloudRepo = CloudSyncRepository(FirebaseFirestore.getInstance(dbId)),
                            prefsRepo = ControllerPreferencesRepository(app),
                            currentUserId = user.uid,
                            currentUserName = user.displayName ?: "",
                            currentUserEmail = user.email ?: "",
                            onRemoteInputReceived = viewModel::applyRemoteRelayInput
                        )
                    }
                }
            )
        }
    }

    DisposableEffect(onlineViewModel) {
        if (onlineViewModel != null) {
            viewModel.setRemoteRelaySink(onlineViewModel::pushControllerFrameIfHosting)
        } else {
            viewModel.setRemoteRelaySink(null)
        }
        onDispose {
            viewModel.setRemoteRelaySink(null)
            onlineViewModel?.stopRelaySession()
        }
    }

    val triggerGoogleSignIn: () -> Unit = {
        authErrorMessage = null
        isAuthLoading = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isAuthLoading = false
                authErrorMessage = null
            },
            onAuthError = { msg ->
                isAuthLoading = false
                authErrorMessage = msg
            },
            scope = scope,
            onAuthCancelled = {
                isAuthLoading = false
            }
        )
    }

    val crossDeviceSyncStatus = onlineViewModel?.crossDeviceSyncStatus?.collectAsStateWithLifecycle()?.value

    LaunchedEffect(uiState.usbStatus.reconnectionState) {
        if (uiState.usbStatus.reconnectionState == UsbReconnectionState.RECONNECTED) {
            suppressedDialogAtMs = null
            snackbarHostState.showSnackbar(reconnectedMessage)
            viewModel.acknowledgeUsbReconnected()
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 640.dp
        val appWideWallpaper = uiState.settings.wallpaperSkin.applyAppWide

        if (appWideWallpaper) {
            WallpaperSkinBackdrop(
                skinSettings = uiState.settings.wallpaperSkin,
                modifier = Modifier.fillMaxSize()
            )
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = if (appWideWallpaper) Color.Transparent else ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 4.dp
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AcidLime,
                                    selectedTextColor = AcidLime,
                                    indicatorColor = XboxEmeraldDeep,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = ChassisDark
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AcidLime,
                                    selectedTextColor = AcidLime,
                                    indicatorColor = XboxEmeraldDeep,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextPrimary
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_CONTROLLER,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_CONTROLLER) {
                        Xbox360ControllerDeck(
                            state = uiState,
                            isLandscapeLocked = isLandscapeLocked,
                            onToggleLandscape = onToggleLandscape,
                            onOpenLinkHub = { navigateTo(ROUTE_LINK_HUB) },
                            onSelectPreset = viewModel::selectPreset,
                            onButtonChange = viewModel::setButtonPressed,
                            onToggleSticky = viewModel::toggleStickyButton,
                            onLeftStickChange = viewModel::updateLeftStick,
                            onRightStickChange = viewModel::updateRightStick,
                            onTriggerChange = viewModel::updateTriggers,
                            onDpadChange = viewModel::setDpadDirections,
                            onSelectWallpaperSkin = viewModel::selectWallpaperSkin,
                            onImportCustomWallpaperUri = viewModel::importCustomWallpaperFromUri,
                            onClearCustomWallpaper = viewModel::clearCustomWallpaper,
                            onUpdateWallpaperDim = viewModel::updateWallpaperDim,
                            onUpdateChassisOpacity = viewModel::updateChassisOpacity,
                            onSetWallpaperAppWide = viewModel::setWallpaperAppWide,
                            requiredBtPermissions = viewModel.requiredBluetoothPermissions(),
                            onRefreshHardware = viewModel::refreshHardwareStatus,
                            onStartPairing = { duration -> viewModel.startControllerPairing(duration) },
                            onCancelPairing = viewModel::cancelControllerPairing,
                            onDiscoverableResult = viewModel::handleDiscoverablePromptResult
                        )
                    }

                    composable(ROUTE_LINK_HUB) {
                        LinkHubScreen(
                            state = uiState,
                            requiredBtPermissions = viewModel.requiredBluetoothPermissions(),
                            requiredBleScanPermissions = viewModel.requiredBleScanPermissions(),
                            onEnableBt5 = viewModel::enableBluetooth5Link,
                            onStopBt5 = viewModel::stopBluetooth5Link,
                            onSelectBtMode = viewModel::setBluetoothTransportMode,
                            onConnectBondedBt = viewModel::connectBondedBluetoothHost,
                            onDisconnectBt = viewModel::disconnectBluetoothHost,
                            onRefreshBlePhy = viewModel::refreshBlePeripheralPhy,
                            onNotifyBleBattery = viewModel::notifyBlePeripheralBattery,
                            onStartBleScan = viewModel::startBleScan,
                            onStopBleScan = viewModel::stopBleScan,
                            onSelectBleFilter = viewModel::setBleScanFilter,
                            onInspectBleDevice = viewModel::inspectBleDevice,
                            onDisconnectBleGatt = viewModel::disconnectBleInspector,
                            onRefreshBleRssi = viewModel::refreshBleGattRssi,
                            onReadBleCharacteristic = viewModel::readBleCharacteristic,
                            onToggleBleNotify = viewModel::toggleBleCharacteristicNotify,
                            onToggleBleAutoSubscribeHid = viewModel::setBleAutoSubscribeHid,
                            onClearBleHidStream = viewModel::clearBleHidReportStream,
                            onRefreshHardware = viewModel::refreshHardwareStatus,
                            onLinkUsb = viewModel::linkUsbDevice,
                            onUnlinkUsb = viewModel::unlinkUsbDevice,
                            onRetryUsbReconnect = viewModel::retryUsbReconnect,
                            onDismissUsbDisconnect = viewModel::dismissUsbDisconnectPrompt,
                            onSetBaudRate = viewModel::setUsbBaudRate,
                            onToggleAutoLinkUsb = viewModel::setAutoLinkUsb,
                            onToggleBridgeUsbToBt = viewModel::setBridgeUsbToBluetooth,
                            onTestRumble = viewModel::triggerRumbleTest,
                            onSetUsbBridgeDirection = viewModel::setUsbBridgeDirection,
                            onSetUsbBridgeProtocol = viewModel::setUsbBridgeProtocol,
                            onToggleUsbBridgePaused = viewModel::setUsbBridgePaused,
                            onSendUsbBridgeTestFrame = viewModel::sendUsbBridgeTestFrame,
                            onResetUsbBridgeCounters = viewModel::resetUsbBridgeCounters
                        )
                    }

                    composable(ROUTE_PROFILES) {
                        ProfilesTuningScreen(
                            state = uiState,
                            onSelectPreset = viewModel::selectPreset,
                            onSaveCustomPreset = viewModel::saveAsCustomPreset,
                            onDeleteCustomPreset = viewModel::deleteCustomPreset,
                            onUpdateDeadzone = viewModel::updateDeadzone,
                            onUpdateHairline = viewModel::updateTriggerHairline,
                            onSelectCurve = viewModel::updateCurve,
                            onSelectHaptic = viewModel::updateHapticStrength,
                            onToggleTurboButton = viewModel::toggleTurboButton,
                            onUpdateTurboRate = viewModel::updateTurboRate,
                            onSetPlayerSlot = viewModel::setPlayerSlot,
                            onSetButtonRemap = viewModel::setButtonRemap,
                            onClearRemaps = viewModel::clearButtonRemaps,
                            onSetCustomKeyRemap = viewModel::setCustomKeyRemap,
                            onClearCustomKeyRemaps = viewModel::clearCustomKeyRemaps,
                            onToggleHexTelemetry = viewModel::setShowHexTelemetry,
                            onToggleControllerButtonHaptics = viewModel::setControllerButtonHapticsEnabled,
                            onTestHapticPulse = viewModel::testDeviceHapticPulse,
                            isSignedIn = currentUser != null,
                            isAuthLoading = isAuthLoading,
                            userEmail = currentUser?.email ?: "",
                            crossDeviceSyncStatus = crossDeviceSyncStatus,
                            onSignInWithGoogle = triggerGoogleSignIn,
                            onSyncNow = {
                                onlineViewModel?.syncProfilesBidirectional(
                                    activeProfile = uiState.settings.activeProfile,
                                    savedLocalPresets = uiState.settings.savedPresets
                                )
                            },
                            onOpenCommunityHub = { navController.navigate(ROUTE_COMMUNITY_HUB) },
                            onSelectWallpaperSkin = viewModel::selectWallpaperSkin,
                            onImportCustomWallpaperUri = viewModel::importCustomWallpaperFromUri,
                            onClearCustomWallpaper = viewModel::clearCustomWallpaper,
                            onUpdateWallpaperDim = viewModel::updateWallpaperDim,
                            onUpdateChassisOpacity = viewModel::updateChassisOpacity,
                            onSetWallpaperAppWide = viewModel::setWallpaperAppWide
                        )
                    }

                    composable(ROUTE_DIAGNOSTICS) {
                        DiagnosticsScreen(
                            state = uiState,
                            onTestButton = viewModel::setButtonPressed,
                            onTestLeftStick = viewModel::updateLeftStick,
                            onTestRightStick = viewModel::updateRightStick,
                            onResetInputs = viewModel::resetAllInputs,
                            onClearLog = viewModel::clearDiagnosticLog,
                            onProbeLatency = viewModel::runSoftwareLatencyProbe,
                            onResetLatency = viewModel::resetLatencyStats
                        )
                    }

                    composable(ROUTE_ONLINE) {
                        val cloudProfiles = onlineViewModel?.cloudProfilesState?.collectAsStateWithLifecycle()?.value
                        val communityPresets = onlineViewModel?.communityPresetsState?.collectAsStateWithLifecycle()?.value
                        val actionStatus = onlineViewModel?.actionStatus?.collectAsStateWithLifecycle()?.value
                            ?: OnlineActionStatus()
                        val relayRoom = onlineViewModel?.relayRoomState?.collectAsStateWithLifecycle()?.value

                        OnlineHubScreen(
                            isSignedIn = currentUser != null,
                            isAuthLoading = isAuthLoading,
                            authErrorMessage = authErrorMessage,
                            currentUserId = currentUser?.uid,
                            userName = currentUser?.displayName ?: "",
                            userEmail = currentUser?.email ?: "",
                            dashboardState = uiState,
                            cloudProfilesState = cloudProfiles,
                            communityPresetsState = communityPresets,
                            actionStatus = actionStatus,
                            relayRoom = relayRoom,
                            crossDeviceSyncStatus = crossDeviceSyncStatus,
                            onSignInWithGoogle = triggerGoogleSignIn,
                            onSignOut = {
                                signOutGoogle(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onBeforeSignOut = {
                                        onlineViewModel?.stopRelaySession()
                                        viewModel.setRemoteRelaySink(null)
                                    }
                                )
                            },
                            onDismissAuthError = { authErrorMessage = null },
                            onClearBanner = { onlineViewModel?.clearBanner() },
                            onSyncNow = {
                                onlineViewModel?.syncProfilesBidirectional(
                                    activeProfile = uiState.settings.activeProfile,
                                    savedLocalPresets = uiState.settings.savedPresets
                                )
                            },
                            onUploadActive = {
                                onlineViewModel?.uploadSingleProfile(uiState.settings.activeProfile)
                            },
                            onApplyCloudProfile = { profile ->
                                onlineViewModel?.applyCloudProfileToDevice(profile)
                            },
                            onDeleteCloudProfile = { profileId ->
                                onlineViewModel?.deleteCloudProfile(profileId)
                            },
                            onPublishPreset = { profile, description ->
                                onlineViewModel?.publishToCommunity(profile, description)
                            },
                            onImportCommunityPreset = { preset ->
                                onlineViewModel?.importCommunityPreset(preset)
                            },
                            onDeleteCommunityPreset = { presetId ->
                                onlineViewModel?.deleteCommunityPreset(presetId)
                            },
                            onHostRelay = { slot ->
                                onlineViewModel?.hostRelayRoom(slot)
                            },
                            onJoinRelay = { code ->
                                onlineViewModel?.joinRelayRoom(code)
                            },
                            onStopRelay = {
                                onlineViewModel?.stopRelaySession()
                            },
                            onStartUdp = viewModel::startWifiUdpRelay,
                            onStopUdp = viewModel::stopWifiUdpRelay,
                            onSetUdpFramed = viewModel::setWifiUdpFramed,
                            onOpenCommunityHub = { navController.navigate(ROUTE_COMMUNITY_HUB) }
                        )
                    }

                    composable(ROUTE_COMMUNITY_HUB) {
                        val communityPresets = onlineViewModel?.communityPresetsState?.collectAsStateWithLifecycle()?.value
                        val actionStatus = onlineViewModel?.actionStatus?.collectAsStateWithLifecycle()?.value
                            ?: OnlineActionStatus()

                        CommunityHubScreen(
                            isSignedIn = currentUser != null,
                            isAuthLoading = isAuthLoading,
                            authErrorMessage = authErrorMessage,
                            currentUserId = currentUser?.uid,
                            dashboardState = uiState,
                            communityPresetsState = communityPresets,
                            actionStatus = actionStatus,
                            onBack = { navController.popBackStack() },
                            onSignInWithGoogle = triggerGoogleSignIn,
                            onDismissAuthError = { authErrorMessage = null },
                            onClearBanner = { onlineViewModel?.clearBanner() },
                            onRefreshPresets = { onlineViewModel?.refreshCommunityPresets() },
                            onImportPreset = { preset, activateImmediately ->
                                onlineViewModel?.importCommunityPreset(preset, activateImmediately)
                            },
                            onPublishPreset = { profile, description ->
                                onlineViewModel?.publishToCommunity(profile, description)
                            },
                            onDeleteCommunityPreset = { presetId ->
                                onlineViewModel?.deleteCommunityPreset(presetId)
                            }
                        )
                    }
                }
            }
        }

        val usb = uiState.usbStatus
        val disconnectedSession = usb.disconnectedSession
        if (disconnectedSession != null &&
            disconnectedSession.disconnectedAtMs != suppressedDialogAtMs &&
            (usb.reconnectionState == UsbReconnectionState.DISCONNECTED_AWAITING_RECONNECT ||
                usb.reconnectionState == UsbReconnectionState.RECONNECTING)
        ) {
            AlertDialog(
                onDismissRequest = {
                    suppressedDialogAtMs = disconnectedSession.disconnectedAtMs
                },
                containerColor = ChassisDark,
                titleContentColor = TextPrimary,
                textContentColor = TextSecondary,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.LinkOff,
                        contentDescription = null,
                        tint = AmberSignal,
                        modifier = Modifier.size(32.dp)
                    )
                },
                title = {
                    Text(
                        text = stringResource(R.string.usb_disconnect_dialog_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "${disconnectedSession.productName} was disconnected during your session.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${disconnectedSession.driverKind.label} • VID %04X PID %04X".format(
                                disconnectedSession.vendorId,
                                disconnectedSession.productId
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = AcidLime
                        )
                        LinearProgressIndicator(
                            color = AcidLime,
                            trackColor = TitaniumBorder
                        )
                        Text(
                            text = if (usb.reconnectionState == UsbReconnectionState.RECONNECTING) {
                                "Reconnecting controller automatically..."
                            } else {
                                "Listening for USB OTG re-attachment (check #${disconnectedSession.attemptCount}). Plug the cable back in to resume automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = viewModel::retryUsbReconnect,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AcidLime,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier.testTag("usb_reconnect_retry_button")
                    ) {
                        Text(stringResource(R.string.usb_disconnect_retry))
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                suppressedDialogAtMs = disconnectedSession.disconnectedAtMs
                                navigateTo(ROUTE_LINK_HUB)
                            },
                            modifier = Modifier.testTag("usb_reconnect_open_hub_button")
                        ) {
                            Text(
                                text = stringResource(R.string.usb_disconnect_open_hub),
                                color = TextPrimary
                            )
                        }
                        TextButton(
                            onClick = {
                                suppressedDialogAtMs = null
                                viewModel.dismissUsbDisconnectPrompt()
                            },
                            modifier = Modifier.testTag("usb_reconnect_dismiss_button")
                        ) {
                            Text(
                                text = stringResource(R.string.usb_disconnect_dismiss),
                                color = TextSecondary
                            )
                        }
                    }
                }
            )
        }
    }
}

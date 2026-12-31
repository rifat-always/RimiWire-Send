package com.example.sharedrop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.sharedrop.domain.ConnectionMethod
import com.example.sharedrop.navigation.ShareDropRoutes
import com.example.sharedrop.ui.components.NavDestination
import com.example.sharedrop.ui.components.ShareDropBottomBar
import com.example.sharedrop.ui.components.UpdateAvailableDialog
import com.example.sharedrop.update.UpdateCheckState
import com.example.sharedrop.ui.screens.AboutShareDropScreen
import com.example.sharedrop.ui.screens.AppPickerScreen
import com.example.sharedrop.ui.screens.ChangelogScreen
import com.example.sharedrop.ui.screens.ChooseConnectionScreen
import com.example.sharedrop.ui.screens.ConfirmSendScreen
import com.example.sharedrop.ui.screens.DiscoveryScreen
import com.example.sharedrop.ui.screens.FileManagerScreen
import com.example.sharedrop.ui.screens.FileSelectionScreen
import com.example.sharedrop.ui.screens.GroupSharingScreen
import com.example.sharedrop.ui.screens.HomeScreen
import com.example.sharedrop.ui.screens.OnboardingScreen
import com.example.sharedrop.ui.screens.PairingConfirmScreen
import com.example.sharedrop.ui.screens.QrDisplayScreen
import com.example.sharedrop.ui.screens.QrScannerScreen
import com.example.sharedrop.ui.screens.ReceiveFilesScreen
import com.example.sharedrop.ui.screens.ReceivedTextDialog
import com.example.sharedrop.ui.screens.SettingsScreen
import com.example.sharedrop.ui.screens.ShareTextScreen
import com.example.sharedrop.ui.screens.SplashScreen
import com.example.sharedrop.ui.screens.TransferCompletedScreen
import com.example.sharedrop.ui.screens.TransferDetailsScreen
import com.example.sharedrop.ui.screens.TransferFailedScreen
import com.example.sharedrop.ui.screens.TransferHistoryScreen
import com.example.sharedrop.ui.screens.TransferProgressScreen
import com.example.sharedrop.ui.screens.TransferStatsScreen
import com.example.sharedrop.ui.screens.TrustedDevicesScreen
import com.example.sharedrop.ui.screens.WebShareScreen
import com.example.sharedrop.ui.viewmodel.ShareDropViewModel

private val bottomNavItems = listOf(
    NavDestination(
        route = ShareDropRoutes.HOME,
        label = "Home",
        icon = Icons.Outlined.Home,
        selectedIcon = Icons.Filled.Home,
        testTag = "nav_home"
    ),
    NavDestination(
        route = ShareDropRoutes.FILE_MANAGER,
        label = "Files",
        icon = Icons.Outlined.Folder,
        selectedIcon = Icons.Filled.Folder,
        testTag = "nav_files"
    ),
    NavDestination(
        route = ShareDropRoutes.HISTORY,
        label = "History",
        icon = Icons.Outlined.History,
        selectedIcon = Icons.Filled.History,
        testTag = "nav_history"
    )
)

@Composable
fun ShareDropRoot(
    viewModel: ShareDropViewModel,
    incomingShareSignal: Int = 0,
    incomingTextSignal: Int = 0,
    quickActionSignal: Pair<Int, String>? = null
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val onboardingState by viewModel.onboardingState.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val peers by viewModel.discoveredPeers.collectAsStateWithLifecycle()
    val status by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val discoveryError by viewModel.discoveryError.collectAsStateWithLifecycle()
    val hotspotInfo by viewModel.hotspotInfo.collectAsStateWithLifecycle()
    val isListening by viewModel.isReceiverListening.collectAsStateWithLifecycle()
    val selectedFiles by viewModel.selectedFiles.collectAsStateWithLifecycle()
    val localFiles by viewModel.fileManagerFiles.collectAsStateWithLifecycle()
    val activeTransfers by viewModel.activeTransfers.collectAsStateWithLifecycle()
    val groupTransfer by viewModel.groupTransfer.collectAsStateWithLifecycle()
    val pendingPairing by viewModel.pendingPairing.collectAsStateWithLifecycle()
    val pendingReceivedText by viewModel.pendingReceivedText.collectAsStateWithLifecycle()
    val pendingTextToShare by viewModel.pendingTextToShare.collectAsStateWithLifecycle()
    val pendingSendPeer by viewModel.pendingSendPeer.collectAsStateWithLifecycle()
    val activeQrPayload by viewModel.activePairingPayload.collectAsStateWithLifecycle()
    val webShareState by viewModel.webShareState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
    val showUpdateAlert by viewModel.showUpdateAlert.collectAsStateWithLifecycle()
    val trustedDevices by viewModel.trustedDevices.collectAsStateWithLifecycle()
    val tempCacheBytes by viewModel.tempCacheBytes.collectAsStateWithLifecycle()
    val zipProgress by viewModel.zipProgress.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
    val isStagingApks by viewModel.isStagingApks.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val releaseHistory by viewModel.releaseHistory.collectAsStateWithLifecycle()
    val isLoadingChangelog by viewModel.isLoadingChangelog.collectAsStateWithLifecycle()
    val changelogError by viewModel.changelogError.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf(
        ShareDropRoutes.HOME,
        ShareDropRoutes.FILE_MANAGER,
        ShareDropRoutes.HISTORY
    )

    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBanner()
        }
    }
    LaunchedEffect(lastError) {
        lastError?.let {
            snackbarHostState.showSnackbar(it.message)
            viewModel.clearError()
        }
    }

    LaunchedEffect(incomingShareSignal) {
        if (incomingShareSignal > 0) {
            navController.navigate(ShareDropRoutes.DISCOVERY) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(incomingTextSignal) {
        if (incomingTextSignal > 0) {
            navController.navigate(ShareDropRoutes.SHARE_TEXT) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(quickActionSignal) {
        val action = quickActionSignal?.second ?: return@LaunchedEffect
        val target = when (action) {
            "send" -> ShareDropRoutes.FILE_SELECTION
            "receive" -> ShareDropRoutes.RECEIVE_FILES
            "web_share" -> ShareDropRoutes.WEB_SHARE
            else -> ShareDropRoutes.HOME
        }
        navController.navigate(target) {
            popUpTo(ShareDropRoutes.HOME) { saveState = true }
            launchSingleTop = true
        }
    }

    // Immediate approval gate whenever an incoming peer requests pairing
    if (pendingPairing != null) {
        val req = pendingPairing!!
        BackHandler {
            viewModel.respondToPairing(req.sessionId, accepted = false)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            PairingConfirmScreen(
                request = req,
                onAccept = { trust ->
                    viewModel.respondToPairing(
                        sessionId = req.sessionId,
                        accepted = true,
                        trustDevice = trust,
                        peerDeviceId = req.peerDeviceId
                    )
                },
                onReject = {
                    viewModel.respondToPairing(req.sessionId, accepted = false)
                }
            )
        }
        return
    }

    // Automatic in-app update alert (skipped on Splash/Onboarding)
    val availableUpdate = (updateState as? UpdateCheckState.UpdateAvailable)?.info
    if (showUpdateAlert && availableUpdate != null &&
        currentRoute != ShareDropRoutes.SPLASH && currentRoute != ShareDropRoutes.ONBOARDING
    ) {
        UpdateAvailableDialog(
            info = availableUpdate,
            downloadState = updateDownloadState,
            onDownload = {
                viewModel.startUpdateDownload(context, availableUpdate)
            },
            onCancelDownload = viewModel::cancelUpdateDownload,
            onInstallUpdate = {
                viewModel.installDownloadedUpdate(context)
            },
            onLater = viewModel::dismissUpdateAlert,
            onSkipVersion = { viewModel.skipUpdateVersion(availableUpdate.tagName) }
        )
    }

    // Incoming encrypted text / link popup dialog
    if (pendingReceivedText != null) {
        val msg = pendingReceivedText!!
        ReceivedTextDialog(
            message = msg,
            onSaveAsFile = { viewModel.saveReceivedTextToFile(msg) },
            onDismiss = viewModel::dismissReceivedText
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (showBottomBar) 0.dp else 12.dp)
                    .let { if (!showBottomBar) it.navigationBarsPadding() else it }
            )
        },
        bottomBar = {
            if (showBottomBar) {
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surface)
                        .navigationBarsPadding()
                ) {
                    ShareDropBottomBar(
                        items = bottomNavItems,
                        currentRoute = currentRoute,
                        onSelect = { route ->
                            if (currentRoute != route) {
                                navController.navigate(route) {
                                    popUpTo(ShareDropRoutes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        val insetMod = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .let { if (!showBottomBar) it.navigationBarsPadding() else it }

        NavHost(
            navController = navController,
            startDestination = ShareDropRoutes.SPLASH,
            enterTransition = { fadeIn(animationSpec = tween(220)) },
            exitTransition = { fadeOut(animationSpec = tween(180)) },
            popEnterTransition = { fadeIn(animationSpec = tween(220)) },
            popExitTransition = { fadeOut(animationSpec = tween(180)) },
            modifier = insetMod
        ) {
            composable(ShareDropRoutes.SPLASH) {
                SplashScreen(
                    onboardingCompleted = onboardingState,
                    onNavigateNext = { showOnboarding ->
                        val dest = if (showOnboarding) ShareDropRoutes.ONBOARDING else ShareDropRoutes.HOME
                        navController.navigate(dest) {
                            popUpTo(ShareDropRoutes.SPLASH) { inclusive = true }
                        }
                    }
                )
            }
            composable(ShareDropRoutes.ONBOARDING) {
                OnboardingScreen(
                    onGetStarted = {
                        viewModel.markOnboardingCompleted()
                        navController.navigate(ShareDropRoutes.HOME) {
                            popUpTo(ShareDropRoutes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }
            composable(ShareDropRoutes.HOME) {
                HomeScreen(
                    recentHistory = history,
                    trustedDevices = trustedDevices,
                    isWebShareRunning = webShareState.isRunning,
                    defaultFolderLabel = settings.defaultFolderLabel,
                    onSendClick = {
                        viewModel.clearPendingRecipient()
                        navController.navigate(ShareDropRoutes.FILE_SELECTION)
                    },
                    onReceiveClick = {
                        navController.navigate(ShareDropRoutes.RECEIVE_FILES)
                    },
                    onDiscoveryClick = {
                        navController.navigate(ShareDropRoutes.DISCOVERY)
                    },
                    onScanQrClick = {
                        navController.navigate(ShareDropRoutes.QR_SCANNER)
                    },
                    onWebShareClick = {
                        navController.navigate(ShareDropRoutes.WEB_SHARE)
                    },
                    onGroupShareClick = {
                        if (selectedFiles.isEmpty()) navController.navigate(ShareDropRoutes.FILE_SELECTION)
                        else navController.navigate(ShareDropRoutes.GROUP_SHARING)
                    },
                    onShareTextClick = {
                        navController.navigate(ShareDropRoutes.SHARE_TEXT)
                    },
                    onShareAppsClick = {
                        navController.navigate(ShareDropRoutes.APP_PICKER)
                    },
                    onQuickSendTrusted = { peer ->
                        viewModel.selectRecipientForConfirmation(peer)
                        if (selectedFiles.isNotEmpty()) {
                            navController.navigate(ShareDropRoutes.CONFIRM_SEND)
                        } else {
                            navController.navigate(ShareDropRoutes.FILE_SELECTION)
                        }
                    },
                    onHistoryItemClick = { tid ->
                        navController.navigate(ShareDropRoutes.transferDetails(tid))
                    },
                    onSeeAllHistory = {
                        navController.navigate(ShareDropRoutes.HISTORY) {
                            popUpTo(ShareDropRoutes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(ShareDropRoutes.SETTINGS)
                    }
                )
            }
            // Send Step 1 — Choose files
            composable(ShareDropRoutes.FILE_SELECTION) {
                FileSelectionScreen(
                    localFiles = localFiles,
                    selectedFiles = selectedFiles,
                    zipProgress = zipProgress,
                    onAddUris = viewModel::addPickedUris,
                    onAddFolderUri = viewModel::addFolderTreeUri,
                    onPickApps = { navController.navigate(ShareDropRoutes.APP_PICKER) },
                    onToggleFile = viewModel::toggleSelectFile,
                    onClearSelection = viewModel::clearSelectedFiles,
                    onContinue = {
                        viewModel.clearPendingTextToShare()
                        val preselectedPeer = pendingSendPeer
                        if (preselectedPeer != null && preselectedPeer.id.startsWith("qr_")) {
                            navController.navigate(ShareDropRoutes.CONFIRM_SEND)
                        } else {
                            navController.navigate(ShareDropRoutes.CHOOSE_CONNECTION)
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            // Send Step 2 — Choose connection method
            composable(ShareDropRoutes.CHOOSE_CONNECTION) {
                val totalBytes = remember(selectedFiles) { selectedFiles.sumOf { it.sizeBytes } }
                ChooseConnectionScreen(
                    selectedCount = selectedFiles.size,
                    totalBytes = totalBytes,
                    onNearbyClick = { navController.navigate(ShareDropRoutes.DISCOVERY) },
                    onQrClick = { navController.navigate(ShareDropRoutes.QR_SCANNER) },
                    onWebShareClick = { navController.navigate(ShareDropRoutes.WEB_SHARE) },
                    onGroupClick = { navController.navigate(ShareDropRoutes.GROUP_SHARING) },
                    onBack = { navController.popBackStack() }
                )
            }
            // Send Step 3 — Discover nearby devices
            composable(ShareDropRoutes.DISCOVERY) {
                DiscoveryScreen(
                    peers = peers,
                    status = status,
                    hotspotInfo = hotspotInfo,
                    error = discoveryError,
                    onStartScan = viewModel::startDiscovery,
                    onStopScan = viewModel::stopDiscovery,
                    onStartHotspot = viewModel::startLocalHotspot,
                    onStopHotspot = viewModel::stopLocalHotspot,
                    onSelectPeer = { peer ->
                        if (!pendingTextToShare.isNullOrBlank()) {
                            val tid = viewModel.sendPendingTextToPeer(peer)
                            if (tid != null) {
                                navController.navigate(ShareDropRoutes.transferProgress(tid)) {
                                    popUpTo(ShareDropRoutes.DISCOVERY) { inclusive = true }
                                }
                            }
                        } else {
                            viewModel.selectRecipientForConfirmation(peer)
                            if (selectedFiles.isNotEmpty()) {
                                navController.navigate(ShareDropRoutes.CONFIRM_SEND)
                            } else {
                                navController.navigate(ShareDropRoutes.FILE_SELECTION)
                            }
                        }
                    },
                    onScanQrClick = { navController.navigate(ShareDropRoutes.QR_SCANNER) },
                    onBack = {
                        viewModel.clearPendingTextToShare()
                        navController.popBackStack()
                    }
                )
            }
            // Send Step 4 — Explicit confirmation before transfer
            composable(ShareDropRoutes.CONFIRM_SEND) {
                ConfirmSendScreen(
                    peer = pendingSendPeer,
                    selectedFiles = selectedFiles,
                    onConfirmSend = {
                        val peer = pendingSendPeer ?: return@ConfirmSendScreen
                        val tid = viewModel.sendToPeer(peer)
                        if (tid != null) {
                            navController.navigate(ShareDropRoutes.transferProgress(tid)) {
                                popUpTo(ShareDropRoutes.CONFIRM_SEND) { inclusive = true }
                            }
                        } else {
                            navController.navigate(ShareDropRoutes.FILE_SELECTION)
                        }
                    },
                    onCancel = {
                        viewModel.clearPendingRecipient()
                        navController.popBackStack()
                    }
                )
            }
            composable(ShareDropRoutes.RECEIVE_FILES) {
                ReceiveFilesScreen(
                    deviceName = settings.deviceName,
                    isListening = isListening,
                    hotspotInfo = hotspotInfo,
                    onScreenOpened = viewModel::announceReceiverNow,
                    onToggleReceiving = {
                        if (isListening) viewModel.stopReceiverAndAdvertise()
                        else viewModel.startReceiverAndAdvertise()
                    },
                    onShowQrClick = {
                        viewModel.generatePairingQr(ConnectionMethod.LOCAL_WIFI)
                        navController.navigate(ShareDropRoutes.QR_DISPLAY)
                    },
                    onStartHotspot = viewModel::startLocalHotspot,
                    onStopHotspot = viewModel::stopLocalHotspot,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.QR_DISPLAY) {
                QrDisplayScreen(
                    payload = activeQrPayload,
                    onRegenerate = { viewModel.generatePairingQr(ConnectionMethod.LOCAL_WIFI) },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.QR_SCANNER) {
                QrScannerScreen(
                    onQrDecoded = { raw ->
                        val result = viewModel.onQrScanned(raw)
                        if (result.isSuccess) {
                            val peer = viewModel.buildPeerFromScannedQr()
                            if (peer != null) {
                                viewModel.selectRecipientForConfirmation(peer)
                                if (selectedFiles.isNotEmpty()) {
                                    navController.navigate(ShareDropRoutes.CONFIRM_SEND) {
                                        popUpTo(ShareDropRoutes.QR_SCANNER) { inclusive = true }
                                    }
                                } else {
                                    navController.navigate(ShareDropRoutes.FILE_SELECTION) {
                                        popUpTo(ShareDropRoutes.QR_SCANNER) { inclusive = true }
                                    }
                                }
                            } else {
                                navController.popBackStack()
                            }
                        } else {
                            navController.popBackStack()
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = ShareDropRoutes.TRANSFER_PROGRESS,
                arguments = listOf(navArgument("transferId") { type = NavType.StringType })
            ) { entry ->
                val tid = entry.arguments?.getString("transferId").orEmpty()
                val transfer = activeTransfers[tid]
                TransferProgressScreen(
                    transfer = transfer,
                    onPause = { viewModel.pauseTransfer(tid) },
                    onResume = { viewModel.resumeTransfer(tid) },
                    onCancel = {
                        viewModel.cancelTransfer(tid)
                        navController.popBackStack()
                    },
                    onCompleted = { id ->
                        viewModel.refreshFilesAndStorage()
                        navController.navigate(ShareDropRoutes.transferCompleted(id)) {
                            popUpTo(ShareDropRoutes.TRANSFER_PROGRESS) { inclusive = true }
                        }
                    },
                    onFailed = { id ->
                        navController.navigate(ShareDropRoutes.transferFailed(id)) {
                            popUpTo(ShareDropRoutes.TRANSFER_PROGRESS) { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = ShareDropRoutes.TRANSFER_COMPLETED,
                arguments = listOf(navArgument("transferId") { type = NavType.StringType })
            ) { entry ->
                val tid = entry.arguments?.getString("transferId").orEmpty()
                TransferCompletedScreen(
                    transfer = activeTransfers[tid],
                    defaultFolderLabel = settings.defaultFolderLabel,
                    onOpenFiles = {
                        navController.navigate(ShareDropRoutes.FILE_MANAGER) {
                            popUpTo(ShareDropRoutes.HOME) { saveState = false }
                            launchSingleTop = true
                        }
                    },
                    onDone = {
                        navController.popBackStack(ShareDropRoutes.HOME, inclusive = false)
                    }
                )
            }
            composable(
                route = ShareDropRoutes.TRANSFER_FAILED,
                arguments = listOf(navArgument("transferId") { type = NavType.StringType })
            ) { entry ->
                val tid = entry.arguments?.getString("transferId").orEmpty()
                TransferFailedScreen(
                    transfer = activeTransfers[tid],
                    onRetry = { navController.navigate(ShareDropRoutes.DISCOVERY) },
                    onHome = { navController.popBackStack(ShareDropRoutes.HOME, inclusive = false) }
                )
            }
            composable(ShareDropRoutes.GROUP_SHARING) {
                GroupSharingScreen(
                    peers = peers,
                    selectedFilesCount = selectedFiles.size,
                    groupTransfer = groupTransfer,
                    onStartScan = viewModel::startDiscovery,
                    onSendToGroup = viewModel::sendToGroup,
                    onRetryPeer = { peer -> viewModel.sendToGroup(listOf(peer)) },
                    onCancelRecipient = viewModel::cancelTransfer,
                    onCancelAll = viewModel::cancelAllGroupTransfers,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.WEB_SHARE) {
                WebShareScreen(
                    state = webShareState,
                    onStartServer = viewModel::startWebShare,
                    onStopServer = viewModel::stopWebShare,
                    onAddFilesClick = { navController.navigate(ShareDropRoutes.FILE_SELECTION) },
                    onApproveClient = viewModel::approveWebShareClient,
                    onRejectClient = viewModel::rejectWebShareClient,
                    onSendClipboard = viewModel::sendWebShareClipboard,
                    onTogglePinLock = viewModel::updateWebSharePinEnabled,
                    onRegeneratePin = viewModel::regenerateWebSharePin,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.FILE_MANAGER) {
                FileManagerScreen(
                    files = localFiles,
                    onRefresh = viewModel::refreshFilesAndStorage,
                    onRename = viewModel::renameLocalFile,
                    onDelete = viewModel::deleteLocalFile,
                    onBuildShareIntent = viewModel::buildShareIntent,
                    onPickAndSend = { navController.navigate(ShareDropRoutes.FILE_SELECTION) }
                )
            }
            composable(ShareDropRoutes.HISTORY) {
                TransferHistoryScreen(
                    history = history,
                    onItemClick = { tid -> navController.navigate(ShareDropRoutes.transferDetails(tid)) },
                    onOpenStats = { navController.navigate(ShareDropRoutes.STATS) },
                    onClearHistory = viewModel::clearHistory
                )
            }
            composable(ShareDropRoutes.STATS) {
                TransferStatsScreen(
                    history = history,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = ShareDropRoutes.TRANSFER_DETAILS,
                arguments = listOf(navArgument("transferId") { type = NavType.StringType })
            ) { entry ->
                val tid = entry.arguments?.getString("transferId").orEmpty()
                val rec = history.firstOrNull { it.transferId == tid }
                TransferDetailsScreen(
                    record = rec,
                    onSendAgain = { item ->
                        viewModel.resendFromHistory(item) {
                            navController.navigate(ShareDropRoutes.DISCOVERY)
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.SETTINGS) {
                LaunchedEffect(Unit) {
                    viewModel.refreshTempCacheSize()
                }
                SettingsScreen(
                    settings = settings,
                    trustedDevicesCount = trustedDevices.size,
                    tempCacheBytes = tempCacheBytes,
                    updateState = updateState,
                    onUpdateTheme = viewModel::updateTheme,
                    onUpdateDeviceName = viewModel::updateDeviceName,
                    onUpdateAutoAcceptTrusted = viewModel::updateAutoAcceptTrusted,
                    onUpdateNotifications = viewModel::updateTransferNotifications,
                    onUpdateAutoReconnect = viewModel::updateAutoReconnect,
                    onUpdateMaxConcurrent = viewModel::updateMaxConcurrent,
                    onUpdateWebShareTimeout = viewModel::updateWebShareTimeout,
                    onUpdateWebSharePinEnabled = viewModel::updateWebSharePinEnabled,
                    onUpdateHapticFeedback = viewModel::updateHapticFeedback,
                    onUpdateTransferSound = viewModel::updateTransferSound,
                    onUpdateAutoCheckUpdates = viewModel::updateAutoCheckUpdates,
                    onPickCustomFolder = viewModel::setCustomSaveFolder,
                    onResetCustomFolder = viewModel::resetCustomSaveFolder,
                    onClearTempCache = viewModel::clearTempCache,
                    onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                    onOpenChangelog = { navController.navigate(ShareDropRoutes.CHANGELOG) },
                    onClearHistory = viewModel::clearHistory,
                    onOpenTrustedDevices = { navController.navigate(ShareDropRoutes.TRUSTED_DEVICES) },
                    onOpenAbout = { navController.navigate(ShareDropRoutes.ABOUT) },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.CHANGELOG) {
                ChangelogScreen(
                    releases = releaseHistory,
                    isLoading = isLoadingChangelog,
                    errorMessage = changelogError,
                    onLoad = viewModel::loadReleaseHistory,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.SHARE_TEXT) {
                ShareTextScreen(
                    initialText = pendingTextToShare.orEmpty(),
                    onSendText = { msg ->
                        viewModel.setPendingTextToShare(msg)
                        navController.navigate(ShareDropRoutes.DISCOVERY)
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.APP_PICKER) {
                AppPickerScreen(
                    apps = installedApps,
                    isLoading = isLoadingApps,
                    isStaging = isStagingApks,
                    onLoadApps = viewModel::loadInstalledApps,
                    onAddSelectedApps = { apps ->
                        viewModel.stageAndAddApps(apps) {
                            navController.navigate(ShareDropRoutes.CHOOSE_CONNECTION) {
                                popUpTo(ShareDropRoutes.APP_PICKER) { inclusive = true }
                            }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.TRUSTED_DEVICES) {
                TrustedDevicesScreen(
                    devices = trustedDevices,
                    onQuickSend = { peer ->
                        viewModel.selectRecipientForConfirmation(peer)
                        if (selectedFiles.isNotEmpty()) {
                            navController.navigate(ShareDropRoutes.CONFIRM_SEND)
                        } else {
                            navController.navigate(ShareDropRoutes.FILE_SELECTION)
                        }
                    },
                    onRenameDevice = viewModel::renameTrustedDevice,
                    onRemoveDevice = viewModel::removeTrustedDevice,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ShareDropRoutes.ABOUT) {
                AboutShareDropScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

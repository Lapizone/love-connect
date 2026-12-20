package com.loveconnect.app

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.loveconnect.app.data.CelebrationEvent
import com.loveconnect.app.data.IncomingPokeEvent
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.app.data.TopToastEvent
import com.loveconnect.app.feature.atlas.AtlasScreen
import com.loveconnect.app.feature.calendar.CalendarScreen
import com.loveconnect.app.feature.call.CallOverlayHost
import com.loveconnect.app.feature.camera.InAppCameraScreen
import com.loveconnect.app.feature.chat.ChatScreen
import com.loveconnect.app.feature.games.GamesScreen
import com.loveconnect.app.feature.health.HealthScreen
import com.loveconnect.app.feature.home.HomeScreen
import com.loveconnect.app.feature.notes_tasks.NotesTasksScreen
import com.loveconnect.app.feature.onboarding.OnboardingScreen
import com.loveconnect.app.feature.overlays.AppUpdateModalOverlay
import com.loveconnect.app.feature.overlays.CelebrationOverlay
import com.loveconnect.app.feature.overlays.CouplePetOverlayHost
import com.loveconnect.app.feature.overlays.GlobalTouchSparkleHost
import com.loveconnect.app.feature.overlays.IncomingPokeOverlay
import com.loveconnect.app.feature.overlays.LoveSplashOverlay
import com.loveconnect.app.feature.overlays.TopCenterToastOverlay
import com.loveconnect.app.update.AppUpdateManager
import com.loveconnect.app.update.AppUpdateUiState
import com.loveconnect.app.util.DriveAuthResult
import com.loveconnect.app.util.GoogleDriveAuthHelper
import com.loveconnect.app.feature.rituals.CoupleRitualsScreen
import com.loveconnect.app.feature.settings.SettingsScreen
import com.loveconnect.app.feature.space.SpaceHubScreen
import com.loveconnect.app.feature.theme_studio.ThemeStudioScreen
import com.loveconnect.app.feature.vault.VaultScreen
import com.loveconnect.core.common.model.CallStatus
import com.loveconnect.core.common.model.CallType
import com.loveconnect.core.common.model.CustomThemeSpec
import com.loveconnect.core.common.model.LocationMode
import com.loveconnect.core.network.location.LocationTrackingService
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import com.loveconnect.core.designsystem.components.LoveFloatingBottomBar
import com.loveconnect.core.designsystem.components.NavTabItem
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveConnectTheme
import com.loveconnect.core.designsystem.theme.LoveTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var repository: LoveRepository

    @Inject
    lateinit var appUpdateManager: AppUpdateManager

    private var isInSystemPip by mutableStateOf(false)
    private var windowSecureRequested = false
    private var pendingRouteFromNotification by mutableStateOf<String?>(null)
    private var pendingCallAction by mutableStateOf<String?>(null)
    private var canInstallPackagesState by mutableStateOf(false)

    private fun sanitizeNotificationRoute(raw: String?): String? =
        raw?.takeIf { it in ALLOWED_NOTIFICATION_ROUTES }

    companion object {
        private val ALLOWED_NOTIFICATION_ROUTES = setOf(
            "home", "chat", "atlas", "space", "health", "calendar", "games", "rituals",
            "notes_tasks", "theme_studio", "camera_widget", "camera_chat", "settings",
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingRouteFromNotification = sanitizeNotificationRoute(intent?.getStringExtra("lc_route"))
        pendingCallAction = intent?.getStringExtra("lc_call_action")
        canInstallPackagesState = appUpdateManager.canInstallPackages()
        enableEdgeToEdge()

        setContent {
            val themeSpec by repository.themeSpecFlow.collectAsStateWithLifecycle(initialValue = CustomThemeSpec())
            val profileOrNull by repository.profileFlow.collectAsStateWithLifecycle(initialValue = null)
            val unreadChatCount by repository.unreadChatCountFlow.collectAsStateWithLifecycle(initialValue = 0)
            val callState by repository.callState.collectAsStateWithLifecycle()
            val updateState by appUpdateManager.state.collectAsStateWithLifecycle()
            val rootScope = rememberCoroutineScope()

            var showSplash by rememberSaveable { mutableStateOf(true) }
            var activeIncomingPoke by remember { mutableStateOf<IncomingPokeEvent?>(null) }
            var activeCelebration by remember { mutableStateOf<CelebrationEvent?>(null) }
            var activeTopToast by remember { mutableStateOf<TopToastEvent?>(null) }
            var screenTapCounter by remember { mutableIntStateOf(0) }

            val notifPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { /* Permission granted or declined; user can revisit anytime in Settings */ }

            // Skip splash immediately when opening from an incoming call or notification deep-link
            LaunchedEffect(pendingRouteFromNotification, pendingCallAction, callState.status) {
                if (pendingRouteFromNotification != null || pendingCallAction != null || callState.status != CallStatus.IDLE) {
                    showSplash = false
                }
            }

            // Accept incoming call tapped directly from CallStyle notification
            LaunchedEffect(pendingCallAction, callState.status) {
                if (pendingCallAction == "accept" && callState.status == CallStatus.RINGING_INCOMING) {
                    pendingCallAction = null
                    repository.acceptIncomingCall()
                }
            }

            // Initialize starter data, unread cursor, live E2EE sync, and auto-start GPS once per pairing session
            LaunchedEffect(profileOrNull?.isPaired) {
                repository.ensureStarterDataIfEmpty()
                repository.initializeLastReadIfUnset()
                val p = profileOrNull
                if (p?.isPaired == true) {
                    repository.startLiveSyncIfPaired()
                    appUpdateManager.checkForUpdates(silent = true)

                    if (p.locationMode != LocationMode.PAUSED_SURPRISE &&
                        lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                        LocationTrackingService.hasForegroundLocationPermission(this@MainActivity)
                    ) {
                        val i = Intent(this@MainActivity, LocationTrackingService::class.java).apply {
                            if (p.preciseTrackingEnabled) {
                                action = LocationTrackingService.ACTION_SET_PRECISE_MODE
                                putExtra(LocationTrackingService.EXTRA_PRECISE_ENABLED, true)
                            } else {
                                action = LocationTrackingService.ACTION_START_AMBIENT
                            }
                        }
                        runCatching { ContextCompat.startForegroundService(this@MainActivity, i) }
                    }
                }
            }

            // Keep live online presence heartbeat fresh while paired and in foreground
            LaunchedEffect(profileOrNull?.isPaired) {
                if (profileOrNull?.isPaired == true) {
                    while (true) {
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                            repository.setMyOnlinePresence(true)
                        }
                        delay(45_000L)
                    }
                }
            }

            // Prompt POST_NOTIFICATIONS once (persisted in DataStore) on Android 13–16 after splash clears
            LaunchedEffect(profileOrNull?.isPaired, profileOrNull?.notifPrompted, showSplash) {
                val p = profileOrNull
                if (p?.isPaired == true && !showSplash && !p.notifPrompted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    repository.prefs.updateProfile { it.copy(notifPrompted = true) }
                    val hasNotif = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasNotif) {
                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            // Collect live partner pokes (Heartbeat, Warm Squeeze, etc.) and celebrations globally across all screens
            LaunchedEffect(Unit) {
                launch {
                    repository.incomingPokeEvents.collect { evt ->
                        activeIncomingPoke = evt
                    }
                }
                launch {
                    repository.celebrationEvents.collect { evt ->
                        activeCelebration = evt
                    }
                }
                launch {
                    repository.topToastEvents.collect { evt ->
                        activeTopToast = evt
                    }
                }
            }

            LoveConnectTheme(themeSpec = themeSpec) {
                CompositionLocalProvider(
                    LocalLoveTapFeedback provides {
                        repository.haptics.lightTap()
                        repository.sfx.playTap()
                    },
                    LocalUse24HourTime provides (profileOrNull?.use24HourTime ?: false),
                ) {
                val isDark = LoveTheme.colors.isDark
                val view = LocalView.current
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDark
                    controller.isAppearanceLightNavigationBars = !isDark
                    // Always suppress Android's generic OS touch-click sound inside Love Connect so
                    // custom sound packs (and the Silent pack) are never overridden by system clicks.
                    view.isSoundEffectsEnabled = false
                    window.decorView.isSoundEffectsEnabled = false
                }
                val profile = profileOrNull
                GlobalTouchSparkleHost(
                    enabled = profile?.screenTapEffectsEnabled ?: true,
                    onScreenTap = { _, consumedByControl ->
                        // On PointerEventPass.Final, any control that played its own sound already stamped lastTapAtMs.
                        // Empty-space taps or un-hooked controls cleanly receive the soft custom pack tap!
                        if (!consumedByControl) {
                            repository.sfx.playSoftScreenTap()
                        } else {
                            repository.sfx.playTap()
                        }
                        screenTapCounter++
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (profile == null) {
                        Box(modifier = Modifier.fillMaxSize().background(LoveTheme.colors.canvas))
                    } else if (!profile.isPaired) {
                        OnboardingScreen(
                            repository = repository,
                            onPairCompleted = { myName, partnerName, startIso, code, fp, isClaiming ->
                                repository.completePairing(myName, partnerName, startIso, code, fp, isClaiming)
                            },
                        )
                    } else {
                        val navController = rememberNavController()
                        val backStack by navController.currentBackStackEntryAsState()
                        val currentRoute = backStack?.destination?.route ?: "home"

                        // Honor whitelisted clickable notification route launches cleanly
                        LaunchedEffect(pendingRouteFromNotification) {
                            val dest = sanitizeNotificationRoute(pendingRouteFromNotification)
                            pendingRouteFromNotification = null
                            if (dest != null) {
                                runCatching {
                                    if (dest == "home") {
                                        navController.popBackStack("home", inclusive = false)
                                    } else {
                                        navController.navigate(dest) { launchSingleTop = true }
                                    }
                                }
                            }
                        }

                        val tabs = listOf(
                            NavTabItem(route = "home", label = "Us", iconRes = LoveIcons.Heart),
                            NavTabItem(route = "chat", label = "Chat", iconRes = LoveIcons.Chat, badgeCount = unreadChatCount),
                            NavTabItem(route = "atlas", label = "Atlas", iconRes = LoveIcons.Atlas),
                            NavTabItem(route = "space", label = "Space", iconRes = LoveIcons.Space),
                        )
                        val topLevelBottomBarRoutes = setOf("home", "atlas", "space")

                        NavHost(
                            navController = navController,
                            startDestination = "home",
                            enterTransition = {
                                slideInHorizontally(tween(220)) { (it * 0.14f).toInt() } + fadeIn(tween(180))
                            },
                            exitTransition = {
                                fadeOut(tween(140))
                            },
                            popEnterTransition = {
                                slideInHorizontally(tween(200)) { -(it * 0.10f).toInt() } + fadeIn(tween(180))
                            },
                            popExitTransition = {
                                slideOutHorizontally(tween(200)) { (it * 0.16f).toInt() } + fadeOut(tween(150))
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            composable("home") {
                                HomeScreen(
                                    repository = repository,
                                    onNavigateToRoute = { dest -> navController.navigate(dest) },
                                )
                            }
                            composable("chat") {
                                ChatScreen(
                                    repository = repository,
                                    onBack = {
                                        val popped = navController.popBackStack("home", inclusive = false)
                                        if (!popped) {
                                            navController.navigate("home") {
                                                popUpTo(navController.graph.id) { inclusive = true }
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    onOpenVault = { navController.navigate("vault") },
                                    onOpenCamera = { navController.navigate("camera_chat") },
                                    onSetFlagSecure = ::setWindowSecure,
                                )
                            }
                            composable("atlas") {
                                AtlasScreen(repository = repository)
                            }
                            composable("space") {
                                SpaceHubScreen(
                                    repository = repository,
                                    onNavigate = { dest -> navController.navigate(dest) },
                                )
                            }
                            composable("calendar") {
                                CalendarScreen(
                                    repository = repository,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable("health") {
                                HealthScreen(
                                    repository = repository,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable("vault") {
                                VaultScreen(
                                    repository = repository,
                                    onSetFlagSecure = ::setWindowSecure,
                                    onOpenCamera = { navController.navigate("camera_vault") },
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable("camera_chat") {
                                InAppCameraScreen(
                                    repository = repository,
                                    defaultSendToChat = true,
                                    defaultSendToWidget = false,
                                    onSetFlagSecure = ::setWindowSecure,
                                    onDone = { navController.popBackStack() },
                                )
                            }
                            composable("camera_widget") {
                                InAppCameraScreen(
                                    repository = repository,
                                    defaultSendToChat = false,
                                    defaultSendToWidget = true,
                                    onSetFlagSecure = ::setWindowSecure,
                                    onDone = { navController.popBackStack() },
                                )
                            }
                            composable("camera_vault") {
                                InAppCameraScreen(
                                    repository = repository,
                                    defaultSendToChat = false,
                                    defaultSendToWidget = false,
                                    onSetFlagSecure = ::setWindowSecure,
                                    onDone = { navController.popBackStack() },
                                )
                            }
                            composable("rituals") {
                                CoupleRitualsScreen(
                                    repository = repository,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable("games") {
                                GamesScreen(
                                    repository = repository,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable("notes_tasks") {
                                NotesTasksScreen(
                                    repository = repository,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable("theme_studio") {
                                SettingsScreen(
                                    repository = repository,
                                    appUpdateManager = appUpdateManager,
                                    initialModule = com.loveconnect.app.feature.settings.SettingsModule.THEME_STUDIO,
                                    onOpenThemeStudio = {},
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            composable("settings") {
                                SettingsScreen(
                                    repository = repository,
                                    appUpdateManager = appUpdateManager,
                                    onOpenThemeStudio = { navController.navigate("theme_studio") },
                                    onBack = { navController.popBackStack() },
                                )
                            }
                        }

                        if (currentRoute in topLevelBottomBarRoutes) {
                            LoveFloatingBottomBar(
                                items = tabs,
                                selectedRoute = currentRoute,
                                onSelect = { target ->
                                    if (target != currentRoute) {
                                        repository.sfx.playTap()
                                        repository.haptics.tick()
                                        if (target == "home") {
                                            // Directly pop to startDestination ("home") so Us tab NEVER gets trapped in Chat's saved stack
                                            val popped = navController.popBackStack("home", inclusive = false)
                                            if (!popped) {
                                                navController.navigate("home") {
                                                    popUpTo(navController.graph.id) { inclusive = true }
                                                    launchSingleTop = true
                                                }
                                            }
                                        } else {
                                            navController.navigate(target) {
                                                popUpTo("home") {
                                                    inclusive = false
                                                    saveState = false
                                                }
                                                launchSingleTop = true
                                                restoreState = false
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }

                        // Interactive Growing Couple Companion Dog floating cleanly above all screens
                        val updateModalVisible = when (val st = updateState) {
                            is AppUpdateUiState.Available -> st.fromAutoCheck
                            is AppUpdateUiState.Downloading, is AppUpdateUiState.ReadyToInstall -> true
                            is AppUpdateUiState.Error -> st.fromModal
                            else -> false
                        }
                        CouplePetOverlayHost(
                            repository = repository,
                            currentRoute = currentRoute,
                            screenTapCounter = screenTapCounter,
                            hideForImmersiveOverlay = showSplash ||
                                isInSystemPip ||
                                (callState.status != CallStatus.IDLE && !callState.isMinimizedPip) ||
                                activeIncomingPoke != null ||
                                activeCelebration != null ||
                                updateModalVisible,
                        )

                        // Full-screen / PiP / Sleep Mode WebRTC Voice & Video Call Overlay
                        CallOverlayHost(
                            repository = repository,
                            isInSystemPip = isInSystemPip,
                            onEnterSystemPip = ::enterCallPictureInPicture,
                        )

                        // Live Partner Incoming Heartbeat / Warm Squeeze / Poke Reaction Overlay
                        IncomingPokeOverlay(
                            event = activeIncomingPoke,
                            onSendBack = { pattern ->
                                rootScope.launch { repository.sendPoke(pattern, "Right back at you") }
                            },
                            onDismiss = { activeIncomingPoke = null },
                        )

                        // Celebratory Confetti & Chime Overlay
                        CelebrationOverlay(
                            event = activeCelebration,
                            onDismiss = { activeCelebration = null },
                        )

                        // Floating Top-Center Toast Overlay ("Sent to Partner", quick confirmations)
                        TopCenterToastOverlay(
                            event = activeTopToast,
                            onDismiss = { activeTopToast = null },
                        )

                        // Automatic In-App Update Modal (shows when a newer signed build is published)
                        var pendingDriveUpdateRelease by remember { mutableStateOf<com.loveconnect.core.network.update.AppUpdateRelease?>(null) }
                        val updateDriveConsentLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.StartIntentSenderForResult(),
                        ) { res ->
                            val rel = pendingDriveUpdateRelease
                            pendingDriveUpdateRelease = null
                            if (rel != null && res.resultCode == Activity.RESULT_OK) {
                                val tok = GoogleDriveAuthHelper.extractTokenFromConsentResult(this@MainActivity, res.data)
                                appUpdateManager.startDownloadAndInstall(rel, driveAccessToken = tok, fromModal = true)
                            }
                        }
                        AppUpdateModalOverlay(
                            state = updateState,
                            canInstallPackages = canInstallPackagesState,
                            onStartUpdate = {
                                val st = updateState
                                val rel = when (st) {
                                    is AppUpdateUiState.Available -> st.release
                                    is AppUpdateUiState.Error -> st.release
                                    else -> null
                                }
                                if (rel != null) {
                                    rootScope.launch {
                                        if (rel.apkUrl.isBlank() && rel.driveFileId.isNotBlank()) {
                                            when (val auth = GoogleDriveAuthHelper.authorize(this@MainActivity)) {
                                                is DriveAuthResult.Authorized -> appUpdateManager.startDownloadAndInstall(rel, driveAccessToken = auth.accessToken, fromModal = true)
                                                is DriveAuthResult.NeedsConsent -> {
                                                    pendingDriveUpdateRelease = rel
                                                    updateDriveConsentLauncher.launch(IntentSenderRequest.Builder(auth.pendingIntent.intentSender).build())
                                                }
                                                is DriveAuthResult.Failed -> repository.showTopToast(auth.message, isError = true)
                                            }
                                        } else {
                                            appUpdateManager.startDownloadAndInstall(rel, fromModal = true)
                                        }
                                    }
                                }
                            },
                            onInstallNow = {
                                (updateState as? AppUpdateUiState.ReadyToInstall)?.let { ready ->
                                    appUpdateManager.launchApkInstaller(ready.apkFile, ready.release.sha256)
                                }
                            },
                            onOpenInstallPermission = { appUpdateManager.openUnknownSourcesSettings() },
                            onDismiss = {
                                val code = when (val st = updateState) {
                                    is AppUpdateUiState.Available -> st.release.versionCode
                                    is AppUpdateUiState.ReadyToInstall -> st.release.versionCode
                                    is AppUpdateUiState.Error -> st.release?.versionCode ?: 0
                                    else -> 0
                                }
                                appUpdateManager.dismissBanner(code)
                            },
                        )
                    }

                    // Signature Animated Loading Splash Reveal on Cold Start (skipped on calls/notifications)
                    LoveSplashOverlay(
                        visible = showSplash && pendingRouteFromNotification == null && callState.status == CallStatus.IDLE,
                        onFinished = { showSplash = false },
                    )
                }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { repository.setMyOnlinePresence(true) }
    }

    override fun onStop() {
        super.onStop()
        lifecycleScope.launch { repository.setMyOnlinePresence(false) }
    }

    override fun onResume() {
        super.onResume()
        LocationTrackingService.refreshBatteryNow(this)
        canInstallPackagesState = appUpdateManager.canInstallPackages()
        appUpdateManager.resumePendingInstallIfPermitted()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sanitizeNotificationRoute(intent.getStringExtra("lc_route"))?.let {
            pendingRouteFromNotification = it
        }
        intent.getStringExtra("lc_call_action")?.let {
            pendingCallAction = it
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInSystemPip = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            repository.callManager.setMinimizedPip(false)
            if (windowSecureRequested) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val call = repository.callState.value
        if (call.status == CallStatus.CONNECTED && call.callType == CallType.VIDEO && !call.isSleepMode) {
            enterCallPictureInPicture()
        }
    }

    private fun enterCallPictureInPicture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                // Ensure FLAG_SECURE is never active when entering System PiP, otherwise Android renders solid black
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                val aspect = if (isLandscape) Rational(16, 9) else Rational(2, 3)
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(aspect)
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    private fun setWindowSecure(enabled: Boolean) {
        windowSecureRequested = enabled
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

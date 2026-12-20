package com.loveconnect.app.feature.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.app.update.AppUpdateManager
import com.loveconnect.app.update.AppUpdateUiState
import com.loveconnect.app.util.BiometricAuthHelper
import com.loveconnect.app.util.BiometricOutcome
import com.loveconnect.app.util.DriveAuthResult
import com.loveconnect.app.util.GoogleDriveAuthHelper
import com.loveconnect.app.worker.DailyBackupAndPruneWorker
import com.loveconnect.app.data.GardenAssetRepository
import com.loveconnect.core.common.model.CustomThemeSpec
import com.loveconnect.core.common.model.SfxSoundPack
import com.loveconnect.core.common.storage.VaultStorageCalculator
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.time.GpsPausePreset
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.common.time.MonthEndPolicy
import com.loveconnect.core.database.prefs.CoupleProfilePrefs
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveDatePickerField
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveSegmentedControl
import com.loveconnect.core.designsystem.components.LoveSelectChip
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import com.loveconnect.core.network.location.LocationTrackingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

enum class SettingsModule(val title: String, val subtitle: String, val iconRes: Int) {
    HUB("Settings", "Everything organized in modules", LoveIcons.Gear),
    THEME_STUDIO("Theme studio", "Colors, dark mode & wallpapers", LoveIcons.Palette),
    GARDEN_WIDGETS("Garden & widgets", "12 garden themes & 4x2 widget style", LoveIcons.Sparkle),
    PROFILE("Profile & dates", "Names, avatars, birthdays & code", LoveIcons.Users),
    CALLS_AUDIO("Calls & audio", "Noise cancel, clarity & 1080p HD", LoveIcons.Video),
    NOTIFICATIONS("Notifications & sounds", "Priority hub, ringtones & haptics", LoveIcons.Bell),
    PRIVACY_LOCATION("Privacy & location", "Vault lock, GPS pause & safety", LoveIcons.Lock),
    CLOUD_CALENDAR("Cloud, calendar & storage", "Drive, Google Calendar & backups", LoveIcons.CloudCheck),
    APP_UPDATES("App & updates", "Check updates & app version", LoveIcons.Download),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    repository: LoveRepository,
    appUpdateManager: AppUpdateManager,
    initialModule: SettingsModule = SettingsModule.HUB,
    onOpenThemeStudio: () -> Unit = {},
    onBack: () -> Unit,
) {
    var activeModule by remember(initialModule) { mutableStateOf(initialModule) }
    var editingModule by remember { mutableStateOf(false) }
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val sectionY = remember { mutableMapOf<String, Int>() }
    val tapFeedback = LocalLoveTapFeedback.current
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = CoupleProfilePrefs())
    val currentThemeSpec by repository.themeSpecFlow.collectAsStateWithLifecycle(initialValue = CustomThemeSpec())
    val vaultItems by repository.vaultAllFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val updateState by appUpdateManager.state.collectAsStateWithLifecycle()
    var canInstallApks by remember { mutableStateOf(appUpdateManager.canInstallPackages()) }
    var isBackingUpNow by remember { mutableStateOf(false) }
    var isRestoringNow by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }
    var storageUsage by remember { mutableStateOf(0L to 0L) }
    LaunchedEffect(vaultItems.size, profile.lastCloudBackupEpochMs) {
        storageUsage = withContext(Dispatchers.IO) { repository.calculateLocalStorageUsage() }
    }

    var draftThemeSpec by remember { mutableStateOf(currentThemeSpec) }
    var stagedWallpaperBlobIds by remember { mutableStateOf(emptySet<String>()) }
    var gardenDraft by remember { mutableStateOf(GardenWidgetDraft.from(profile)) }
    var callsDraft by remember { mutableStateOf(CallsAudioDraft.from(profile)) }

    var myName by remember { mutableStateOf(profile.myName) }
    var partnerName by remember { mutableStateOf(profile.partnerName) }
    var startDateIso by remember { mutableStateOf(profile.relationshipStartIso) }
    var myBirthdayIso by remember { mutableStateOf(profile.myBirthdayIso) }
    var partnerBirthdayIso by remember { mutableStateOf(profile.partnerBirthdayIso) }
    var monthEndPolicy by remember { mutableStateOf(profile.monthEndPolicy) }
    var defaultPauseMin by remember { mutableIntStateOf(profile.defaultPauseMinutes) }
    var vaultBio by remember { mutableStateOf(profile.vaultBiometricLock) }
    var flagSecure by remember { mutableStateOf(profile.flagSecureVault) }
    var quietHours by remember { mutableStateOf(profile.quietHoursEnabled) }
    var discreetNotifs by remember { mutableStateOf(profile.discreetLockscreenNotifs) }
    var paperGrain by remember { mutableStateOf(profile.paperGrainEnabled) }
    var soundEffects by remember { mutableStateOf(profile.soundEffectsEnabled) }
    var hapticsEnabled by remember { mutableStateOf(profile.hapticsEnabled) }
    var sfxPack by remember { mutableStateOf(profile.sfxPack) }
    var callRingtoneUri by remember { mutableStateOf(profile.callRingtoneUri) }
    var notifSoundUri by remember { mutableStateOf(profile.notificationSoundUri) }
    var showBloom by remember { mutableStateOf(profile.showBloomCompanion) }
    var use24HourTime by remember { mutableStateOf(profile.use24HourTime) }
    var showPet by remember { mutableStateOf(profile.showPetCompanion) }
    var tapEffects by remember { mutableStateOf(profile.screenTapEffectsEnabled) }
    var partnerEmail by remember { mutableStateOf(profile.partnerGoogleEmail) }
    var dailyAutoBackup by remember { mutableStateOf(profile.dailyAutoBackupEnabled) }
    var backupWifiOnly by remember { mutableStateOf(profile.backupWifiOnly) }

    fun resetDraftsFromSaved() {
        draftThemeSpec = currentThemeSpec
        stagedWallpaperBlobIds = emptySet()
        gardenDraft = GardenWidgetDraft.from(profile)
        callsDraft = CallsAudioDraft.from(profile)
        myName = profile.myName
        partnerName = profile.partnerName
        startDateIso = profile.relationshipStartIso
        myBirthdayIso = profile.myBirthdayIso
        partnerBirthdayIso = profile.partnerBirthdayIso
        monthEndPolicy = profile.monthEndPolicy
        defaultPauseMin = profile.defaultPauseMinutes
        vaultBio = profile.vaultBiometricLock
        flagSecure = profile.flagSecureVault
        quietHours = profile.quietHoursEnabled
        discreetNotifs = profile.discreetLockscreenNotifs
        paperGrain = profile.paperGrainEnabled
        soundEffects = profile.soundEffectsEnabled
        hapticsEnabled = profile.hapticsEnabled
        sfxPack = profile.sfxPack
        callRingtoneUri = profile.callRingtoneUri
        notifSoundUri = profile.notificationSoundUri
        showBloom = profile.showBloomCompanion
        use24HourTime = profile.use24HourTime
        showPet = profile.showPetCompanion
        tapEffects = profile.screenTapEffectsEnabled
        partnerEmail = profile.partnerGoogleEmail
        dailyAutoBackup = profile.dailyAutoBackupEnabled
        backupWifiOnly = profile.backupWifiOnly
        repository.sfx.soundPack = profile.sfxPack
        repository.sfx.enabled = profile.soundEffectsEnabled
        repository.haptics.enabled = profile.hapticsEnabled
    }

    BackHandler {
        if (editingModule) {
            resetDraftsFromSaved()
            editingModule = false
        } else if (activeModule != SettingsModule.HUB && initialModule == SettingsModule.HUB) {
            activeModule = SettingsModule.HUB
        } else {
            onBack()
        }
    }

    fun persistInstantSettings(toastMessage: String? = null) {
        val safeDate = runCatching { LocalDate.parse(startDateIso).toString() }.getOrElse { profile.relationshipStartIso }
        scope.launch {
            repository.updateSettingsProfile(
                myName = myName,
                partnerName = partnerName,
                startDateIso = safeDate,
                monthEndPolicy = monthEndPolicy,
                defaultPauseMinutes = defaultPauseMin,
                vaultBiometricLock = vaultBio,
                flagSecureVault = flagSecure,
                quietHoursEnabled = quietHours,
                discreetLockscreenNotifs = discreetNotifs,
                paperGrainEnabled = paperGrain,
                soundEffectsEnabled = soundEffects,
                hapticsEnabled = hapticsEnabled,
                sfxPack = sfxPack,
                callRingtoneUri = callRingtoneUri,
                notificationSoundUri = notifSoundUri,
                showBloomCompanion = showBloom,
                use24HourTime = use24HourTime,
                showPetCompanion = showPet,
                screenTapEffectsEnabled = tapEffects,
                myBirthdayIso = myBirthdayIso,
                partnerBirthdayIso = partnerBirthdayIso,
            )
            if (toastMessage != null) repository.showTopToast(toastMessage)
        }
    }

    var hasNotifPerm by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasFineGps by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasBgGps by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val powerMgr = remember { context.getSystemService(PowerManager::class.java) }
    var batteryUnrestricted by remember {
        mutableStateOf(
            runCatching { powerMgr?.isIgnoringBatteryOptimizations(context.packageName) == true }.getOrDefault(false),
        )
    }

    val settingsLifecycle = LocalLifecycleOwner.current
    DisposableEffect(settingsLifecycle) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                hasFineGps = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                hasBgGps = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
                batteryUnrestricted = runCatching { powerMgr?.isIgnoringBatteryOptimizations(context.packageName) == true }.getOrDefault(false)
                canInstallApks = appUpdateManager.canInstallPackages()
            }
        }
        settingsLifecycle.lifecycle.addObserver(obs)
        onDispose { settingsLifecycle.lifecycle.removeObserver(obs) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifPerm = granted
        repository.showTopToast(if (granted) "Notifications enabled" else "Notifications blocked in Android Settings", isError = !granted)
    }
    val fineGpsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { perms ->
        hasFineGps = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (hasFineGps) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, LocationTrackingService::class.java).apply { action = LocationTrackingService.ACTION_START_AMBIENT },
                )
            }
            repository.showTopToast("Live GPS enabled")
        }
    }
    val bgGpsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasBgGps = granted
        if (granted) repository.showTopToast("Background GPS active")
    }
    val driveConsentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val token = GoogleDriveAuthHelper.extractTokenFromConsentResult(context, result.data)
            if (!token.isNullOrBlank()) {
                scope.launch {
                    repository.connectGoogleDriveVault(token, partnerEmail)
                        .onSuccess {
                            val syncRes = repository.syncAllPendingVaultItemsToDrive(token).getOrNull()
                            val msg = when {
                                syncRes == null -> "Cloud Drive connected!"
                                syncRes.second == 0 && syncRes.first > 0 -> "Backed up ${syncRes.first} items to Cloud Drive!"
                                syncRes.second == 0 -> "Cloud Drive synced!"
                                else -> "Backed up ${syncRes.first} (${syncRes.second} pending)"
                            }
                            repository.showTopToast(msg)
                        }
                        .onFailure { repository.showTopToast(it.message ?: "Drive setup failed", isError = true) }
                }
            } else {
                repository.showTopToast("No Drive token returned. Please retry.", isError = true)
            }
        } else {
            repository.showTopToast("Google Drive consent cancelled", isError = true)
        }
    }

    // Native Android System Ringtone & Notification Sound Pickers (stage into draft until Save)
    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK && editingModule) {
            @Suppress("DEPRECATION")
            val picked = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            callRingtoneUri = picked?.toString().orEmpty()
            repository.showTopToast("Ringtone selected. Tap Save to apply.")
        }
    }
    val notifSoundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK && editingModule) {
            @Suppress("DEPRECATION")
            val picked = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            notifSoundUri = picked?.toString().orEmpty()
            repository.showTopToast("Alert tone selected. Tap Save to apply.")
        }
    }

    LaunchedEffect(profile, editingModule) {
        if (!editingModule) {
            gardenDraft = GardenWidgetDraft.from(profile)
            callsDraft = CallsAudioDraft.from(profile)
            myName = profile.myName
            partnerName = profile.partnerName
            startDateIso = profile.relationshipStartIso
            myBirthdayIso = profile.myBirthdayIso
            partnerBirthdayIso = profile.partnerBirthdayIso
            monthEndPolicy = profile.monthEndPolicy
            defaultPauseMin = profile.defaultPauseMinutes
            vaultBio = profile.vaultBiometricLock
            flagSecure = profile.flagSecureVault
            quietHours = profile.quietHoursEnabled
            discreetNotifs = profile.discreetLockscreenNotifs
            paperGrain = profile.paperGrainEnabled
            soundEffects = profile.soundEffectsEnabled
            hapticsEnabled = profile.hapticsEnabled
            sfxPack = profile.sfxPack
            callRingtoneUri = profile.callRingtoneUri
            notifSoundUri = profile.notificationSoundUri
            showBloom = profile.showBloomCompanion
            use24HourTime = profile.use24HourTime
            showPet = profile.showPetCompanion
            tapEffects = profile.screenTapEffectsEnabled
            partnerEmail = profile.partnerGoogleEmail
            dailyAutoBackup = profile.dailyAutoBackupEnabled
            backupWifiOnly = profile.backupWifiOnly
        }
    }
    LaunchedEffect(currentThemeSpec, editingModule) {
        if (!editingModule) {
            draftThemeSpec = currentThemeSpec
            stagedWallpaperBlobIds = emptySet()
        }
    }

    val myAvatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val path = repository.saveAvatarFromUri(uri, isPartner = false)
                if (path == null) repository.showTopToast("Could not load photo", isError = true)
            }
        }
    }
    val partnerAvatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val path = repository.saveAvatarFromUri(uri, isPartner = true)
                if (path == null) repository.showTopToast("Could not load photo", isError = true)
            }
        }
    }

    var ringtoneTitle by remember { mutableStateOf("Default ringtone") }
    var notifSoundTitle by remember { mutableStateOf("Default alert") }
    LaunchedEffect(callRingtoneUri) {
        ringtoneTitle = if (callRingtoneUri.isBlank()) {
            "Default ringtone"
        } else {
            withContext(Dispatchers.IO) {
                runCatching { RingtoneManager.getRingtone(context, Uri.parse(callRingtoneUri))?.getTitle(context) }.getOrNull()
                    ?: "Custom ringtone"
            }
        }
    }
    LaunchedEffect(notifSoundUri) {
        notifSoundTitle = if (notifSoundUri.isBlank()) {
            "Default alert"
        } else {
            withContext(Dispatchers.IO) {
                runCatching { RingtoneManager.getRingtone(context, Uri.parse(notifSoundUri))?.getTitle(context) }.getOrNull()
                    ?: "Custom sound"
            }
        }
    }

    LoveBackgroundCanvas(slot = SurfaceSlot.SPACE) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space200),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                            .clip(RoundedCornerShape(LoveRadius.R16))
                            .background(colors.surfacePrimary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                            .clickable {
                                tapFeedback()
                                if (editingModule) {
                                    resetDraftsFromSaved()
                                    editingModule = false
                                } else if (activeModule != SettingsModule.HUB && initialModule == SettingsModule.HUB) {
                                    activeModule = SettingsModule.HUB
                                } else {
                                    onBack()
                                }
                            },
                    ) {
                        LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                    Text(
                        text = activeModule.title,
                        style = LoveTheme.type.heading5,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (activeModule != SettingsModule.HUB && activeModule != SettingsModule.APP_UPDATES && !editingModule) {
                    LoveStatusPill(
                        label = "Edit",
                        iconRes = LoveIcons.Sparkle,
                        tone = colors.textAccent,
                        modifier = Modifier.clickable {
                            tapFeedback()
                            editingModule = true
                        },
                    )
                }
            }

            if (activeModule != SettingsModule.HUB && activeModule != SettingsModule.APP_UPDATES) {
                if (editingModule) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.surfaceAccentSubtle)
                            .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R12))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Editing",
                            style = LoveTheme.type.title4,
                            color = colors.textAccent,
                            maxLines = 1,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            LoveStatusPill(
                                label = "Cancel",
                                iconRes = LoveIcons.Close,
                                tone = colors.textSecondary,
                                modifier = Modifier.clickable {
                                    tapFeedback()
                                    resetDraftsFromSaved()
                                    editingModule = false
                                },
                            )
                            LoveStatusPill(
                                label = "Save",
                                iconRes = LoveIcons.Check,
                                tone = colors.success,
                                modifier = Modifier.clickable {
                                    tapFeedback()
                                    val savedMod = activeModule
                                    scope.launch {
                                        when (savedMod) {
                                            SettingsModule.THEME_STUDIO -> {
                                                repository.saveThemeAndUploadStagedWallpapers(draftThemeSpec, stagedWallpaperBlobIds)
                                                stagedWallpaperBlobIds = emptySet()
                                            }
                                            SettingsModule.GARDEN_WIDGETS -> {
                                                val g = gardenDraft
                                                repository.prefs.updateProfile {
                                                    it.copy(
                                                        gardenStyle = g.gardenStyle,
                                                        gardenThemeId = g.gardenThemeId,
                                                        widget4x2Style = g.widget4x2Style,
                                                        widgetAccentHex = g.widgetAccentHex,
                                                        widgetShowDays = g.widgetShowDays,
                                                        widgetShowMonthsary = g.widgetShowMonthsary,
                                                        widgetShowMood = g.widgetShowMood,
                                                        widgetShowQuickActions = g.widgetShowQuickActions,
                                                    )
                                                }
                                                if (g.gardenStyle == GardenAssetRepository.STYLE_ANIME &&
                                                    !repository.gardenAssets.isAnimePackDownloaded(g.gardenThemeId)
                                                ) {
                                                    launch { repository.gardenAssets.downloadAnimePack(g.gardenThemeId) }
                                                }
                                                com.loveconnect.app.widget.LovePictureWidget.refreshAll(context)
                                            }
                                            SettingsModule.PROFILE -> {
                                                val safeDate = runCatching { LocalDate.parse(startDateIso).toString() }.getOrElse { profile.relationshipStartIso }
                                                repository.updateSettingsProfile(
                                                    myName = myName,
                                                    partnerName = partnerName,
                                                    startDateIso = safeDate,
                                                    monthEndPolicy = monthEndPolicy,
                                                    defaultPauseMinutes = defaultPauseMin,
                                                    vaultBiometricLock = vaultBio,
                                                    flagSecureVault = flagSecure,
                                                    quietHoursEnabled = quietHours,
                                                    discreetLockscreenNotifs = discreetNotifs,
                                                    paperGrainEnabled = paperGrain,
                                                    soundEffectsEnabled = soundEffects,
                                                    hapticsEnabled = hapticsEnabled,
                                                    sfxPack = sfxPack,
                                                    callRingtoneUri = callRingtoneUri,
                                                    notificationSoundUri = notifSoundUri,
                                                    showBloomCompanion = showBloom,
                                                    use24HourTime = use24HourTime,
                                                    showPetCompanion = showPet,
                                                    screenTapEffectsEnabled = tapEffects,
                                                    myBirthdayIso = myBirthdayIso,
                                                    partnerBirthdayIso = partnerBirthdayIso,
                                                )
                                                repository.saveBirthdays(myBirthdayIso = myBirthdayIso, partnerBirthdayIso = partnerBirthdayIso)
                                                com.loveconnect.app.widget.LovePictureWidget.refreshAll(context)
                                            }
                                            SettingsModule.CALLS_AUDIO -> {
                                                val c = callsDraft
                                                repository.prefs.updateProfile {
                                                    it.copy(
                                                        callNoiseCancellationLevel = c.noiseCancellationLevel,
                                                        callVoiceClarityEnabled = c.voiceClarityEnabled,
                                                        callVoiceClarityBoost = c.voiceClarityBoost,
                                                        callHdVideoEnabled = c.hdVideoEnabled,
                                                        callAutoFadeUi = c.autoFadeUi,
                                                    )
                                                }
                                                repository.syncCallSettingsToEngine()
                                            }
                                            SettingsModule.NOTIFICATIONS -> {
                                                repository.sfx.soundPack = sfxPack
                                                repository.sfx.enabled = soundEffects
                                                repository.haptics.enabled = hapticsEnabled
                                                repository.prefs.updateProfile {
                                                    it.copy(
                                                        callRingtoneUri = callRingtoneUri,
                                                        notificationSoundUri = notifSoundUri,
                                                        sfxPack = sfxPack,
                                                        soundEffectsEnabled = soundEffects,
                                                        hapticsEnabled = hapticsEnabled,
                                                        screenTapEffectsEnabled = tapEffects,
                                                    )
                                                }
                                            }
                                            SettingsModule.PRIVACY_LOCATION -> {
                                                persistInstantSettings(null)
                                            }
                                            SettingsModule.CLOUD_CALENDAR -> {
                                                val clean = partnerEmail.trim()
                                                repository.prefs.updateProfile {
                                                    it.copy(
                                                        partnerGoogleEmail = clean,
                                                        dailyAutoBackupEnabled = dailyAutoBackup,
                                                        backupWifiOnly = backupWifiOnly,
                                                    )
                                                }
                                                if (profile.driveConnected && clean.isNotBlank()) {
                                                    val tok = GoogleDriveAuthHelper.tryGetSilentAccessToken(context)
                                                    if (!tok.isNullOrBlank()) {
                                                        repository.connectGoogleDriveVault(tok, clean)
                                                    }
                                                }
                                                DailyBackupAndPruneWorker.schedule(context, enabled = dailyAutoBackup, wifiOnly = backupWifiOnly)
                                            }
                                            else -> Unit
                                        }
                                        editingModule = false
                                        repository.showTopToast("Saved ${savedMod.title}")
                                    }
                                },
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.surfaceSecondary)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R12))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "View mode · Tap Edit above to make changes",
                            style = LoveTheme.type.caption4,
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            // Consolidated Module Menu Hub (Clean navigation between organized Settings modules)
            if (activeModule == SettingsModule.HUB) {
                Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                    SettingsModule.entries.filter { it != SettingsModule.HUB }.forEach { mod ->
                        LoveCard(
                            outerRadius = LoveRadius.R24,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                tapFeedback()
                                editingModule = false
                                activeModule = mod
                                scope.launch { scrollState.scrollTo(0) }
                            },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(LoveRadius.R12))
                                        .background(colors.surfaceAccentSubtle),
                                ) {
                                    LoveIcon(iconRes = mod.iconRes, contentDescription = null, tint = colors.textAccent, size = 22.dp)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = mod.title, style = LoveTheme.type.title3, color = colors.textPrimary)
                                    Text(text = mod.subtitle, style = LoveTheme.type.caption4, color = colors.textSecondary)
                                }
                                LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = null, tint = colors.iconSubtle, size = 18.dp)
                            }
                        }
                    }
                }
            }

            // Module: FULL Embedded Theme Studio
            if (activeModule == SettingsModule.THEME_STUDIO) {
                com.loveconnect.app.feature.theme_studio.ThemeStudioScreen(
                    repository = repository,
                    embedded = true,
                    isEditing = editingModule,
                    draftSpec = draftThemeSpec,
                    onDraftSpecChange = { draftThemeSpec = it },
                    onWallpaperStaged = { blobId -> stagedWallpaperBlobIds = stagedWallpaperBlobIds + blobId },
                    onBack = { activeModule = SettingsModule.HUB },
                )
            }

            // Module: Living Garden (12 themes) & 4x2 Widget Customizer
            if (activeModule == SettingsModule.GARDEN_WIDGETS) {
                AppearanceGardenAndWidgetSettingsCard(
                    repository = repository,
                    isEditing = editingModule,
                    draft = gardenDraft,
                    onDraftChange = { gardenDraft = it },
                    modifier = Modifier.onGloballyPositioned { sectionY["appearance"] = it.positionInParent().y.toInt() },
                )
            }

            // Module: Calls & Audio Studio (Krisp NC, Voice Clarity, 1080p HD, Auto-fade HUD)
            if (activeModule == SettingsModule.CALLS_AUDIO) {
                CallsAudioStudioSettingsCard(
                    isEditing = editingModule,
                    draft = callsDraft,
                    onDraftChange = { callsDraft = it },
                    modifier = Modifier.onGloballyPositioned { sectionY["calls"] = it.positionInParent().y.toInt() },
                )
            }

            // Module: Notifications, Priority Readiness & Sounds
            if (activeModule == SettingsModule.NOTIFICATIONS) {
                PriorityNotificationsHubCard(
                    repository = repository,
                    profile = profile,
                    modifier = Modifier.onGloballyPositioned { sectionY["priority"] = it.positionInParent().y.toInt() },
                )
            }

            // Module: Cloud Drive, Google Calendar & Backups
            if (activeModule == SettingsModule.CLOUD_CALENDAR) {
                GoogleCalendarSyncSettingsCard(
                    repository = repository,
                    profile = profile,
                )
            }

            if (activeModule == SettingsModule.PROFILE) {
            // 1. Couple Profile & Live-Synced Portraits (View mode + inline Edit & Save!)
            LoveCard(
                outerRadius = LoveRadius.R24,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { sectionY["profile"] = it.positionInParent().y.toInt() },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.Users, contentDescription = null, tint = colors.textAccent, size = 20.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(text = "Profile & dates", style = LoveTheme.type.title2, color = colors.textPrimary)
                    }
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                Text(
                    text = "Your photo syncs automatically to Home, Chat, and your Atlas map pin.",
                    style = LoveTheme.type.caption5,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AvatarPickerTile(
                        label = myName.ifBlank { "You" },
                        avatarPath = profile.myAvatarPath,
                        onPick = {
                            tapFeedback()
                            if (editingModule) {
                                myAvatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            } else {
                                repository.showTopToast("Tap Edit above to change photos")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    AvatarPickerTile(
                        label = partnerName.ifBlank { "Partner" },
                        avatarPath = profile.partnerAvatarPath,
                        onPick = {
                            tapFeedback()
                            if (editingModule) {
                                partnerAvatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            } else {
                                repository.showTopToast("Tap Edit above to change photos")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (!editingModule) {
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    Text(
                        text = "${myName.ifBlank { "You" }} & ${partnerName.ifBlank { "Partner" }} · Anniversary: $startDateIso",
                        style = LoveTheme.type.body6,
                        color = colors.textPrimary,
                    )
                    val bdaySummary = buildString {
                        if (myBirthdayIso.isNotBlank()) append("Your birthday: $myBirthdayIso")
                        if (partnerBirthdayIso.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append("${partnerName.ifBlank { "Partner" }}: $partnerBirthdayIso")
                        }
                    }
                    if (bdaySummary.isNotBlank()) {
                        Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                        Text(text = bdaySummary, style = LoveTheme.type.caption5, color = colors.textSecondary)
                    }
                }

                AnimatedVisibility(visible = editingModule) {
                    Column {
                        Spacer(modifier = Modifier.height(LoveSpacing.Space200))
                        Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100)) {
                            OutlinedTextField(
                                value = myName,
                                onValueChange = { myName = it },
                                label = { Text("Your name") },
                                singleLine = true,
                                shape = RoundedCornerShape(LoveRadius.R16),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = partnerName,
                                onValueChange = { partnerName = it },
                                label = { Text("Partner's name") },
                                singleLine = true,
                                shape = RoundedCornerShape(LoveRadius.R16),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        LoveDatePickerField(
                            label = "Anniversary start date",
                            dateIso = startDateIso,
                            onDateSelected = { startDateIso = it },
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        Text(text = "Birthdays (auto-added to calendar)", style = LoveTheme.type.title4, color = colors.textPrimary)
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                        LoveDatePickerField(
                            label = "${myName.ifBlank { "Your" }}'s birthday",
                            dateIso = myBirthdayIso,
                            emptyPlaceholder = "Tap to set your birthday",
                            defaultPickerDate = LocalDate.of(2000, 1, 1),
                            onDateSelected = { picked -> myBirthdayIso = picked },
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                        LoveDatePickerField(
                            label = "${partnerName.ifBlank { "Partner" }}'s birthday",
                            dateIso = partnerBirthdayIso,
                            emptyPlaceholder = "Tap to set partner's birthday",
                            defaultPickerDate = LocalDate.of(2000, 1, 1),
                            onDateSelected = { picked -> partnerBirthdayIso = picked },
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        Text(text = "Month-end monthsary rule", style = LoveTheme.type.title4, color = colors.textPrimary)
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                        Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                            LoveButton(
                                text = "Last day",
                                variant = if (monthEndPolicy == MonthEndPolicy.LAST_DAY_OF_MONTH) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                                onClick = { monthEndPolicy = MonthEndPolicy.LAST_DAY_OF_MONTH },
                                modifier = Modifier.weight(1f),
                            )
                            LoveButton(
                                text = "1st of next",
                                variant = if (monthEndPolicy == MonthEndPolicy.FIRST_OF_NEXT_MONTH) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                                onClick = { monthEndPolicy = MonthEndPolicy.FIRST_OF_NEXT_MONTH },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                Text(text = "Time format", style = LoveTheme.type.title4, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                LoveSegmentedControl(
                    options = listOf(
                        Triple(false, "12-hour (AM/PM)", LoveIcons.Clock),
                        Triple(true, "24-hour", LoveIcons.Clock),
                    ),
                    selected = use24HourTime,
                    enabled = editingModule,
                    onSelect = { is24 -> use24HourTime = is24 },
                )
            }

            }

            if (activeModule == SettingsModule.NOTIFICATIONS) {
            // 2. Sounds, Call Ringtone, Notification Tone & Haptics Customization (Auto-saves immediately)
            LoveCard(
                outerRadius = LoveRadius.R24,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { sectionY["audio"] = it.positionInParent().y.toInt() },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LoveIcon(iconRes = LoveIcons.MusicNotes, contentDescription = null, tint = colors.textAccent, size = 20.dp)
                    Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                    Text(text = "Sounds, ringtone & haptics", style = LoveTheme.type.title2, color = colors.textPrimary)
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                SettingsPickerRow(
                    title = "Call ringtone",
                    value = ringtoneTitle,
                    iconRes = LoveIcons.Phone,
                    enabled = editingModule,
                    onClick = {
                        tapFeedback()
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose Love Connect call ringtone")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            if (callRingtoneUri.isNotBlank()) {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(callRingtoneUri))
                            }
                        }
                        runCatching { ringtonePicker.launch(intent) }
                    },
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                SettingsPickerRow(
                    title = "Notification sound",
                    value = notifSoundTitle,
                    iconRes = LoveIcons.Bell,
                    enabled = editingModule,
                    onClick = {
                        tapFeedback()
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose notification tone")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                            if (notifSoundUri.isNotBlank()) {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(notifSoundUri))
                            }
                        }
                        runCatching { notifSoundPicker.launch(intent) }
                    },
                )

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                Text(text = "Button & app sound pack", style = LoveTheme.type.title4, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                ) {
                    SfxSoundPack.entries.forEach { pack ->
                        LoveSelectChip(
                            label = pack.label,
                            iconRes = if (pack == SfxSoundPack.SILENT) LoveIcons.SpeakerSlash else LoveIcons.MusicNotes,
                            selected = sfxPack == pack,
                            enabled = editingModule,
                            onClick = {
                                sfxPack = pack
                                soundEffects = pack != SfxSoundPack.SILENT
                                if (soundEffects) repository.sfx.playPackPreview(pack)
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                SettingsToggleRow(
                    title = "Haptic feedback on taps",
                    subtitle = "Gentle tactile click on every button, wheel, and poke.",
                    checked = hapticsEnabled,
                    enabled = editingModule,
                    onCheckedChange = {
                        hapticsEnabled = it
                        if (it) repository.haptics.tick()
                    },
                )
                SettingsToggleRow(
                    title = "Sound effects (SFX)",
                    subtitle = "Play custom tap chimes, pops, heartbeats, dog barks, and shutter clicks.",
                    checked = soundEffects,
                    enabled = editingModule,
                    onCheckedChange = {
                        soundEffects = it
                        if (it) repository.sfx.playPackPreview(sfxPack)
                    },
                )
                if (soundEffects && repository.sfx.isDeviceAudioMuted()) {
                    Text(
                        text = "Tip: Your phone's Media & Ring volumes are both muted. Turn either one up to hear your custom sound pack.",
                        style = LoveTheme.type.caption5,
                        color = colors.warning,
                        modifier = Modifier.padding(bottom = LoveSpacing.Space50),
                    )
                }
                SettingsToggleRow(
                    title = "Tap sparkle effects everywhere",
                    subtitle = "Show floating mini hearts and sparkles whenever you tap anywhere on screen.",
                    checked = tapEffects,
                    enabled = editingModule,
                    onCheckedChange = { tapEffects = it },
                )
            }

            }

            if (activeModule == SettingsModule.CLOUD_CALENDAR) {
            // 3. Phone Readiness & Cloud Drive + Daily Auto-Backup
            LoveCard(
                outerRadius = LoveRadius.R24,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { sectionY["cloud"] = it.positionInParent().y.toInt() },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.CloudCheck, contentDescription = null, tint = colors.textAccent, size = 20.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(text = "Cloud Drive & backup", style = LoveTheme.type.title2, color = colors.textPrimary)
                    }
                    LoveStatusPill(
                        label = if (profile.driveConnected) "Connected" else "Not connected",
                        iconRes = LoveIcons.CloudCheck,
                        tone = if (profile.driveConnected) colors.success else colors.warning,
                    )
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                ReadinessActionRow(
                    title = "Notifications (calls, notes, chats, pills)",
                    statusLabel = if (hasNotifPerm) "Active" else "Enable",
                    ready = hasNotifPerm,
                    onClick = {
                        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                ReadinessActionRow(
                    title = "Live & background GPS",
                    statusLabel = when {
                        hasFineGps && hasBgGps -> "Always on"
                        hasFineGps -> "Allow always"
                        else -> "Enable GPS"
                    },
                    ready = hasFineGps && hasBgGps,
                    onClick = {
                        if (!hasFineGps) {
                            fineGpsLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasBgGps) {
                            bgGpsLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        }
                    },
                )
                ReadinessActionRow(
                    title = "Keep calls & GPS awake (battery)",
                    statusLabel = if (batteryUnrestricted) "Unrestricted" else "Optimize",
                    ready = batteryUnrestricted,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    },
                                )
                            }
                        }
                    },
                )

                val totalMedia = vaultItems.count { it.albumName != LoveRepository.VIEW_ONCE_ALBUM_SENTINEL }
                val backedUpMedia = vaultItems.count { it.albumName != LoveRepository.VIEW_ONCE_ALBUM_SENTINEL && !it.driveFileId.isNullOrBlank() }
                val lastBackupStr = if (profile.lastCloudBackupEpochMs > 0L) {
                    SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(profile.lastCloudBackupEpochMs))
                } else {
                    "Not backed up yet"
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                Text(
                    text = "Last full backup: $lastBackupStr · $backedUpMedia of $totalMedia media synced",
                    style = LoveTheme.type.caption5,
                    color = colors.textSecondary,
                )

                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                OutlinedTextField(
                    value = partnerEmail,
                    onValueChange = { partnerEmail = it },
                    enabled = editingModule,
                    label = { Text("Partner Gmail (shared Cloud Drive)") },
                    singleLine = true,
                    shape = RoundedCornerShape(LoveRadius.R16),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                LoveButton(
                    text = if (profile.driveConnected) "Sync to Cloud Drive" else "Connect Cloud Drive",
                    leadingIcon = LoveIcons.CloudCheck,
                    variant = if (profile.driveConnected) LoveButtonVariant.Secondary else LoveButtonVariant.Primary,
                    onClick = {
                        scope.launch {
                            when (val res = GoogleDriveAuthHelper.authorize(context)) {
                                is DriveAuthResult.Authorized -> {
                                    repository.connectGoogleDriveVault(res.accessToken, partnerEmail)
                                        .onSuccess {
                                            val syncRes = repository.syncAllPendingVaultItemsToDrive(res.accessToken).getOrNull()
                                            val msg = when {
                                                syncRes == null -> "Cloud Drive synced!"
                                                syncRes.second == 0 && syncRes.first > 0 -> "Backed up ${syncRes.first} remaining to Cloud Drive!"
                                                syncRes.second == 0 -> "All Vault items backed up on Cloud Drive!"
                                                else -> "Backed up ${syncRes.first} (${syncRes.second} pending)"
                                            }
                                            repository.showTopToast(msg)
                                        }
                                        .onFailure { repository.showTopToast(it.message ?: "Drive error", isError = true) }
                                }
                                is DriveAuthResult.NeedsConsent -> {
                                    driveConsentLauncher.launch(
                                        IntentSenderRequest.Builder(res.pendingIntent.intentSender).build(),
                                    )
                                }
                                is DriveAuthResult.Failed -> repository.showTopToast(res.message, isError = true)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                    LoveButton(
                        text = if (isBackingUpNow) "Backing up..." else "Back up now",
                        enabled = !isBackingUpNow && !isRestoringNow,
                        variant = LoveButtonVariant.Secondary,
                        onClick = {
                            isBackingUpNow = true
                            scope.launch {
                                repository.createAndUploadCloudBackup(runPruneAfter = true)
                                    .onSuccess { r ->
                                        repository.showTopToast("Backup saved! (${r.prunedMediaBlobs} old blobs cleaned)")
                                    }
                                    .onFailure { repository.showTopToast(it.message ?: "Backup failed", isError = true) }
                                isBackingUpNow = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    LoveButton(
                        text = if (isRestoringNow) "Restoring..." else "Restore",
                        enabled = !isBackingUpNow && !isRestoringNow,
                        variant = LoveButtonVariant.Secondary,
                        onClick = {
                            isRestoringNow = true
                            scope.launch {
                                repository.restoreFromCloudBackup()
                                    .onSuccess { r ->
                                        repository.showTopToast("Restored ${r.messagesRestored} chats, ${r.notesRestored} notes & ${r.vaultItemsRestored} media")
                                    }
                                    .onFailure { repository.showTopToast(it.message ?: "Restore failed", isError = true) }
                                isRestoringNow = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                SettingsToggleRow(
                    title = "Daily auto-backup & Firebase cleanup",
                    subtitle = "Snapshots chats, notes, cycle, calendar & media daily, then prunes old relay cache.",
                    checked = dailyAutoBackup,
                    enabled = editingModule,
                    onCheckedChange = { enabled -> dailyAutoBackup = enabled },
                )
                SettingsToggleRow(
                    title = "Back up on Wi-Fi only",
                    subtitle = "Wait for Wi-Fi before uploading daily full-device snapshots.",
                    checked = backupWifiOnly,
                    enabled = editingModule,
                    onCheckedChange = { wifiOnly -> backupWifiOnly = wifiOnly },
                )
            }

            }

            if (activeModule == SettingsModule.PRIVACY_LOCATION) {
            // 4. GPS Surprise Pause Auto-Resume Timer
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LoveIcon(iconRes = LoveIcons.Clock, contentDescription = null, tint = colors.textAccent, size = 18.dp)
                    Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                    Text(text = "GPS Pause auto-resume", style = LoveTheme.type.title2, color = colors.textPrimary)
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                Text(
                    text = "Resumes live sharing automatically after this timer when you pause GPS for a surprise.",
                    style = LoveTheme.type.body6,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                ) {
                    GpsPausePreset.entries.forEach { preset ->
                        LoveSelectChip(
                            label = preset.label,
                            selected = defaultPauseMin == preset.minutes,
                            enabled = editingModule,
                            onClick = { defaultPauseMin = preset.minutes },
                        )
                    }
                }
            }

            // 5. Privacy, Atmosphere & Fun Touches (Auto-saves immediately)
            LoveCard(
                outerRadius = LoveRadius.R24,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { sectionY["privacy"] = it.positionInParent().y.toInt() },
            ) {
                Text(text = "Privacy & atmosphere", style = LoveTheme.type.title2, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                SettingsToggleRow(
                    title = "Show growing couple dog overlay",
                    subtitle = "Floating puppy companion across all pages that talks, grows daily, and plays tricks.",
                    checked = showPet,
                    enabled = editingModule,
                    onCheckedChange = { showPet = it },
                )
                SettingsToggleRow(
                    title = "Show Shared Bloom on Us",
                    subtitle = "Gentle living plant on your home screen that grows with your daily moments.",
                    checked = showBloom,
                    enabled = editingModule,
                    onCheckedChange = { showBloom = it },
                )
                SettingsToggleRow(
                    title = "Lock our Private Vault",
                    subtitle = "Require fingerprint or face unlock before opening your private gallery.",
                    checked = vaultBio,
                    enabled = editingModule,
                    onCheckedChange = { wantEnabled ->
                        if (wantEnabled) {
                            vaultBio = true
                        } else {
                            BiometricAuthHelper.authenticate(
                                context = context,
                                title = "Confirm unlocking Vault",
                                subtitle = "Verify your identity before changing Vault lock",
                            ) { outcome, _ ->
                                if (outcome == BiometricOutcome.AUTHENTICATED || outcome == BiometricOutcome.NO_CREDENTIAL_ENROLLED) {
                                    vaultBio = false
                                } else {
                                    vaultBio = true
                                    repository.showTopToast("Verification needed to disable lock", isError = true)
                                }
                            }
                        }
                    },
                )
                SettingsToggleRow(
                    title = "Hide screenshots in Vault",
                    subtitle = "Prevent screenshots and app-switcher thumbnails inside Vault.",
                    checked = flagSecure,
                    enabled = editingModule,
                    onCheckedChange = { flagSecure = it },
                )
                SettingsToggleRow(
                    title = "Discreet lockscreen previews",
                    subtitle = "Hide message & note previews on your lockscreen.",
                    checked = discreetNotifs,
                    enabled = editingModule,
                    onCheckedChange = { discreetNotifs = it },
                )
                SettingsToggleRow(
                    title = "Quiet hours (${LoveTimeFormatter.quietHoursWindow(use24HourTime)})",
                    subtitle = "Soften non-urgent alerts overnight while keeping calls reachable.",
                    checked = quietHours,
                    enabled = editingModule,
                    onCheckedChange = { quietHours = it },
                )
                SettingsToggleRow(
                    title = "Subtle paper texture",
                    subtitle = "Soft tactile grain across app backgrounds.",
                    checked = paperGrain,
                    enabled = editingModule,
                    onCheckedChange = { paperGrain = it },
                )
            }

            }

            if (activeModule == SettingsModule.CLOUD_CALENDAR) {
            // 6. Storage & Cache Manager
            LoveCard(
                outerRadius = LoveRadius.R24,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { sectionY["storage"] = it.positionInParent().y.toInt() },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LoveIcon(iconRes = LoveIcons.Trash, contentDescription = null, tint = colors.textAccent, size = 20.dp)
                    Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                    Text(text = "Storage & cache", style = LoveTheme.type.title2, color = colors.textPrimary)
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                Text(
                    text = "Encrypted Vault & chats: ${VaultStorageCalculator.formatBytes(storageUsage.first)} · Temp cache: ${VaultStorageCalculator.formatBytes(storageUsage.second)}",
                    style = LoveTheme.type.caption4,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                LoveButton(
                    text = "Clear temp cache",
                    leadingIcon = LoveIcons.Trash,
                    variant = LoveButtonVariant.Secondary,
                    onClick = { confirmClearCache = true },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (confirmClearCache) {
                    com.loveconnect.core.designsystem.components.LoveConfirmDeleteDialog(
                        title = "Clear temp cache?",
                        message = "Temporary preview files will be removed. Your encrypted Vault and messages stay safe.",
                        confirmLabel = "Clear",
                        onConfirm = {
                            confirmClearCache = false
                            scope.launch {
                                val freed = withContext(Dispatchers.IO) { repository.clearTempCache() }
                                storageUsage = withContext(Dispatchers.IO) { repository.calculateLocalStorageUsage() }
                                repository.showTopToast("Cleared ${VaultStorageCalculator.formatBytes(freed)} temp cache")
                            }
                        },
                        onDismiss = { confirmClearCache = false },
                    )
                }
            }

            }

            if (activeModule == SettingsModule.APP_UPDATES) {
            // 7. Automatic In-App Updates Card
            LoveCard(
                outerRadius = LoveRadius.R24,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { sectionY["updates"] = it.positionInParent().y.toInt() },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.Download, contentDescription = null, tint = colors.textAccent, size = 20.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(text = "App updates", style = LoveTheme.type.title2, color = colors.textPrimary)
                    }
                    LoveStatusPill(
                        label = "v${appUpdateManager.currentVersionName}",
                        iconRes = LoveIcons.CheckCircle,
                        tone = colors.textAccent,
                    )
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                Text(
                    text = "Love Connect checks GitHub Releases automatically on launch and every 12 hours, verifies every download with SHA-256, and upgrades in place without losing chats or gallery items.",
                    style = LoveTheme.type.caption5,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                ReadinessActionRow(
                    title = "Allow 1-tap in-app installs",
                    statusLabel = if (canInstallApks) "Allowed" else "Allow once",
                    ready = canInstallApks,
                    onClick = { appUpdateManager.openUnknownSourcesSettings() },
                )

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                when (val st = updateState) {
                    is AppUpdateUiState.Checking -> {
                        Text(text = "Checking for new version…", style = LoveTheme.type.body5, color = colors.textAccent)
                    }
                    is AppUpdateUiState.UpToDate -> {
                        LoveStatusPill(
                            label = "You're up to date (build ${appUpdateManager.currentVersionCode})",
                            iconRes = LoveIcons.CheckCircle,
                            tone = colors.success,
                        )
                    }
                    is AppUpdateUiState.Available -> {
                        var pendingDriveRel by remember { mutableStateOf<com.loveconnect.core.network.update.AppUpdateRelease?>(null) }
                        val settingsUpdateDriveLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.StartIntentSenderForResult(),
                        ) { res ->
                            val rel = pendingDriveRel
                            pendingDriveRel = null
                            if (rel != null && res.resultCode == Activity.RESULT_OK) {
                                val tok = GoogleDriveAuthHelper.extractTokenFromConsentResult(context, res.data)
                                appUpdateManager.startDownloadAndInstall(rel, driveAccessToken = tok, fromModal = false)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                            Text(
                                text = "Version ${st.release.versionName} (build ${st.release.versionCode}) available",
                                style = LoveTheme.type.title4,
                                color = colors.textAccent,
                            )
                            if (st.release.releaseNotes.isNotBlank()) {
                                Text(text = st.release.releaseNotes, style = LoveTheme.type.body6, color = colors.textSecondary)
                            }
                            LoveButton(
                                text = "Download & install ${st.release.versionName}",
                                leadingIcon = LoveIcons.Download,
                                onClick = {
                                    scope.launch {
                                        if (st.release.apkUrl.isBlank() && st.release.driveFileId.isNotBlank()) {
                                            when (val auth = GoogleDriveAuthHelper.authorize(context)) {
                                                is DriveAuthResult.Authorized -> appUpdateManager.startDownloadAndInstall(st.release, driveAccessToken = auth.accessToken, fromModal = false)
                                                is DriveAuthResult.NeedsConsent -> {
                                                    pendingDriveRel = st.release
                                                    settingsUpdateDriveLauncher.launch(IntentSenderRequest.Builder(auth.pendingIntent.intentSender).build())
                                                }
                                                is DriveAuthResult.Failed -> repository.showTopToast(auth.message, isError = true)
                                            }
                                        } else {
                                            appUpdateManager.startDownloadAndInstall(st.release, fromModal = false)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    is AppUpdateUiState.Downloading -> {
                        val pct = (st.progress * 100f).toInt().coerceIn(0, 100)
                        Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space50)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(colors.surfaceSecondary),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(st.progress.coerceIn(0.03f, 1f))
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(LoveRadius.Full))
                                        .background(colors.actionPrimary),
                                )
                            }
                            Text(
                                text = "Downloading ${st.release.versionName}… $pct%",
                                style = LoveTheme.type.monoCaption,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    is AppUpdateUiState.ReadyToInstall -> {
                        LoveButton(
                            text = if (canInstallApks) "Install ${st.release.versionName} now" else "Allow installs & upgrade",
                            leadingIcon = LoveIcons.Download,
                            onClick = { appUpdateManager.launchApkInstaller(st.apkFile, st.release.sha256) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is AppUpdateUiState.Error -> {
                        Text(text = st.message, style = LoveTheme.type.caption4, color = colors.error)
                    }
                    AppUpdateUiState.Idle -> Unit
                }

                if (updateState !is AppUpdateUiState.Downloading) {
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    LoveButton(
                        text = if (updateState is AppUpdateUiState.Checking) "Checking..." else "Check for updates",
                        leadingIcon = LoveIcons.Sparkle,
                        variant = LoveButtonVariant.Secondary,
                        enabled = updateState !is AppUpdateUiState.Checking,
                        onClick = { appUpdateManager.checkForUpdates(silent = false) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            }

            if (activeModule == SettingsModule.PROFILE) {
                // 8. Account & Pairing Info Card (replaces old buried bottom Save button)
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.ShieldCheck, contentDescription = null, tint = colors.textAccent, size = 20.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(text = "Account & pairing", style = LoveTheme.type.title2, color = colors.textPrimary)
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    val signedInEmail = remember {
                        runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email }.getOrNull().orEmpty()
                    }
                    if (signedInEmail.isNotBlank()) {
                        Text(text = "Signed in: $signedInEmail", style = LoveTheme.type.caption4, color = colors.textSecondary)
                    }
                    Text(
                        text = "Partner: ${profile.partnerName}${profile.partnerGoogleEmail.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}",
                        style = LoveTheme.type.caption4,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = "Version: ${appUpdateManager.currentVersionName} (${appUpdateManager.currentVersionCode})",
                        style = LoveTheme.type.caption5,
                        color = colors.textTertiary,
                    )
                    if (profile.coupleId.isNotBlank()) {
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        LoveButton(
                            text = "Copy pairing code",
                            leadingIcon = LoveIcons.Copy,
                            variant = LoveButtonVariant.Secondary,
                            onClick = {
                                clipboard.setText(AnnotatedString(profile.coupleId))
                                repository.showTopToast("Pairing code copied")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            }
        }
    }

@Composable
private fun SettingsPickerRow(
    title: String,
    value: String,
    iconRes: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.72f }
            .clip(RoundedCornerShape(LoveRadius.R16))
            .background(colors.surfaceSecondary)
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            LoveIcon(iconRes = iconRes, contentDescription = null, tint = colors.textAccent, size = 18.dp)
            Spacer(modifier = Modifier.width(LoveSpacing.Space100))
            Column {
                Text(text = title, style = LoveTheme.type.title4, color = colors.textPrimary)
                Text(text = value, style = LoveTheme.type.caption5, color = colors.textSecondary)
            }
        }
        LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = "Pick", tint = colors.iconSubtle, size = 16.dp)
    }
}

@Composable
private fun AvatarPickerTile(
    label: String,
    avatarPath: String,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    var bmp by remember(avatarPath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(avatarPath) {
        bmp = if (avatarPath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val f = File(avatarPath)
                if (f.exists()) runCatching { BitmapFactory.decodeFile(avatarPath)?.asImageBitmap() }.getOrNull() else null
            }
        } else null
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(LoveRadius.R16))
            .background(colors.surfaceSecondary)
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
            .clickable { onPick() }
            .padding(LoveSpacing.Space100),
    ) {
        val resolvedBmp = bmp
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.surfacePrimary)
                .border(2.dp, colors.actionPrimary, CircleShape),
        ) {
            if (resolvedBmp != null) {
                Image(bitmap = resolvedBmp, contentDescription = "$label portrait", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(text = label.take(1).uppercase(), style = LoveTheme.type.title2, color = colors.textAccent)
            }
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
        Text(text = label, style = LoveTheme.type.caption4, color = colors.textPrimary)
        Text(text = "Tap to set photo", style = LoveTheme.type.caption5, color = colors.textSecondary)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LoveTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.72f }
            .padding(vertical = LoveSpacing.Space75),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = LoveTheme.type.title4, color = colors.textPrimary)
            Text(text = subtitle, style = LoveTheme.type.caption5, color = colors.textSecondary)
        }
        Spacer(modifier = Modifier.width(LoveSpacing.Space100))
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ReadinessActionRow(
    title: String,
    statusLabel: String,
    ready: Boolean,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = LoveSpacing.Space50),
    ) {
        Text(
            text = title,
            style = LoveTheme.type.body5,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
        LoveStatusPill(
            label = statusLabel,
            iconRes = if (ready) LoveIcons.CheckCircle else LoveIcons.Clock,
            tone = if (ready) colors.success else colors.warning,
            modifier = Modifier
                .defaultMinSize(minHeight = LoveSpacing.MinTouchTarget)
                .clickable(enabled = !ready || statusLabel == "Optimize") { onClick() },
        )
    }
}

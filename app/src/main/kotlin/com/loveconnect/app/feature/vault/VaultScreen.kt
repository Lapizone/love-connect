package com.loveconnect.app.feature.vault

import android.app.Activity
import android.graphics.BitmapFactory
import android.app.DatePickerDialog
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.app.feature.camera.CollageStudioScreen
import com.loveconnect.app.feature.camera.PhotoEditorSurface
import com.loveconnect.core.common.model.PhotoFilterPreset
import com.loveconnect.app.util.BiometricAuthHelper
import com.loveconnect.app.util.BiometricOutcome
import com.loveconnect.app.util.DriveAuthResult
import com.loveconnect.app.util.GoogleDriveAuthHelper
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.model.VaultScope
import com.loveconnect.core.common.storage.VaultStorageCalculator
import com.loveconnect.core.common.storage.VaultStorageItemSnapshot
import com.loveconnect.core.common.storage.VaultStorageSummary
import com.loveconnect.core.crypto.TinkStreamingAeadDataSource
import com.loveconnect.core.database.entity.VaultItemEntity
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveConfirmDeleteDialog
import com.loveconnect.core.designsystem.components.LoveEmptyState
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class VaultDateFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    SEVEN_DAYS("7 days"),
    THIS_MONTH("Month"),
    CUSTOM("Pick date"),
}

/**
 * Private & Shared Encrypted Media Vault:
 *  - Completely hidden from Android device Gallery & Google Photos (`context.filesDir/vault_blobs/` + `.nomedia`)
 *  - Encrypted at rest with Google Tink StreamingAead AES-256-GCM-HKDF (1 MB chunks)
 *  - Photos decode exclusively in RAM; videos stream via Media3 ExoPlayer `TinkStreamingAeadDataSource`
 *  - Plaintext ONLY reaches Device Gallery when the user explicitly taps "Download to device gallery"
 */
@Composable
fun VaultScreen(
    repository: LoveRepository,
    onSetFlagSecure: (Boolean) -> Unit,
    onOpenCamera: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allItems by repository.vaultAllFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = com.loveconnect.core.database.prefs.CoupleProfilePrefs())

    var selectedScope by remember { mutableStateOf(VaultScope.SHARED) }
    var activeViewerItem by remember { mutableStateOf<VaultItemEntity?>(null) }
    var gridColumns by remember { mutableStateOf(3) }
    var dateFilter by remember { mutableStateOf(VaultDateFilter.ALL) }
    var customEpochDay by remember { mutableStateOf<Long?>(null) }
    var editingVaultItem by remember { mutableStateOf<VaultItemEntity?>(null) }
    var editingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var collageSelectingMode by remember { mutableStateOf(false) }
    var selectedCollageIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var collageBitmaps by remember { mutableStateOf<List<Bitmap>?>(null) }
    var vaultUnlocked by remember { mutableStateOf(false) }
    var authErrorMsg by remember { mutableStateOf<String?>(null) }
    var authAttemptTrigger by remember { mutableStateOf(0) }
    var syncingPendingDrive by remember { mutableStateOf(false) }
    var pendingDeleteVaultItem by remember { mutableStateOf<VaultItemEntity?>(null) }
    var importProgressPct by remember { mutableStateOf<Float?>(null) }
    var importStatusLabel by remember { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Enforce FLAG_SECURE whenever Vault screen is open (blocks screenshots & Recents thumbnail leak)
    DisposableEffect(profile.flagSecureVault) {
        onSetFlagSecure(profile.flagSecureVault)
        onDispose { onSetFlagSecure(false) }
    }

    // Re-lock Vault automatically whenever app goes to background (ON_STOP)
    DisposableEffect(lifecycleOwner, profile.vaultBiometricLock) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && profile.vaultBiometricLock) {
                vaultUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Hardened Android BiometricPrompt gate (fails CLOSED on cancel/error/missing host; supports API 26-36)
    LaunchedEffect(profile.vaultBiometricLock, authAttemptTrigger) {
        if (!profile.vaultBiometricLock) {
            vaultUnlocked = true
            authErrorMsg = null
            return@LaunchedEffect
        }
        if (vaultUnlocked) return@LaunchedEffect
        authErrorMsg = null
        BiometricAuthHelper.authenticate(
            context = context,
            title = "Unlock Private Gallery",
            subtitle = "Verify to view your private couple photos & videos",
        ) { outcome, msg ->
            when (outcome) {
                BiometricOutcome.AUTHENTICATED -> {
                    vaultUnlocked = true
                    authErrorMsg = null
                }
                BiometricOutcome.NO_CREDENTIAL_ENROLLED -> {
                    vaultUnlocked = true
                    repository.showTopToast("Tip: Set a screen lock in Settings for gallery privacy")
                }
                BiometricOutcome.FAILED_OR_CANCELLED -> {
                    vaultUnlocked = false
                    authErrorMsg = msg ?: "Authentication cancelled. Tap Unlock to try again."
                }
            }
        }
    }

    val mediaImporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                importProgressPct = 0.25f
                importStatusLabel = "Encrypting & saving to Private gallery..."
                runCatching {
                    val saved = repository.importMediaToEncryptedVault(
                        sourceUri = uri,
                        scope = selectedScope,
                        albumName = when (selectedScope) {
                            VaultScope.SHARED -> "Our Gallery"
                            VaultScope.PRIVATE_MINE -> "My Private"
                            VaultScope.FOR_PARTNER -> "For You"
                        },
                    )
                    importProgressPct = 0.85f
                    importStatusLabel = if (saved.driveFileId != null) "Synced to Cloud Drive" else "Saved locally"
                    repository.showTopToast("Saved privately · Hidden from device gallery")
                }.onFailure {
                    repository.showTopToast("Import failed · Check media permissions", isError = true)
                }
                importProgressPct = null
                importStatusLabel = ""
            }
        }
    }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val token = GoogleDriveAuthHelper.extractTokenFromConsentResult(context, result.data)
            if (!token.isNullOrBlank()) {
                scope.launch {
                    syncingPendingDrive = true
                    repository.connectGoogleDriveVault(token)
                        .onSuccess {
                            val res = repository.syncAllPendingVaultItemsToDrive(token).getOrNull()
                            val msg = when {
                                res == null -> "Cloud Drive connected!"
                                res.second == 0 && res.first > 0 -> "Backed up ${res.first} item${if (res.first == 1) "" else "s"} to Cloud Drive!"
                                res.second == 0 -> "All Vault items are backed up on Cloud Drive!"
                                else -> "Backed up ${res.first} item${if (res.first == 1) "" else "s"} (${res.second} still pending)"
                            }
                            repository.showTopToast(msg)
                        }
                        .onFailure { repository.showTopToast("Drive setup failed: ${it.message}", isError = true) }
                    syncingPendingDrive = false
                }
            } else {
                repository.showTopToast("Google Drive consent succeeded, please retry", isError = true)
            }
        } else {
            repository.showTopToast("Google Drive consent cancelled")
        }
    }

    fun triggerDriveConnect() {
        scope.launch {
            syncingPendingDrive = true
            when (val res = GoogleDriveAuthHelper.authorize(context)) {
                is DriveAuthResult.Authorized -> {
                    repository.connectGoogleDriveVault(res.accessToken)
                        .onSuccess {
                            val syncRes = repository.syncAllPendingVaultItemsToDrive(res.accessToken).getOrNull()
                            val msg = when {
                                syncRes == null -> "Cloud Drive connected!"
                                syncRes.second == 0 && syncRes.first > 0 -> "Backed up ${syncRes.first} remaining to Cloud Drive!"
                                syncRes.second == 0 -> "All Vault items are backed up on Cloud Drive!"
                                else -> "Backed up ${syncRes.first} (${syncRes.second} still waiting on partner file)"
                            }
                            repository.showTopToast(msg)
                        }
                        .onFailure { repository.showTopToast("Drive error: ${it.message}", isError = true) }
                }
                is DriveAuthResult.NeedsConsent -> {
                    driveConsentLauncher.launch(IntentSenderRequest.Builder(res.pendingIntent.intentSender).build())
                }
                is DriveAuthResult.Failed -> {
                    repository.showTopToast(res.message, isError = true)
                }
            }
            syncingPendingDrive = false
        }
    }

    val nonViewOnceItems = remember(allItems) {
        allItems.filter { it.albumName != LoveRepository.VIEW_ONCE_ALBUM_SENTINEL }
    }
    var localDiskBytes by remember { mutableStateOf(0L) }
    LaunchedEffect(nonViewOnceItems) {
        val activePaths = nonViewOnceItems.mapNotNull { it.localEncryptedPath.takeIf { p -> p.isNotBlank() } }.toSet()
        localDiskBytes = repository.computeLocalVaultDiskBytes(activePaths)
    }
    val storageSummary = remember(nonViewOnceItems, localDiskBytes) {
        VaultStorageCalculator.summarize(
            items = nonViewOnceItems.map { item ->
                VaultStorageItemSnapshot(
                    scope = runCatching { VaultScope.valueOf(item.scope) }.getOrDefault(VaultScope.SHARED),
                    mimeType = item.mimeType,
                    sizeBytes = item.sizeBytes,
                    isCloudBacked = !item.driveFileId.isNullOrBlank(),
                )
            },
            localCacheBytes = localDiskBytes,
        )
    }
    val filtered = remember(nonViewOnceItems, selectedScope, dateFilter, customEpochDay) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        nonViewOnceItems.filter { item ->
            if (item.scope != selectedScope.name) return@filter false
            val itemDate = Instant.ofEpochMilli(item.createdAtEpochMs).atZone(zone).toLocalDate()
            when (dateFilter) {
                VaultDateFilter.ALL -> true
                VaultDateFilter.TODAY -> itemDate == today
                VaultDateFilter.SEVEN_DAYS -> !itemDate.isBefore(today.minusDays(6))
                VaultDateFilter.THIS_MONTH -> itemDate.year == today.year && itemDate.month == today.month
                VaultDateFilter.CUSTOM -> customEpochDay == null || itemDate.toEpochDay() == customEpochDay
            }
        }
    }

    // Best-effort silent backfill once on entering Vault (not keyed on unbackedCount so it never self-cancels mid-upload!)
    LaunchedEffect(vaultUnlocked, profile.driveConnected) {
        if (vaultUnlocked && profile.driveConnected) {
            syncingPendingDrive = true
            try {
                repository.syncAllPendingVaultItemsToDrive()
            } finally {
                syncingPendingDrive = false
            }
        }
    }

    LoveBackgroundCanvas(slot = SurfaceSlot.SPACE) {
        if (!vaultUnlocked) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(LoveSpacing.Space300),
            ) {
                LoveCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        LoveIcon(iconRes = LoveIcons.Fingerprint, contentDescription = null, tint = colors.textAccent, size = 36.dp)
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        Text(text = "Gallery locked", style = LoveTheme.type.title2, color = colors.textPrimary)
                        Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                        Text(
                            text = authErrorMsg ?: "Verify your fingerprint or device PIN to view private photos and videos.",
                            style = LoveTheme.type.body6,
                            color = colors.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space200))
                        Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                            LoveButton(
                                text = "Go back",
                                variant = LoveButtonVariant.Secondary,
                                onClick = onBack,
                                modifier = Modifier.weight(1f),
                            )
                            LoveButton(
                                text = "Unlock",
                                leadingIcon = LoveIcons.Fingerprint,
                                variant = LoveButtonVariant.Primary,
                                onClick = { authAttemptTrigger++ },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        } else if (collageBitmaps != null) {
            CollageStudioScreen(
                bitmaps = collageBitmaps!!,
                partnerName = profile.partnerName.ifBlank { "Partner" },
                allowChatSend = true,
                onConfirmSend = { jpegBytes, caption, overlayText, filter, sendToChat, sendToWidget, targetScope, viewOnce ->
                    repository.sendEditedPhoto(
                        renderedJpegBytes = jpegBytes,
                        scope = targetScope,
                        caption = caption.ifBlank { "Vault collage" },
                        overlayText = overlayText,
                        filterId = filter.id,
                        sendToChat = sendToChat,
                        sendToWidget = sendToWidget,
                        viewOnce = viewOnce,
                    )
                    collageBitmaps = null
                    collageSelectingMode = false
                    selectedCollageIds = emptyList()
                    repository.showTopToast("Collage saved to Private gallery")
                },
                onBack = { collageBitmaps = null },
            )
        } else if (editingVaultItem != null && editingBitmap != null) {
            PhotoEditorSurface(
                sourceBitmap = editingBitmap!!,
                partnerName = profile.partnerName.ifBlank { "Partner" },
                initialFilter = PhotoFilterPreset.NORMAL,
                defaultSendToChat = false,
                defaultSendToWidget = false,
                defaultViewOnce = false,
                onCancel = {
                    editingVaultItem = null
                    editingBitmap = null
                },
                onConfirmSend = { jpegBytes, caption, overlayText, filter, sendToChat, sendToWidget, targetScope, viewOnce ->
                    repository.sendEditedPhoto(
                        renderedJpegBytes = jpegBytes,
                        scope = targetScope,
                        caption = caption.ifBlank { editingVaultItem?.caption.orEmpty() },
                        overlayText = overlayText,
                        filterId = filter.id,
                        sendToChat = sendToChat,
                        sendToWidget = sendToWidget,
                        viewOnce = viewOnce,
                    )
                    editingVaultItem = null
                    editingBitmap = null
                    activeViewerItem = null
                    repository.showTopToast("Edited photo saved to Private gallery")
                },
            )
        } else if (activeViewerItem != null) {
            VaultMediaFullscreenViewer(
                item = activeViewerItem!!,
                repository = repository,
                onClose = { activeViewerItem = null },
                onEdit = { bmp ->
                    editingVaultItem = activeViewerItem
                    editingBitmap = bmp
                },
                onExport = {
                    val item = activeViewerItem!!
                    scope.launch {
                        runCatching {
                            repository.exportVaultItemToGallery(item)
                            repository.showTopToast("Saved to Pictures/LoveConnect")
                        }.onFailure {
                            repository.showTopToast("Export failed · Please try again", isError = true)
                        }
                    }
                },
                onDelete = {
                    pendingDeleteVaultItem = activeViewerItem
                },
            )
            val confirmDel = pendingDeleteVaultItem
            if (confirmDel != null) {
                LoveConfirmDeleteDialog(
                    title = "Delete from Private gallery?",
                    message = "This will remove the item from both phones and your private Vault.",
                    confirmLabel = "Delete",
                    onConfirm = {
                        pendingDeleteVaultItem = null
                        scope.launch {
                            repository.deleteVaultItem(confirmDel)
                            activeViewerItem = null
                            repository.showTopToast("Deleted from private gallery")
                        }
                    },
                    onDismiss = { pendingDeleteVaultItem = null },
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = LoveSpacing.Space200)
                    .padding(top = LoveSpacing.Space200, bottom = LoveSpacing.Space100),
                verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(colors.surfacePrimary)
                                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                                .clickable { onBack() },
                        ) {
                            LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Back")
                        }
                        Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                        Text(text = "Private gallery", style = LoveTheme.type.heading5, color = colors.textPrimary)
                    }
                    LoveStatusPill(
                        label = if (profile.driveConnected) "Cloud Drive" else "Connect Drive",
                        iconRes = LoveIcons.CloudCheck,
                        tone = if (profile.driveConnected) colors.success else colors.warning,
                        modifier = Modifier.clickable {
                            repository.sfx.playTap()
                            triggerDriveConnect()
                        },
                    )
                }

                // Vault Storage Usage Breakdown Card (all scopes + local cache + 5 TB Family Drive)
                VaultStorageSummaryCard(
                    summary = storageSummary,
                    driveConnected = profile.driveConnected,
                    syncingPending = syncingPendingDrive,
                    onSyncRemaining = { triggerDriveConnect() },
                )

                // 3 Vault Scope Tabs (Shared / My Private / For Partner)
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        VaultScope.SHARED to "Shared",
                        VaultScope.PRIVATE_MINE to "My private",
                        VaultScope.FOR_PARTNER to "For partner",
                    ).forEach { (vaultScope, label) ->
                        LoveButton(
                            text = label,
                            variant = if (selectedScope == vaultScope) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                            onClick = { selectedScope = vaultScope },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                    LoveButton(
                        text = "Take photo",
                        leadingIcon = LoveIcons.CameraPlus,
                        variant = LoveButtonVariant.Primary,
                        onClick = {
                            repository.sfx.playTap()
                            onOpenCamera()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    LoveButton(
                        text = "Import",
                        leadingIcon = LoveIcons.Images,
                        variant = LoveButtonVariant.Secondary,
                        onClick = {
                            repository.sfx.playTap()
                            mediaImporter.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Grid Density (3 / 5 / 2), Collage Studio & Date Filter Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(3, 5, 2).forEach { cols ->
                            val active = gridColumns == cols
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .background(if (active) colors.actionPrimary else colors.surfacePrimary)
                                    .border(1.dp, if (active) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                                    .clickable {
                                        repository.sfx.playTap()
                                        gridColumns = cols
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "${cols}x",
                                    style = LoveTheme.type.caption4,
                                    color = if (active) colors.textOnAction else colors.textPrimary,
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (collageSelectingMode) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .background(colors.surfacePrimary)
                                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                                    .clickable {
                                        collageSelectingMode = false
                                        selectedCollageIds = emptyList()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(text = "Cancel", style = LoveTheme.type.caption4, color = colors.textSecondary)
                            }
                            if (selectedCollageIds.size >= 2) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(LoveRadius.R12))
                                        .background(colors.actionPrimary)
                                        .clickable {
                                            val chosen = filtered.filter { it.id in selectedCollageIds }
                                            scope.launch {
                                                val decoded = chosen.mapNotNull { item ->
                                                    runCatching {
                                                        val bytes = repository.decryptVaultImageToRam(item)
                                                        repository.decodeScaledBitmapOffMain(bytes, maxDim = 1400)
                                                    }.getOrNull()
                                                }
                                                if (decoded.size >= 2) {
                                                    collageBitmaps = decoded
                                                } else {
                                                    repository.showTopToast("Could not load selected photos", isError = true)
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = "Make (${selectedCollageIds.size})",
                                        style = LoveTheme.type.caption4,
                                        color = colors.textOnAction,
                                    )
                                }
                            }
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .background(colors.surfacePrimary)
                                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                                    .clickable {
                                        repository.sfx.playTap()
                                        collageSelectingMode = true
                                        selectedCollageIds = emptyList()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(text = "Collage", style = LoveTheme.type.caption4, color = colors.textPrimary)
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    val customLabel = customEpochDay?.let {
                        LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("MMM d"))
                    }
                    VaultDateFilter.entries.forEach { f ->
                        val active = dateFilter == f
                        val chipText = if (f == VaultDateFilter.CUSTOM && customLabel != null && active) customLabel else f.label
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(if (active) colors.actionPrimary.copy(alpha = 0.18f) else colors.surfacePrimary)
                                .border(1.dp, if (active) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                                .clickable {
                                    repository.sfx.playTap()
                                    if (f == VaultDateFilter.CUSTOM) {
                                        val initDate = customEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
                                        DatePickerDialog(
                                            context,
                                            { _, year, month, day ->
                                                customEpochDay = LocalDate.of(year, month + 1, day).toEpochDay()
                                                dateFilter = VaultDateFilter.CUSTOM
                                            },
                                            initDate.year,
                                            initDate.monthValue - 1,
                                            initDate.dayOfMonth,
                                        ).show()
                                    } else {
                                        dateFilter = f
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = chipText,
                                style = LoveTheme.type.caption4,
                                color = if (active) colors.actionPrimary else colors.textSecondary,
                            )
                        }
                    }
                }

                if (importProgressPct != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.surfacePrimary)
                            .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R12))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(
                            progress = { importProgressPct ?: 0.5f },
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.actionPrimary,
                        )
                        Text(
                            text = importStatusLabel.ifBlank { "Uploading..." },
                            style = LoveTheme.type.caption3,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    LoveEmptyState(
                        iconRes = LoveIcons.Images,
                        title = "Private from your phone gallery",
                        description = "Photos and videos saved here stay private, hidden from your device gallery, and sync with your Cloud Drive. Nothing appears in Photos unless you tap Download.",
                    )
                } else {
                    val gridShape = RoundedCornerShape(LoveRadius.R16)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(gridShape)
                            .background(colors.surfacePrimary.copy(alpha = 0.45f))
                            .border(1.5.dp, colors.borderAction.copy(alpha = 0.78f), gridShape),
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(gridColumns),
                            verticalArrangement = Arrangement.spacedBy(if (gridColumns >= 5) 4.dp else LoveSpacing.Space100),
                            horizontalArrangement = Arrangement.spacedBy(if (gridColumns >= 5) 4.dp else LoveSpacing.Space100),
                            contentPadding = PaddingValues(LoveSpacing.Space75),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(filtered, key = { it.id }) { item ->
                                val collageIndex = selectedCollageIds.indexOf(item.id)
                                VaultGridTile(
                                    item = item,
                                    repository = repository,
                                    compactMode = gridColumns >= 5,
                                    selectionOrder = if (collageSelectingMode && collageIndex >= 0) collageIndex + 1 else null,
                                    onClick = {
                                        if (collageSelectingMode) {
                                            if (item.mimeType.startsWith("video/")) {
                                                repository.showTopToast("Collages support photos only")
                                            } else if (item.id in selectedCollageIds) {
                                                selectedCollageIds = selectedCollageIds - item.id
                                            } else if (selectedCollageIds.size < 6) {
                                                selectedCollageIds = selectedCollageIds + item.id
                                            } else {
                                                repository.showTopToast("Max 6 photos per collage")
                                            }
                                        } else {
                                            activeViewerItem = item
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultStorageSummaryCard(
    summary: VaultStorageSummary,
    driveConnected: Boolean,
    syncingPending: Boolean = false,
    onSyncRemaining: () -> Unit = {},
) {
    val colors = LoveTheme.colors
    val typeLine = buildList {
        if (summary.photoCount > 0) add("${summary.photoCount} photo${if (summary.photoCount == 1) "" else "s"}")
        if (summary.videoCount > 0) add("${summary.videoCount} video${if (summary.videoCount == 1) "" else "s"}")
        if (summary.gifCount > 0) add("${summary.gifCount} GIF${if (summary.gifCount == 1) "" else "s"}")
    }.joinToString(" · ").ifBlank { "No items stored yet" }

    LoveCard(
        outerRadius = LoveRadius.R24,
        contentPadding = PaddingValues(LoveSpacing.Space200),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Vault storage used", style = LoveTheme.type.caption3, color = colors.textSecondary)
                Text(
                    text = VaultStorageCalculator.formatBytes(summary.totalBytes),
                    style = LoveTheme.type.heading5,
                    color = colors.textPrimary,
                )
                Text(text = typeLine, style = LoveTheme.type.caption5, color = colors.textSecondary)
            }
            Column(horizontalAlignment = Alignment.End) {
                LoveStatusPill(
                    label = "${summary.totalItems} item${if (summary.totalItems == 1) "" else "s"}",
                    iconRes = LoveIcons.Lock,
                    tone = colors.textAccent,
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                Text(
                    text = "On phone: ${VaultStorageCalculator.formatBytes(summary.localCacheBytes)}",
                    style = LoveTheme.type.monoCaption,
                    color = colors.textTertiary,
                )
            }
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space100))

        // Flat segmented usage bar across Shared / My Private / For Partner (zero gradients)
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(LoveRadius.Full))
                .background(colors.surfaceSecondary),
        ) {
            if (summary.totalBytes > 0L) {
                if (summary.sharedBytes > 0L) {
                    Box(
                        modifier = Modifier
                            .weight(summary.sharedFraction.coerceAtLeast(0.04f))
                            .fillMaxSize()
                            .background(colors.actionPrimary),
                    )
                }
                if (summary.privateBytes > 0L) {
                    Box(
                        modifier = Modifier
                            .weight(summary.privateFraction.coerceAtLeast(0.04f))
                            .fillMaxSize()
                            .background(colors.fertileTone),
                    )
                }
                if (summary.forPartnerBytes > 0L) {
                    Box(
                        modifier = Modifier
                            .weight(summary.forPartnerFraction.coerceAtLeast(0.04f))
                            .fillMaxSize()
                            .background(colors.pillTone),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space100))

        Row(
            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StorageLegendDot(
                label = "Shared",
                sizeText = VaultStorageCalculator.formatBytes(summary.sharedBytes),
                tone = colors.actionPrimary,
                modifier = Modifier.weight(1f),
            )
            StorageLegendDot(
                label = "Private",
                sizeText = VaultStorageCalculator.formatBytes(summary.privateBytes),
                tone = colors.fertileTone,
                modifier = Modifier.weight(1f),
            )
            StorageLegendDot(
                label = "For partner",
                sizeText = VaultStorageCalculator.formatBytes(summary.forPartnerBytes),
                tone = colors.pillTone,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
        val pendingCount = (summary.totalItems - summary.cloudBackedItems).coerceAtLeast(0)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = when {
                    !driveConnected -> "Connect Cloud Drive above to back up full videos & photos"
                    syncingPending -> "Backing up remaining items to Cloud Drive…"
                    pendingCount == 0 && summary.totalItems > 0 -> "Cloud Drive: All ${summary.totalItems} backed up"
                    else -> "Cloud Drive: ${summary.cloudBackedItems} of ${summary.totalItems} backed up"
                },
                style = LoveTheme.type.caption5,
                color = if (driveConnected && pendingCount == 0) colors.success else if (driveConnected) colors.warning else colors.textTertiary,
                modifier = Modifier.weight(1f),
            )
            if (driveConnected && pendingCount > 0 && !syncingPending) {
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                LoveStatusPill(
                    label = "Back up $pendingCount",
                    iconRes = LoveIcons.CloudCheck,
                    tone = colors.textAccent,
                    modifier = Modifier.clickable { onSyncRemaining() },
                )
            }
        }
    }
}

@Composable
private fun StorageLegendDot(
    label: String,
    sizeText: String,
    tone: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(tone))
            Spacer(modifier = Modifier.width(5.dp))
            Text(text = label, style = LoveTheme.type.caption5, color = colors.textSecondary, maxLines = 1)
        }
        Text(text = sizeText, style = LoveTheme.type.monoCaption, color = colors.textPrimary, maxLines = 1)
    }
}

@Composable
private fun VaultGridTile(
    item: VaultItemEntity,
    repository: LoveRepository,
    compactMode: Boolean = false,
    selectionOrder: Int? = null,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    val isVideo = item.mimeType.startsWith("video/")
    var bitmap by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(item.id) {
        if (!isVideo) {
            runCatching {
                val bytes = repository.decryptVaultImageToRam(item)
                repository.decodeScaledBitmapOffMain(bytes, maxDim = if (compactMode) 360 else 640)?.asImageBitmap()
            }.onSuccess { bitmap = it }
        } else {
            runCatching {
                repository.extractVaultVideoThumbnail(item, maxDim = if (compactMode) 360 else 640)?.asImageBitmap()
            }.onSuccess { bitmap = it }
        }
    }

    if (compactMode) {
        val tileShape = RoundedCornerShape(LoveRadius.R12)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(tileShape)
                .background(colors.surfaceSecondary)
                .border(
                    width = if (selectionOrder != null) 2.dp else 1.dp,
                    color = if (selectionOrder != null) colors.actionPrimary else colors.borderPrimary.copy(alpha = 0.6f),
                    shape = tileShape,
                )
                .clickable(onClick = onClick),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = item.caption.ifBlank { if (isVideo) "Private video" else "Private photo" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (isVideo) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                    ) {
                        LoveIcon(
                            iconRes = LoveIcons.Video,
                            contentDescription = "Video",
                            tint = Color.White,
                            size = 14.dp,
                        )
                    }
                }
            } else {
                LoveIcon(
                    iconRes = if (isVideo) LoveIcons.Video else LoveIcons.Images,
                    contentDescription = null,
                    tint = colors.iconAccent,
                    size = 20.dp,
                )
            }
            if (selectionOrder != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(colors.actionPrimary),
                ) {
                    Text(text = "$selectionOrder", style = LoveTheme.type.caption5, color = colors.textOnAction)
                }
            }
        }
        return
    }

    LoveCard(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.92f),
        contentPadding = PaddingValues(LoveSpacing.Space75),
        onClick = onClick,
    ) {
        val innerShape = RoundedCornerShape(LoveRadius.nestedRadius(LoveRadius.R16, LoveSpacing.Space75))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(innerShape)
                .background(colors.surfaceSecondary)
                .border(
                    width = if (selectionOrder != null) 2.dp else 1.dp,
                    color = if (selectionOrder != null) colors.actionPrimary else colors.borderPrimary.copy(alpha = 0.4f),
                    shape = innerShape,
                ),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = item.caption.ifBlank { if (isVideo) "Private video" else "Private photo" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (isVideo) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                    ) {
                        LoveIcon(
                            iconRes = LoveIcons.Video,
                            contentDescription = "Video",
                            tint = Color.White,
                            size = 20.dp,
                        )
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LoveIcon(
                        iconRes = if (isVideo) LoveIcons.Video else LoveIcons.Images,
                        contentDescription = null,
                        tint = colors.iconAccent,
                        size = 28.dp,
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                    Text(
                        text = if (isVideo) "Private video" else "Loading...",
                        style = LoveTheme.type.caption4,
                        color = colors.textSecondary,
                    )
                }
            }
            if (selectionOrder != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.actionPrimary),
                ) {
                    Text(text = "$selectionOrder", style = LoveTheme.type.caption4, color = colors.textOnAction)
                }
            }
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space50))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = VaultStorageCalculator.formatBytes(item.sizeBytes),
                style = LoveTheme.type.monoCaption,
                color = colors.textSecondary,
            )
            LoveIcon(iconRes = LoveIcons.Lock, contentDescription = "Encrypted", tint = colors.success, size = 14.dp)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VaultMediaFullscreenViewer(
    item: VaultItemEntity,
    repository: LoveRepository,
    onClose: () -> Unit,
    onEdit: (Bitmap) -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val isVideo = item.mimeType.startsWith("video/")
    var fullBitmap by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    var readyVideoItem by remember(item.id) { mutableStateOf<VaultItemEntity?>(null) }
    var viewerError by remember(item.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(item.id) {
        val ready = runCatching { repository.ensureVaultItemDownloaded(item) }.getOrDefault(item)
        val f = File(ready.localEncryptedPath)
        if (!f.exists() || f.length() == 0L) {
            viewerError = if (isVideo) {
                "Connect Cloud Drive to stream partner videos."
            } else {
                "Photo is still syncing from cloud..."
            }
            return@LaunchedEffect
        }
        if (isVideo) {
            readyVideoItem = ready
        } else {
            runCatching {
                val bytes = repository.decryptVaultImageToRam(ready)
                repository.decodeScaledBitmapOffMain(bytes, maxDim = 2048)?.asImageBitmap()
            }.onSuccess { fullBitmap = it }
                .onFailure { viewerError = "Could not open photo." }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(LoveSpacing.Space200),
        verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            LoveButton(text = "Close", leadingIcon = LoveIcons.ArrowLeft, variant = LoveButtonVariant.Secondary, onClick = onClose)
            LoveStatusPill(label = "Private view", iconRes = LoveIcons.Lock, tone = colors.success)
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24)),
        ) {
            if (viewerError != null) {
                Text(
                    text = viewerError!!,
                    style = LoveTheme.type.body4,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(LoveSpacing.Space300),
                )
            } else if (isVideo && readyVideoItem != null) {
                val vItem = readyVideoItem!!
                val (fileKey, aad) = remember(vItem.id) { repository.vaultDecryptionParams(vItem) }
                val exoPlayer = remember(vItem.id) {
                    val dsFactory = TinkStreamingAeadDataSource.Factory(
                        fileKey = fileKey,
                        aad = aad,
                        allowedVaultRoot = repository.vaultStorage.vaultRoot,
                    )
                    ExoPlayer.Builder(context)
                        .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(dsFactory))
                        .build()
                        .apply {
                            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(vItem.localEncryptedPath))))
                            prepare()
                            playWhenReady = true
                        }
                }
                DisposableEffect(exoPlayer) {
                    onDispose { exoPlayer.release() }
                }
                AndroidView(
                    factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer } },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (fullBitmap != null) {
                Image(
                    bitmap = fullBitmap!!,
                    contentDescription = "Decrypted vault photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(text = if (isVideo) "Loading video..." else "Opening photo...", style = LoveTheme.type.body4, color = colors.textSecondary)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
            if (!isVideo && fullBitmap != null) {
                LoveButton(
                    text = "Edit",
                    leadingIcon = LoveIcons.Sparkle,
                    variant = LoveButtonVariant.Primary,
                    onClick = { onEdit(fullBitmap!!.asAndroidBitmap()) },
                )
            }
            LoveButton(
                text = "Download",
                leadingIcon = LoveIcons.Download,
                variant = LoveButtonVariant.Secondary,
                onClick = onExport,
                modifier = Modifier.weight(1f),
            )
            LoveButton(
                text = "Delete",
                leadingIcon = LoveIcons.Trash,
                variant = LoveButtonVariant.Danger,
                onClick = onDelete,
            )
        }
    }
}

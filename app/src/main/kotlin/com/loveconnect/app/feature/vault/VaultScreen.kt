package com.loveconnect.app.feature.vault

import android.app.Activity
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.ImageBitmap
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
import com.loveconnect.core.designsystem.components.LoveEmptyState
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch
import java.io.File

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
    var vaultUnlocked by remember { mutableStateOf(false) }
    var authErrorMsg by remember { mutableStateOf<String?>(null) }
    var authAttemptTrigger by remember { mutableStateOf(0) }
    var syncingPendingDrive by remember { mutableStateOf(false) }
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
                runCatching {
                    repository.importMediaToEncryptedVault(
                        sourceUri = uri,
                        scope = selectedScope,
                        albumName = when (selectedScope) {
                            VaultScope.SHARED -> "Our Gallery"
                            VaultScope.PRIVATE_MINE -> "My Private"
                            VaultScope.FOR_PARTNER -> "For You"
                        },
                    )
                    repository.showTopToast("Saved privately · Hidden from device gallery")
                }.onFailure {
                    repository.showTopToast("Import failed · Check media permissions", isError = true)
                }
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
                                res == null -> "5 TB Shared Google Drive connected!"
                                res.second == 0 && res.first > 0 -> "Backed up ${res.first} item${if (res.first == 1) "" else "s"} to 5 TB Drive!"
                                res.second == 0 -> "All Vault items are backed up on 5 TB Drive!"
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
                                syncRes == null -> "5 TB Shared Google Drive connected!"
                                syncRes.second == 0 && syncRes.first > 0 -> "Backed up ${syncRes.first} remaining to 5 TB Drive!"
                                syncRes.second == 0 -> "All Vault items are backed up on 5 TB Drive!"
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
    val filtered = remember(nonViewOnceItems, selectedScope) {
        nonViewOnceItems.filter { it.scope == selectedScope.name }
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
        } else if (activeViewerItem != null) {
            VaultMediaFullscreenViewer(
                item = activeViewerItem!!,
                repository = repository,
                onClose = { activeViewerItem = null },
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
                    val item = activeViewerItem!!
                    scope.launch {
                        repository.deleteVaultItem(item)
                        activeViewerItem = null
                        repository.showTopToast("Deleted from private gallery")
                    }
                },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = LoveSpacing.Space200)
                    .padding(top = LoveSpacing.Space200, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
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
                        label = if (profile.driveConnected) "5 TB Drive" else "Connect Drive",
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

                if (filtered.isEmpty()) {
                    LoveEmptyState(
                        iconRes = LoveIcons.Images,
                        title = "Private from your phone gallery",
                        description = "Photos and videos saved here stay private, hidden from your device gallery, and sync with your 5 TB Family Drive. Nothing appears in Photos unless you tap Download.",
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                        horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                        contentPadding = PaddingValues(bottom = LoveSpacing.Space300),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            VaultGridTile(
                                item = item,
                                repository = repository,
                                onClick = { activeViewerItem = item },
                            )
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
                    !driveConnected -> "Connect 5 TB Family Drive above to back up full videos & photos"
                    syncingPending -> "Backing up remaining items to 5 TB Family Drive…"
                    pendingCount == 0 && summary.totalItems > 0 -> "5 TB Family Drive: All ${summary.totalItems} backed up"
                    else -> "5 TB Family Drive: ${summary.cloudBackedItems} of ${summary.totalItems} backed up"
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
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    val isVideo = item.mimeType.startsWith("video/")
    var bitmap by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(item.id) {
        if (!isVideo) {
            runCatching {
                val bytes = repository.decryptVaultImageToRam(item)
                repository.decodeScaledBitmapOffMain(bytes, maxDim = 640)?.asImageBitmap()
            }.onSuccess { bitmap = it }
        }
    }

    LoveCard(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.92f),
        contentPadding = PaddingValues(LoveSpacing.Space75),
        onClick = onClick,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(LoveRadius.nestedRadius(LoveRadius.R16, LoveSpacing.Space75)))
                .background(colors.surfaceSecondary),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = item.caption.ifBlank { "Private photo" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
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
                "Connect 5 TB Google Drive to stream partner videos."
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
            LoveButton(
                text = "Download to gallery",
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

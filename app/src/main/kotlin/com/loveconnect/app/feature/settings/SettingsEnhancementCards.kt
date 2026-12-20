package com.loveconnect.app.feature.settings

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.GardenAssetRepository
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.app.util.CalendarAuthResult
import com.loveconnect.app.util.GoogleCalendarAuthHelper
import com.loveconnect.app.widget.LovePictureWidget
import com.loveconnect.core.database.prefs.CoupleProfilePrefs
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveConfirmDeleteDialog
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import com.loveconnect.core.network.push.LoveNotificationManager
import kotlinx.coroutines.launch

@Composable
internal fun AppearanceGardenAndWidgetSettingsCard(
    repository: LoveRepository,
    profile: CoupleProfilePrefs,
    onOpenThemeStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current
    val downloadMap by repository.gardenAssets.downloadProgress.collectAsStateWithLifecycle()
    val cacheRev by repository.gardenAssets.cacheRevision.collectAsStateWithLifecycle()
    var pendingDeletePackId by remember { mutableStateOf<String?>(null) }

    LoveCard(outerRadius = LoveRadius.R24, modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LoveIcon(iconRes = LoveIcons.Palette, contentDescription = null, tint = colors.textAccent, size = 20.dp)
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                Text(text = "Theme, garden & widgets", style = LoveTheme.type.title2, color = colors.textPrimary)
            }
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))

        // Relocated Theme Studio Entry Card
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R16))
                .background(colors.surfaceAccentSubtle)
                .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16))
                .clickable { tapFeedback(); onOpenThemeStudio() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Theme studio", style = LoveTheme.type.title3, color = colors.textPrimary)
                Text(
                    text = "Custom colors, dark mode & synced wallpapers",
                    style = LoveTheme.type.caption4,
                    color = colors.textSecondary,
                )
            }
            LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = "Open Theme Studio", tint = colors.textAccent, size = 18.dp)
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space200))

        // Living Garden 12-Theme Picker (6 Vector + 6 Anime)
        Text(text = "Living garden style (10 stages)", style = LoveTheme.type.title3, color = colors.textPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(
                GardenAssetRepository.STYLE_VECTOR to "Vector (Instant)",
                GardenAssetRepository.STYLE_ANIME to "Anime (HD WebP)",
            ).forEach { (styleKey, label) ->
                val active = profile.gardenStyle == styleKey
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(LoveRadius.R12))
                        .background(if (active) colors.actionPrimary else colors.surfaceSecondary)
                        .border(1.dp, if (active) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                        .clickable {
                            tapFeedback()
                            scope.launch {
                                repository.prefs.updateProfile { it.copy(gardenStyle = styleKey) }
                            }
                        }
                        .padding(vertical = 10.dp),
                ) {
                    Text(
                        text = label,
                        style = LoveTheme.type.caption3,
                        color = if (active) colors.textOnAction else colors.textPrimary,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            GardenAssetRepository.THEMES.forEach { t ->
                val selected = profile.gardenThemeId == t.id
                val downloaded = remember(t.id, cacheRev) { repository.gardenAssets.isAnimePackDownloaded(t.id) }
                val dlPct = downloadMap[t.id]
                Column(
                    modifier = Modifier
                        .width(142.dp)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(if (selected) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) colors.actionPrimary else colors.borderPrimary,
                            shape = RoundedCornerShape(LoveRadius.R16),
                        )
                        .clickable {
                            tapFeedback()
                            scope.launch {
                                repository.prefs.updateProfile { it.copy(gardenThemeId = t.id) }
                                if (profile.gardenStyle == GardenAssetRepository.STYLE_ANIME && !downloaded && dlPct == null) {
                                    repository.gardenAssets.downloadAnimePack(t.id)
                                }
                            }
                        }
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(Color(t.accentHex)))
                        if (profile.gardenStyle == GardenAssetRepository.STYLE_ANIME) {
                            when {
                                dlPct != null -> CircularProgressIndicator(
                                    progress = { dlPct },
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.actionPrimary,
                                )
                                downloaded -> LoveIcon(
                                    iconRes = LoveIcons.Trash,
                                    contentDescription = "Delete pack",
                                    tint = colors.textTertiary,
                                    size = 14.dp,
                                    modifier = Modifier.clickable { pendingDeletePackId = t.id },
                                )
                                else -> LoveIcon(
                                    iconRes = LoveIcons.Download,
                                    contentDescription = "Download pack",
                                    tint = colors.textAccent,
                                    size = 14.dp,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = t.name, style = LoveTheme.type.caption2, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = if (profile.gardenStyle == GardenAssetRepository.STYLE_ANIME && downloaded) "Anime saved" else t.subtitle,
                        style = LoveTheme.type.caption5,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space200))

        // 4x2 Widget Customizer
        Text(text = "4x2 couple widget style", style = LoveTheme.type.title3, color = colors.textPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            listOf(
                "VELVET_BANNER" to "Velvet",
                "GLASS_SPLIT" to "Glass",
                "POLAROID_DUO" to "Polaroid",
                "MINIMAL_DARK" to "Minimal",
                "MATCH_THEME" to "Match app",
            ).forEach { (key, label) ->
                val active = profile.widget4x2Style == key
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(if (active) colors.actionPrimary else colors.surfaceSecondary)
                        .border(1.dp, if (active) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                        .clickable {
                            tapFeedback()
                            scope.launch {
                                repository.prefs.updateProfile { it.copy(widget4x2Style = key) }
                                LovePictureWidget.refreshAll(context)
                                repository.showTopToast("Widget updated")
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(text = label, style = LoveTheme.type.caption4, color = if (active) colors.textOnAction else colors.textPrimary)
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Accent:", style = LoveTheme.type.caption4, color = colors.textSecondary)
            listOf("" to colors.actionPrimary, "#E5987E" to Color(0xFFE5987E), "#D98B9A" to Color(0xFFD98B9A), "#8CC084" to Color(0xFF8CC084), "#8CB6E8" to Color(0xFF8CB6E8), "#C0A4F0" to Color(0xFFC0A4F0)).forEach { (hex, col) ->
                val active = profile.widgetAccentHex == hex
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(col)
                        .border(if (active) 2.5.dp else 1.dp, if (active) Color.White else colors.borderPrimary, CircleShape)
                        .clickable {
                            tapFeedback()
                            scope.launch {
                                repository.prefs.updateProfile { it.copy(widgetAccentHex = hex) }
                                LovePictureWidget.refreshAll(context)
                            }
                        },
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            listOf<Triple<String, Boolean, suspend (Boolean) -> Unit>>(
                Triple("Days", profile.widgetShowDays) { v -> repository.prefs.updateProfile { it.copy(widgetShowDays = v) } },
                Triple("Monthsary", profile.widgetShowMonthsary) { v -> repository.prefs.updateProfile { it.copy(widgetShowMonthsary = v) } },
                Triple("Mood", profile.widgetShowMood) { v -> repository.prefs.updateProfile { it.copy(widgetShowMood = v) } },
                Triple("Buttons", profile.widgetShowQuickActions) { v -> repository.prefs.updateProfile { it.copy(widgetShowQuickActions = v) } },
            ).forEach { (label, checked, setter) ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(LoveRadius.R12))
                        .background(if (checked) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                        .border(1.dp, if (checked) colors.borderAction else colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                        .clickable {
                            tapFeedback()
                            scope.launch {
                                setter(!checked)
                                LovePictureWidget.refreshAll(context)
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = if (checked) "$label ✓" else label,
                        style = LoveTheme.type.caption4,
                        color = if (checked) colors.textAccent else colors.textSecondary,
                    )
                }
            }
        }
    }

    val delPack = pendingDeletePackId
    if (delPack != null) {
        LoveConfirmDeleteDialog(
            title = "Delete Anime pack?",
            message = "This removes the downloaded Anime files from your phone. You can re-download anytime.",
            confirmLabel = "Delete",
            onConfirm = {
                pendingDeletePackId = null
                scope.launch {
                    repository.gardenAssets.deleteAnimePack(delPack)
                    repository.showTopToast("Anime pack removed")
                }
            },
            onDismiss = { pendingDeletePackId = null },
        )
    }
}

@Composable
internal fun CallsAudioStudioSettingsCard(
    repository: LoveRepository,
    profile: CoupleProfilePrefs,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current

    LoveCard(outerRadius = LoveRadius.R24, modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LoveIcon(iconRes = LoveIcons.Video, contentDescription = null, tint = colors.textAccent, size = 20.dp)
            Spacer(modifier = Modifier.width(LoveSpacing.Space75))
            Text(text = "Calls & audio studio", style = LoveTheme.type.title2, color = colors.textPrimary)
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))

        Text(text = "Noise cancellation (Krisp mode)", style = LoveTheme.type.title4, color = colors.textPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(0 to "Off", 1 to "Std", 2 to "Strong", 3 to "Max").forEach { (lvl, label) ->
                val active = profile.callNoiseCancellationLevel == lvl
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(LoveRadius.R12))
                        .background(if (active) colors.actionPrimary else colors.surfaceSecondary)
                        .border(1.dp, if (active) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                        .clickable {
                            tapFeedback()
                            scope.launch {
                                repository.prefs.updateProfile { it.copy(callNoiseCancellationLevel = lvl) }
                                repository.syncCallSettingsToEngine()
                            }
                        }
                        .padding(vertical = 8.dp),
                ) {
                    Text(label, style = LoveTheme.type.caption4, color = if (active) colors.textOnAction else colors.textPrimary)
                }
            }
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Voice clarity boost", style = LoveTheme.type.title4, color = colors.textPrimary)
                Text("Brightens partner speech & evens volume", style = LoveTheme.type.caption5, color = colors.textSecondary)
            }
            Switch(
                checked = profile.callVoiceClarityEnabled,
                onCheckedChange = { checked ->
                    tapFeedback()
                    scope.launch {
                        repository.prefs.updateProfile { it.copy(callVoiceClarityEnabled = checked) }
                        repository.syncCallSettingsToEngine()
                    }
                },
            )
        }
        if (profile.callVoiceClarityEnabled) {
            Text("Boost strength: ${profile.callVoiceClarityBoost}%", style = LoveTheme.type.monoCaption, color = colors.textSecondary)
            Slider(
                value = profile.callVoiceClarityBoost.toFloat(),
                valueRange = 0f..100f,
                onValueChange = { v ->
                    scope.launch {
                        repository.prefs.updateProfile { it.copy(callVoiceClarityBoost = v.toInt()) }
                        repository.syncCallSettingsToEngine()
                    }
                },
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Adaptive 1080p HD video", style = LoveTheme.type.title4, color = colors.textPrimary)
                Text("Streams highest quality; drops only if unstable", style = LoveTheme.type.caption5, color = colors.textSecondary)
            }
            Switch(
                checked = profile.callHdVideoEnabled,
                onCheckedChange = { checked ->
                    tapFeedback()
                    scope.launch {
                        repository.prefs.updateProfile { it.copy(callHdVideoEnabled = checked) }
                        repository.syncCallSettingsToEngine()
                    }
                },
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto-fade call controls", style = LoveTheme.type.title4, color = colors.textPrimary)
                Text("Hides buttons after 4s idle for clean video view", style = LoveTheme.type.caption5, color = colors.textSecondary)
            }
            Switch(
                checked = profile.callAutoFadeUi,
                onCheckedChange = { checked ->
                    tapFeedback()
                    scope.launch {
                        repository.prefs.updateProfile { it.copy(callAutoFadeUi = checked) }
                    }
                },
            )
        }
    }
}

@Composable
internal fun PriorityNotificationsHubCard(
    repository: LoveRepository,
    profile: CoupleProfilePrefs,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val tapFeedback = LocalLoveTapFeedback.current
    val notifMgr = remember { context.getSystemService(NotificationManager::class.java) }
    val alarmMgr = remember { context.getSystemService(AlarmManager::class.java) }
    val powerMgr = remember { context.getSystemService(PowerManager::class.java) }

    val canFullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || (notifMgr?.canUseFullScreenIntent() == true)
    val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || (alarmMgr?.canScheduleExactAlarms() == true)
    val ignoringBattery = powerMgr?.isIgnoringBatteryOptimizations(context.packageName) == true

    LoveCard(outerRadius = LoveRadius.R24, modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LoveIcon(iconRes = LoveIcons.Bell, contentDescription = null, tint = colors.textAccent, size = 20.dp)
            Spacer(modifier = Modifier.width(LoveSpacing.Space75))
            Text(text = "Priority notifications", style = LoveTheme.type.title2, color = colors.textPrimary)
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
        Text(
            text = "Keep calls, chat messages, and pill alarms breaking through Do Not Disturb on Android.",
            style = LoveTheme.type.caption4,
            color = colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LoveButton(
                text = if (canFullScreen) "Full-screen alarms & calls: Allowed" else "Allow full-screen alarms & calls",
                variant = if (canFullScreen) LoveButtonVariant.Secondary else LoveButtonVariant.Primary,
                onClick = {
                    tapFeedback()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                },
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            LoveButton(
                text = if (canExact) "Exact pill alarms: Allowed" else "Allow exact pill alarms",
                variant = if (canExact) LoveButtonVariant.Secondary else LoveButtonVariant.Primary,
                onClick = {
                    tapFeedback()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                },
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            LoveButton(
                text = if (ignoringBattery) "Battery: Unrestricted" else "Set battery to Unrestricted",
                variant = if (ignoringBattery) LoveButtonVariant.Secondary else LoveButtonVariant.Primary,
                onClick = {
                    tapFeedback()
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            },
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                LoveButton(
                    text = "Chat priority",
                    variant = LoveButtonVariant.Secondary,
                    onClick = {
                        tapFeedback()
                        repository.notifications.ensurePartnerConversationShortcut(profile.partnerName, profile.partnerAvatarPath)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        putExtra(Settings.EXTRA_CHANNEL_ID, LoveNotificationManager.CHANNEL_MESSAGES)
                                    },
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                LoveButton(
                    text = "Calls channel",
                    variant = LoveButtonVariant.Secondary,
                    onClick = {
                        tapFeedback()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        putExtra(Settings.EXTRA_CHANNEL_ID, LoveNotificationManager.CHANNEL_CALLS)
                                    },
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun GoogleCalendarSyncSettingsCard(
    repository: LoveRepository,
    profile: CoupleProfilePrefs,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current
    var syncing by remember { mutableStateOf(false) }

    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { res ->
        val token = GoogleCalendarAuthHelper.extractTokenFromConsentResult(context, res.data)
        if (!token.isNullOrBlank()) {
            scope.launch {
                syncing = true
                repository.syncGoogleCalendarNow(token)
                    .onSuccess { cnt -> repository.showTopToast("Synced $cnt Google Calendar events") }
                    .onFailure { err -> repository.showTopToast(err.message ?: "Calendar sync failed", isError = true) }
                syncing = false
            }
        }
    }

    LoveCard(outerRadius = LoveRadius.R24, modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LoveIcon(iconRes = LoveIcons.Calendar, contentDescription = null, tint = colors.textAccent, size = 20.dp)
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                Text(text = "Google Calendar", style = LoveTheme.type.title2, color = colors.textPrimary)
            }
            LoveStatusPill(
                label = if (profile.googleCalendarConnected) "Connected" else "Off",
                iconRes = LoveIcons.Calendar,
                tone = if (profile.googleCalendarConnected) colors.success else colors.textSecondary,
            )
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
        Text(
            text = "2-way sync your shared plans with your logged-in Google account's Calendar.",
            style = LoveTheme.type.caption4,
            color = colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
        LoveButton(
            text = if (syncing) "Syncing..." else if (profile.googleCalendarConnected) "Sync Google Calendar now" else "Connect Google Calendar",
            leadingIcon = LoveIcons.Calendar,
            enabled = !syncing,
            onClick = {
                tapFeedback()
                scope.launch {
                    syncing = true
                    when (val auth = GoogleCalendarAuthHelper.authorize(context)) {
                        is CalendarAuthResult.Authorized -> {
                            repository.syncGoogleCalendarNow(auth.accessToken)
                                .onSuccess { cnt -> repository.showTopToast("Synced $cnt Google Calendar events") }
                                .onFailure { err -> repository.showTopToast(err.message ?: "Calendar sync failed", isError = true) }
                        }
                        is CalendarAuthResult.NeedsConsent -> {
                            consentLauncher.launch(IntentSenderRequest.Builder(auth.pendingIntent.intentSender).build())
                        }
                        is CalendarAuthResult.Failed -> {
                            repository.showTopToast(auth.message, isError = true)
                        }
                    }
                    syncing = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

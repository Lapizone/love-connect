package com.loveconnect.app.feature.home

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.model.CallType
import com.loveconnect.core.common.model.GeofenceEvaluator
import com.loveconnect.core.common.model.LocationMode
import com.loveconnect.core.common.model.PokePattern
import com.loveconnect.core.common.model.QuoteVoice
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.time.CalendarEventSnapshot
import com.loveconnect.core.common.time.CalendarRecurrenceEngine
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.common.time.MonthsaryCalculator
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import kotlinx.coroutines.delay
import com.loveconnect.core.database.prefs.CoupleProfilePrefs
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveOdometerText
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
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val QUICK_MOODS = listOf(
    "Thinking of you" to LoveIcons.Heart,
    "Need a hug" to LoveIcons.HandHeart,
    "At work" to LoveIcons.Briefcase,
    "Caffeinated" to LoveIcons.Coffee,
    "On my way" to LoveIcons.Car,
    "Cozy at home" to LoveIcons.House,
)

@Composable
fun HomeScreen(
    repository: LoveRepository,
    onNavigateToRoute: (String) -> Unit,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current

    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = CoupleProfilePrefs())
    val myLoc by LocationTrackingService.myTelemetry.collectAsStateWithLifecycle()
    val partnerLoc by repository.partnerTelemetry.collectAsStateWithLifecycle()
    val partnerWeather by repository.partnerWeather.collectAsStateWithLifecycle()
    val partnerCareHint by repository.partnerHealthHint.collectAsStateWithLifecycle()
    val quotes by repository.quotesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val notes by repository.notesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val events by repository.calendarEventsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val pokes by repository.pokesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val startDate = remember(profile.relationshipStartIso) {
        runCatching { LocalDate.parse(profile.relationshipStartIso) }.getOrElse { LocalDate.now().minusMonths(8) }
    }
    var dayTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            dayTick++
        }
    }
    val today = remember(dayTick) { LocalDate.now() }
    val duration = remember(startDate, today) { MonthsaryCalculator.durationBetween(startDate, today) }
    val nextMilestone = remember(startDate, today, profile.monthEndPolicy) {
        MonthsaryCalculator.nextMonthsary(startDate, today, profile.monthEndPolicy)
    }
    val activeDayEvents = remember(events, today) {
        CalendarRecurrenceEngine.activeUsBannerEvents(
            events = events.map { CalendarEventSnapshot(it.id, it.title, it.dateIso, it.timeLabel, it.category, it.notes) },
            today = today,
        )
    }

    val distanceKm = remember(myLoc.latitude, myLoc.longitude, partnerLoc.latitude, partnerLoc.longitude) {
        if ((partnerLoc.latitude == 0.0 && partnerLoc.longitude == 0.0) || partnerLoc.mode == LocationMode.PAUSED_SURPRISE) {
            null
        } else {
            GeofenceEvaluator.distanceMeters(myLoc.latitude, myLoc.longitude, partnerLoc.latitude, partnerLoc.longitude) / 1000.0
        }
    }

    var selectedVoice by remember { mutableStateOf(QuoteVoice.WARM_GROUNDED) }
    var generatingQuote by remember { mutableStateOf(false) }
    var whisperInput by remember { mutableStateOf("") }
    var bloomWaterPulse by remember { mutableStateOf(false) }

    val pulseProgress = remember { Animatable(0f) }

    val activeQuote = quotes.firstOrNull()
    val fridgeNote = notes.firstOrNull { it.isPinnedFridge }
    val nextEvent = events.firstOrNull()

    LoveBackgroundCanvas(slot = SurfaceSlot.HOME) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LoveSpacing.Space200)
                .padding(top = LoveSpacing.Space200, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            // Refined Compact Couple Header: Synced Dual Portraits + Balanced Single-Line Names + Partner's Live Mood
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    CoupleDualAvatarBadge(
                        myInitial = profile.myName.take(1).uppercase(),
                        partnerInitial = profile.partnerName.take(1).uppercase(),
                        myAvatarPath = profile.myAvatarPath,
                        partnerAvatarPath = profile.partnerAvatarPath,
                        onClick = { tapFeedback(); onNavigateToRoute("settings") },
                    )
                    Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                    Column(modifier = Modifier.weight(1f)) {
                        // Full couple names rendered cleanly with accent "&" — never truncates long two-word names!
                        val coupleLockup = remember(profile.myName, profile.partnerName, colors.textPrimary, colors.textAccent) {
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = colors.textPrimary)) { append(profile.myName.trim()) }
                                withStyle(SpanStyle(color = colors.textAccent)) { append(" & ") }
                                withStyle(SpanStyle(color = colors.textPrimary)) { append(profile.partnerName.trim()) }
                            }
                        }
                        Text(
                            text = coupleLockup,
                            style = LoveTheme.type.title4,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        // Partner's LIVE SYNCED Mood Status directly under their name!
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.success),
                            )
                            Spacer(modifier = Modifier.width(LoveSpacing.Space50))
                            Text(
                                text = profile.partnerMood.ifBlank { "Online with you" },
                                style = LoveTheme.type.caption4,
                                color = colors.textAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                            .clip(RoundedCornerShape(LoveRadius.R16))
                            .background(colors.surfacePrimary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                            .clickable { tapFeedback(); onNavigateToRoute("theme_studio") },
                    ) {
                        LoveIcon(iconRes = LoveIcons.Palette, contentDescription = "Theme studio")
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                            .clip(RoundedCornerShape(LoveRadius.R16))
                            .background(colors.surfacePrimary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                            .clickable { tapFeedback(); onNavigateToRoute("settings") },
                    ) {
                        LoveIcon(iconRes = LoveIcons.Gear, contentDescription = "Couple settings")
                    }
                }
            }

            // Persistent Calendar Events Banner: surfaces tomorrow's & today's plans/birthdays from the day before until the end of the event day!
            if (activeDayEvents.isNotEmpty() || nextMilestone.daysRemaining in 0L..1L) {
                val use24Banner = LocalUse24HourTime.current
                LoveCard(
                    outerRadius = LoveRadius.R24,
                    borderColor = colors.actionPrimary,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onNavigateToRoute("calendar") },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LoveIcon(iconRes = LoveIcons.Calendar, contentDescription = null, tint = colors.textAccent, size = 18.dp)
                            Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                            Text(text = "Happening & tomorrow", style = LoveTheme.type.title3, color = colors.textPrimary)
                        }
                        LoveStatusPill(
                            label = if (activeDayEvents.any { it.isToday } || nextMilestone.daysRemaining == 0L) "Today" else "Tomorrow",
                            iconRes = LoveIcons.Sparkle,
                            tone = colors.textAccent,
                        )
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    if (nextMilestone.daysRemaining in 0L..1L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(colors.surfaceAccentSubtle)
                                .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                LoveIcon(iconRes = LoveIcons.Heart, contentDescription = null, tint = colors.textAccent, size = 16.dp)
                                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                                Text(text = nextMilestone.title, style = LoveTheme.type.title4, color = colors.textPrimary)
                            }
                            Text(
                                text = if (nextMilestone.daysRemaining == 0L) "Today!" else "Tomorrow",
                                style = LoveTheme.type.monoCaption,
                                color = colors.textAccent,
                            )
                        }
                        if (activeDayEvents.isNotEmpty()) Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    }
                    activeDayEvents.forEachIndexed { idx, evt ->
                        val prettyTime = LoveTimeFormatter.formatStoredTimeLabel(evt.timeLabel, use24Banner)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(if (evt.isToday) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                LoveIcon(
                                    iconRes = if (evt.isBirthday) LoveIcons.Gift else LoveIcons.Calendar,
                                    contentDescription = null,
                                    tint = if (evt.isBirthday) colors.warning else colors.textAccent,
                                    size = 16.dp,
                                )
                                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                                Column {
                                    Text(
                                        text = evt.title + (evt.turningAge?.let { " (Turns $it)" } ?: ""),
                                        style = LoveTheme.type.title4,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (evt.notes.isNotBlank()) {
                                        Text(
                                            text = evt.notes,
                                            style = LoveTheme.type.caption5,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                            Text(
                                text = buildString {
                                    append(if (evt.isToday) "Today" else "Tomorrow")
                                    if (prettyTime.isNotBlank()) append(" · $prettyTime")
                                },
                                style = LoveTheme.type.monoCaption,
                                color = if (evt.isToday) colors.textAccent else colors.textSecondary,
                            )
                        }
                        if (idx < activeDayEvents.lastIndex) Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    }
                }
            }

            // Hero Card: Days Counter + Partner Live Weather/Distance/Battery + Big-Icon 4-Action Dock + Mood Selector
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        LoveOdometerText(
                            value = duration.totalDays.toInt(),
                            style = LoveTheme.type.monoHero,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Days together · ${duration.years}y ${duration.months}m ${duration.days}d",
                            style = LoveTheme.type.body5,
                            color = colors.textSecondary,
                        )
                    }
                    LoveStatusPill(
                        label = "${nextMilestone.title} · ${nextMilestone.daysRemaining}d",
                        iconRes = LoveIcons.Calendar,
                        tone = colors.textAccent,
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                // Partner Live Pulse + Weather Whisper + Live Battery + Big-Icon Quick Dock
                val innerRadius = LoveRadius.R16
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(innerRadius))
                        .background(colors.surfaceSecondary)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(innerRadius))
                        .clickable { tapFeedback(); onNavigateToRoute("atlas") }
                        .padding(LoveSpacing.Space100),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${profile.partnerName} · ${partnerLoc.placeLabel}",
                                style = LoveTheme.type.title4,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val whisperParts = buildList {
                                partnerWeather?.let { add("${it.temperatureC}°C ${it.conditionLabel}") }
                                distanceKm?.let { add(String.format("%.1f km apart", it)) }
                                add(partnerLoc.activityLabel)
                            }
                            Text(
                                text = whisperParts.joinToString(" · "),
                                style = LoveTheme.type.caption2,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LoveIcon(
                                iconRes = if (partnerLoc.isCharging) LoveIcons.BatteryCharging else LoveIcons.BatteryHigh,
                                contentDescription = "Partner battery",
                                tint = if (partnerLoc.batteryPercent > 20) colors.success else colors.warning,
                                size = 18.dp,
                            )
                            Spacer(modifier = Modifier.width(LoveSpacing.Space25))
                            Text(
                                text = "${partnerLoc.batteryPercent}%",
                                style = LoveTheme.type.monoCaption,
                                color = colors.textPrimary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                    // Big-Icon 4-Action Quick Strip: Voice · Video · Widget Snap · Rituals
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                        HomeBigIconTile(
                            iconRes = LoveIcons.Phone,
                            label = "Voice",
                            highlighted = false,
                            onClick = { tapFeedback(); repository.startCall(CallType.VOICE) },
                            modifier = Modifier.weight(1f),
                        )
                        HomeBigIconTile(
                            iconRes = LoveIcons.Video,
                            label = "Video",
                            highlighted = true,
                            onClick = { tapFeedback(); repository.startCall(CallType.VIDEO) },
                            modifier = Modifier.weight(1f),
                        )
                        HomeBigIconTile(
                            iconRes = LoveIcons.CameraPlus,
                            label = "Widget",
                            highlighted = false,
                            onClick = { tapFeedback(); onNavigateToRoute("camera_widget") },
                            modifier = Modifier.weight(1f),
                        )
                        HomeBigIconTile(
                            iconRes = LoveIcons.Dice,
                            label = "Rituals",
                            highlighted = false,
                            onClick = { tapFeedback(); onNavigateToRoute("rituals") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                // 1-Tap Live Synced Status Chips (immediately reflects under your name on partner's phone!)
                Text(text = "Your live status", style = LoveTheme.type.caption5, color = colors.textSecondary)
                Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    QUICK_MOODS.forEach { (mood, moodIcon) ->
                        val active = profile.myMood == mood
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 42.dp)
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(if (active) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                .border(
                                    1.dp,
                                    if (active) colors.borderAction else colors.borderPrimary,
                                    RoundedCornerShape(LoveRadius.Full),
                                )
                                .clickable {
                                    tapFeedback()
                                    scope.launch { repository.updateMyMood(mood) }
                                }
                                .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                        ) {
                            LoveIcon(
                                iconRes = moodIcon,
                                contentDescription = null,
                                tint = if (active) colors.textAccent else colors.iconSubtle,
                                size = 16.dp,
                            )
                            Spacer(modifier = Modifier.width(LoveSpacing.Space50))
                            Text(
                                text = mood,
                                style = LoveTheme.type.caption4,
                                color = if (active) colors.textAccent else colors.textSecondary,
                            )
                        }
                    }
                }
            }

            // Live Home Screen Picture Widget Card (Locket-style snap preview + 1-tap snap back)
            LivePictureWidgetCard(
                photoPath = profile.widgetPhotoPath,
                senderName = profile.widgetPhotoSender.ifBlank { profile.partnerName },
                caption = profile.widgetPhotoCaption,
                updatedAtMs = profile.widgetPhotoUpdatedAtMs,
                partnerName = profile.partnerName,
                onSnapToWidget = { onNavigateToRoute("camera_widget") },
            )

            // Optional Cutesy Shared Living Bloom Companion (grows gently with daily moments — toggleable in Settings)
            if (profile.showBloomCompanion) {
                SharedLivingBloomCard(
                    points = profile.bloomPoints,
                    pulsed = bloomWaterPulse,
                    onNurture = {
                        bloomWaterPulse = !bloomWaterPulse
                        scope.launch {
                            repository.growBloom(2)
                            repository.showTopToast("You watered your shared bloom!")
                        }
                    },
                )
            }

            if (partnerCareHint != null) {
                LoveCard(
                    outerRadius = LoveRadius.R24,
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.surfaceAccentSubtle,
                    onClick = { onNavigateToRoute("health") },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.Drop, contentDescription = null, tint = colors.periodTone, size = 20.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                        Text(text = partnerCareHint!!, style = LoveTheme.type.body5, color = colors.textPrimary)
                    }
                }
            }

            // Interactive Tactile Heartbeat ECG Pulse + Big-Icon Poke Cards
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Heartbeat & pokes", style = LoveTheme.type.title2, color = colors.textPrimary)
                    Text(
                        text = "${pokes.size} sent",
                        style = LoveTheme.type.monoCaption,
                        color = colors.textSecondary,
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                val reducedMotion = LoveTheme.reducedMotion
                val idleBeat = if (reducedMotion) {
                    1f
                } else {
                    val inf = rememberInfiniteTransition(label = "home_ecg_idle")
                    inf.animateFloat(
                        initialValue = 0.96f,
                        targetValue = 1.12f,
                        animationSpec = infiniteRepeatable(tween(920, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                        label = "home_heart_beat",
                    ).value
                }
                val ecgPath = remember { Path() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfaceSecondary)
                        .border(1.dp, colors.borderAction.copy(alpha = 0.6f), RoundedCornerShape(LoveRadius.R16))
                        .clickable {
                            scope.launch {
                                repository.sendPoke(PokePattern.HEARTBEAT, whisperInput)
                                whisperInput = ""
                                pulseProgress.snapTo(0f)
                                pulseProgress.animateTo(1f, animationSpec = tween(750))
                                pulseProgress.animateTo(0f, animationSpec = spring(stiffness = Spring.StiffnessLow))
                            }
                        }
                        .padding(horizontal = LoveSpacing.Space200),
                ) {
                    val accent = colors.actionPrimary
                    val subtle = colors.borderPrimary
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val midY = size.height / 2f
                        val peakScale = 0.34f + 0.14f * pulseProgress.value + (idleBeat - 1f) * 0.45f
                        ecgPath.reset()
                        ecgPath.moveTo(0f, midY)
                        ecgPath.lineTo(size.width * 0.28f, midY)
                        ecgPath.lineTo(size.width * 0.34f, midY - size.height * 0.16f)
                        ecgPath.lineTo(size.width * 0.39f, midY + size.height * 0.14f)
                        ecgPath.lineTo(size.width * 0.45f, midY - size.height * peakScale)
                        ecgPath.lineTo(size.width * 0.51f, midY + size.height * 0.24f)
                        ecgPath.lineTo(size.width * 0.56f, midY)
                        ecgPath.lineTo(size.width, midY)
                        drawPath(
                            path = ecgPath,
                            color = if (pulseProgress.value > 0.05f) accent else accent.copy(alpha = 0.42f),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        if (pulseProgress.value > 0.02f) {
                            drawCircle(
                                color = accent.copy(alpha = (1f - pulseProgress.value) * 0.50f),
                                radius = 14.dp.toPx() + 38.dp.toPx() * pulseProgress.value,
                                center = Offset(size.width * 0.48f, midY),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                            drawCircle(
                                color = accent.copy(alpha = (1f - pulseProgress.value) * 0.28f),
                                radius = 8.dp.toPx() + 24.dp.toPx() * pulseProgress.value,
                                center = Offset(size.width * 0.48f, midY),
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LoveIcon(
                                iconRes = LoveIcons.Heartbeat,
                                contentDescription = null,
                                tint = colors.textAccent,
                                size = 24.dp,
                                modifier = Modifier.graphicsLayer {
                                    val s = idleBeat + pulseProgress.value * 0.24f
                                    scaleX = s
                                    scaleY = s
                                },
                            )
                            Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                            Text(text = "Tap for heartbeat", style = LoveTheme.type.body4, color = colors.textPrimary)
                        }
                        Text(text = "Lub-dub", style = LoveTheme.type.monoCaption, color = colors.textAccent)
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    PokePattern.entries.forEach { pattern ->
                        val pokeIcon = when (pattern) {
                            PokePattern.HEARTBEAT -> LoveIcons.Heartbeat
                            PokePattern.WARM_SQUEEZE -> LoveIcons.HandHeart
                            PokePattern.CHECK_CHAT -> LoveIcons.Chat
                            PokePattern.URGENT_REACH -> LoveIcons.Bell
                            PokePattern.THINKING_OF_YOU -> LoveIcons.Sparkle
                            PokePattern.GENTLE_TAP -> LoveIcons.Poke
                        }
                        LoveCard(
                            outerRadius = LoveRadius.R16,
                            containerColor = colors.surfaceSecondary,
                            contentPadding = PaddingValues(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space100),
                            onClick = {
                                scope.launch {
                                    repository.sendPoke(pattern, whisperInput)
                                    whisperInput = ""
                                    pulseProgress.snapTo(0f)
                                    pulseProgress.animateTo(1f, animationSpec = tween(650))
                                    pulseProgress.animateTo(0f, animationSpec = spring(stiffness = Spring.StiffnessLow))
                                }
                            },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(LoveRadius.R12))
                                        .background(colors.surfaceAccentSubtle),
                                ) {
                                    LoveIcon(
                                        iconRes = pokeIcon,
                                        contentDescription = null,
                                        tint = colors.iconAccent,
                                        size = 22.dp,
                                    )
                                }
                                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                                Column {
                                    Text(text = pattern.label, style = LoveTheme.type.body4, color = colors.textPrimary)
                                    Text(text = pattern.subtitle, style = LoveTheme.type.caption5, color = colors.textSecondary)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                OutlinedTextField(
                    value = whisperInput,
                    onValueChange = { if (it.length <= 48) whisperInput = it },
                    placeholder = { Text("Add a short whisper with your poke...") },
                    singleLine = true,
                    shape = RoundedCornerShape(LoveRadius.R16),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Daily Love Note Card
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.Sparkle, contentDescription = null, tint = colors.iconAccent, size = 20.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(text = "Daily love note", style = LoveTheme.type.title2, color = colors.textPrimary)
                    }
                    Text(
                        text = if (activeQuote?.source == "gemini") "AI Note" else "Curated",
                        style = LoveTheme.type.caption4,
                        color = colors.textSecondary,
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    QuoteVoice.entries.forEach { voice ->
                        val active = voice == selectedVoice
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 42.dp)
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(if (active) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                .border(
                                    1.dp,
                                    if (active) colors.borderAction else colors.borderPrimary,
                                    RoundedCornerShape(LoveRadius.Full),
                                )
                                .clickable { tapFeedback(); selectedVoice = voice }
                                .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                        ) {
                            Text(
                                text = voice.label,
                                style = LoveTheme.type.caption4,
                                color = if (active) colors.textAccent else colors.textSecondary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                Text(
                    text = activeQuote?.text ?: "Tap generate for a fresh note written in your chosen tone.",
                    style = LoveTheme.type.title2,
                    color = colors.textPrimary,
                )

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                    LoveButton(
                        text = if (generatingQuote) "Writing..." else "New note",
                        leadingIcon = LoveIcons.Sparkle,
                        enabled = !generatingQuote,
                        onClick = {
                            scope.launch {
                                generatingQuote = true
                                repository.generateFreshQuote(selectedVoice, duration.totalDays, profile.partnerName)
                                generatingQuote = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    LoveButton(
                        text = "Send",
                        leadingIcon = LoveIcons.Send,
                        variant = LoveButtonVariant.Secondary,
                        enabled = activeQuote != null,
                        onClick = {
                            activeQuote?.let { q ->
                                scope.launch {
                                    repository.sendTextMessage(text = q.text, msgType = "quote")
                                    repository.showTopToast("Sent love note to ${profile.partnerName}")
                                    onNavigateToRoute("chat")
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Couple Rituals Quick Banner
            LoveCard(
                outerRadius = LoveRadius.R24,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onNavigateToRoute("rituals") },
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
                                .size(52.dp)
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(colors.surfaceAccentSubtle),
                        ) {
                            LoveIcon(iconRes = LoveIcons.Trophy, contentDescription = null, tint = colors.textAccent, size = 28.dp)
                        }
                        Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                        Column {
                            Text(text = "Daily Q · Wheel · Coupons", style = LoveTheme.type.title3, color = colors.textPrimary)
                            Text(text = "Answer today's prompt or spin for date night", style = LoveTheme.type.caption4, color = colors.textSecondary)
                        }
                    }
                    LoveStatusPill(label = "${profile.dailyQuestionStreak}d", iconRes = LoveIcons.Flame, tone = colors.warning)
                }
            }

            if (fridgeNote != null) {
                LoveCard(
                    outerRadius = LoveRadius.R24,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onNavigateToRoute("notes_tasks") },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.Note, contentDescription = null, tint = colors.iconAccent, size = 20.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(text = fridgeNote.title, style = LoveTheme.type.title3, color = colors.textPrimary)
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                    Text(text = fridgeNote.body, style = LoveTheme.type.body6, color = colors.textSecondary)
                }
            }

            if (nextEvent != null) {
                LoveCard(
                    outerRadius = LoveRadius.R24,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onNavigateToRoute("calendar") },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Coming up next", style = LoveTheme.type.caption4, color = colors.textAccent)
                            Text(text = nextEvent.title, style = LoveTheme.type.title3, color = colors.textPrimary)
                            val use24 = LocalUse24HourTime.current
                            val prettyTime = remember(nextEvent.timeLabel, use24) {
                                LoveTimeFormatter.formatStoredTimeLabel(nextEvent.timeLabel, use24)
                            }
                            Text(
                                text = "${nextEvent.dateIso}${if (prettyTime.isNotBlank()) " · $prettyTime" else ""}",
                                style = LoveTheme.type.monoCaption,
                                color = colors.textSecondary,
                            )
                        }
                        LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = "Open calendar", tint = colors.iconSubtle)
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePictureWidgetCard(
    photoPath: String,
    senderName: String,
    caption: String,
    updatedAtMs: Long,
    partnerName: String,
    onSnapToWidget: () -> Unit,
) {
    val colors = LoveTheme.colors
    var bmp by remember(photoPath, updatedAtMs) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(photoPath, updatedAtMs) {
        bmp = if (photoPath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val f = File(photoPath)
                if (f.exists() && f.length() > 0L) {
                    runCatching {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(photoPath, bounds)
                        var sample = 1
                        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                        while (maxSide / (sample * 2) >= 256) sample *= 2
                        BitmapFactory.decodeFile(photoPath, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
                    }.getOrNull()
                } else null
            }
        } else null
    }

    val use24Hour = LocalUse24HourTime.current
    val timeLabel = remember(updatedAtMs, use24Hour) {
        LoveTimeFormatter.formatEpochTime(updatedAtMs, use24Hour)
    }

    LoveCard(
        outerRadius = LoveRadius.R24,
        modifier = Modifier.fillMaxWidth(),
        onClick = onSnapToWidget,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(78.dp)
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(colors.surfaceSecondary)
                    .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16)),
            ) {
                val loaded = bmp
                if (loaded != null) {
                    Image(
                        bitmap = loaded,
                        contentDescription = "Latest widget photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    LoveIcon(iconRes = LoveIcons.CameraPlus, contentDescription = null, tint = colors.textAccent, size = 30.dp)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (bmp != null) "Picture widget · $senderName" else "Picture widget",
                    style = LoveTheme.type.title3,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (caption.isNotBlank()) caption else "Snap a filtered photo straight to $partnerName's home screen",
                    style = LoveTheme.type.body6,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (timeLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = "Updated $timeLabel", style = LoveTheme.type.monoCaption, color = colors.textAccent)
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(colors.actionPrimary),
            ) {
                LoveIcon(iconRes = LoveIcons.Camera, contentDescription = "Snap to widget", tint = colors.textOnAction, size = 22.dp)
            }
        }
    }
}

@Composable
private fun SharedLivingBloomCard(
    points: Int,
    pulsed: Boolean,
    onNurture: () -> Unit,
) {
    val colors = LoveTheme.colors
    val stage = when {
        points >= 80 -> "Radiant Garden"
        points >= 45 -> "Full Bloom"
        points >= 25 -> "Budding Rose"
        points >= 12 -> "Little Sprout"
        else -> "Warm Seed"
    }
    val petalCount = when {
        points >= 80 -> 8
        points >= 45 -> 6
        points >= 25 -> 5
        points >= 12 -> 3
        else -> 2
    }
    val sway by animateFloatAsState(
        targetValue = if (pulsed) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "bloom_pulse",
    )

    LoveCard(
        outerRadius = LoveRadius.R24,
        modifier = Modifier.fillMaxWidth(),
        onClick = onNurture,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // Flat Editorial Botanical Bloom Canvas
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(colors.surfaceSecondary)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16)),
            ) {
                val accent = colors.actionPrimary
                val leaf = colors.fertileTone
                Canvas(modifier = Modifier.size(44.dp)) {
                    val cx = size.width / 2f
                    val baseY = size.height * 0.85f
                    val topY = size.height * 0.36f
                    drawLine(
                        color = leaf,
                        start = Offset(cx, baseY),
                        end = Offset(cx, topY),
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    // Pair of leaves
                    drawCircle(color = leaf.copy(alpha = 0.85f), radius = 4.dp.toPx(), center = Offset(cx - 6.dp.toPx(), size.height * 0.64f))
                    drawCircle(color = leaf.copy(alpha = 0.85f), radius = 4.dp.toPx(), center = Offset(cx + 6.dp.toPx(), size.height * 0.58f))
                    // Blooming petals scaled by shared couple moments
                    val petalR = (5.2f * sway).dp.toPx()
                    val orbitR = (6.8f * sway).dp.toPx()
                    for (i in 0 until petalCount) {
                        val a = (i * (360.0 / petalCount)) * Math.PI / 180.0
                        drawCircle(
                            color = accent.copy(alpha = 0.88f),
                            radius = petalR,
                            center = Offset(cx + (cos(a) * orbitR).toFloat(), topY + (sin(a) * orbitR).toFloat()),
                        )
                    }
                    drawCircle(color = Color(0xFFF6D6A8), radius = 4.dp.toPx(), center = Offset(cx, topY))
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Our bloom · $stage", style = LoveTheme.type.title4, color = colors.textPrimary)
                Text(
                    text = "Grows with snaps, pokes & notes",
                    style = LoveTheme.type.caption5,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            LoveStatusPill(label = "$points pts", iconRes = LoveIcons.Sparkle, tone = colors.fertileTone)
        }
    }
}

@Composable
private fun HomeBigIconTile(
    iconRes: Int,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tileScale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.93f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "home_tile_$label",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 1.16f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "home_tile_icon_$label",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(RoundedCornerShape(LoveRadius.R16))
            .background(if (highlighted) colors.actionPrimary else colors.surfacePrimary)
            .border(1.dp, if (highlighted) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(bounded = true, color = if (highlighted) colors.textOnAction else colors.textAccent),
                onClick = onClick,
            )
            .padding(vertical = LoveSpacing.Space100, horizontal = LoveSpacing.Space50),
    ) {
        LoveIcon(
            iconRes = iconRes,
            contentDescription = label,
            tint = if (highlighted) colors.textOnAction else colors.textPrimary,
            size = 26.dp,
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
        )
        Spacer(modifier = Modifier.height(LoveSpacing.Space50))
        Text(
            text = label,
            style = LoveTheme.type.caption4,
            color = if (highlighted) colors.textOnAction else colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun CoupleDualAvatarBadge(
    myInitial: String,
    partnerInitial: String,
    myAvatarPath: String,
    partnerAvatarPath: String,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    var myBmp by remember(myAvatarPath) { mutableStateOf<ImageBitmap?>(null) }
    var partnerBmp by remember(partnerAvatarPath) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(myAvatarPath) {
        myBmp = if (myAvatarPath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val f = File(myAvatarPath)
                if (f.exists()) runCatching { BitmapFactory.decodeFile(myAvatarPath)?.asImageBitmap() }.getOrNull() else null
            }
        } else null
    }
    LaunchedEffect(partnerAvatarPath) {
        partnerBmp = if (partnerAvatarPath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val f = File(partnerAvatarPath)
                if (f.exists()) runCatching { BitmapFactory.decodeFile(partnerAvatarPath)?.asImageBitmap() }.getOrNull() else null
            }
        } else null
    }

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .width(62.dp)
            .defaultMinSize(minHeight = LoveSpacing.MinTouchTarget)
            .clickable { onClick() },
    ) {
        val resolvedMyBmp = myBmp
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.surfacePrimary)
                .border(1.5.dp, Color(0xFFE6C9A8), CircleShape),
        ) {
            if (resolvedMyBmp != null) {
                Image(bitmap = resolvedMyBmp, contentDescription = "Your portrait", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(text = myInitial.ifBlank { "Y" }, style = LoveTheme.type.title4, color = colors.textPrimary)
            }
        }
        val resolvedPartnerBmp = partnerBmp
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset(x = 22.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.surfaceSecondary)
                .border(1.5.dp, colors.actionPrimary, CircleShape),
        ) {
            if (resolvedPartnerBmp != null) {
                Image(bitmap = resolvedPartnerBmp, contentDescription = "Partner portrait", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(text = partnerInitial.ifBlank { "P" }, style = LoveTheme.type.title4, color = colors.textAccent)
            }
        }
    }
}

package com.loveconnect.app.feature.health

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.health.CyclePhase
import com.loveconnect.core.common.health.CyclePredictionEngine
import com.loveconnect.core.common.model.FlowLevel
import com.loveconnect.core.common.model.HealthSharingLevel
import com.loveconnect.core.common.model.PillPackType
import com.loveconnect.core.common.model.ProtectionMethod
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.database.entity.PillScheduleEntity
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveDatePickerField
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveSegmentedControl
import com.loveconnect.core.designsystem.components.LoveSelectChip
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.components.LoveTimePickerField
import com.loveconnect.core.designsystem.components.LoveWheelDatePickerDialog
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveMotion
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val SYMPTOM_CHIPS = listOf(
    "Cramps" to LoveIcons.Lightning,
    "Fatigue" to LoveIcons.Moon,
    "Headache" to LoveIcons.CloudRain,
    "Bloating" to LoveIcons.Circle,
    "Tender" to LoveIcons.Heart,
    "Calm" to LoveIcons.Coffee,
    "Happy" to LoveIcons.Smiley,
    "High energy" to LoveIcons.Sun,
)

private val SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

/**
 * Redesigned Cycle, Pills & Intimacy Suite (Clue + Flo + Stardust + MyTherapy inspired):
 *  - Interactive Radial Cycle Ring + 36-day scrollable Date Strip + 1-tap period start picker.
 *  - Live-synced 4x7 Birth-Control Pill Blister Pack with weekday headers, visual wheel pickers,
 *    and Priority Urgent Pill Alarm toggle for her.
 *  - Zero clipped buttons (LoveSegmentedControl "Full | Hints | Private" + FlowRow icon chips).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthScreen(
    repository: LoveRepository,
    onBack: () -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current
    val use24Hour = LocalUse24HourTime.current
    val reducedMotion = LoveTheme.reducedMotion

    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = com.loveconnect.core.database.prefs.CoupleProfilePrefs())
    val healthLogs by repository.healthLogsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val pillSchedule by repository.pillScheduleFlow.collectAsStateWithLifecycle(initialValue = null)
    val pillIntakes by repository.pillIntakesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var dayTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            dayTick++
        }
    }
    val today = remember(dayTick) { LocalDate.now() }
    var selectedDate by remember { mutableStateOf(today) }
    val selectedIso = selectedDate.toString()
    val logsByDate = remember(healthLogs) { healthLogs.associateBy { it.dateIso } }
    val selectedLog = logsByDate[selectedIso]

    var selectedProtection by remember { mutableStateOf(ProtectionMethod.PILL) }
    var selectedFlow by remember(selectedIso, selectedLog?.flowLevel) {
        mutableStateOf(runCatching { FlowLevel.valueOf(selectedLog?.flowLevel ?: "NONE") }.getOrDefault(FlowLevel.NONE))
    }
    var selectedSymptoms by remember(selectedIso, selectedLog?.symptomsCsv) {
        mutableStateOf(selectedLog?.symptomsCsv?.split(",")?.filter { it.isNotBlank() }?.toSet().orEmpty())
    }

    var showPeriodStartDialog by remember { mutableStateOf(false) }
    var showPillConfigDialog by remember { mutableStateOf(false) }

    val periodDates = remember(healthLogs) {
        healthLogs.filter { it.isPeriodDay }
            .mapNotNull { runCatching { LocalDate.parse(it.dateIso) }.getOrNull() }
            .toSet()
    }
    val periodStarts = remember(periodDates) {
        periodDates.sorted().filter { d -> !periodDates.contains(d.minusDays(1)) }
    }
    val suppressOvulation = pillSchedule != null && profile.suppressOvulationOnPills
    val forecast = remember(periodStarts, selectedDate, suppressOvulation) {
        CyclePredictionEngine.forecast(
            periodStartDates = periodStarts,
            today = selectedDate,
            suppressOvulation = suppressOvulation,
        )
    }

    val fertileStart = forecast?.fertileWindowStart
    val fertileEnd = forecast?.fertileWindowEnd
    val isSelectedFertile = fertileStart != null && fertileEnd != null &&
        !selectedDate.isBefore(fertileStart) &&
        !selectedDate.isAfter(fertileEnd)

    val selectedIntimacyCount = selectedLog?.intimacyCount ?: 0
    val last30IntimacyTotal = remember(healthLogs) { healthLogs.take(30).sumOf { it.intimacyCount } }
    val bestDayIntimacy = remember(healthLogs) { healthLogs.maxOfOrNull { it.intimacyCount } ?: 0 }
    val takenDates = remember(pillIntakes) { pillIntakes.filter { it.taken }.map { it.dateIso }.toSet() }
    val todayIso = today.toString()
    val todayPillTaken = todayIso in takenDates

    val stripDays = remember(today) { (-21..14).map { today.plusDays(it.toLong()) } }
    val stripState = rememberLazyListState(initialFirstVisibleItemIndex = 18)

    LoveBackgroundCanvas(slot = SurfaceSlot.SPACE) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LoveSpacing.Space200)
                .padding(top = LoveSpacing.Space200, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            // Compact Clean Header (Zero E2EE clutter!)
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
                            .clickable { tapFeedback(); onBack() },
                    ) {
                        LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                    Text(
                        text = "Cycle & care",
                        style = LoveTheme.type.heading6,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                        .clickable { tapFeedback(); showPillConfigDialog = true },
                ) {
                    LoveIcon(iconRes = LoveIcons.Bell, contentDescription = "Pill & alarm setup", tint = colors.textAccent)
                }
            }

            // 1. HERO: RADIAL CYCLE & OVULATION RING + SCROLLABLE DATE STRIP
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                // Scrollable Date Strip
                LazyRow(
                    state = stripState,
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(stripDays, key = { it.toString() }) { d ->
                        val isSel = d == selectedDate
                        val isToday = d == today
                        val isPer = d in periodDates
                        val isFert = fertileStart != null && fertileEnd != null && !d.isBefore(fertileStart) && !d.isAfter(fertileEnd)
                        val hasInt = (logsByDate[d.toString()]?.intimacyCount ?: 0) > 0
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .width(44.dp)
                                .height(64.dp)
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(if (isSel) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                .border(
                                    width = if (isSel) 2.dp else if (isToday) 1.dp else 1.dp,
                                    color = when {
                                        isSel -> colors.borderAction
                                        isToday -> colors.textAccent
                                        else -> colors.borderSubtle
                                    },
                                    shape = RoundedCornerShape(LoveRadius.R12),
                                )
                                .clickable { tapFeedback(); selectedDate = d },
                        ) {
                            Text(
                                text = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                                style = LoveTheme.type.caption5,
                                color = if (isSel) colors.textAccent else colors.textTertiary,
                            )
                            Text(
                                text = "${d.dayOfMonth}",
                                style = LoveTheme.type.monoBody,
                                color = colors.textPrimary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (isPer) Box(Modifier.size(5.dp).clip(CircleShape).background(colors.periodTone))
                                if (isFert) Box(Modifier.size(5.dp).clip(CircleShape).background(colors.fertileTone))
                                if (hasInt) Box(Modifier.size(5.dp).clip(CircleShape).background(colors.intimacyTone))
                            }
                        }
                    }
                }

                if (selectedDate != today) {
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Viewing ${selectedDate.format(SHORT_DATE_FMT)}",
                            style = LoveTheme.type.caption4,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = "Jump to Today",
                            style = LoveTheme.type.caption3,
                            color = colors.textAccent,
                            modifier = Modifier.clickable { tapFeedback(); selectedDate = today },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                // Radial Cycle Dial
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (forecast != null) {
                        val avgLen = forecast.averageCycleLength.coerceAtLeast(21)
                        val dayAngle by animateFloatAsState(
                            targetValue = ((forecast.currentCycleDay - 1).coerceIn(0, avgLen) * (360f / avgLen)) - 90f,
                            animationSpec = tween(LoveMotion.LayoutDurationMs, easing = LoveMotion.WeightedCurve),
                            label = "cycle_dial_angle",
                        )
                        val phaseTone = when (forecast.phase) {
                            CyclePhase.MENSTRUAL -> colors.periodTone
                            CyclePhase.OVULATORY -> colors.fertileTone
                            CyclePhase.PILL_ACTIVE -> colors.actionPrimary
                            CyclePhase.FOLLICULAR -> colors.textAccent
                            CyclePhase.LUTEAL -> colors.warning
                        }

                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(208.dp)) {
                            Canvas(modifier = Modifier.size(196.dp)) {
                                val strokeW = 14.dp.toPx()
                                val inset = strokeW / 2f + 6.dp.toPx()
                                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                                val topLeft = Offset(inset, inset)
                                val degPerDay = 360f / avgLen

                                // Base neutral ring
                                drawArc(
                                    color = colors.surfaceSecondary,
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                )
                                // Menstrual arc (Days 1..5)
                                drawArc(
                                    color = colors.periodTone,
                                    startAngle = -90f,
                                    sweepAngle = (5f * degPerDay - 4f).coerceAtLeast(12f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                )
                                val r = arcSize.width / 2f
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                if (!forecast.ovulationSuppressed) {
                                    // Fertile arc (approx ovulation - 5 .. ovulation + 1)
                                    val ovDay = (avgLen - 14).coerceIn(8, avgLen - 4)
                                    val fertStartDay = (ovDay - 5).coerceAtLeast(6)
                                    drawArc(
                                        color = colors.fertileTone,
                                        startAngle = -90f + fertStartDay * degPerDay,
                                        sweepAngle = (6f * degPerDay - 4f).coerceAtLeast(18f),
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                    )
                                    // Ovulation precision dot
                                    val ovRad = Math.toRadians((-90f + ovDay * degPerDay).toDouble())
                                    val ovPos = Offset(cx + (cos(ovRad) * r).toFloat(), cy + (sin(ovRad) * r).toFloat())
                                    drawCircle(color = colors.surfacePrimary, radius = 7.dp.toPx(), center = ovPos)
                                    drawCircle(color = colors.fertileTone, radius = 4.5.dp.toPx(), center = ovPos)
                                } else {
                                    // Hormonal pill-protection arc
                                    drawArc(
                                        color = colors.actionPrimary.copy(alpha = 0.45f),
                                        startAngle = -90f + 5f * degPerDay,
                                        sweepAngle = ((avgLen - 7) * degPerDay).coerceAtLeast(40f),
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                    )
                                }

                                // Current cycle day knob
                                val curRad = Math.toRadians(dayAngle.toDouble())
                                val curPos = Offset(cx + (cos(curRad) * r).toFloat(), cy + (sin(curRad) * r).toFloat())
                                drawCircle(color = colors.surfacePrimary, radius = 9.dp.toPx(), center = curPos)
                                drawCircle(
                                    color = phaseTone,
                                    radius = 9.dp.toPx(),
                                    center = curPos,
                                    style = Stroke(width = 3.dp.toPx()),
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = LoveSpacing.Space200),
                            ) {
                                Text(
                                    text = "Day ${forecast.currentCycleDay}",
                                    style = LoveTheme.type.monoCaption,
                                    color = colors.textSecondary,
                                )
                                val headline = when {
                                    selectedDate in periodDates -> "Period day"
                                    isSelectedFertile -> "Fertile window"
                                    forecast.daysUntilNextPeriod < 0 -> "${-forecast.daysUntilNextPeriod}d late"
                                    else -> "Period in ${forecast.daysUntilNextPeriod}d"
                                }
                                Text(
                                    text = headline,
                                    style = LoveTheme.type.title2,
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                )
                                Spacer(modifier = Modifier.height(LoveSpacing.Space25))
                                Text(
                                    text = forecast.phase.displayName,
                                    style = LoveTheme.type.caption3,
                                    color = phaseTone,
                                )
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(colors.surfaceSecondary)
                                .padding(LoveSpacing.Space200),
                        ) {
                            LoveIcon(iconRes = LoveIcons.Drop, contentDescription = null, tint = colors.periodTone, size = 32.dp)
                            Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                            Text(text = "Set your real cycle start date", style = LoveTheme.type.title3, color = colors.textPrimary)
                            Text(
                                text = "Syncs live to both phones with accurate ovulation & period dates.",
                                style = LoveTheme.type.caption4,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                // 1-Tap Period Toggle + Real Start Date Wheel Picker
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                    val isPeriodLoggedToday = selectedFlow != FlowLevel.NONE
                    LoveButton(
                        text = if (isPeriodLoggedToday) "Period logged" else "Log period",
                        leadingIcon = LoveIcons.Drop,
                        variant = if (isPeriodLoggedToday) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                        onClick = {
                            val nextFlow = if (isPeriodLoggedToday) FlowLevel.NONE else FlowLevel.MEDIUM
                            selectedFlow = nextFlow
                            scope.launch {
                                repository.updatePeriodLog(
                                    dateIso = selectedIso,
                                    isPeriodDay = nextFlow != FlowLevel.NONE,
                                    flowLevel = nextFlow,
                                    symptoms = selectedSymptoms,
                                )
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    LoveButton(
                        text = "Set start date",
                        leadingIcon = LoveIcons.Calendar,
                        variant = LoveButtonVariant.Secondary,
                        onClick = { showPeriodStartDialog = true },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (forecast != null) {
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                        val estOv = forecast.estimatedOvulationDate
                        if (forecast.ovulationSuppressed || estOv == null) {
                            CycleDateMiniTile(
                                iconRes = LoveIcons.ShieldCheck,
                                tone = colors.actionPrimary,
                                label = "Pill protection",
                                dateText = "${takenDates.size} logged",
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            CycleDateMiniTile(
                                iconRes = LoveIcons.Sparkle,
                                tone = colors.fertileTone,
                                label = "Ovulation est.",
                                dateText = estOv.format(SHORT_DATE_FMT),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        CycleDateMiniTile(
                            iconRes = LoveIcons.Drop,
                            tone = colors.periodTone,
                            label = "Next period",
                            dateText = forecast.predictedNextPeriodStart.format(SHORT_DATE_FMT),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.HandHeart, contentDescription = null, tint = colors.textAccent, size = 16.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(
                            text = forecast.phase.partnerCareHint,
                            style = LoveTheme.type.body6,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                    Text(
                        text = "Informational estimates only — not medical advice.",
                        style = LoveTheme.type.caption5,
                        color = colors.textTertiary,
                    )
                }
            }

            // 2. LIVE-SYNCED 4x7 BIRTH-CONTROL PILL BLISTER PACK + PRIORITY ALARM
            val schedule = pillSchedule
            val packType = runCatching { PillPackType.valueOf(schedule?.packType ?: "") }.getOrDefault(PillPackType.PACK_21_7)
            val packStart = remember(schedule?.packStartDateIso) {
                runCatching { LocalDate.parse(schedule?.packStartDateIso ?: "") }.getOrElse { today }
            }
            val remHour = schedule?.reminderHour ?: 21
            val remMin = schedule?.reminderMinute ?: 0
            val urgentOn = schedule?.urgentAlarmEnabled ?: false

            // Count missed active pills in the last 7 days before today
            val missedActiveCount = remember(packStart, packType, takenDates, today) {
                var missed = 0
                for (i in 0 until packType.activeDays.coerceAtMost(28)) {
                    val d = packStart.plusDays(i.toLong())
                    if (d.isBefore(today) && !d.isBefore(today.minusDays(7)) && d.toString() !in takenDates) {
                        missed++
                    }
                }
                missed
            }

            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(colors.pillTone.copy(alpha = 0.18f)),
                        ) {
                            LoveIcon(iconRes = LoveIcons.Pill, contentDescription = null, tint = colors.pillTone, size = 24.dp)
                        }
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Column {
                            Text(
                                text = schedule?.name ?: "Daily pill",
                                style = LoveTheme.type.title2,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val formattedPillTime = LoveTimeFormatter.formatHourMinute(remHour, remMin, use24Hour)
                            Text(
                                text = "${packType.shortLabel} · $formattedPillTime${if (urgentOn) " · Priority" else ""}",
                                style = LoveTheme.type.monoCaption,
                                color = if (urgentOn) colors.warning else colors.textSecondary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(LoveSpacing.Space50))
                    LoveStatusPill(
                        label = if (todayPillTaken) "Taken" else "Due",
                        iconRes = if (todayPillTaken) LoveIcons.CheckCircle else LoveIcons.Bell,
                        tone = if (todayPillTaken) colors.success else colors.warning,
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                // Clear header line showing BOTH real calendar date AND pill slot number (so Dec 10 never looks like Dec 11!)
                val todayPackSlot = remember(packStart, today) {
                    val diff = java.time.temporal.ChronoUnit.DAYS.between(packStart, today).toInt() + 1
                    if (diff in 1..28) diff else null
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = buildString {
                            append("Today: ")
                            append(today.format(SHORT_DATE_FMT))
                            if (todayPackSlot != null) append(" · Pill #$todayPackSlot")
                        },
                        style = LoveTheme.type.caption4,
                        color = colors.textAccent,
                    )
                    Text(
                        text = "Synced · ${profile.partnerName} sees live",
                        style = LoveTheme.type.caption5,
                        color = colors.success,
                    )
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))

                // Weekday alignment row matching the physical blister pack
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val dow = DayOfWeek.of(((packStart.dayOfWeek.value - 1 + col) % 7) + 1)
                        Text(
                            text = dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                            style = LoveTheme.type.caption5,
                            color = colors.textTertiary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space50))

                // 4x7 Blister Pack Grid (syncs live across BOTH phones!)
                Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space50)) {
                    for (row in 0 until 4) {
                        if (row == 3 && packType == PillPackType.PACK_21_7) {
                            Text(
                                text = "Break week",
                                style = LoveTheme.type.caption5,
                                color = colors.textTertiary,
                                modifier = Modifier.padding(top = LoveSpacing.Space25),
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            for (col in 0 until 7) {
                                val index = row * 7 + col
                                val pillDate = packStart.plusDays(index.toLong())
                                val iso = pillDate.toString()
                                val taken = iso in takenDates
                                val isBreak = index >= packType.activeDays
                                val isTodaySlot = pillDate == today
                                val isMissed = !taken && !isBreak && pillDate.isBefore(today)

                                val pillScale by animateFloatAsState(
                                    targetValue = if (taken && !reducedMotion) 1.05f else 1f,
                                    animationSpec = if (reducedMotion) tween(0) else spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                    label = "pill_scale_$index",
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .graphicsLayer {
                                            scaleX = pillScale
                                            scaleY = pillScale
                                        }
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                taken -> colors.pillTone
                                                isMissed -> colors.error.copy(alpha = 0.16f)
                                                isBreak -> colors.surfaceSubtle
                                                else -> colors.surfaceSecondary
                                            },
                                        )
                                        .clickable {
                                            tapFeedback()
                                            scope.launch {
                                                repository.togglePillTaken(iso, schedule?.id ?: "pill_primary", taken)
                                            }
                                        },
                                ) {
                                    if (isBreak && !taken) {
                                        val dashColor = colors.borderSubtle
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            drawCircle(
                                                color = dashColor,
                                                radius = size.minDimension / 2f - 1.dp.toPx(),
                                                style = Stroke(
                                                    width = 1.dp.toPx(),
                                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                                                ),
                                            )
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .border(
                                                    width = if (isTodaySlot) 2.dp else 1.dp,
                                                    color = when {
                                                        isTodaySlot -> colors.borderAction
                                                        isMissed -> colors.error
                                                        else -> colors.borderPrimary
                                                    },
                                                    shape = CircleShape,
                                                ),
                                        )
                                    }
                                    Text(
                                        text = when {
                                            taken -> "✓"
                                            isMissed -> "!"
                                            else -> "${pillDate.dayOfMonth}"
                                        },
                                        style = LoveTheme.type.monoCaption,
                                        color = when {
                                            taken -> colors.textOnPill
                                            isMissed -> colors.error
                                            isTodaySlot -> colors.textAccent
                                            else -> colors.textSecondary
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                if (missedActiveCount > 0) {
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.surfaceSecondary)
                            .border(1.dp, colors.warning, RoundedCornerShape(LoveRadius.R12))
                            .padding(LoveSpacing.Space100),
                    ) {
                        LoveIcon(iconRes = LoveIcons.Warning, contentDescription = null, tint = colors.warning, size = 18.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(
                            text = if (missedActiveCount == 1) "1 missed pill recently — tap its circle if already taken."
                            else "$missedActiveCount missed pills recently — check your pack guide if needed.",
                            style = LoveTheme.type.caption4,
                            color = colors.textPrimary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                LoveButton(
                    text = if (todayPillTaken) "Today's pill logged (undo)" else "Mark today's pill taken",
                    leadingIcon = if (todayPillTaken) LoveIcons.CheckCircle else LoveIcons.Pill,
                    variant = if (todayPillTaken) LoveButtonVariant.Secondary else LoveButtonVariant.Primary,
                    onClick = {
                        scope.launch {
                            repository.togglePillTaken(todayIso, schedule?.id ?: "pill_primary", todayPillTaken)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                // Quick Tappable Strip for Priority Reminder & Pack Setup
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfaceSecondary)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                        .clickable { tapFeedback(); showPillConfigDialog = true }
                        .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space100),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        LoveIcon(
                            iconRes = LoveIcons.Bell,
                            contentDescription = null,
                            tint = if (urgentOn) colors.warning else colors.textAccent,
                            size = 18.dp,
                        )
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Column {
                            Text(
                                text = if (urgentOn) "Priority pill alarm: ON" else "Reminder & pack setup",
                                style = LoveTheme.type.title4,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Synced live · Tap to edit pack start, time, or priority alarm",
                                style = LoveTheme.type.caption5,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    LoveIcon(iconRes = LoveIcons.CaretRight, contentDescription = "Configure pill alarm", tint = colors.iconSubtle, size = 16.dp)
                }
            }

            // 3. DAILY CHECK-IN CARD (Flow + Symptoms — FlowRow, ZERO edge clipping!)
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Daily check-in", style = LoveTheme.type.title2, color = colors.textPrimary)
                    Text(
                        text = if (selectedDate == today) "Today" else selectedDate.format(SHORT_DATE_FMT),
                        style = LoveTheme.type.monoCaption,
                        color = colors.textAccent,
                    )
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Text(text = "Flow", style = LoveTheme.type.title4, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                ) {
                    FlowLevel.entries.forEach { level ->
                        LoveSelectChip(
                            label = level.label,
                            iconRes = if (level == FlowLevel.NONE) LoveIcons.Circle else LoveIcons.Drop,
                            tone = colors.periodTone,
                            selected = level == selectedFlow,
                            onClick = {
                                selectedFlow = level
                                scope.launch {
                                    repository.updatePeriodLog(
                                        dateIso = selectedIso,
                                        isPeriodDay = level != FlowLevel.NONE,
                                        flowLevel = level,
                                        symptoms = selectedSymptoms,
                                    )
                                }
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))
                Text(text = "Symptoms & energy", style = LoveTheme.type.title4, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                ) {
                    SYMPTOM_CHIPS.forEach { (sym, iconRes) ->
                        val active = sym in selectedSymptoms
                        LoveSelectChip(
                            label = sym,
                            iconRes = iconRes,
                            tone = colors.textAccent,
                            selected = active,
                            onClick = {
                                val next = if (active) selectedSymptoms - sym else selectedSymptoms + sym
                                selectedSymptoms = next
                                scope.launch {
                                    repository.updatePeriodLog(
                                        dateIso = selectedIso,
                                        isPeriodDay = selectedFlow != FlowLevel.NONE,
                                        flowLevel = selectedFlow,
                                        symptoms = next,
                                    )
                                }
                            },
                        )
                    }
                }
            }

            // 4. DAILY INTIMACY LOG CARD
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LoveIcon(iconRes = LoveIcons.Flame, contentDescription = null, tint = colors.intimacyTone, size = 22.dp)
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        Text(text = "Intimacy log", style = LoveTheme.type.title2, color = colors.textPrimary)
                    }
                    if (isSelectedFertile) {
                        LoveStatusPill(label = "Fertile", iconRes = LoveIcons.Sparkle, tone = colors.fertileTone)
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfaceSecondary)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                        .padding(LoveSpacing.Space100),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.surfacePrimary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                            .clickable(enabled = selectedIntimacyCount > 0) {
                                tapFeedback()
                                scope.launch { repository.adjustDailyIntimacyCount(selectedIso, -1) }
                            },
                    ) {
                        LoveIcon(
                            iconRes = LoveIcons.Minus,
                            contentDescription = "Decrease",
                            tint = if (selectedIntimacyCount > 0) colors.textPrimary else colors.textTertiary,
                        )
                    }
                    val counterBounce = remember { Animatable(1f) }
                    androidx.compose.runtime.LaunchedEffect(selectedIntimacyCount) {
                        if (!reducedMotion && selectedIntimacyCount > 0) {
                            counterBounce.snapTo(1.26f)
                            counterBounce.animateTo(
                                1f,
                                spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$selectedIntimacyCount",
                            style = LoveTheme.type.monoHero,
                            color = colors.textPrimary,
                            modifier = Modifier.graphicsLayer {
                                scaleX = counterBounce.value
                                scaleY = counterBounce.value
                            },
                        )
                        Text(
                            text = if (selectedDate == today) "today" else selectedDate.format(SHORT_DATE_FMT),
                            style = LoveTheme.type.caption4,
                            color = colors.textSecondary,
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.actionPrimary)
                            .clickable {
                                tapFeedback()
                                scope.launch {
                                    repository.adjustDailyIntimacyCount(selectedIso, +1, protection = selectedProtection)
                                }
                            },
                    ) {
                        LoveIcon(iconRes = LoveIcons.Plus, contentDescription = "Add", tint = colors.textOnAction)
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                // Short non-truncating Protection Chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                ) {
                    ProtectionMethod.entries.forEach { method ->
                        val icon = when (method) {
                            ProtectionMethod.PILL -> LoveIcons.Pill
                            ProtectionMethod.CONDOM -> LoveIcons.ShieldCheck
                            ProtectionMethod.NONE -> LoveIcons.Heart
                            ProtectionMethod.OTHER -> LoveIcons.Sparkle
                        }
                        LoveSelectChip(
                            label = method.shortLabel,
                            iconRes = icon,
                            selected = method == selectedProtection,
                            onClick = { selectedProtection = method },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "30d total: $last30IntimacyTotal", style = LoveTheme.type.monoCaption, color = colors.textSecondary)
                    Text(text = "Best day: $bestDayIntimacy", style = LoveTheme.type.monoCaption, color = colors.textAccent)
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                val countsByDate = remember(healthLogs) { healthLogs.associate { it.dateIso to it.intimacyCount } }
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space25), modifier = Modifier.fillMaxWidth()) {
                    for (daysAgo in 13 downTo 0) {
                        val d = today.minusDays(daysAgo.toLong())
                        val cnt = countsByDate[d.toString()] ?: 0
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(LoveRadius.R6))
                                .background(
                                    when {
                                        cnt >= 2 -> colors.actionPrimary
                                        cnt == 1 -> colors.actionPrimary.copy(alpha = 0.55f)
                                        else -> colors.surfaceSecondary
                                    },
                                )
                                .clickable { tapFeedback(); selectedDate = d },
                        ) {
                            if (cnt > 0) {
                                Text(text = "$cnt", style = LoveTheme.type.monoCaption, color = colors.textOnAction)
                            }
                        }
                    }
                }
            }

            // 5. PARTNER SYNC & PRIVACY CONTROL (Zero clipping: Full | Hints | Private!)
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Text(text = "Partner sharing", style = LoveTheme.type.title2, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                LoveSegmentedControl(
                    options = listOf(
                        Triple(HealthSharingLevel.FULL, "Full", LoveIcons.Users),
                        Triple(HealthSharingLevel.HINTS_ONLY, "Hints", LoveIcons.HandHeart),
                        Triple(HealthSharingLevel.PRIVATE, "Private", LoveIcons.Lock),
                    ),
                    selected = profile.healthSharingLevel,
                    onSelect = { lvl -> scope.launch { repository.updateHealthSharing(lvl) } },
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                val previewCopy = when (profile.healthSharingLevel) {
                    HealthSharingLevel.FULL -> "${profile.partnerName} sees your live cycle calendar, pill pack status, and intimacy log."
                    HealthSharingLevel.HINTS_ONLY -> "${profile.partnerName} only sees gentle care hints & pill reminders — never detailed symptoms."
                    HealthSharingLevel.PRIVATE -> "Kept strictly on your phone only. Nothing syncs to ${profile.partnerName}."
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LoveRadius.R12))
                        .background(colors.surfaceSecondary)
                        .padding(LoveSpacing.Space100),
                ) {
                    Text(text = previewCopy, style = LoveTheme.type.caption4, color = colors.textSecondary)
                }
            }

            // 6. MISSED-PILL QUICK GUIDE
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                    LoveIcon(iconRes = LoveIcons.ShieldCheck, contentDescription = null, tint = colors.actionPrimary, size = 18.dp)
                    Text(text = "Missed-pill quick guide", style = LoveTheme.type.title3, color = colors.textPrimary)
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                Text(
                    text = "If 1 active pill is late (<24h): take it as soon as you remember and take the next one at your usual time. If 2+ active pills are missed, take the most recent pill now and use backup protection for 7 days.",
                    style = LoveTheme.type.body6,
                    color = colors.textSecondary,
                )
            }
        }
    }

    // Wheel Date Picker Dialog for Real Last Period Start Date
    if (showPeriodStartDialog) {
        LoveWheelDatePickerDialog(
            title = "Last period start date",
            initialDate = periodStarts.lastOrNull() ?: today,
            onDismiss = { showPeriodStartDialog = false },
            onConfirm = { picked ->
                showPeriodStartDialog = false
                scope.launch { repository.resetAndSetPeriodStart(picked.toString(), durationDays = 5) }
            },
        )
    }

    // Pill Pack & Priority Alarm Config Dialog (Scrollable Date & Time Pickers!)
    if (showPillConfigDialog) {
        PillAlarmConfigDialog(
            schedule = pillSchedule,
            partnerName = profile.partnerName,
            suppressOvulationOnPills = profile.suppressOvulationOnPills,
            onToggleSuppressOvulation = { enabled ->
                scope.launch { repository.setSuppressOvulationOnPills(enabled) }
            },
            onTestLockscreenAlarm = {
                val testIntent = Intent(context, PillAlarmActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(PillAlarmReceiver.EXTRA_PILL_NAME, pillSchedule?.name ?: "Daily pill")
                    putExtra(PillAlarmReceiver.EXTRA_SNOOZE_MIN, pillSchedule?.snoozeMinutes ?: 15)
                    putExtra(PillAlarmReceiver.EXTRA_URGENT, true)
                    putExtra(PillAlarmReceiver.EXTRA_DISCREET, pillSchedule?.discreetNotification ?: false)
                }
                runCatching { context.startActivity(testIntent) }
            },
            onDismiss = { showPillConfigDialog = false },
            onSave = { updated ->
                showPillConfigDialog = false
                scope.launch { repository.savePillSchedule(updated) }
            },
            onResetPackIntakes = { startIso ->
                showPillConfigDialog = false
                scope.launch { repository.resetPillPackIntakes(startIso) }
            },
            onOpenFullScreenIntentSettings = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT))
                    }
                }
            },
        )
    }
}

@Composable
private fun CycleDateMiniTile(
    iconRes: Int,
    tone: Color,
    label: String,
    dateText: String,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(LoveRadius.R12))
            .background(colors.surfaceSecondary)
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R12))
            .padding(LoveSpacing.Space100),
    ) {
        LoveIcon(iconRes = iconRes, contentDescription = null, tint = tone, size = 18.dp)
        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
        Column {
            Text(text = label, style = LoveTheme.type.caption5, color = colors.textSecondary, maxLines = 1)
            Text(text = dateText, style = LoveTheme.type.monoBody, color = colors.textPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun PillAlarmConfigDialog(
    schedule: PillScheduleEntity?,
    partnerName: String,
    suppressOvulationOnPills: Boolean,
    onToggleSuppressOvulation: (Boolean) -> Unit,
    onTestLockscreenAlarm: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (PillScheduleEntity) -> Unit,
    onResetPackIntakes: (String) -> Unit,
    onOpenFullScreenIntentSettings: () -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    var packType by remember {
        mutableStateOf(runCatching { PillPackType.valueOf(schedule?.packType ?: "") }.getOrDefault(PillPackType.PACK_21_7))
    }
    var startIso by remember { mutableStateOf(schedule?.packStartDateIso ?: today.toString()) }
    var hour by remember { mutableIntStateOf(schedule?.reminderHour ?: 21) }
    var minute by remember { mutableIntStateOf(schedule?.reminderMinute ?: 0) }
    var urgentAlarm by remember { mutableStateOf(schedule?.urgentAlarmEnabled ?: false) }
    var snoozeMin by remember { mutableIntStateOf(schedule?.snoozeMinutes ?: 15) }
    var discreet by remember { mutableStateOf(schedule?.discreetNotification ?: false) }
    var partnerBackup by remember { mutableStateOf(schedule?.partnerBackupEnabled ?: true) }

    val dialogLifecycle = LocalLifecycleOwner.current
    fun checkNeedsFsi(): Boolean =
        urgentAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            runCatching { context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == false }.getOrDefault(false)

    var needsFsiPerm by remember(urgentAlarm) { mutableStateOf(checkNeedsFsi()) }
    DisposableEffect(dialogLifecycle, urgentAlarm) {
        needsFsiPerm = checkNeedsFsi()
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                needsFsiPerm = checkNeedsFsi()
            }
        }
        dialogLifecycle.lifecycle.addObserver(obs)
        onDispose { dialogLifecycle.lifecycle.removeObserver(obs) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                .verticalScroll(rememberScrollState())
                .padding(LoveSpacing.Space200),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
        ) {
            Text(text = "Pill pack & reminder", style = LoveTheme.type.title2, color = colors.textPrimary)

            LoveSegmentedControl(
                options = listOf(
                    Triple(PillPackType.PACK_21_7, "21/7", null),
                    Triple(PillPackType.PACK_24_4, "24/4", null),
                    Triple(PillPackType.PACK_28_CONTINUOUS, "28-day", null),
                ),
                selected = packType,
                onSelect = { packType = it },
            )

            LoveDatePickerField(
                label = "Pack start date",
                dateIso = startIso,
                onDateSelected = { startIso = it },
            )

            LoveTimePickerField(
                label = "Daily reminder time",
                hour24 = hour,
                minute = minute,
                onTimeSelected = { h, m -> hour = h; minute = m },
            )

            // Priority Urgent Alarm Toggle for her!
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Priority alarm reminder", style = LoveTheme.type.title4, color = colors.textPrimary)
                    Text(text = "Alarm-volume alert & wake screen until logged", style = LoveTheme.type.caption5, color = colors.textSecondary)
                }
                Switch(checked = urgentAlarm, onCheckedChange = { urgentAlarm = it })
            }

            if (urgentAlarm) {
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50), modifier = Modifier.fillMaxWidth()) {
                    listOf(10, 15, 30).forEach { mins ->
                        LoveSelectChip(
                            label = "Snooze ${mins}m",
                            selected = snoozeMin == mins,
                            onClick = { snoozeMin = mins },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (needsFsiPerm) {
                    LoveButton(
                        text = "Allow full-screen alarm",
                        leadingIcon = LoveIcons.Bell,
                        variant = LoveButtonVariant.Secondary,
                        onClick = onOpenFullScreenIntentSettings,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Discreet notification text", style = LoveTheme.type.title4, color = colors.textPrimary)
                    Text(text = "Shows \"Daily check-in\" on lockscreen", style = LoveTheme.type.caption5, color = colors.textSecondary)
                }
                Switch(checked = discreet, onCheckedChange = { discreet = it })
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Partner backup nudge", style = LoveTheme.type.title4, color = colors.textPrimary)
                    Text(text = "Alerts $partnerName if unlogged", style = LoveTheme.type.caption5, color = colors.textSecondary)
                }
                Switch(checked = partnerBackup, onCheckedChange = { partnerBackup = it })
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Pills suppress ovulation", style = LoveTheme.type.title4, color = colors.textPrimary)
                    Text(text = "Hides fertile window & ovulation phase while on active pills", style = LoveTheme.type.caption5, color = colors.textSecondary)
                }
                Switch(checked = suppressOvulationOnPills, onCheckedChange = onToggleSuppressOvulation)
            }

            LoveButton(
                text = "Test lockscreen alarm",
                leadingIcon = LoveIcons.Bell,
                variant = LoveButtonVariant.Secondary,
                onClick = onTestLockscreenAlarm,
                modifier = Modifier.fillMaxWidth(),
            )

            LoveButton(
                text = "Start fresh pack (clear checks)",
                variant = LoveButtonVariant.Tertiary,
                onClick = { onResetPackIntakes(startIso) },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                LoveButton(
                    text = "Cancel",
                    variant = LoveButtonVariant.Secondary,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                LoveButton(
                    text = "Save",
                    leadingIcon = LoveIcons.Check,
                    onClick = {
                        onSave(
                            PillScheduleEntity(
                                id = schedule?.id ?: "pill_primary",
                                name = schedule?.name ?: "Daily pill",
                                packType = packType.name,
                                packStartDateIso = startIso,
                                reminderHour = hour,
                                reminderMinute = minute,
                                partnerBackupNudgeMinutes = schedule?.partnerBackupNudgeMinutes ?: 45,
                                partnerBackupEnabled = partnerBackup,
                                pillsRemainingInStock = schedule?.pillsRemainingInStock ?: 28,
                                urgentAlarmEnabled = urgentAlarm,
                                snoozeMinutes = snoozeMin,
                                discreetNotification = discreet,
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

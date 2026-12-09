package com.loveconnect.app.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.health.CyclePredictionEngine
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.common.time.MonthsaryCalculator
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveDatePickerField
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.components.LoveTimePickerField
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(
    repository: LoveRepository,
    onBack: () -> Unit,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current
    val use24Hour = LocalUse24HourTime.current
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = com.loveconnect.core.database.prefs.CoupleProfilePrefs())
    val events by repository.calendarEventsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val tasks by repository.tasksFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val healthLogs by repository.healthLogsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showCycleOverlay by remember { mutableStateOf(true) }
    var showAddForm by remember { mutableStateOf(false) }
    var eventTitle by remember { mutableStateOf("") }
    var eventHour by remember { mutableIntStateOf(19) }
    var eventMinute by remember { mutableIntStateOf(0) }
    var eventNotes by remember { mutableStateOf("") }

    val startDate = remember(profile.relationshipStartIso) {
        runCatching { LocalDate.parse(profile.relationshipStartIso) }.getOrElse { LocalDate.now().minusMonths(8) }
    }
    val milestones = remember(startDate, profile.monthEndPolicy) {
        MonthsaryCalculator.upcomingMilestones(startDate, LocalDate.now(), profile.monthEndPolicy)
    }

    val periodDates = remember(healthLogs) {
        healthLogs.filter { it.isPeriodDay }.mapNotNull { runCatching { LocalDate.parse(it.dateIso) }.getOrNull() }.toSet()
    }
    val periodStarts = remember(periodDates) {
        periodDates.sorted().filter { d -> !periodDates.contains(d.minusDays(1)) }
    }
    val forecast = remember(periodStarts) {
        CyclePredictionEngine.forecast(periodStarts, LocalDate.now())
    }

    val eventDates = remember(events) { events.map { it.dateIso }.toSet() }
    val taskDates = remember(tasks) { tasks.mapNotNull { it.dueDateIso }.toSet() }
    val selectedDateEvents = events.filter { it.dateIso == selectedDate.toString() }

    LoveBackgroundCanvas(slot = SurfaceSlot.SPACE) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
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
                            .clickable { tapFeedback(); onBack() },
                    ) {
                        LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                    Text(text = "Shared calendar", style = LoveTheme.type.heading5, color = colors.textPrimary)
                }
                LoveStatusPill(
                    label = if (showCycleOverlay) "Cycle on" else "Cycle off",
                    iconRes = LoveIcons.Drop,
                    tone = if (showCycleOverlay) colors.periodTone else colors.iconSubtle,
                    modifier = Modifier.clickable { tapFeedback(); showCycleOverlay = !showCycleOverlay },
                )
            }

            // Month Grid Card
            LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LoveButton(
                        text = "Prev",
                        variant = LoveButtonVariant.Secondary,
                        onClick = { displayedMonth = displayedMonth.minusMonths(1) },
                    )
                    Text(
                        text = "${displayedMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${displayedMonth.year}",
                        style = LoveTheme.type.title2,
                        color = colors.textPrimary,
                    )
                    LoveButton(
                        text = "Next",
                        variant = LoveButtonVariant.Secondary,
                        onClick = { displayedMonth = displayedMonth.plusMonths(1) },
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { d ->
                        Text(
                            text = d,
                            style = LoveTheme.type.caption4,
                            color = colors.textTertiary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space75))

                val firstOfMonth = displayedMonth.atDay(1)
                val leadingEmpty = firstOfMonth.dayOfWeek.value - 1
                val totalDays = displayedMonth.lengthOfMonth()
                val totalCells = ((leadingEmpty + totalDays + 6) / 7) * 7

                Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space50)) {
                    for (week in 0 until (totalCells / 7)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            for (dow in 0 until 7) {
                                val dayNum = week * 7 + dow - leadingEmpty + 1
                                if (dayNum !in 1..totalDays) {
                                    Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                } else {
                                    val date = displayedMonth.atDay(dayNum)
                                    val iso = date.toString()
                                    val isSelected = date == selectedDate
                                    val hasEvent = iso in eventDates || iso in taskDates
                                    val isPeriod = showCycleOverlay && date in periodDates
                                    val isFertile = showCycleOverlay && forecast != null &&
                                        !date.isBefore(forecast.fertileWindowStart) &&
                                        !date.isAfter(forecast.fertileWindowEnd)
                                    val isMonthsaryDay = date.dayOfMonth == startDate.dayOfMonth

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(LoveRadius.R12))
                                            .background(
                                                when {
                                                    isSelected -> colors.actionPrimary
                                                    isPeriod -> colors.periodTone.copy(alpha = 0.22f)
                                                    isFertile -> colors.fertileTone.copy(alpha = 0.18f)
                                                    else -> colors.surfaceSecondary
                                                },
                                            )
                                            .border(
                                                1.dp,
                                                if (isMonthsaryDay) colors.borderAction else colors.borderSubtle,
                                                RoundedCornerShape(LoveRadius.R12),
                                            )
                                            .clickable { tapFeedback(); selectedDate = date },
                                    ) {
                                        Text(
                                            text = "$dayNum",
                                            style = LoveTheme.type.monoCaption,
                                            color = if (isSelected) colors.textOnAction else colors.textPrimary,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (hasEvent) {
                                                Box(Modifier.size(4.dp).clip(CircleShape).background(if (isSelected) colors.textOnAction else colors.textAccent))
                                            }
                                            if (isPeriod) {
                                                Box(Modifier.size(4.dp).clip(CircleShape).background(colors.periodTone))
                                            }
                                            if (isFertile) {
                                                Box(Modifier.size(4.dp).clip(CircleShape).background(colors.fertileTone))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "Plans for $selectedDate", style = LoveTheme.type.title2, color = colors.textPrimary)
                LoveButton(
                    text = if (showAddForm) "Close" else "Add plan",
                    leadingIcon = LoveIcons.Plus,
                    variant = LoveButtonVariant.Primary,
                    onClick = { showAddForm = !showAddForm },
                )
            }

            if (showAddForm) {
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = eventTitle,
                        onValueChange = { eventTitle = it },
                        label = { Text("Event title") },
                        singleLine = true,
                        shape = RoundedCornerShape(LoveRadius.R16),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    LoveDatePickerField(
                        label = "Date",
                        dateIso = selectedDate.toString(),
                        onDateSelected = { iso ->
                            runCatching { LocalDate.parse(iso) }.onSuccess {
                                selectedDate = it
                                displayedMonth = YearMonth.from(it)
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    LoveTimePickerField(
                        label = "Time",
                        hour24 = eventHour,
                        minute = eventMinute,
                        onTimeSelected = { h, m -> eventHour = h; eventMinute = m },
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    OutlinedTextField(
                        value = eventNotes,
                        onValueChange = { eventNotes = it },
                        label = { Text("Notes") },
                        shape = RoundedCornerShape(LoveRadius.R16),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    LoveButton(
                        text = "Save to shared calendar",
                        leadingIcon = LoveIcons.Check,
                        enabled = eventTitle.isNotBlank(),
                        onClick = {
                            val titleToSave = eventTitle
                            val timeLabel = String.format(Locale.US, "%02d:%02d", eventHour, eventMinute)
                            val notesToSave = eventNotes
                            eventTitle = ""
                            eventNotes = ""
                            showAddForm = false
                            scope.launch {
                                repository.addCalendarEvent(
                                    title = titleToSave,
                                    dateIso = selectedDate.toString(),
                                    timeLabel = timeLabel,
                                    category = "DATE_NIGHT",
                                    notes = notesToSave,
                                )
                                repository.showTopToast("Saved '$titleToSave'")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (selectedDateEvents.isEmpty()) {
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No shared plans pinned on $selectedDate yet.",
                        style = LoveTheme.type.body6,
                        color = colors.textSecondary,
                    )
                }
            } else {
                selectedDateEvents.forEach { evt ->
                    LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = evt.title, style = LoveTheme.type.title3, color = colors.textPrimary)
                                val formattedTime = LoveTimeFormatter.formatStoredTimeLabel(evt.timeLabel, use24Hour)
                                Text(
                                    text = "${evt.dateIso}${if (formattedTime.isNotBlank()) " · $formattedTime" else ""}",
                                    style = LoveTheme.type.monoCaption,
                                    color = colors.textAccent,
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .clickable {
                                        tapFeedback()
                                        scope.launch { repository.deleteCalendarEvent(evt.id) }
                                    },
                            ) {
                                LoveIcon(iconRes = LoveIcons.Trash, contentDescription = "Delete plan", tint = colors.iconSubtle, size = 18.dp)
                            }
                        }
                        if (evt.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                            Text(text = evt.notes, style = LoveTheme.type.body6, color = colors.textSecondary)
                        }
                    }
                }
            }

            Text(text = "Monthsary & milestones", style = LoveTheme.type.title2, color = colors.textPrimary)
            milestones.forEach { m ->
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            Text(text = m.title, style = LoveTheme.type.title3, color = colors.textPrimary)
                            Text(text = m.date.toString(), style = LoveTheme.type.monoCaption, color = colors.textSecondary)
                        }
                        LoveStatusPill(
                            label = if (m.daysRemaining == 0L) "Today" else "In ${m.daysRemaining}d",
                            iconRes = LoveIcons.Heart,
                            tone = colors.textAccent,
                        )
                    }
                }
            }
        }
    }
}

package com.loveconnect.app.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import com.loveconnect.app.util.CalendarAuthResult
import com.loveconnect.app.util.GoogleCalendarAuthHelper
import com.loveconnect.core.network.calendar.GoogleCalendarEventDto
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import androidx.compose.ui.platform.LocalContext
import com.loveconnect.core.common.health.CyclePredictionEngine
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.time.CalendarEventSnapshot
import com.loveconnect.core.common.time.CalendarRecurrenceEngine
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.common.time.MonthsaryCalculator
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveConfirmDeleteDialog
import com.loveconnect.core.designsystem.components.LoveDatePickerField
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveSelectChip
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

@OptIn(ExperimentalLayoutApi::class)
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
    var eventCategory by remember { mutableStateOf(CalendarRecurrenceEngine.CATEGORY_DATE_NIGHT) }
    var eventHour by remember { mutableIntStateOf(19) }
    var eventMinute by remember { mutableIntStateOf(0) }
    var eventNotes by remember { mutableStateOf("") }
    var pendingDeleteEventId by remember { mutableStateOf<String?>(null) }
    var syncingGcal by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val gcalConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { res ->
        val token = GoogleCalendarAuthHelper.extractTokenFromConsentResult(context, res.data)
        if (!token.isNullOrBlank()) {
            scope.launch {
                syncingGcal = true
                repository.syncGoogleCalendarNow(token)
                    .onSuccess { cnt -> repository.showTopToast("Synced $cnt Google Calendar events") }
                    .onFailure { err -> repository.showTopToast(err.message ?: "Calendar sync failed", isError = true) }
                syncingGcal = false
            }
        }
    }
    val gcalEvents = remember(profile.googleCalendarEventsJson) {
        if (profile.googleCalendarEventsJson.isBlank()) emptyList()
        else runCatching {
            Json { ignoreUnknownKeys = true }.decodeFromString(
                ListSerializer(GoogleCalendarEventDto.serializer()),
                profile.googleCalendarEventsJson,
            )
        }.getOrDefault(emptyList())
    }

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

    val today = remember { LocalDate.now() }
    val settingsBirthdays = remember(profile.myName, profile.myBirthdayIso, profile.partnerName, profile.partnerBirthdayIso) {
        CalendarRecurrenceEngine.buildSettingsBirthdaySnapshots(
            myName = profile.myName,
            myBirthdayIso = profile.myBirthdayIso,
            partnerName = profile.partnerName,
            partnerBirthdayIso = profile.partnerBirthdayIso,
        )
    }
    val eventSnapshots = remember(events, settingsBirthdays) {
        events.map { CalendarEventSnapshot(it.id, it.title, it.dateIso, it.timeLabel, it.category, it.notes) } + settingsBirthdays
    }
    val taskDates = remember(tasks) { tasks.mapNotNull { it.dueDateIso }.toSet() }
    val selectedDateSnapshots = remember(eventSnapshots, selectedDate) {
        eventSnapshots.filter { CalendarRecurrenceEngine.occursOnDate(it, selectedDate) }
    }
    val recurringBirthdays = remember(eventSnapshots, today) {
        eventSnapshots.mapNotNull { snap ->
            if (!CalendarRecurrenceEngine.isRecurringBirthday(snap.category)) return@mapNotNull null
            val nextDate = CalendarRecurrenceEngine.nextOccurrence(snap, today) ?: return@mapNotNull null
            val days = CalendarRecurrenceEngine.daysUntilNext(snap, today) ?: return@mapNotNull null
            val age = CalendarRecurrenceEngine.turningAgeOn(snap, nextDate)
            Triple(snap, nextDate, days to age)
        }.sortedBy { it.third.first }
    }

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
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    LoveStatusPill(
                        label = if (syncingGcal) "Sync..." else if (profile.googleCalendarConnected) "GCal" else "Sync",
                        iconRes = LoveIcons.Calendar,
                        tone = if (profile.googleCalendarConnected) colors.success else colors.textAccent,
                        modifier = Modifier.clickable(enabled = !syncingGcal) {
                            tapFeedback()
                            scope.launch {
                                syncingGcal = true
                                when (val auth = GoogleCalendarAuthHelper.authorize(context)) {
                                    is CalendarAuthResult.Authorized -> {
                                        repository.syncGoogleCalendarNow(auth.accessToken)
                                            .onSuccess { cnt -> repository.showTopToast("Synced $cnt Google Calendar events") }
                                            .onFailure { err -> repository.showTopToast(err.message ?: "Calendar sync failed", isError = true) }
                                    }
                                    is CalendarAuthResult.NeedsConsent -> {
                                        gcalConsentLauncher.launch(IntentSenderRequest.Builder(auth.pendingIntent.intentSender).build())
                                    }
                                    is CalendarAuthResult.Failed -> {
                                        repository.showTopToast(auth.message, isError = true)
                                    }
                                }
                                syncingGcal = false
                            }
                        },
                    )
                    LoveStatusPill(
                        label = if (showCycleOverlay) "Cycle" else "Off",
                        iconRes = LoveIcons.Drop,
                        tone = if (showCycleOverlay) colors.periodTone else colors.iconSubtle,
                        modifier = Modifier.clickable { tapFeedback(); showCycleOverlay = !showCycleOverlay },
                    )
                }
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
                                    val hasBirthday = eventSnapshots.any { CalendarRecurrenceEngine.isRecurringBirthday(it.category) && CalendarRecurrenceEngine.occursOnDate(it, date) }
                                    val hasEvent = hasBirthday || eventSnapshots.any { CalendarRecurrenceEngine.occursOnDate(it, date) } || iso in taskDates
                                    val isPeriod = showCycleOverlay && date in periodDates
                                    val fertileStart = forecast?.fertileWindowStart
                                    val fertileEnd = forecast?.fertileWindowEnd
                                    val isFertile = showCycleOverlay && fertileStart != null && fertileEnd != null &&
                                        !date.isBefore(fertileStart) &&
                                        !date.isAfter(fertileEnd)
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
                                            if (hasBirthday) {
                                                Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSelected) colors.textOnAction else colors.warning))
                                            } else if (hasEvent) {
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
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                        verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                    ) {
                        listOf(
                            Triple(CalendarRecurrenceEngine.CATEGORY_DATE_NIGHT, "Date night", LoveIcons.Heart),
                            Triple(CalendarRecurrenceEngine.CATEGORY_MILESTONE, "Milestone", LoveIcons.Star),
                            Triple(CalendarRecurrenceEngine.CATEGORY_SHARED_EVENT, "Shared plan", LoveIcons.Calendar),
                        ).forEach { (cat, label, icon) ->
                            LoveSelectChip(
                                label = label,
                                iconRes = icon,
                                selected = eventCategory == cat,
                                tone = colors.textAccent,
                                onClick = { eventCategory = cat },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                    Text(
                        text = "Birthdays are set in Settings and appear on your calendar automatically.",
                        style = LoveTheme.type.caption5,
                        color = colors.textTertiary,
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
                            val categoryToSave = eventCategory
                            val timeLabel = if (categoryToSave == CalendarRecurrenceEngine.CATEGORY_BIRTHDAY) "" else String.format(Locale.US, "%02d:%02d", eventHour, eventMinute)
                            val notesToSave = eventNotes
                            eventTitle = ""
                            eventNotes = ""
                            showAddForm = false
                            scope.launch {
                                repository.addCalendarEvent(
                                    title = titleToSave,
                                    dateIso = selectedDate.toString(),
                                    timeLabel = timeLabel,
                                    category = categoryToSave,
                                    notes = notesToSave,
                                )
                                repository.showTopToast(
                                    if (categoryToSave == CalendarRecurrenceEngine.CATEGORY_BIRTHDAY) "Saved yearly birthday '$titleToSave'"
                                    else "Saved '$titleToSave'",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (selectedDateSnapshots.isEmpty()) {
                LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No shared plans pinned on $selectedDate yet.",
                        style = LoveTheme.type.body6,
                        color = colors.textSecondary,
                    )
                }
            } else {
                selectedDateSnapshots.forEach { snap ->
                    val isSettingsBirthday = snap.id.startsWith("settings_bday_")
                    val isBday = CalendarRecurrenceEngine.isRecurringBirthday(snap.category)
                    val turningAge = CalendarRecurrenceEngine.turningAgeOn(snap, selectedDate)
                    LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = snap.title, style = LoveTheme.type.title3, color = colors.textPrimary)
                                val formattedTime = LoveTimeFormatter.formatStoredTimeLabel(snap.timeLabel, use24Hour)
                                Text(
                                    text = if (isBday) {
                                        buildString {
                                            append("Repeats every year")
                                            if (turningAge != null) append(" · Turns $turningAge")
                                        }
                                    } else {
                                        "${snap.dateIso}${if (formattedTime.isNotBlank()) " · $formattedTime" else ""}"
                                    },
                                    style = LoveTheme.type.monoCaption,
                                    color = if (isBday) colors.warning else colors.textAccent,
                                )
                            }
                            if (isSettingsBirthday) {
                                LoveStatusPill(
                                    label = "Settings",
                                    iconRes = LoveIcons.Gift,
                                    tone = colors.warning,
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                                        .clip(RoundedCornerShape(LoveRadius.R12))
                                        .clickable {
                                            tapFeedback()
                                            pendingDeleteEventId = snap.id
                                        },
                                ) {
                                    LoveIcon(iconRes = LoveIcons.Trash, contentDescription = "Delete plan", tint = colors.iconSubtle, size = 18.dp)
                                }
                            }
                        }
                        if (snap.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                            Text(text = snap.notes, style = LoveTheme.type.body6, color = colors.textSecondary)
                        }
                    }
                }
            }

            if (recurringBirthdays.isNotEmpty()) {
                Text(text = "Birthdays", style = LoveTheme.type.title2, color = colors.textPrimary)
                recurringBirthdays.forEach { (snap, nextDate, meta) ->
                    val (daysLeft, turningAge) = meta
                    LoveCard(outerRadius = LoveRadius.R24, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = snap.title, style = LoveTheme.type.title3, color = colors.textPrimary)
                                Text(
                                    text = "$nextDate · Yearly${if (turningAge != null) " · Turns $turningAge" else ""}",
                                    style = LoveTheme.type.monoCaption,
                                    color = colors.textSecondary,
                                )
                            }
                            LoveStatusPill(
                                label = when (daysLeft) {
                                    0L -> "Today!"
                                    1L -> "Tomorrow"
                                    else -> "In ${daysLeft}d"
                                },
                                iconRes = LoveIcons.Gift,
                                tone = colors.warning,
                            )
                        }
                    }
                }
            }

            val selectedGcal = remember(gcalEvents, selectedDate) {
                val selIso = selectedDate.toString()
                gcalEvents.filter { it.dateIso == selIso && it.loveConnectId.isBlank() }
            }
            if (selectedGcal.isNotEmpty()) {
                Text(text = "From Google Calendar", style = LoveTheme.type.title3, color = colors.textPrimary)
                selectedGcal.forEach { gev ->
                    LoveCard(outerRadius = LoveRadius.R16, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = gev.title, style = LoveTheme.type.title4, color = colors.textPrimary)
                                if (gev.timeLabel.isNotBlank()) {
                                    Text(text = gev.timeLabel, style = LoveTheme.type.monoCaption, color = colors.textSecondary)
                                }
                            }
                            LoveStatusPill(label = "Google", iconRes = LoveIcons.Calendar, tone = colors.success)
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
    val delEvId = pendingDeleteEventId
    if (delEvId != null) {
        LoveConfirmDeleteDialog(
            title = "Delete plan?",
            message = "This event will be removed from your shared calendar (and Google Calendar if synced).",
            onConfirm = {
                pendingDeleteEventId = null
                scope.launch { repository.deleteCalendarEvent(delEvId) }
            },
            onDismiss = { pendingDeleteEventId = null },
        )
    }
}

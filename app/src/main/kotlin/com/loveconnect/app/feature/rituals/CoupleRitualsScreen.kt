package com.loveconnect.app.feature.rituals

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.DateWheelSlice
import com.loveconnect.app.data.LoveCouponItem
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.database.prefs.CoupleProfilePrefs
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveSegmentedControl
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.components.LoveWheelDatePickerDialog
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
import kotlin.random.Random

private val DAILY_QUESTIONS = listOf(
    "What tiny thing did I do recently that quietly made your day better?",
    "If we teleported anywhere for 48 hours this weekend, where are we going?",
    "What is one song that instantly reminds you of us?",
    "Which memory of us always makes you smile when you think about it?",
    "What new recipe or midnight snack should we try making together?",
    "When do you feel most relaxed and yourself around me?",
    "What is one dream for our next year together you want to make real?",
    "If you could relive one date we've already had, which one would you pick?",
)

private val DEFAULT_DATE_WHEEL_OPTIONS = listOf(
    "Ramen & walk",
    "Cook together",
    "Cozy movie",
    "Dessert run",
    "Sunset drive",
    "Game night",
    "Coffee date",
    "Picnic spot",
)

/**
 * Couple Rituals Hub (inspired by the highest-loved rituals from Paired, SumOne & Widgetable, 100% E2EE & $0):
 *  - Tab 0: Daily Couple Question + Dual-Lock Secret Reveal + Live Streak
 *  - Tab 1: Animated Spin-the-Wheel Date Night Picker with real peg-tick SFX & haptics
 *  - Tab 2: Redeemable Love Coupons / Voucher Book synced live via RTDB
 */
@Composable
fun CoupleRitualsScreen(
    repository: LoveRepository,
    onBack: () -> Unit,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = CoupleProfilePrefs())

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Daily Question, 1 = Date Wheel, 2 = Love Coupons

    // Live E2EE RTDB conflict-free merge for Daily Question + Love Coupons
    LaunchedEffect(Unit) {
        launch {
            repository.observeCoopGameState("daily_question").collect { raw ->
                repository.mergeRemoteDailyQuestion(raw)
            }
        }
        launch {
            repository.observeCoopGameState("love_coupons").collect { raw ->
                repository.mergeRemoteLoveCoupons(raw)
            }
        }
        launch {
            repository.observeCoopGameState("date_wheel").collect { raw ->
                repository.mergeRemoteDateWheel(raw)
            }
        }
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
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.surfacePrimary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                            .clickable { repository.sfx.playTap(); onBack() },
                    ) {
                        LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                    Text(text = "Couple rituals", style = LoveTheme.type.heading5, color = colors.textPrimary)
                }
                LoveStatusPill(
                    label = "${profile.dailyQuestionStreak}d streak",
                    iconRes = LoveIcons.Flame,
                    tone = colors.warning,
                )
            }

            // Icon-first 3-tab selector
            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                RitualTabTile(
                    iconRes = LoveIcons.Question,
                    label = "Daily Q",
                    selected = activeTab == 0,
                    onClick = { activeTab = 0; repository.sfx.playTap() },
                    modifier = Modifier.weight(1f),
                )
                RitualTabTile(
                    iconRes = LoveIcons.Dice,
                    label = "Date wheel",
                    selected = activeTab == 1,
                    onClick = { activeTab = 1; repository.sfx.playTap() },
                    modifier = Modifier.weight(1f),
                )
                RitualTabTile(
                    iconRes = LoveIcons.Ticket,
                    label = "Coupons",
                    selected = activeTab == 2,
                    onClick = { activeTab = 2; repository.sfx.playTap() },
                    modifier = Modifier.weight(1f),
                )
            }

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "ritual_tab_anim",
            ) { tab ->
                when (tab) {
                    0 -> DailyCoupleQuestionTab(repository = repository, profile = profile)
                    1 -> DateWheelSpinnerTab(repository = repository, profile = profile)
                    else -> LoveCouponsTab(repository = repository, profile = profile)
                }
            }
        }
    }
}

@Composable
private fun RitualTabTile(
    iconRes: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(LoveRadius.R16))
            .background(if (selected) colors.surfaceAccentSubtle else colors.surfacePrimary)
            .border(1.dp, if (selected) colors.borderAction else colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
            .clickable { onClick() }
            .padding(vertical = LoveSpacing.Space100, horizontal = LoveSpacing.Space75),
    ) {
        LoveIcon(
            iconRes = iconRes,
            contentDescription = label,
            tint = if (selected) colors.textAccent else colors.iconSubtle,
            size = 22.dp,
        )
        Spacer(modifier = Modifier.height(LoveSpacing.Space50))
        Text(
            text = label,
            style = LoveTheme.type.caption4,
            color = if (selected) colors.textAccent else colors.textSecondary,
        )
    }
}

@Composable
private fun DailyCoupleQuestionTab(
    repository: LoveRepository,
    profile: CoupleProfilePrefs,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    val todayIdx = (today.dayOfYear) % DAILY_QUESTIONS.size
    val myUid = repository.syncEngine.currentUid ?: "me"

    val qState = remember(profile.dailyQuestionStateJson) {
        repository.parseDailyQuestionState(profile.dailyQuestionStateJson)
    }
    val history = remember(profile.dailyQuestionHistoryJson, qState) {
        val base = repository.parseDailyQHistory(profile.dailyQuestionHistoryJson)
        if (base.isNotEmpty()) base else qState.history
    }
    val sameDay = qState.dateIso == today.toString()
    val answers = if (sameDay) qState.answersByUid else emptyMap()
    val myAnswer = answers[myUid]
    val partnerAnswer = answers.entries.firstOrNull { it.key != myUid }?.value
    val bothAnswered = myAnswer != null && partnerAnswer != null

    var draft by remember { mutableStateOf("") }
    var sortNewestFirst by remember { mutableStateOf(true) }
    var filterDateIso by remember { mutableStateOf<String?>(null) }
    var showDateFilterDialog by remember { mutableStateOf(false) }

    val filteredHistory = remember(history, sortNewestFirst, filterDateIso) {
        val base = if (filterDateIso != null) {
            history.filter { it.dateIso == filterDateIso }
        } else {
            history
        }
        if (sortNewestFirst) base.sortedByDescending { it.dateIso } else base.sortedBy { it.dateIso }
    }

    if (showDateFilterDialog) {
        val initial = filterDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
        LoveWheelDatePickerDialog(
            title = "Filter Q&A by date",
            initialDate = initial,
            onDismiss = { showDateFilterDialog = false },
            onConfirm = { picked ->
                filterDateIso = picked.toString()
                showDateFilterDialog = false
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200)) {
        LoveCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LoveStatusPill(
                    label = if (bothAnswered) "Unlocked together" else "Dual-lock secret",
                    iconRes = if (bothAnswered) LoveIcons.CheckCircle else LoveIcons.Lock,
                    tone = if (bothAnswered) colors.success else colors.textAccent,
                )
                Text(
                    text = today.toString(),
                    style = LoveTheme.type.monoCaption,
                    color = colors.textSecondary,
                )
            }

            Spacer(modifier = Modifier.height(LoveSpacing.Space200))
            Text(
                text = DAILY_QUESTIONS[todayIdx],
                style = LoveTheme.type.heading5,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(LoveSpacing.Space200))

            if (myAnswer == null) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Your honest answer...") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                LoveButton(
                    text = "Lock my answer",
                    leadingIcon = LoveIcons.Lock,
                    enabled = draft.isNotBlank(),
                    onClick = {
                        val txt = draft
                        draft = ""
                        scope.launch { repository.submitDailyQuestionAnswer(txt, todayIdx, DAILY_QUESTIONS[todayIdx]) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (!bothAnswered) {
                LoveStatusPill(
                    label = "Your answer is locked — waiting for ${profile.partnerName}",
                    iconRes = LoveIcons.Clock,
                    tone = colors.warning,
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                Text(
                    text = "Once ${profile.partnerName} submits their answer, both reveal simultaneously and your streak grows!",
                    style = LoveTheme.type.body6,
                    color = colors.textSecondary,
                )
            } else {
                LoveCard(containerColor = colors.surfaceSecondary, modifier = Modifier.fillMaxWidth()) {
                    Text(text = profile.myName, style = LoveTheme.type.caption4, color = colors.textAccent)
                    Spacer(modifier = Modifier.height(LoveSpacing.Space25))
                    Text(text = myAnswer, style = LoveTheme.type.body3, color = colors.textPrimary)
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                LoveCard(containerColor = colors.surfaceSecondary, modifier = Modifier.fillMaxWidth()) {
                    Text(text = profile.partnerName, style = LoveTheme.type.caption4, color = colors.success)
                    Spacer(modifier = Modifier.height(LoveSpacing.Space25))
                    Text(text = partnerAnswer!!, style = LoveTheme.type.body3, color = colors.textPrimary)
                }
            }
        }

        // Past Answered Questions + Calendar Date Sorter & Filter
        LoveCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "Past answers (${filteredHistory.size})", style = LoveTheme.type.title3, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(LoveRadius.Full))
                            .background(colors.surfaceSecondary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                            .clickable { sortNewestFirst = !sortNewestFirst }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = if (sortNewestFirst) "Newest" else "Oldest",
                            style = LoveTheme.type.caption5,
                            color = colors.textPrimary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(LoveRadius.Full))
                            .background(if (filterDateIso != null) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                            .border(1.dp, if (filterDateIso != null) colors.borderAction else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                            .clickable { showDateFilterDialog = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = filterDateIso ?: "Pick date",
                            style = LoveTheme.type.caption5,
                            color = if (filterDateIso != null) colors.textAccent else colors.textPrimary,
                        )
                    }
                    if (filterDateIso != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(colors.surfaceSecondary)
                                .clickable { filterDateIso = null }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Text(text = "Clear", style = LoveTheme.type.caption5, color = colors.textSecondary)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            if (filteredHistory.isEmpty()) {
                Text(
                    text = if (filterDateIso != null) "No answered question recorded on $filterDateIso." else "Your unlocked answers will build a keepsake journal here.",
                    style = LoveTheme.type.body6,
                    color = colors.textSecondary,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100)) {
                    filteredHistory.forEach { entry ->
                        val qPrompt = entry.questionText.ifBlank {
                            DAILY_QUESTIONS[entry.promptIndex.mod(DAILY_QUESTIONS.size)]
                        }
                        val eMyAns = entry.answersByUid[myUid]
                        val ePartnerAns = entry.answersByUid.entries.firstOrNull { it.key != myUid }?.value
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(colors.surfaceSecondary)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16))
                                .padding(12.dp),
                        ) {
                            Text(text = entry.dateIso, style = LoveTheme.type.monoCaption, color = colors.textAccent)
                            Text(text = qPrompt, style = LoveTheme.type.title4, color = colors.textPrimary)
                            if (eMyAns != null) {
                                Text(text = "${profile.myName}: $eMyAns", style = LoveTheme.type.body6, color = colors.textPrimary)
                            }
                            if (ePartnerAns != null && eMyAns != null) {
                                Text(text = "${profile.partnerName}: $ePartnerAns", style = LoveTheme.type.body6, color = colors.success)
                            } else if (ePartnerAns != null) {
                                Text(text = "${profile.partnerName} answered (lock yours to reveal)", style = LoveTheme.type.caption5, color = colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val WHEEL_COLOR_PALETTE = listOf(
    0xFFD98B9AL,
    0xFF473742L,
    0xFFE6C9A8L,
    0xFF2D3944L,
    0xFFC46D82L,
    0xFF39463EL,
    0xFFD8A878L,
    0xFF3A303BL,
    0xFF5D737EL,
    0xFF8C5383L,
)

@Composable
private fun DateWheelSpinnerTab(
    repository: LoveRepository,
    profile: CoupleProfilePrefs,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    var winner by remember { mutableStateOf<String?>(null) }
    var lastSliceIdx by remember { mutableIntStateOf(-1) }
    var showEditWheel by remember { mutableStateOf(false) }

    val slices = remember(profile.dateWheelConfigJson) {
        repository.parseDateWheelSlices(profile.dateWheelConfigJson)
    }

    // Play a wooden peg tick SFX + haptic tick each time a slice crosses the top pointer
    LaunchedEffect(rotation.value, slices.size) {
        if (!spinning || slices.isEmpty()) return@LaunchedEffect
        val sliceAngle = 360f / slices.size
        val idx = (((rotation.value % 360f) + 360f) % 360f / sliceAngle).toInt()
        if (idx != lastSliceIdx) {
            lastSliceIdx = idx
            repository.sfx.playWheelTick()
            repository.haptics.tick()
        }
    }

    if (showEditWheel) {
        EditDateWheelDialog(
            initialSlices = slices,
            onDismiss = { showEditWheel = false },
            onSave = { updated ->
                showEditWheel = false
                scope.launch { repository.saveAndSyncDateWheel(updated) }
            },
        )
    }

    LoveCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "Can't decide tonight?", style = LoveTheme.type.title2, color = colors.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(colors.surfaceSecondary)
                        .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.Full))
                        .clickable { showEditWheel = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(text = "Edit (${slices.size})", style = LoveTheme.type.caption4, color = colors.textAccent)
                }
            }
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space200))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(312.dp),
        ) {
            val labelPaint = remember {
                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE
                    textAlign = android.graphics.Paint.Align.RIGHT
                    isFakeBoldText = true
                }
            }
            Canvas(modifier = Modifier.size(286.dp)) {
                val sweep = 360f / slices.size
                val diameter = size.minDimension
                val radius = diameter / 2f
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)
                labelPaint.textSize = (if (slices.size > 8) 10.5f else 12f) * density

                rotate(degrees = rotation.value) {
                    slices.forEachIndexed { idx, slice ->
                        val startDeg = idx * sweep - 90f
                        drawArc(
                            color = Color(slice.colorArgb),
                            startAngle = startDeg,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = topLeft,
                            size = arcSize,
                        )
                        // Draw readable label along each wedge radius
                        rotate(degrees = startDeg + sweep / 2f) {
                            val clipped = if (slice.label.length > 13) slice.label.take(12) + "…" else slice.label
                            drawContext.canvas.nativeCanvas.drawText(
                                clipped,
                                center.x + radius - 14.dp.toPx(),
                                center.y + 4.dp.toPx(),
                                labelPaint,
                            )
                        }
                    }
                    drawCircle(
                        color = Color(0xFFFAF6F5).copy(alpha = 0.4f),
                        radius = radius,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }

                // Center hub
                drawCircle(color = Color(0xFF1A1719), radius = 26.dp.toPx())
                drawCircle(color = colors.actionPrimary, radius = 26.dp.toPx(), style = Stroke(width = 2.dp.toPx()))

                // Top pointer triangle
                val pointer = Path().apply {
                    moveTo(size.width / 2f, 4.dp.toPx())
                    lineTo(size.width / 2f - 11.dp.toPx(), -14.dp.toPx())
                    lineTo(size.width / 2f + 11.dp.toPx(), -14.dp.toPx())
                    close()
                }
                drawPath(pointer, color = colors.actionPrimary)
            }

            LoveIcon(iconRes = LoveIcons.Heart, contentDescription = null, tint = colors.actionPrimary, size = 22.dp)
        }

        if (winner != null) {
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            LoveCard(containerColor = colors.surfaceAccentSubtle, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text(text = "Tonight's winner", style = LoveTheme.type.caption4, color = colors.textAccent)
                        Text(text = winner!!, style = LoveTheme.type.heading5, color = colors.textPrimary)
                    }
                    LoveIcon(iconRes = LoveIcons.Trophy, contentDescription = null, tint = colors.textAccent, size = 24.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space200))
        LoveButton(
            text = if (spinning) "Spinning..." else "Spin date wheel",
            leadingIcon = LoveIcons.Dice,
            enabled = !spinning,
            onClick = {
                scope.launch {
                    spinning = true
                    winner = null
                    val extraTurns = 4 * 360f + Random.nextFloat() * 360f
                    val target = rotation.value + extraTurns
                    rotation.animateTo(
                        targetValue = target,
                        animationSpec = tween(durationMillis = 3200, easing = CubicBezierEasing(0.12f, 0.85f, 0.22f, 1.0f)),
                    )
                    val sliceAngle = 360f / slices.size
                    val normalized = (((-rotation.value) % 360f) + 360f) % 360f
                    val chosen = slices[(normalized / sliceAngle).toInt().coerceIn(0, slices.lastIndex)].label
                    winner = chosen
                    spinning = false
                    repository.triggerCelebration("Date night picked!", chosen)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EditDateWheelDialog(
    initialSlices: List<DateWheelSlice>,
    onDismiss: () -> Unit,
    onSave: (List<DateWheelSlice>) -> Unit,
) {
    val colors = LoveTheme.colors
    var editableSlices by remember { mutableStateOf(initialSlices) }
    var pendingRemoveSliceIdx by remember { mutableStateOf<Int?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .imePadding()
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R24))
                .padding(LoveSpacing.Space200),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "Customize wheel (${editableSlices.size}/12)", style = LoveTheme.type.title2, color = colors.textPrimary)
                if (editableSlices.size < 12) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(LoveRadius.Full))
                            .background(colors.surfaceAccentSubtle)
                            .clickable {
                                val nextColor = WHEEL_COLOR_PALETTE[editableSlices.size % WHEEL_COLOR_PALETTE.size]
                                editableSlices = editableSlices + DateWheelSlice("New date idea", nextColor)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(text = "+ Add", style = LoveTheme.type.caption4, color = colors.textAccent)
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                editableSlices.forEachIndexed { idx, slice ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        // Tap color dot to cycle palette color
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(slice.colorArgb))
                                .border(1.5.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                .clickable {
                                    val curIdx = WHEEL_COLOR_PALETTE.indexOf(slice.colorArgb)
                                    val nextColor = WHEEL_COLOR_PALETTE[(curIdx + 1) % WHEEL_COLOR_PALETTE.size]
                                    editableSlices = editableSlices.toMutableList().also {
                                        it[idx] = slice.copy(colorArgb = nextColor)
                                    }
                                },
                        )
                        OutlinedTextField(
                            value = slice.label,
                            onValueChange = { txt ->
                                editableSlices = editableSlices.toMutableList().also {
                                    it[idx] = slice.copy(label = txt)
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        if (editableSlices.size > 2) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceSecondary)
                                    .clickable {
                                        pendingRemoveSliceIdx = idx
                                    },
                            ) {
                                LoveIcon(iconRes = LoveIcons.Trash, contentDescription = "Remove slice", tint = colors.error, size = 16.dp)
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100), modifier = Modifier.fillMaxWidth()) {
                LoveButton(
                    text = "Cancel",
                    variant = LoveButtonVariant.Secondary,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                LoveButton(
                    text = "Save & sync",
                    variant = LoveButtonVariant.Primary,
                    enabled = editableSlices.count { it.label.isNotBlank() } >= 2,
                    onClick = { onSave(editableSlices) },
                    modifier = Modifier.weight(1f),
                )
            }
            val delSliceIdx = pendingRemoveSliceIdx
            if (delSliceIdx != null && delSliceIdx in editableSlices.indices) {
                com.loveconnect.core.designsystem.components.LoveConfirmDeleteDialog(
                    title = "Remove slice?",
                    message = "Remove \"${editableSlices[delSliceIdx].label.ifBlank { "this option" }}\" from the Date Wheel?",
                    confirmLabel = "Remove",
                    onConfirm = {
                        editableSlices = editableSlices.toMutableList().also {
                            if (delSliceIdx in it.indices && it.size > 2) it.removeAt(delSliceIdx)
                        }
                        pendingRemoveSliceIdx = null
                    },
                    onDismiss = { pendingRemoveSliceIdx = null },
                )
            }
        }
    }
}

@Composable
private fun LoveCouponsTab(
    repository: LoveRepository,
    profile: CoupleProfilePrefs,
) {
    val colors = LoveTheme.colors
    val use24Hour = LocalUse24HourTime.current
    val scope = rememberCoroutineScope()
    val coupons = remember(profile.loveCouponsJson) { repository.parseLoveCoupons(profile.loveCouponsJson) }
    var newTitle by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var filterTab by remember { mutableIntStateOf(0) } // 0 = Redeemable, 1 = Used, 2 = All
    var sortNewest by remember { mutableStateOf(true) }

    val redeemableCoupons = remember(coupons) { coupons.filter { !it.redeemed } }
    val usedCoupons = remember(coupons) { coupons.filter { it.redeemed } }
    val displayedCoupons = remember(coupons, filterTab, sortNewest) {
        val base = when (filterTab) {
            0 -> redeemableCoupons
            1 -> usedCoupons
            else -> coupons
        }
        if (filterTab == 1) {
            if (sortNewest) base.sortedByDescending { it.redeemedAtEpochMs } else base.sortedBy { it.redeemedAtEpochMs }
        } else {
            if (sortNewest) base.sortedByDescending { it.createdAtEpochMs } else base.sortedBy { it.createdAtEpochMs }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100)) {
        LoveCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LoveIcon(iconRes = LoveIcons.Ticket, contentDescription = null, tint = colors.textAccent, size = 18.dp)
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                Text(text = "Mint a love coupon", style = LoveTheme.type.title3, color = colors.textPrimary)
            }
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            OutlinedTextField(
                value = newTitle,
                onValueChange = { newTitle = it },
                label = { Text("Coupon title (e.g. Breakfast in bed)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(LoveSpacing.Space75))
            OutlinedTextField(
                value = newDesc,
                onValueChange = { newDesc = it },
                label = { Text("Short note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            LoveButton(
                text = "Add coupon",
                leadingIcon = LoveIcons.Plus,
                enabled = newTitle.isNotBlank(),
                onClick = {
                    val created = LoveCouponItem(
                        id = "cpn_${UUID.randomUUID().toString().take(8)}",
                        title = newTitle.trim(),
                        description = newDesc.trim().ifBlank { "Redeemable anytime with love." },
                        createdAtEpochMs = System.currentTimeMillis(),
                    )
                    val next = listOf(created) + coupons
                    newTitle = ""
                    newDesc = ""
                    scope.launch {
                        repository.saveAndSyncLoveCoupons(next)
                        repository.triggerCelebration("Coupon minted!", created.title)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Redeemable vs Used Filter + Sort
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            LoveSegmentedControl(
                options = listOf(
                    Triple(0, "Active (${redeemableCoupons.size})", null),
                    Triple(1, "Used (${usedCoupons.size})", null),
                    Triple(2, "All (${coupons.size})", null),
                ),
                selected = filterTab,
                onSelect = { filterTab = it },
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(LoveRadius.Full))
                    .background(colors.surfacePrimary)
                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                    .clickable { sortNewest = !sortNewest }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = if (sortNewest) "Newest" else "Oldest",
                    style = LoveTheme.type.caption5,
                    color = colors.textPrimary,
                )
            }
        }

        if (displayedCoupons.isEmpty()) {
            LoveCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (filterTab == 1) "No redeemed coupons yet." else "No active coupons right now. Mint one above!",
                    style = LoveTheme.type.body6,
                    color = colors.textSecondary,
                )
            }
        } else {
            displayedCoupons.forEach { coupon ->
                LoveCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = if (coupon.redeemed) colors.surfaceSecondary else colors.surfacePrimary,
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
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(LoveRadius.R12))
                                    .background(if (coupon.redeemed) colors.surfaceSubtle else colors.surfaceAccentSubtle),
                            ) {
                                LoveIcon(
                                    iconRes = if (coupon.redeemed) LoveIcons.CheckCircle else LoveIcons.Ticket,
                                    contentDescription = null,
                                    tint = if (coupon.redeemed) colors.success else colors.textAccent,
                                    size = 20.dp,
                                )
                            }
                            Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                            Column {
                                Text(text = coupon.title, style = LoveTheme.type.title4, color = colors.textPrimary)
                                Text(text = coupon.description, style = LoveTheme.type.caption5, color = colors.textSecondary)
                                if (coupon.redeemed) {
                                    val redeemedWhen = if (coupon.redeemedAtEpochMs > 0L) {
                                        " · ${LoveTimeFormatter.formatFullDateTime(coupon.redeemedAtEpochMs, use24Hour)}"
                                    } else ""
                                    Text(
                                        text = "Redeemed by ${coupon.redeemedBy.ifBlank { "partner" }}$redeemedWhen",
                                        style = LoveTheme.type.caption5,
                                        color = colors.success,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                        LoveButton(
                            text = if (coupon.redeemed) "Used" else "Redeem",
                            variant = if (coupon.redeemed) LoveButtonVariant.Secondary else LoveButtonVariant.Primary,
                            enabled = !coupon.redeemed,
                            onClick = {
                                val now = System.currentTimeMillis()
                                val updated = coupons.map {
                                    if (it.id == coupon.id) {
                                        it.copy(redeemed = true, redeemedBy = profile.myName, redeemedAtEpochMs = now)
                                    } else it
                                }
                                scope.launch {
                                    repository.saveAndSyncLoveCoupons(updated)
                                    repository.triggerCelebration("Coupon redeemed!", coupon.title)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

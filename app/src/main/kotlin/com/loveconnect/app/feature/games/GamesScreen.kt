package com.loveconnect.app.feature.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.model.PokePattern
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing

private enum class MiniGameKind(val title: String, val tag: String, val description: String, val iconRes: Int) {
    LOVE_CANVAS("Love canvas", "Co-op draw", "Draw clues together on a shared live canvas.", LoveIcons.PaintBrush),
    TWO_HALVES("Two halves maze", "Asymmetric co-op", "Guide sees hidden walls; navigator moves the orb to the heart.", LoveIcons.Compass),
    HEARTBEAT_SYNC("Heartbeat sync", "Haptic rhythm", "Tap on a shared cadence to build your constellation.", LoveIcons.Heartbeat),
    DAILY_DEEP("Unlock together", "Love game", "Both answer secretly; answers reveal simultaneously.", LoveIcons.Heart),
    TILE_PUZZLE("3x3 sliding puzzle", "Couple puzzle", "Slide the tiles back into order together.", LoveIcons.Puzzle),
    MINI_CROSSWORD("Our mini crossword", "Word puzzle", "5x5 romantic crossword with custom couple clues.", LoveIcons.Note),
    DATE_DECK("Truth, dare or date", "Card deck", "Draw prompts across Sweet, Playful, Deep, and After Dark.", LoveIcons.Dice),
}

@Composable
fun GamesScreen(
    repository: LoveRepository,
    onBack: () -> Unit,
) {
    val colors = LoveTheme.colors
    var activeGame by remember { mutableStateOf<MiniGameKind?>(null) }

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
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.surfacePrimary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                            .clickable {
                                if (activeGame != null) activeGame = null else onBack()
                            },
                    ) {
                        LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                    Text(
                        text = activeGame?.title ?: "Co-op games & puzzles",
                        style = LoveTheme.type.heading5,
                        color = colors.textPrimary,
                    )
                }
            }

            when (activeGame) {
                null -> {
                    MiniGameKind.entries.forEach { game ->
                        LoveCard(
                            outerRadius = LoveRadius.R24,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { activeGame = game },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                // Big-Icon Design Principle: large clear icon directly on the game button!
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(LoveRadius.R16))
                                        .background(colors.surfaceAccentSubtle)
                                        .border(1.dp, colors.borderAction.copy(alpha = 0.45f), RoundedCornerShape(LoveRadius.R16)),
                                ) {
                                    LoveIcon(
                                        iconRes = game.iconRes,
                                        contentDescription = game.title,
                                        tint = colors.textAccent,
                                        size = 30.dp,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = game.title, style = LoveTheme.type.title2, color = colors.textPrimary)
                                    Text(text = game.tag, style = LoveTheme.type.caption4, color = colors.textAccent)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(text = game.description, style = LoveTheme.type.body6, color = colors.textSecondary)
                                }
                                LoveIcon(
                                    iconRes = LoveIcons.CaretRight,
                                    contentDescription = "Play",
                                    tint = colors.iconSubtle,
                                    size = 18.dp,
                                )
                            }
                        }
                    }
                }
                MiniGameKind.LOVE_CANVAS -> LoveCanvasGame(repository = repository)
                MiniGameKind.TWO_HALVES -> TwoHalvesMazeGame(onWinHaptic = { repository.haptics.playPoke(PokePattern.HEARTBEAT) })
                MiniGameKind.HEARTBEAT_SYNC -> HeartbeatSyncGame(onPulse = { repository.haptics.playPoke(PokePattern.HEARTBEAT) })
                MiniGameKind.DAILY_DEEP -> DailyDeepCardGame()
                MiniGameKind.TILE_PUZZLE -> SlidingTilePuzzleGame(onWin = { repository.haptics.playPoke(PokePattern.WARM_SQUEEZE) })
                MiniGameKind.MINI_CROSSWORD -> MiniCrosswordGame(onSolved = { repository.haptics.playPoke(PokePattern.HEARTBEAT) })
                MiniGameKind.DATE_DECK -> DateDeckGame(onDraw = { repository.haptics.tick() })
            }
        }
    }
}

private data class DrawStroke(val color: Color, val points: List<Offset>)

@Serializable
private data class SyncedCanvasPayload(
    val senderUid: String = "",
    val promptIdx: Int = 0,
    val strokes: List<List<Float>> = emptyList(),
)

@Composable
private fun LoveCanvasGame(repository: LoveRepository) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val gameJson = remember { Json { ignoreUnknownKeys = true } }
    val prompts = listOf("Our first date spot", "Your favorite comfort food", "Dream weekend trip", "Inside joke only we know", "Midnight snack")
    var promptIdx by remember { mutableIntStateOf(0) }
    val strokes = remember { mutableStateListOf<DrawStroke>() }
    val partnerStrokes = remember { mutableStateListOf<DrawStroke>() }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    val inkChoices = listOf(colors.actionPrimary, Color(0xFFFAF8F5), Color(0xFF6FB98F), Color(0xFFE0B45C), Color(0xFF8CAAD8))
    var selectedInk by remember { mutableStateOf(inkChoices.first()) }
    val partnerInk = Color(0xFFE6C9A8)

    // Live E2EE RTDB co-op stroke sync using normalized [0f..1f] coordinates so different screen sizes align 1:1
    LaunchedEffect(Unit) {
        repository.observeCoopGameState("love_canvas").collect { raw ->
            runCatching { gameJson.decodeFromString(SyncedCanvasPayload.serializer(), raw) }
                .onSuccess { payload ->
                    if (payload.senderUid != repository.syncEngine.currentUid) {
                        val nextPrompt = payload.promptIdx.coerceIn(0, prompts.lastIndex)
                        if (nextPrompt != promptIdx) {
                            promptIdx = nextPrompt
                            strokes.clear()
                        }
                        partnerStrokes.clear()
                        payload.strokes.forEach { flat ->
                            val pts = mutableListOf<Offset>()
                            var idx = 0
                            while (idx + 1 < flat.size) {
                                pts += Offset(flat[idx].coerceIn(0f, 1f), flat[idx + 1].coerceIn(0f, 1f))
                                idx += 2
                            }
                            if (pts.size >= 2) partnerStrokes += DrawStroke(partnerInk, pts)
                        }
                    }
                }
        }
    }

    fun syncStrokesToPartner(currentPrompt: Int = promptIdx) {
        val compact = strokes.takeLast(12).map { s ->
            s.points.take(36).flatMap { listOf(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
        }
        val payload = SyncedCanvasPayload(
            senderUid = repository.syncEngine.currentUid ?: "me",
            promptIdx = currentPrompt,
            strokes = compact,
        )
        scope.launch {
            repository.pushCoopGameState("love_canvas", gameJson.encodeToString(SyncedCanvasPayload.serializer(), payload))
        }
    }

    LoveCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Prompt", style = LoveTheme.type.caption4, color = colors.textAccent)
                Text(text = prompts[promptIdx], style = LoveTheme.type.title3, color = colors.textPrimary)
            }
            LoveButton(
                text = "Next prompt",
                variant = LoveButtonVariant.Secondary,
                onClick = {
                    val next = (promptIdx + 1) % prompts.size
                    promptIdx = next
                    strokes.clear()
                    partnerStrokes.clear()
                    syncStrokesToPartner(next)
                },
            )
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(RoundedCornerShape(LoveRadius.R12))
                .background(Color(0xFF181818))
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                .onSizeChanged { canvasSize = it }
                .pointerInput(selectedInk) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = canvasSize.width.coerceAtLeast(1).toFloat()
                            val h = canvasSize.height.coerceAtLeast(1).toFloat()
                            activePoints = listOf(Offset((start.x / w).coerceIn(0f, 1f), (start.y / h).coerceIn(0f, 1f)))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val w = canvasSize.width.coerceAtLeast(1).toFloat()
                            val h = canvasSize.height.coerceAtLeast(1).toFloat()
                            activePoints = activePoints + Offset(
                                (change.position.x / w).coerceIn(0f, 1f),
                                (change.position.y / h).coerceIn(0f, 1f),
                            )
                        },
                        onDragEnd = {
                            if (activePoints.size >= 2) {
                                strokes += DrawStroke(selectedInk, activePoints)
                                syncStrokesToPartner()
                            }
                            activePoints = emptyList()
                        },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val all = partnerStrokes + strokes + if (activePoints.size >= 2) listOf(DrawStroke(selectedInk, activePoints)) else emptyList()
                all.forEach { stroke ->
                    val path = Path().apply {
                        moveTo(stroke.points.first().x * size.width, stroke.points.first().y * size.height)
                        stroke.points.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                    }
                    drawPath(
                        path = path,
                        color = stroke.color,
                        style = Stroke(width = 8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space25)) {
                inkChoices.forEach { ink ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                            .clip(CircleShape)
                            .clickable { selectedInk = ink },
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(ink)
                                .border(
                                    width = if (ink == selectedInk) 3.dp else 1.dp,
                                    color = if (ink == selectedInk) colors.textPrimary else colors.borderPrimary,
                                    shape = CircleShape,
                                ),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                LoveButton(
                    text = "Undo",
                    variant = LoveButtonVariant.Secondary,
                    enabled = strokes.isNotEmpty(),
                    onClick = {
                        if (strokes.isNotEmpty()) {
                            strokes.removeAt(strokes.lastIndex)
                            syncStrokesToPartner()
                        }
                    },
                )
                LoveButton(
                    text = "Clear",
                    variant = LoveButtonVariant.Tertiary,
                    onClick = {
                        strokes.clear()
                        syncStrokesToPartner()
                    },
                )
            }
        }
    }
}

@Composable
private fun TwoHalvesMazeGame(onWinHaptic: () -> Unit) {
    val colors = LoveTheme.colors
    // 5x5 asymmetric maze: 1 = wall (only visible to Guide!)
    val walls = remember {
        setOf(0 to 2, 1 to 2, 1 to 4, 2 to 0, 2 to 1, 3 to 3, 4 to 1, 4 to 2)
    }
    val goal = 4 to 4
    var pos by remember { mutableStateOf(0 to 0) }
    var isGuideView by remember { mutableStateOf(false) }
    var moves by remember { mutableIntStateOf(0) }
    val won = pos == goal

    fun tryMove(dr: Int, dc: Int) {
        if (won) return
        val nr = pos.first + dr
        val nc = pos.second + dc
        if (nr in 0..4 && nc in 0..4 && (nr to nc) !in walls) {
            pos = nr to nc
            moves++
            if (pos == goal) onWinHaptic()
        }
    }

    LoveCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (isGuideView) "Guide view (sees walls)" else "Navigator view (moves orb)",
                style = LoveTheme.type.title3,
                color = colors.textPrimary,
            )
            LoveButton(
                text = if (isGuideView) "Switch to navigator" else "Switch to guide",
                variant = LoveButtonVariant.Secondary,
                onClick = { isGuideView = !isGuideView },
            )
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))

        Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space50)) {
            for (r in 0..4) {
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50), modifier = Modifier.fillMaxWidth()) {
                    for (c in 0..4) {
                        val cell = r to c
                        val isWall = cell in walls
                        val isPlayer = cell == pos
                        val isGoal = cell == goal
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(LoveRadius.R8))
                                .background(
                                    when {
                                        isPlayer -> colors.actionPrimary
                                        isGoal -> colors.success.copy(alpha = 0.25f)
                                        isWall && isGuideView -> colors.error.copy(alpha = 0.35f)
                                        else -> colors.surfaceSecondary
                                    },
                                )
                                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R8)),
                        ) {
                            when {
                                isPlayer -> LoveIcon(LoveIcons.Circle, "Player", tint = colors.textOnAction, size = 16.dp)
                                isGoal -> LoveIcon(LoveIcons.Heart, "Goal", tint = colors.success, size = 18.dp)
                                isWall && isGuideView -> Text("×", style = LoveTheme.type.monoBody, color = colors.error)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space200))
        if (won) {
            LoveStatusPill(label = "Escaped together in $moves moves", iconRes = LoveIcons.Heart, tone = colors.success)
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            LoveButton(text = "Play again", onClick = { pos = 0 to 0; moves = 0 }, modifier = Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                LoveButton(text = "Left", variant = LoveButtonVariant.Secondary, onClick = { tryMove(0, -1) }, modifier = Modifier.weight(1f))
                LoveButton(text = "Up", variant = LoveButtonVariant.Secondary, onClick = { tryMove(-1, 0) }, modifier = Modifier.weight(1f))
                LoveButton(text = "Down", variant = LoveButtonVariant.Secondary, onClick = { tryMove(1, 0) }, modifier = Modifier.weight(1f))
                LoveButton(text = "Right", variant = LoveButtonVariant.Secondary, onClick = { tryMove(0, 1) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeartbeatSyncGame(onPulse: () -> Unit) {
    val colors = LoveTheme.colors
    var syncScore by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableStateOf(0L) }
    var cadenceStatus by remember { mutableStateOf("Tap steadily at ~72 BPM to weave stars together") }

    LoveCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = "Constellation score: $syncScore", style = LoveTheme.type.monoTitle, color = colors.textAccent)
        Spacer(modifier = Modifier.height(LoveSpacing.Space50))
        Text(text = cadenceStatus, style = LoveTheme.type.body6, color = colors.textSecondary)
        Spacer(modifier = Modifier.height(LoveSpacing.Space200))

        LoveButton(
            text = "Pulse heartbeat",
            leadingIcon = LoveIcons.Heart,
            onClick = {
                val now = System.currentTimeMillis()
                onPulse()
                if (lastTapMs != 0L) {
                    val delta = now - lastTapMs
                    if (delta in 600L..1100L) {
                        syncScore += 10
                        cadenceStatus = "In rhythm (${delta}ms) · Constellation growing"
                    } else {
                        syncScore += 2
                        cadenceStatus = if (delta < 600L) "Slightly fast — breathe slower" else "Gentle reset — keep tapping"
                    }
                }
                lastTapMs = now
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DailyDeepCardGame() {
    val colors = LoveTheme.colors
    val question = "What small ordinary habit of mine quietly makes you feel most loved?"
    var myAnswer by remember { mutableStateOf("") }
    var myLocked by remember { mutableStateOf(false) }
    var partnerAnswer by remember { mutableStateOf("") }
    var partnerLocked by remember { mutableStateOf(false) }

    LoveCard(modifier = Modifier.fillMaxWidth()) {
        LoveStatusPill(label = "Dual-lock reveal", iconRes = LoveIcons.Lock, tone = colors.textAccent)
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
        Text(text = question, style = LoveTheme.type.title2, color = colors.textPrimary)
        Spacer(modifier = Modifier.height(LoveSpacing.Space200))

        if (!myLocked) {
            OutlinedTextField(
                value = myAnswer,
                onValueChange = { myAnswer = it },
                label = { Text("Your reflection") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            LoveButton(
                text = "Lock my answer",
                enabled = myAnswer.isNotBlank(),
                onClick = { myLocked = true },
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (!partnerLocked) {
            Text(text = "Your answer is locked. Pass phone or wait for partner sync:", style = LoveTheme.type.body6, color = colors.textSecondary)
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            OutlinedTextField(
                value = partnerAnswer,
                onValueChange = { partnerAnswer = it },
                label = { Text("Partner's reflection") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            LoveButton(
                text = "Lock & unlock both together",
                enabled = partnerAnswer.isNotBlank(),
                onClick = { partnerLocked = true },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LoveCard(containerColor = colors.surfaceSecondary, modifier = Modifier.fillMaxWidth()) {
                Text(text = "You wrote", style = LoveTheme.type.caption4, color = colors.textAccent)
                Text(text = myAnswer, style = LoveTheme.type.body3, color = colors.textPrimary)
            }
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            LoveCard(containerColor = colors.surfaceSecondary, modifier = Modifier.fillMaxWidth()) {
                Text(text = "Partner wrote", style = LoveTheme.type.caption4, color = colors.fertileTone)
                Text(text = partnerAnswer, style = LoveTheme.type.body3, color = colors.textPrimary)
            }
        }
    }
}

@Composable
private fun SlidingTilePuzzleGame(onWin: () -> Unit) {
    val colors = LoveTheme.colors
    val solved = listOf(1, 2, 3, 4, 5, 6, 7, 8, 0)
    // Solvable shuffled start (only a few moves away so it's genuinely enjoyable)
    var tiles by remember { mutableStateOf(listOf(1, 2, 3, 4, 5, 6, 0, 7, 8)) }
    val isSolved = tiles == solved

    fun tapIndex(idx: Int) {
        val emptyIdx = tiles.indexOf(0)
        val r1 = idx / 3; val c1 = idx % 3
        val r2 = emptyIdx / 3; val c2 = emptyIdx % 3
        if (kotlin.math.abs(r1 - r2) + kotlin.math.abs(c1 - c2) == 1) {
            val next = tiles.toMutableList()
            next[emptyIdx] = tiles[idx]
            next[idx] = 0
            tiles = next
            if (next == solved) onWin()
        }
    }

    LoveCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (isSolved) "Solved together" else "Slide tiles into 1 through 8 order",
            style = LoveTheme.type.title3,
            color = if (isSolved) colors.success else colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
        Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
            for (r in 0..2) {
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                    for (c in 0..2) {
                        val i = r * 3 + c
                        val v = tiles[i]
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(LoveRadius.R12))
                                .background(if (v == 0) colors.surfaceSubtle else colors.surfaceSecondary)
                                .border(1.dp, if (v == 0) colors.borderSubtle else colors.borderAction, RoundedCornerShape(LoveRadius.R12))
                                .clickable(enabled = v != 0) { tapIndex(i) },
                        ) {
                            if (v != 0) {
                                Text(text = "$v", style = LoveTheme.type.monoHero, color = colors.textPrimary)
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
        LoveButton(
            text = "Scramble again",
            variant = LoveButtonVariant.Secondary,
            onClick = { tiles = listOf(1, 2, 3, 4, 0, 6, 7, 5, 8) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MiniCrosswordGame(onSolved: () -> Unit) {
    val colors = LoveTheme.colors
    // 4-word couple mini crossword clues
    val clues = listOf(
        "1 Across: Shared home feeling" to "WARM",
        "2 Across: Monthly celebration" to "DATE",
        "3 Across: Quick tactile nudge" to "POKE",
    )
    var answers by remember { mutableStateOf(List(clues.size) { "" }) }
    val allCorrect = clues.indices.all { answers[it].trim().equals(clues[it].second, ignoreCase = true) }

    LoveCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = "Couple mini crossword", style = LoveTheme.type.title2, color = colors.textPrimary)
        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
        clues.forEachIndexed { idx, (clue, expected) ->
            val ok = answers[idx].trim().equals(expected, ignoreCase = true)
            OutlinedTextField(
                value = answers[idx],
                onValueChange = { v ->
                    val next = answers.toMutableList()
                    next[idx] = v.uppercase().take(expected.length)
                    answers = next
                    if (clues.indices.all { next[it].trim().equals(clues[it].second, ignoreCase = true) }) {
                        onSolved()
                    }
                },
                label = { Text("$clue (${expected.length} letters)") },
                supportingText = { if (ok) Text("Matched") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(LoveSpacing.Space75))
        }
        if (allCorrect) {
            LoveStatusPill(label = "Crossword complete", iconRes = LoveIcons.CheckCircle, tone = colors.success)
        }
    }
}

@Composable
private fun DateDeckGame(onDraw: () -> Unit) {
    val colors = LoveTheme.colors
    val decks = mapOf(
        "Sweet" to listOf(
            "Tell your partner one moment from this past week you quietly loved.",
            "Plan a 30 minute phone-free walk tonight with zero destination.",
            "Give a 60 second shoulder massage right now.",
        ),
        "Playful" to listOf(
            "Do your best impression of how your partner orders coffee.",
            "Swap hoodies for the rest of the evening.",
            "Each pick one song the other has to slow dance to in the kitchen.",
        ),
        "Deep" to listOf(
            "What is one trip or skill you want us to tackle in the next 12 months?",
            "When do you feel most understood by me?",
        ),
        "After dark" to listOf(
            "Whisper one thing you want tonight without using the obvious words.",
            "Set a 10 minute timer with phones face down across the room.",
        ),
    )
    var selectedCategory by remember { mutableStateOf("Sweet") }
    var cardIndex by remember { mutableIntStateOf(0) }
    val activeCards = decks[selectedCategory].orEmpty()

    LoveCard(modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50), modifier = Modifier.fillMaxWidth()) {
            decks.keys.forEach { cat ->
                LoveButton(
                    text = cat,
                    variant = if (cat == selectedCategory) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                    onClick = { selectedCategory = cat; cardIndex = 0 },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space200))
        LoveCard(containerColor = colors.surfaceSecondary, modifier = Modifier.fillMaxWidth()) {
            Text(text = selectedCategory, style = LoveTheme.type.caption4, color = colors.textAccent)
            Spacer(modifier = Modifier.height(LoveSpacing.Space75))
            Text(
                text = activeCards.getOrElse(cardIndex % activeCards.size) { "" },
                style = LoveTheme.type.title2,
                color = colors.textPrimary,
            )
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space200))
        LoveButton(
            text = "Draw next card",
            leadingIcon = LoveIcons.Sparkle,
            onClick = { cardIndex++; onDraw() },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

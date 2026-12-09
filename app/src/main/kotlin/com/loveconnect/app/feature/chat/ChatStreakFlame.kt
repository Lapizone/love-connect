package com.loveconnect.app.feature.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.loveconnect.core.common.streak.ChatStreakEngine
import com.loveconnect.core.common.streak.ChatStreakState
import com.loveconnect.core.common.streak.ChatStreakTier
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveOdometerText
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draggable floating TikTok-style streak flame mounted ONLY inside ChatScreen (so it never clutters
 * the Chat top bar or truncates your partner's name, and snaps cleanly to left/right edge!).
 */
@Composable
fun FloatingChatStreakFlame(
    streakState: ChatStreakState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var dockedRight by remember { mutableStateOf(true) }
    var yFraction by remember { mutableFloatStateOf(0.02f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragDx by remember { mutableFloatStateOf(0f) }
    var dragDy by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val pillW = with(density) { 68.dp.toPx() }
        val pillH = with(density) { 42.dp.toPx() }
        val pad = with(density) { 10.dp.toPx() }
        val minY = pad
        val maxY = (hPx - pillH - with(density) { 72.dp.toPx() }).coerceAtLeast(minY)

        val targetX = if (dockedRight) (wPx - pillW - pad).coerceAtLeast(pad) else pad
        val targetY = minY + yFraction * (maxY - minY).coerceAtLeast(0f)

        val curTargetX by rememberUpdatedState(targetX)
        val curTargetY by rememberUpdatedState(targetY)
        val curW by rememberUpdatedState(wPx)
        val curMinY by rememberUpdatedState(minY)
        val curMaxY by rememberUpdatedState(maxY)

        val animX by animateFloatAsState(
            targetValue = if (isDragging) (targetX + dragDx).coerceIn(0f, (wPx - pillW).coerceAtLeast(0f)) else targetX,
            animationSpec = if (isDragging) tween(0) else spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow),
            label = "streak_float_x",
        )
        val animY by animateFloatAsState(
            targetValue = if (isDragging) (targetY + dragDy).coerceIn(minY, maxY) else targetY,
            animationSpec = if (isDragging) tween(0) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
            label = "streak_float_y",
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(animX.roundToInt(), animY.roundToInt()) }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragDx = 0f
                            dragDy = 0f
                        },
                        onDragEnd = {
                            val finalX = curTargetX + dragDx
                            val finalY = (curTargetY + dragDy).coerceIn(curMinY, curMaxY)
                            dockedRight = (finalX + pillW * 0.5f) >= curW * 0.5f
                            yFraction = if (curMaxY > curMinY) ((finalY - curMinY) / (curMaxY - curMinY)).coerceIn(0f, 1f) else 0.02f
                            isDragging = false
                            dragDx = 0f
                            dragDy = 0f
                        },
                        onDragCancel = {
                            isDragging = false
                            dragDx = 0f
                            dragDy = 0f
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragDx += amount.x
                            dragDy += amount.y
                        },
                    )
                },
        ) {
            ChatStreakFlameBadge(
                streakState = streakState,
                onClick = onClick,
            )
        }
    }
}

/**
 * Compact TikTok-style animated streak pill.
 * Flame dynamically scales up and shifts palette/ornamentation as relationship streak milestones grow.
 */
@Composable
fun ChatStreakFlameBadge(
    streakState: ChatStreakState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    var clockTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            clockTick++
        }
    }
    val today = remember(clockTick) { LocalDate.now() }
    val days = remember(streakState, today) { ChatStreakEngine.effectiveDays(streakState, today) }
    val tier = remember(days) { ChatStreakEngine.tierForDays(days) }
    val atRisk = remember(streakState, today, clockTick) {
        ChatStreakEngine.isAtRisk(streakState, today, LocalTime.now().hour)
    }
    val mutualToday = remember(streakState, today) {
        ChatStreakEngine.bothChattedToday(streakState, today.toString())
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.90f else 1f,
        animationSpec = if (reducedMotion) tween(0) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "streak_pill_scale",
    )
    val accentColor = remember(tier, atRisk) { flamePrimaryColor(tier, atRisk) }
    val shape = RoundedCornerShape(LoveRadius.Full)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(accentColor.copy(alpha = if (days > 0) 0.16f else 0.08f))
            .border(
                width = if (mutualToday || tier.levelIndex >= 4) 1.5.dp else 1.dp,
                color = accentColor.copy(alpha = if (days > 0) 0.72f else 0.35f),
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = accentColor),
                onClick = onClick,
            )
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        StreakFlameCanvas(
            tier = tier,
            atRisk = atRisk,
            size = (22 + tier.levelIndex.coerceAtMost(4) * 1.5f).dp,
        )
        LoveOdometerText(
            value = days,
            style = LoveTheme.type.buttonXsm,
            color = if (days > 0) accentColor else colors.textSecondary,
        )
    }
}

/**
 * Procedural layered Compose Canvas animated flame that evolves across 7 detailed milestones:
 *  - Kindling Spark (1d) -> Warm Ember (3d) -> Blazing Rose (7d) -> Heartflame (30d, glowing heart core)
 *    -> Hollow Violet (100d, amethyst ring) -> Celestial Blue (200d, plasma sparks)
 *    -> Eternal Aurora (365d+, prismatic phoenix flame + floating crown).
 * Uses pre-allocated Path objects reset each draw frame (zero DrawScope allocations).
 */
@Composable
fun StreakFlameCanvas(
    tier: ChatStreakTier,
    atRisk: Boolean = false,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LoveTheme.reducedMotion
    val phase = if (reducedMotion) {
        0.25f
    } else {
        val infinite = rememberInfiniteTransition(label = "streak_flame_anim")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = (1550 - tier.levelIndex * 90).coerceAtLeast(950), easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "flame_phase",
        ).value
    }

    val outerPath = remember { Path() }
    val innerPath = remember { Path() }
    val corePath = remember { Path() }
    val crownPath = remember { Path() }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val baseY = h * 0.90f

        val sway1 = sin(phase.toDouble()).toFloat() * w * 0.055f
        val sway2 = cos((phase * 1.6f).toDouble()).toFloat() * w * 0.04f
        val breathe = 1f + sin((phase * 2.0f).toDouble()).toFloat() * 0.045f

        val primary = flamePrimaryColor(tier, atRisk)
        val secondary = flameSecondaryColor(tier, atRisk, phase)
        val coreColor = flameCoreColor(tier, atRisk)

        if (tier == ChatStreakTier.DORMANT) {
            // Unlit ember ring + gentle spark center
            drawCircle(
                color = primary.copy(alpha = 0.28f),
                radius = w * 0.32f * breathe,
                center = Offset(cx, h * 0.58f),
                style = Stroke(width = w * 0.08f),
            )
            drawCircle(
                color = primary.copy(alpha = 0.72f),
                radius = w * 0.12f * breathe,
                center = Offset(cx, h * 0.58f),
            )
            return@Canvas
        }

        // Size growth factor as streak climbs milestones!
        val heightFactor = (0.58f + tier.levelIndex * 0.055f).coerceAtMost(0.86f) * breathe
        val widthFactor = (0.28f + tier.levelIndex * 0.022f).coerceAtMost(0.41f)
        val topY = (baseY - h * heightFactor).coerceAtLeast(h * 0.08f)

        // Radiant glow halo behind higher tiers (Blazing Rose+)
        if (tier.levelIndex >= 3 && !atRisk) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(cx, h * 0.58f),
                    radius = w * 0.52f * breathe,
                ),
                radius = w * 0.52f * breathe,
                center = Offset(cx, h * 0.58f),
            )
        }

        // Outer silhouette teardrop flame
        outerPath.reset()
        outerPath.moveTo(cx, baseY)
        outerPath.cubicTo(
            cx - w * widthFactor * 1.15f, baseY - h * 0.04f,
            cx - w * widthFactor * 1.25f + sway2, h * 0.44f,
            cx + sway1, topY,
        )
        outerPath.cubicTo(
            cx + w * widthFactor * 1.25f + sway2, h * 0.44f,
            cx + w * widthFactor * 1.15f, baseY - h * 0.04f,
            cx, baseY,
        )
        outerPath.close()

        drawPath(
            path = outerPath,
            brush = Brush.verticalGradient(
                colors = listOf(secondary, primary),
                startY = topY,
                endY = baseY,
            ),
        )

        // Twin flickering side tongue for Blazing Rose (7d+) and above
        if (tier.levelIndex >= 3) {
            innerPath.reset()
            val sideX = cx + w * 0.24f
            val sideTop = topY + h * 0.22f
            innerPath.moveTo(cx + w * 0.05f, baseY - h * 0.06f)
            innerPath.cubicTo(
                sideX + w * 0.14f, h * 0.68f,
                sideX + w * 0.10f - sway1, h * 0.45f,
                sideX - sway2, sideTop,
            )
            innerPath.cubicTo(
                cx + w * 0.14f, h * 0.56f,
                cx + w * 0.16f, baseY - h * 0.08f,
                cx + w * 0.05f, baseY - h * 0.06f,
            )
            innerPath.close()
            drawPath(path = innerPath, color = primary.copy(alpha = 0.82f))
        }

        // Inner core design evolves per milestone!
        when {
            tier == ChatStreakTier.HOLLOW_VIOLET && !atRisk -> {
                // Iconic 100-day Hollow Violet prestige void core with bright rim!
                corePath.reset()
                val innerTop = topY + h * 0.28f
                corePath.moveTo(cx, baseY - h * 0.12f)
                corePath.cubicTo(
                    cx - w * 0.20f, baseY - h * 0.16f,
                    cx - w * 0.20f, h * 0.58f,
                    cx + sway1 * 0.5f, innerTop,
                )
                corePath.cubicTo(
                    cx + w * 0.20f, h * 0.58f,
                    cx + w * 0.20f, baseY - h * 0.16f,
                    cx, baseY - h * 0.12f,
                )
                corePath.close()
                drawPath(path = corePath, color = Color(0xFF1A0F24))
                drawPath(path = corePath, color = Color(0xFFF9A8D4), style = Stroke(width = w * 0.055f))
            }
            tier.levelIndex >= 4 && !atRisk -> {
                // Heartflame (30d+) & higher: unmistakable glowing heart core inside the flame!
                val heartCy = baseY - h * 0.24f
                val hs = w * 0.16f * breathe
                corePath.reset()
                corePath.moveTo(cx, heartCy + hs * 0.95f)
                corePath.cubicTo(cx - hs * 1.4f, heartCy + hs * 0.15f, cx - hs * 1.2f, heartCy - hs * 0.95f, cx, heartCy - hs * 0.25f)
                corePath.cubicTo(cx + hs * 1.2f, heartCy - hs * 0.95f, cx + hs * 1.4f, heartCy + hs * 0.15f, cx, heartCy + hs * 0.95f)
                corePath.close()
                drawPath(path = corePath, color = coreColor)
            }
            else -> {
                // Warm bright inner core teardrop
                corePath.reset()
                val innerTop = topY + h * 0.28f
                corePath.moveTo(cx, baseY - h * 0.06f)
                corePath.cubicTo(
                    cx - w * 0.18f, baseY - h * 0.10f,
                    cx - w * 0.18f, h * 0.60f,
                    cx - sway1 * 0.4f, innerTop,
                )
                corePath.cubicTo(
                    cx + w * 0.18f, h * 0.60f,
                    cx + w * 0.18f, baseY - h * 0.10f,
                    cx, baseY - h * 0.06f,
                )
                corePath.close()
                drawPath(path = corePath, color = coreColor)
            }
        }

        // Rising floating embers (Warm Ember 3d+ scales count with tier)
        if (tier.levelIndex >= 2 && !atRisk) {
            val sparkCount = (tier.levelIndex).coerceAtMost(5)
            for (i in 0 until sparkCount) {
                val p = ((phase / (2f * PI.toFloat())) + i * (1f / sparkCount)) % 1f
                val sx = cx + sin((p * 5f + i * 1.9f).toDouble()).toFloat() * w * 0.30f
                val sy = baseY - h * (0.35f + p * 0.56f)
                val alpha = (1f - p) * 0.85f
                drawCircle(
                    color = if (i % 2 == 0) coreColor.copy(alpha = alpha) else secondary.copy(alpha = alpha),
                    radius = (w * (0.042f - p * 0.018f)).coerceAtLeast(1.2f),
                    center = Offset(sx, sy),
                )
            }
        }

        // Eternal Aurora (365d+): hovering golden crown crest right above the tip!
        if (tier == ChatStreakTier.ETERNAL_AURORA && !atRisk) {
            val cyCrown = topY - h * 0.04f + sin(phase.toDouble()).toFloat() * h * 0.02f
            val cw = w * 0.20f
            val ch = h * 0.10f
            crownPath.reset()
            crownPath.moveTo(cx - cw, cyCrown + ch)
            crownPath.lineTo(cx - cw * 0.78f, cyCrown)
            crownPath.lineTo(cx - cw * 0.25f, cyCrown + ch * 0.55f)
            crownPath.lineTo(cx, cyCrown - ch * 0.2f)
            crownPath.lineTo(cx + cw * 0.25f, cyCrown + ch * 0.55f)
            crownPath.lineTo(cx + cw * 0.78f, cyCrown)
            crownPath.lineTo(cx + cw, cyCrown + ch)
            crownPath.close()
            drawPath(path = crownPath, color = Color(0xFFFFD166))
            drawLine(
                color = Color(0xFFFFF3C4),
                start = Offset(cx - cw * 0.7f, cyCrown + ch),
                end = Offset(cx + cw * 0.7f, cyCrown + ch),
                strokeWidth = w * 0.04f,
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Interactive Streak Evolution Sheet showing your live flame, Flame Shields, Rekindle option,
 * and a tappable milestone gallery so couples can preview every higher-tier animated flame!
 */
@Composable
fun StreakMilestonesOverlay(
    streakState: ChatStreakState,
    partnerName: String,
    onRekindle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    val today = remember { LocalDate.now() }
    val nowMs = remember { System.currentTimeMillis() }
    val days = remember(streakState, today) { ChatStreakEngine.effectiveDays(streakState, today) }
    val activeTier = remember(days) { ChatStreakEngine.tierForDays(days) }
    val atRisk = remember(streakState, today) { ChatStreakEngine.isAtRisk(streakState, today, LocalTime.now().hour) }
    val mutualToday = remember(streakState, today) { ChatStreakEngine.bothChattedToday(streakState, today.toString()) }
    val canRekindle = remember(streakState, nowMs) { ChatStreakEngine.canRekindle(streakState, nowMs) }
    val nextMilestone = remember(days) { ChatStreakEngine.nextMilestoneFor(days) }

    var previewTier by remember(activeTier) { mutableStateOf(activeTier) }
    val isPreviewingFuture = previewTier.levelIndex > activeTier.levelIndex

    BackHandler { onDismiss() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(LoveSpacing.Space200),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.5.dp, flamePrimaryColor(previewTier, atRisk && !isPreviewingFuture), RoundedCornerShape(LoveRadius.R24))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(LoveSpacing.Space200),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "Chat streak flame", style = LoveTheme.type.title2, color = colors.textPrimary)
                LoveStatusPill(
                    label = "${streakState.shieldsAvailable} shield${if (streakState.shieldsAvailable == 1) "" else "s"}",
                    iconRes = LoveIcons.ShieldCheck,
                    tone = colors.success,
                )
            }

            // Hero Animated Flame Showcase
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(116.dp)
                    .clip(CircleShape)
                    .background(flamePrimaryColor(previewTier, atRisk && !isPreviewingFuture).copy(alpha = 0.12f))
                    .border(1.dp, flamePrimaryColor(previewTier, atRisk && !isPreviewingFuture).copy(alpha = 0.45f), CircleShape),
            ) {
                StreakFlameCanvas(
                    tier = previewTier,
                    atRisk = atRisk && !isPreviewingFuture,
                    size = 86.dp,
                )
            }

            if (isPreviewingFuture) {
                Text(
                    text = "Preview · ${previewTier.title} (${previewTier.minDays}d+)",
                    style = LoveTheme.type.title3,
                    color = flamePrimaryColor(previewTier, false),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = previewTier.subtitle,
                    style = LoveTheme.type.caption3,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LoveOdometerText(
                        value = days,
                        style = LoveTheme.type.heading3,
                        color = flamePrimaryColor(activeTier, atRisk),
                    )
                    Text(
                        text = if (days == 1) "day streak" else "days streak",
                        style = LoveTheme.type.title3,
                        color = colors.textPrimary,
                    )
                }
                Text(
                    text = "${activeTier.title} · Best: ${streakState.longestDays}d · Next goal: ${nextMilestone}d",
                    style = LoveTheme.type.caption3,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = when {
                        atRisk -> "Flame is smoldering! Text $partnerName before midnight to keep it glowing."
                        mutualToday -> "Both you and $partnerName lit the flame today!"
                        days > 0 -> "Flame is lit today, and gets even hotter when $partnerName replies!"
                        else -> "Send a message to spark Day 1 together!"
                    },
                    style = LoveTheme.type.caption4,
                    color = if (atRisk) colors.warning else colors.textAccent,
                    textAlign = TextAlign.Center,
                )
            }

            if (canRekindle) {
                LoveButton(
                    text = "Rekindle ${streakState.brokenFromDays}-day flame",
                    leadingIcon = LoveIcons.Flame,
                    onClick = {
                        onRekindle()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Interactive Flame Evolution Milestone Strip (tap any milestone to preview!)
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Flame evolution (tap to preview)",
                    style = LoveTheme.type.caption4,
                    color = colors.textSecondary,
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    ChatStreakTier.entries.filter { it != ChatStreakTier.DORMANT }.forEach { t ->
                        val unlocked = days >= t.minDays
                        val selected = previewTier == t
                        val tone = flamePrimaryColor(t, false)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(66.dp)
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(if (selected) tone.copy(alpha = 0.20f) else colors.surfaceSecondary)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) tone else colors.borderSubtle,
                                    shape = RoundedCornerShape(LoveRadius.R16),
                                )
                                .clickable { previewTier = t }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        ) {
                            StreakFlameCanvas(tier = t, size = 28.dp)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "${t.minDays}d",
                                style = LoveTheme.type.monoCaption,
                                color = if (unlocked || selected) tone else colors.textTertiary,
                            )
                        }
                    }
                }
            }

            LoveButton(
                text = "Keep chatting",
                variant = LoveButtonVariant.Secondary,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun flamePrimaryColor(tier: ChatStreakTier, atRisk: Boolean): Color {
    if (atRisk) return Color(0xFF9EA4B0)
    return when (tier) {
        ChatStreakTier.DORMANT -> Color(0xFF9B8F95)
        ChatStreakTier.KINDLING -> Color(0xFFF4A261)
        ChatStreakTier.WARM_EMBER -> Color(0xFFFF7A3D)
        ChatStreakTier.BLAZING_ROSE -> Color(0xFFFF5A79)
        ChatStreakTier.HEARTFLAME -> Color(0xFFE83F6F)
        ChatStreakTier.HOLLOW_VIOLET -> Color(0xFFB366FF)
        ChatStreakTier.CELESTIAL_BLUE -> Color(0xFF38BDF8)
        ChatStreakTier.ETERNAL_AURORA -> Color(0xFFFF6EC7)
    }
}

private fun flameSecondaryColor(tier: ChatStreakTier, atRisk: Boolean, phase: Float): Color {
    if (atRisk) return Color(0xFFCFD4DC)
    return when (tier) {
        ChatStreakTier.DORMANT -> Color(0xFFB5AAB0)
        ChatStreakTier.KINDLING -> Color(0xFFFFD166)
        ChatStreakTier.WARM_EMBER -> Color(0xFFFFC145)
        ChatStreakTier.BLAZING_ROSE -> Color(0xFFFFA94D)
        ChatStreakTier.HEARTFLAME -> Color(0xFFFFD166)
        ChatStreakTier.HOLLOW_VIOLET -> Color(0xFFF472B6)
        ChatStreakTier.CELESTIAL_BLUE -> Color(0xFF818CF8)
        ChatStreakTier.ETERNAL_AURORA -> {
            // Smooth aurora shimmer between rose-gold, violet, and cyan
            val s = (sin(phase.toDouble()).toFloat() + 1f) * 0.5f
            Color(
                red = 0.55f + 0.45f * s,
                green = 0.48f + 0.40f * (1f - s),
                blue = 0.96f,
                alpha = 1f,
            )
        }
    }
}

private fun flameCoreColor(tier: ChatStreakTier, atRisk: Boolean): Color {
    if (atRisk) return Color(0xFFE5E7EB)
    return when (tier) {
        ChatStreakTier.CELESTIAL_BLUE -> Color(0xFFE0F7FF)
        ChatStreakTier.ETERNAL_AURORA -> Color(0xFFFFF5CC)
        else -> Color(0xFFFFF3C4)
    }
}

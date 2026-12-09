package com.loveconnect.app.feature.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.loveconnect.app.data.CelebrationEvent
import com.loveconnect.app.data.IncomingPokeEvent
import com.loveconnect.app.data.TopToastEvent
import com.loveconnect.app.update.AppUpdateUiState
import com.loveconnect.core.common.model.PokePattern
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * Signature Editorial Launch Splash Animation:
 *  - Intertwined gold & blush-rose rings converge and bloom into a glowing heart over an ECG pulse.
 *  - Plays once per cold start (~1.2s) so launching Love Connect feels unmistakably alive.
 */
@Composable
fun LoveSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val converge = remember { Animatable(0f) }
    val pulse = remember { Animatable(0f) }

    LaunchedEffect(visible, reducedMotion) {
        if (!visible) return@LaunchedEffect
        if (reducedMotion) {
            converge.snapTo(1f)
            pulse.snapTo(1f)
            delay(250L)
        } else {
            converge.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
            pulse.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
            delay(220L)
        }
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reducedMotion) 0 else 120)),
        exit = fadeOut(tween(if (reducedMotion) 0 else 360)),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF100E10))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(164.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val spread = (1f - converge.value) * 34.dp.toPx() + 14.dp.toPx()
                        val r = 34.dp.toPx()

                        // Expanding pulse halo
                        if (pulse.value > 0.01f) {
                            drawCircle(
                                color = colors.actionPrimary.copy(alpha = (1f - pulse.value) * 0.45f),
                                radius = r + 42.dp.toPx() * pulse.value,
                                center = Offset(cx, cy),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }

                        // Champagne Gold ring (left)
                        drawCircle(
                            color = Color(0xFFE6C9A8),
                            radius = r,
                            center = Offset(cx - spread, cy),
                            style = Stroke(width = 3.5.dp.toPx()),
                        )
                        // Blush Rose ring (right)
                        drawCircle(
                            color = colors.actionPrimary,
                            radius = r,
                            center = Offset(cx + spread, cy),
                            style = Stroke(width = 3.5.dp.toPx()),
                        )
                    }

                    LoveIcon(
                        iconRes = LoveIcons.Heart,
                        contentDescription = null,
                        tint = colors.actionPrimary,
                        size = (26 + (10 * converge.value)).dp,
                        modifier = Modifier.graphicsLayer {
                            val s = 0.7f + 0.3f * converge.value + 0.12f * sin(pulse.value * Math.PI).toFloat()
                            scaleX = s
                            scaleY = s
                            alpha = converge.value
                        },
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                // Subtle ECG line drawing itself
                Canvas(modifier = Modifier.width(140.dp).height(28.dp)) {
                    val w = size.width * converge.value
                    val midY = size.height / 2f
                    val p = Path().apply {
                        moveTo(0f, midY)
                        lineTo(w * 0.35f, midY)
                        lineTo(w * 0.43f, midY - size.height * 0.28f)
                        lineTo(w * 0.50f, midY + size.height * 0.38f)
                        lineTo(w * 0.58f, midY - size.height * 0.42f)
                        lineTo(w * 0.66f, midY)
                        lineTo(w, midY)
                    }
                    drawPath(
                        path = p,
                        color = colors.actionPrimary.copy(alpha = 0.85f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Text(
                    text = "Love Connect",
                    style = LoveTheme.type.heading4,
                    color = Color(0xFFFAF6F5),
                    modifier = Modifier.graphicsLayer { alpha = converge.value },
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space25))
                Text(
                    text = "Private space for two",
                    style = LoveTheme.type.caption2,
                    color = Color(0xFFA89EA2),
                    modifier = Modifier.graphicsLayer { alpha = converge.value },
                )
            }
        }
    }
}

/**
 * Full-Screen Tactile Incoming Poke & Heartbeat Reaction Overlay:
 *  - Shows unmistakably on the partner's phone whenever Heartbeat, Warm Squeeze, Gentle Tap,
 *    Kiss, Thinking of You, or Goodnight arrives live via RTDB!
 *  - Distinct animated visual per pattern + optional whisper + 1-tap "Send back" button.
 */
@Composable
fun IncomingPokeOverlay(
    event: IncomingPokeEvent?,
    onSendBack: (PokePattern) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val wave1 = remember { Animatable(0f) }
    val wave2 = remember { Animatable(0f) }

    LaunchedEffect(event?.id, reducedMotion) {
        if (event == null) return@LaunchedEffect
        wave1.snapTo(0f)
        wave2.snapTo(0f)
        if (reducedMotion) {
            wave1.snapTo(0.5f)
            wave2.snapTo(0.5f)
            delay(3_200L)
        } else {
            // Double pulse animation (mirrors real lub-dub / warm embrace!)
            repeat(2) {
                wave1.snapTo(0f)
                wave1.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
                wave2.snapTo(0f)
                wave2.animateTo(1f, tween(760, easing = FastOutSlowInEasing))
            }
            delay(2_600L)
        }
        onDismiss()
    }

    AnimatedVisibility(
        visible = event != null,
        enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
        exit = fadeOut(tween(if (reducedMotion) 0 else 240)),
    ) {
        val active = event ?: return@AnimatedVisibility
        val isHeartbeat = active.pattern == PokePattern.HEARTBEAT
        val isSqueeze = active.pattern == PokePattern.WARM_SQUEEZE
        val accentTone = when (active.pattern) {
            PokePattern.HEARTBEAT -> Color(0xFFE86A82)
            PokePattern.WARM_SQUEEZE -> Color(0xFFE6C9A8)
            PokePattern.CHECK_CHAT -> Color(0xFF8CAAD8)
            PokePattern.URGENT_REACH -> Color(0xFFF2994A)
            else -> colors.actionPrimary
        }
        val iconRes = when (active.pattern) {
            PokePattern.HEARTBEAT -> LoveIcons.Heartbeat
            PokePattern.WARM_SQUEEZE -> LoveIcons.HandHeart
            PokePattern.CHECK_CHAT -> LoveIcons.Chat
            PokePattern.URGENT_REACH -> LoveIcons.Bell
            PokePattern.THINKING_OF_YOU -> LoveIcons.Sparkle
            PokePattern.GENTLE_TAP -> LoveIcons.Poke
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable { onDismiss() },
        ) {
            // Full-screen animated flat concentric pulse waves (zero background gradients)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 0.44f)
                val maxR = size.minDimension * 0.46f
                if (isSqueeze) {
                    // Warm embracing flat outer concentric halo rings
                    val pulseAlpha = 0.28f * sin(wave1.value * Math.PI).toFloat().coerceAtLeast(0.20f)
                    drawCircle(
                        color = accentTone.copy(alpha = pulseAlpha),
                        radius = size.minDimension * 0.48f,
                        center = center,
                        style = Stroke(width = 10.dp.toPx()),
                    )
                    drawCircle(
                        color = accentTone.copy(alpha = pulseAlpha * 0.65f),
                        radius = size.minDimension * 0.38f,
                        center = center,
                        style = Stroke(width = 4.dp.toPx()),
                    )
                }
                if (wave1.value > 0f) {
                    drawCircle(
                        color = accentTone.copy(alpha = (1f - wave1.value) * 0.55f),
                        radius = 48.dp.toPx() + maxR * wave1.value,
                        center = center,
                        style = Stroke(width = if (isSqueeze) 8.dp.toPx() else 3.dp.toPx()),
                    )
                }
                if (wave2.value > 0f) {
                    drawCircle(
                        color = accentTone.copy(alpha = (1f - wave2.value) * 0.38f),
                        radius = 36.dp.toPx() + maxR * 0.85f * wave2.value,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LoveSpacing.Space300)
                    .clip(RoundedCornerShape(LoveRadius.R24))
                    .background(Color(0xFF1A1719))
                    .border(1.5.dp, accentTone, RoundedCornerShape(LoveRadius.R24))
                    .padding(LoveSpacing.Space300),
            ) {
                val iconScale by animateFloatAsState(
                    targetValue = 1f + 0.18f * sin(wave1.value * Math.PI).toFloat(),
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "poke_icon_scale",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(84.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                        .clip(CircleShape)
                        .background(accentTone.copy(alpha = 0.16f))
                        .border(1.5.dp, accentTone, CircleShape),
                ) {
                    LoveIcon(iconRes = iconRes, contentDescription = null, tint = accentTone, size = 40.dp)
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                Text(
                    text = "${active.partnerName} sent a ${active.pattern.label.lowercase()}",
                    style = LoveTheme.type.heading5,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                Text(
                    text = if (active.whisper.isNotBlank()) "\"${active.whisper}\"" else active.pattern.subtitle,
                    style = LoveTheme.type.body4,
                    color = Color(0xFFD6CED0),
                    textAlign = TextAlign.Center,
                )

                if (isHeartbeat) {
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    Text(
                        text = "Lub-dub heartbeat synced live",
                        style = LoveTheme.type.monoCaption,
                        color = accentTone,
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100), modifier = Modifier.fillMaxWidth()) {
                    LoveButton(
                        text = "Dismiss",
                        variant = LoveButtonVariant.Secondary,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    LoveButton(
                        text = "Send back",
                        leadingIcon = iconRes,
                        variant = LoveButtonVariant.Primary,
                        onClick = {
                            onSendBack(active.pattern)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Celebratory floating confetti + toast pill triggered on tasks, coupons, Date Wheel wins, and streaks.
 */
@Composable
fun CelebrationOverlay(
    event: CelebrationEvent?,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val burst = remember { Animatable(0f) }

    LaunchedEffect(event?.id, reducedMotion) {
        if (event == null) return@LaunchedEffect
        burst.snapTo(0f)
        if (reducedMotion) {
            burst.snapTo(1f)
            delay(2_200L)
        } else {
            burst.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            delay(1_800L)
        }
        onDismiss()
    }

    AnimatedVisibility(
        visible = event != null,
        enter = if (reducedMotion) fadeIn(tween(0)) else slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(200)),
        exit = if (reducedMotion) fadeOut(tween(0)) else slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(220)),
    ) {
        val active = event ?: return@AnimatedVisibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            val heartPath = remember { Path() }
            Canvas(modifier = Modifier.fillMaxWidth().height(240.dp)) {
                val cx = size.width / 2f
                val cy = 58.dp.toPx()
                val palette = listOf(colors.actionPrimary, Color(0xFFFFD166), colors.success, Color(0xFF8CAAD8), Color(0xFFFF85A2))
                for (i in 0 until 26) {
                    val angle = (i * (360.0 / 26.0)) * Math.PI / 180.0
                    val dist = (32.dp.toPx() + (i % 5) * 24.dp.toPx()) * burst.value
                    val flutter = sin((burst.value * 7.5f + i).toDouble()).toFloat() * 10.dp.toPx()
                    val x = cx + (cos(angle) * dist).toFloat() + flutter
                    val y = cy + (sin(angle) * dist * 0.68f + burst.value * burst.value * 64.dp.toPx()).toFloat()
                    val alpha = (1f - burst.value).coerceIn(0f, 1f)
                    val tone = palette[i % palette.size].copy(alpha = alpha)
                    if (i % 3 == 0) {
                        val hs = (5.5f - (i % 2)).dp.toPx()
                        heartPath.reset()
                        heartPath.moveTo(x, y + hs * 0.9f)
                        heartPath.cubicTo(x - hs * 1.3f, y + hs * 0.1f, x - hs * 1.1f, y - hs * 0.9f, x, y - hs * 0.2f)
                        heartPath.cubicTo(x + hs * 1.1f, y - hs * 0.9f, x + hs * 1.3f, y + hs * 0.1f, x, y + hs * 0.9f)
                        heartPath.close()
                        drawPath(path = heartPath, color = tone)
                    } else {
                        drawCircle(
                            color = tone,
                            radius = (4.8f - (i % 3)).dp.toPx(),
                            center = Offset(x, y),
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = LoveSpacing.Space100, start = LoveSpacing.Space200, end = LoveSpacing.Space200)
                    .clip(RoundedCornerShape(LoveRadius.Full))
                    .background(colors.surfacePrimary)
                    .border(1.dp, colors.actionPrimary, RoundedCornerShape(LoveRadius.Full))
                    .clickable { onDismiss() }
                    .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
            ) {
                LoveIcon(iconRes = LoveIcons.Trophy, contentDescription = null, tint = colors.actionPrimary, size = 18.dp)
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                Column {
                    Text(text = active.title, style = LoveTheme.type.title4, color = colors.textPrimary)
                    Text(text = active.subtitle, style = LoveTheme.type.caption5, color = colors.textSecondary)
                }
            }
        }
    }
}

/**
 * Floating Top-Center Toast Notification Pill (for all "Sent to <Partner>" & quick status confirmations).
 */
@Composable
fun TopCenterToastOverlay(
    event: TopToastEvent?,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion

    LaunchedEffect(event?.id) {
        if (event == null) return@LaunchedEffect
        delay(2_400L)
        onDismiss()
    }

    AnimatedVisibility(
        visible = event != null,
        enter = if (reducedMotion) fadeIn(tween(0)) else slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(180)),
        exit = if (reducedMotion) fadeOut(tween(0)) else slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(180)),
    ) {
        val active = event ?: return@AnimatedVisibility
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = LoveSpacing.Space100, start = LoveSpacing.Space200, end = LoveSpacing.Space200),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(LoveRadius.Full))
                    .background(colors.surfacePrimary.copy(alpha = 0.96f))
                    .border(
                        1.dp,
                        if (active.isError) colors.error else colors.actionPrimary,
                        RoundedCornerShape(LoveRadius.Full),
                    )
                    .clickable { onDismiss() }
                    .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
            ) {
                LoveIcon(
                    iconRes = if (active.isError) LoveIcons.Warning else LoveIcons.CheckCircle,
                    contentDescription = null,
                    tint = if (active.isError) colors.error else colors.actionPrimary,
                    size = 16.dp,
                )
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                Text(
                    text = active.message,
                    style = LoveTheme.type.caption3,
                    color = colors.textPrimary,
                )
            }
        }
    }
}

/**
 * Sleek in-app automatic update prompt shown when a newer signed build is published to Firebase RTDB.
 * Displays release notes, live streaming download progress, SHA-256 verification status, and 1-tap install.
 */
@Composable
fun AppUpdateModalOverlay(
    state: AppUpdateUiState,
    canInstallPackages: Boolean,
    onStartUpdate: () -> Unit,
    onInstallNow: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onDismiss: () -> Unit,
) {
    val showModal = when (state) {
        is AppUpdateUiState.Available -> state.fromAutoCheck
        is AppUpdateUiState.Downloading -> true
        is AppUpdateUiState.ReadyToInstall -> true
        is AppUpdateUiState.Error -> state.fromModal
        else -> false
    }
    if (!showModal) return

    val colors = LoveTheme.colors
    val release = when (state) {
        is AppUpdateUiState.Available -> state.release
        is AppUpdateUiState.Downloading -> state.release
        is AppUpdateUiState.ReadyToInstall -> state.release
        is AppUpdateUiState.Error -> state.release
        else -> null
    }
    val canDismiss = when (state) {
        is AppUpdateUiState.Available -> !state.release.mandatory
        is AppUpdateUiState.ReadyToInstall -> !state.release.mandatory
        is AppUpdateUiState.Error -> true
        else -> false
    }
    val sizeMb = if ((release?.sizeBytes ?: 0L) > 0L) String.format("%.1f MB", release!!.sizeBytes / (1024f * 1024f)) else ""

    BackHandler(enabled = true) {
        if (canDismiss) onDismiss()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (canDismiss) onDismiss()
            }
            .padding(LoveSpacing.Space300),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(colors.surfacePrimary)
                .border(1.dp, if (state is AppUpdateUiState.Error) colors.error else colors.actionPrimary, RoundedCornerShape(LoveRadius.R24))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { /* consume taps inside card so scrim doesn't dismiss */ }
                .padding(LoveSpacing.Space300),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfaceAccentSubtle)
                        .border(1.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16)),
                ) {
                    LoveIcon(
                        iconRes = if (state is AppUpdateUiState.Error) LoveIcons.Warning else LoveIcons.Download,
                        contentDescription = null,
                        tint = if (state is AppUpdateUiState.Error) colors.error else colors.textAccent,
                        size = 24.dp,
                    )
                }
                Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (release != null) "Love Connect ${release.versionName}" else "App update",
                        style = LoveTheme.type.title2,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = when (state) {
                            is AppUpdateUiState.Error -> "Update could not finish"
                            else -> if (sizeMb.isNotBlank()) "New update ready · $sizeMb" else "New update ready"
                        },
                        style = LoveTheme.type.caption4,
                        color = if (state is AppUpdateUiState.Error) colors.error else colors.textAccent,
                    )
                }
            }

            if (state !is AppUpdateUiState.Error && !release?.releaseNotes.isNullOrBlank()) {
                Text(
                    text = release!!.releaseNotes,
                    style = LoveTheme.type.body5,
                    color = colors.textSecondary,
                )
            }

            when (state) {
                is AppUpdateUiState.Downloading -> {
                    val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
                    val dlMb = state.downloadedBytes / (1024f * 1024f)
                    val totMb = state.totalBytes / (1024f * 1024f)
                    Column(verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space50)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(colors.surfaceSecondary),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(state.progress.coerceIn(0.03f, 1f))
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(colors.actionPrimary),
                            )
                        }
                        Text(
                            text = if (totMb > 0f) String.format("Downloading update… %d%% (%.1f / %.1f MB)", pct, dlMb, totMb) else "Downloading update… $pct%",
                            style = LoveTheme.type.monoCaption,
                            color = colors.textSecondary,
                        )
                    }
                }
                is AppUpdateUiState.ReadyToInstall -> {
                    Text(
                        text = if (canInstallPackages) {
                            "Verified and ready. Tap Install to upgrade seamlessly without losing any chats or gallery items."
                        } else {
                            "Verified and ready. Flip \"Allow from this source\" once so Love Connect can install updates."
                        },
                        style = LoveTheme.type.caption2,
                        color = colors.success,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                        if (canDismiss) {
                            LoveButton(
                                text = "Later",
                                variant = LoveButtonVariant.Secondary,
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        LoveButton(
                            text = if (canInstallPackages) "Install now" else "Allow & install",
                            leadingIcon = LoveIcons.Download,
                            onClick = if (canInstallPackages) onInstallNow else onOpenInstallPermission,
                            modifier = Modifier.weight(1.3f),
                        )
                    }
                }
                is AppUpdateUiState.Available -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                        if (canDismiss) {
                            LoveButton(
                                text = "Later",
                                variant = LoveButtonVariant.Secondary,
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        LoveButton(
                            text = "Update now",
                            leadingIcon = LoveIcons.Download,
                            onClick = onStartUpdate,
                            modifier = Modifier.weight(1.3f),
                        )
                    }
                }
                is AppUpdateUiState.Error -> {
                    Text(
                        text = state.message,
                        style = LoveTheme.type.body5,
                        color = colors.error,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                        LoveButton(
                            text = "Close",
                            variant = LoveButtonVariant.Secondary,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.release != null) {
                            LoveButton(
                                text = "Retry",
                                leadingIcon = LoveIcons.Download,
                                onClick = onStartUpdate,
                                modifier = Modifier.weight(1.2f),
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

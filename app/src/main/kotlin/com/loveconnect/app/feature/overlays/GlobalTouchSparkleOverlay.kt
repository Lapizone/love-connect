package com.loveconnect.app.feature.overlays

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.loveconnect.core.designsystem.theme.LoveTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private class TapRippleSlot(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var ageSec: Float = 0f,
    var durationSec: Float = 0.56f,
    var seed: Int = 0,
)

/**
 * Zero-blocking global screen tap sparkle & heart ripple overlay.
 *  - Observes PointerEventPass.Final (AFTER clickable controls & pet gestures run on Main pass)
 *    so buttons, pet barks, and long-press reactions always play their own full-volume SFX first.
 *  - Filters out drags (> 20dp), long-press releases (> 380ms), and OS gesture cancellations.
 *  - Suspends frame ticking at 0% idle CPU when no bursts are active and never restarts the loop on rapid taps.
 */
@Composable
fun GlobalTouchSparkleHost(
    enabled: Boolean,
    onScreenTap: (position: Offset, consumedByControl: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val density = LocalDensity.current
    val tapSlopPx = with(density) { 20.dp.toPx() }
    val latestOnTap by rememberUpdatedState(onScreenTap)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestReduced by rememberUpdatedState(reducedMotion)

    val pool = remember { Array(14) { TapRippleSlot() } }
    var isAnimating by remember { mutableStateOf(false) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var spawnCursor by remember { mutableIntStateOf(0) }
    val heartPath = remember { Path() }

    // Single continuous frame loop while any burst is active; suspends at 0% CPU when idle
    LaunchedEffect(isAnimating) {
        if (!isAnimating) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNanos = now
            var anyActive = false
            for (slot in pool) {
                if (slot.active) {
                    slot.ageSec += dt
                    if (slot.ageSec >= slot.durationSec) {
                        slot.active = false
                    } else {
                        anyActive = true
                    }
                }
            }
            frameTick = now
            if (!anyActive) {
                isAnimating = false
                break
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var downPos: Offset? = null
                var downPointerId: Long = -1L
                var downAtMs: Long = 0L
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        if (event.type == PointerEventType.Exit) {
                            downPos = null
                            downPointerId = -1L
                            continue
                        }
                        for (c in event.changes) {
                            if (c.changedToDownIgnoreConsumed()) {
                                downPos = c.position
                                downPointerId = c.id.value
                                downAtMs = SystemClock.elapsedRealtime()
                            } else if (event.type == PointerEventType.Release && c.changedToUpIgnoreConsumed() && c.id.value == downPointerId) {
                                val start = downPos
                                val elapsed = SystemClock.elapsedRealtime() - downAtMs
                                downPos = null
                                downPointerId = -1L
                                if (start != null && elapsed <= 380L) {
                                    val dist = hypot((c.position.x - start.x).toDouble(), (c.position.y - start.y).toDouble())
                                    if (dist <= tapSlopPx) {
                                        if (latestEnabled && !latestReduced) {
                                            val idx = spawnCursor % pool.size
                                            spawnCursor++
                                            val slot = pool[idx]
                                            slot.active = true
                                            slot.x = c.position.x
                                            slot.y = c.position.y
                                            slot.ageSec = 0f
                                            slot.durationSec = 0.56f
                                            slot.seed = spawnCursor
                                            isAnimating = true
                                        }
                                        latestOnTap(c.position, c.isConsumed)
                                    }
                                }
                            }
                        }
                    }
                }
            },
    ) {
        content()

        if (enabled && !reducedMotion && isAnimating) {
            val primaryTone = colors.actionPrimary
            val goldTone = Color(0xFFFFD166)
            val roseTone = Color(0xFFFF85A2)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val _tick = frameTick
                for (slot in pool) {
                    if (!slot.active) continue
                    val p = (slot.ageSec / slot.durationSec).coerceIn(0f, 1f)
                    val ease = 1f - (1f - p) * (1f - p)
                    val fade = (1f - p).coerceIn(0f, 1f)

                    val outerRadius = (10f + ease * 34f).dp.toPx()
                    drawCircle(
                        color = primaryTone.copy(alpha = fade * 0.55f),
                        radius = outerRadius,
                        center = Offset(slot.x, slot.y),
                        style = Stroke(width = (2.4f * fade + 0.6f).dp.toPx()),
                    )
                    val innerRadius = (4f + ease * 18f).dp.toPx()
                    drawCircle(
                        color = goldTone.copy(alpha = fade * 0.42f),
                        radius = innerRadius,
                        center = Offset(slot.x, slot.y),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )

                    val baseAngle = (slot.seed % 6) * 0.52f
                    for (i in 0 until 6) {
                        val a = baseAngle + i * (2f * PI.toFloat() / 6f)
                        val dist = (8f + ease * (24f + (i % 2) * 10f)).dp.toPx()
                        val sx = slot.x + cos(a.toDouble()).toFloat() * dist
                        val sy = slot.y + sin(a.toDouble()).toFloat() * dist - (ease * 8f).dp.toPx()
                        val dotR = ((3.4f - p * 2.1f) * if (i % 2 == 0) 1.15f else 0.85f).coerceAtLeast(0.8f).dp.toPx()
                        drawCircle(
                            color = (if (i % 2 == 0) roseTone else goldTone).copy(alpha = fade * 0.90f),
                            radius = dotR,
                            center = Offset(sx, sy),
                        )
                    }

                    val hx = slot.x + sin((p * 4.5f + slot.seed).toDouble()).toFloat() * 5.dp.toPx()
                    val hy = slot.y - (8f + ease * 26f).dp.toPx()
                    val hs = (5.5f * (0.65f + 0.55f * sin(p * PI).toFloat())).dp.toPx()
                    if (hs > 0.5f) {
                        heartPath.reset()
                        heartPath.moveTo(hx, hy + hs * 0.9f)
                        heartPath.cubicTo(hx - hs * 1.35f, hy + hs * 0.1f, hx - hs * 1.15f, hy - hs * 0.9f, hx, hy - hs * 0.22f)
                        heartPath.cubicTo(hx + hs * 1.15f, hy - hs * 0.9f, hx + hs * 1.35f, hy + hs * 0.1f, hx, hy + hs * 0.9f)
                        heartPath.close()
                        drawPath(path = heartPath, color = primaryTone.copy(alpha = fade * 0.88f))
                    }
                }
            }
        }
    }
}

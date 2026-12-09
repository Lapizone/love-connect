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
import kotlinx.coroutines.channels.Channel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private class TapRippleSlot(
    @Volatile var spawnUptimeMs: Long = 0L,
    @Volatile var x: Float = 0f,
    @Volatile var y: Float = 0f,
    @Volatile var seed: Int = 0,
)

private const val TAP_BURST_DURATION_MS = 520L

/**
 * Race-free, zero-blocking global screen tap sparkle & heart ripple overlay.
 *  - Uses monotonic `SystemClock.uptimeMillis()` timestamps on every slot + a single permanent
 *    conflated `Channel` wakeup loop so bursts can NEVER freeze or get stuck on screen!
 *  - Observes PointerEventPass.Final (after controls run) and ignores drags, long-presses, and cancels.
 *  - Suspends at 0% idle CPU whenever all bursts have expired.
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
    val wakeupChannel = remember { Channel<Unit>(Channel.CONFLATED) }
    var frameNowMs by remember { mutableLongStateOf(0L) }
    var spawnCursor by remember { mutableIntStateOf(0) }
    val heartPath = remember { Path() }

    // Permanent single animation driver: wakes on any new tap, ticks until every slot passes TAP_BURST_DURATION_MS,
    // emits one final clean clear frame, then suspends cleanly with zero race conditions!
    LaunchedEffect(Unit) {
        while (true) {
            wakeupChannel.receive()
            while (true) {
                withFrameNanos { }
                val nowMs = SystemClock.uptimeMillis()
                frameNowMs = nowMs
                var anyAlive = false
                for (slot in pool) {
                    val spawned = slot.spawnUptimeMs
                    if (spawned > 0L) {
                        if (nowMs - spawned >= TAP_BURST_DURATION_MS) {
                            slot.spawnUptimeMs = 0L
                        } else {
                            anyAlive = true
                        }
                    }
                }
                if (!anyAlive) {
                    // Emit one final draw tick with all slots cleared so nothing ever lingers
                    frameNowMs = SystemClock.uptimeMillis() + 1L
                    break
                }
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
                                downAtMs = SystemClock.uptimeMillis()
                            } else if (event.type == PointerEventType.Release && c.changedToUpIgnoreConsumed() && c.id.value == downPointerId) {
                                val start = downPos
                                val elapsed = SystemClock.uptimeMillis() - downAtMs
                                downPos = null
                                downPointerId = -1L
                                if (start != null && elapsed <= 380L) {
                                    val dist = hypot((c.position.x - start.x).toDouble(), (c.position.y - start.y).toDouble())
                                    if (dist <= tapSlopPx) {
                                        if (latestEnabled && !latestReduced) {
                                            val idx = spawnCursor % pool.size
                                            spawnCursor++
                                            val slot = pool[idx]
                                            slot.x = c.position.x
                                            slot.y = c.position.y
                                            slot.seed = spawnCursor
                                            slot.spawnUptimeMs = SystemClock.uptimeMillis()
                                            wakeupChannel.trySend(Unit)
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

        if (enabled && !reducedMotion) {
            val primaryTone = colors.actionPrimary
            val goldTone = Color(0xFFFFD166)
            val roseTone = Color(0xFFFF85A2)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val nowMs = frameNowMs
                if (nowMs <= 0L) return@Canvas
                for (slot in pool) {
                    val spawned = slot.spawnUptimeMs
                    if (spawned <= 0L) continue
                    val ageMs = nowMs - spawned
                    if (ageMs < 0L || ageMs >= TAP_BURST_DURATION_MS) continue
                    val p = (ageMs.toFloat() / TAP_BURST_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                    val ease = 1f - (1f - p) * (1f - p)
                    val fade = (1f - p).coerceIn(0f, 1f)

                    val outerRadius = (10f + ease * 32f).dp.toPx()
                    drawCircle(
                        color = primaryTone.copy(alpha = fade * 0.52f),
                        radius = outerRadius,
                        center = Offset(slot.x, slot.y),
                        style = Stroke(width = (2.2f * fade + 0.5f).dp.toPx()),
                    )
                    val innerRadius = (4f + ease * 16f).dp.toPx()
                    drawCircle(
                        color = goldTone.copy(alpha = fade * 0.38f),
                        radius = innerRadius,
                        center = Offset(slot.x, slot.y),
                        style = Stroke(width = 1.1.dp.toPx()),
                    )

                    val baseAngle = (slot.seed % 6) * 0.52f
                    for (i in 0 until 6) {
                        val a = baseAngle + i * (2f * PI.toFloat() / 6f)
                        val dist = (8f + ease * (22f + (i % 2) * 9f)).dp.toPx()
                        val sx = slot.x + cos(a.toDouble()).toFloat() * dist
                        val sy = slot.y + sin(a.toDouble()).toFloat() * dist - (ease * 8f).dp.toPx()
                        val dotR = ((3.2f - p * 2.1f) * if (i % 2 == 0) 1.1f else 0.85f).coerceAtLeast(0.6f).dp.toPx()
                        drawCircle(
                            color = (if (i % 2 == 0) roseTone else goldTone).copy(alpha = fade * 0.88f),
                            radius = dotR,
                            center = Offset(sx, sy),
                        )
                    }

                    val hx = slot.x + sin((p * 4.5f + slot.seed).toDouble()).toFloat() * 5.dp.toPx()
                    val hy = slot.y - (8f + ease * 25f).dp.toPx()
                    val hs = (5.2f * (0.65f + 0.55f * sin(p * PI).toFloat())).dp.toPx()
                    if (hs > 0.5f) {
                        heartPath.reset()
                        heartPath.moveTo(hx, hy + hs * 0.9f)
                        heartPath.cubicTo(hx - hs * 1.35f, hy + hs * 0.1f, hx - hs * 1.15f, hy - hs * 0.9f, hx, hy - hs * 0.22f)
                        heartPath.cubicTo(hx + hs * 1.15f, hy - hs * 0.9f, hx + hs * 1.35f, hy + hs * 0.1f, hx, hy + hs * 0.9f)
                        heartPath.close()
                        drawPath(path = heartPath, color = primaryTone.copy(alpha = fade * 0.85f))
                    }
                }
            }
        }
    }
}

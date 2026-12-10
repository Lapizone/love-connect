package com.loveconnect.app.feature.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val GARDEN_STAR_COORDS = listOf(0.10f to 0.16f, 0.24f to 0.11f, 0.42f to 0.20f, 0.62f to 0.12f, 0.72f to 0.26f)
private val GARDEN_ARCH_ROSES = listOf(0.32f to 0.70f, 0.38f to 0.52f, 0.50f to 0.43f, 0.62f to 0.52f, 0.68f to 0.70f)
private val GARDEN_FIREFLY_COORDS = listOf(0.22f to 0.56f, 0.48f to 0.34f, 0.66f to 0.58f, 0.82f to 0.44f)
private val DARK_SKY_GRADIENT = listOf(Color(0xFF151226), Color(0xFF281D36), Color(0xFF3A2538))
private val LIGHT_SKY_GRADIENT = listOf(Color(0xFFD7EAFB), Color(0xFFF6E3EC), Color(0xFFFDEFD9))
private val DARK_MEADOW_GRADIENT = listOf(Color(0xFF284838), Color(0xFF1A2F24))
private val LIGHT_MEADOW_GRADIENT = listOf(Color(0xFF6AB17A), Color(0xFF478858))

private data class GardenStageMeta(
    val level: Int,
    val title: String,
    val minPts: Int,
    val nextPts: Int?,
)

private fun stageMetaForPoints(points: Int): GardenStageMeta = when {
    points >= 120 -> GardenStageMeta(5, "Radiant Sanctuary", 120, null)
    points >= 70 -> GardenStageMeta(4, "Rose Arbor", 70, 120)
    points >= 35 -> GardenStageMeta(3, "Blooming Meadow", 35, 70)
    points >= 15 -> GardenStageMeta(2, "Sprouting Patch", 15, 35)
    else -> GardenStageMeta(1, "Warm Seedbed", 0, 15)
}

/**
 * Living animated botanical garden card that grows strictly from real couple moments:
 * sending picture widgets (+3), chatting (+1 per message), caring for Mochi (+2), and heartbeats (+2).
 * Intentionally NOT tappable to farm points.
 */
@Composable
internal fun RadiantGardenCard(
    points: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LoveTheme.colors
    val reducedMotion = LoveTheme.reducedMotion
    val meta = stageMetaForPoints(points)
    val stageProgress = if (meta.nextPts == null) {
        1f
    } else {
        ((points - meta.minPts).toFloat() / (meta.nextPts - meta.minPts).coerceAtLeast(1)).coerceIn(0.06f, 1f)
    }

    val windPhase: Float
    val ambientPhase: Float
    val twinklePhase: Float
    if (reducedMotion) {
        windPhase = 0f
        ambientPhase = 0f
        twinklePhase = 0.5f
    } else {
        val inf = rememberInfiniteTransition(label = "radiant_garden_anim")
        windPhase = inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
            label = "garden_wind",
        ).value
        ambientPhase = inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
            label = "garden_ambient",
        ).value
        twinklePhase = inf.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "garden_twinkle",
        ).value
    }

    LoveCard(
        outerRadius = LoveRadius.R24,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Our bloom · ${meta.title}",
                    style = LoveTheme.type.title4,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Stage ${meta.level}/5 · ${if (meta.nextPts != null) "${meta.nextPts - points} pts to grow" else "Fully blossomed"}",
                    style = LoveTheme.type.caption5,
                    color = colors.fertileTone,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.padding(start = 8.dp))
            LoveStatusPill(
                label = "$points pts",
                iconRes = LoveIcons.Sparkle,
                tone = colors.fertileTone,
            )
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space100))

        // Full-width Living Animated Garden Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
                .clip(RoundedCornerShape(LoveRadius.R16))
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(LoveRadius.R16)),
        ) {
            val isDark = colors.isDark
            val accent = colors.actionPrimary
            val fertile = colors.fertileTone
            val scratchPath = remember { Path() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLivingGardenScene(
                    stage = meta.level,
                    windPhase = windPhase,
                    ambientPhase = ambientPhase,
                    twinklePhase = twinklePhase,
                    isDark = isDark,
                    accent = accent,
                    fertile = fertile,
                    scratchPath = scratchPath,
                )
            }
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space75))

        // Progress bar toward next garden tier
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(LoveRadius.Full))
                .background(colors.surfaceSecondary),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(stageProgress)
                    .height(6.dp)
                    .clip(RoundedCornerShape(LoveRadius.Full))
                    .background(
                        Brush.horizontalGradient(
                            listOf(colors.fertileTone, colors.actionPrimary),
                        ),
                    ),
            )
        }

        Spacer(modifier = Modifier.height(LoveSpacing.Space75))

        Text(
            text = "Grows from chats (+1), widgets (+3), Mochi care & heartbeats",
            style = LoveTheme.type.caption5,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun DrawScope.drawLivingGardenScene(
    stage: Int,
    windPhase: Float,
    ambientPhase: Float,
    twinklePhase: Float,
    isDark: Boolean,
    accent: Color,
    fertile: Color,
    scratchPath: Path,
) {
    val w = size.width
    val h = size.height

    // 1. Atmospheric Sky Backdrop (moonlit rose twilight in dark mode, warm pastel morning in light mode)
    drawRect(brush = Brush.verticalGradient(if (isDark) DARK_SKY_GRADIENT else LIGHT_SKY_GRADIENT))

    // 2. Moon / Sun glow + Twinkling Stars (in dark) or Soft Clouds (in light)
    val celestialCenter = Offset(w * 0.84f, h * 0.22f)
    drawCircle(
        color = (if (isDark) Color(0xFFFFEAB6) else Color(0xFFFFD885)).copy(alpha = 0.16f + 0.08f * twinklePhase),
        radius = 24.dp.toPx(),
        center = celestialCenter,
    )
    drawCircle(
        color = if (isDark) Color(0xFFFFF2CE) else Color(0xFFFFC95C),
        radius = 11.dp.toPx(),
        center = celestialCenter,
    )
    if (isDark) {
        drawCircle(
            color = Color(0xFF1C172B),
            radius = 9.5.dp.toPx(),
            center = Offset(celestialCenter.x + 4.dp.toPx(), celestialCenter.y - 2.dp.toPx()),
        )
        GARDEN_STAR_COORDS.forEachIndexed { idx, (sx, sy) ->
            val alpha = if (idx % 2 == 0) twinklePhase else (1.15f - twinklePhase).coerceIn(0.2f, 1f)
            drawCircle(
                color = Color(0xFFFFF5DA).copy(alpha = alpha * 0.85f),
                radius = (1.3f + (idx % 2) * 0.7f).dp.toPx(),
                center = Offset(w * sx, h * sy),
            )
        }
    }

    // 3. Soft Distant Rolling Hills + Rich Garden Lawn
    scratchPath.reset()
    scratchPath.moveTo(0f, h * 0.74f)
    scratchPath.quadraticTo(w * 0.28f, h * 0.54f, w * 0.56f, h * 0.68f)
    scratchPath.quadraticTo(w * 0.82f, h * 0.80f, w, h * 0.62f)
    scratchPath.lineTo(w, h)
    scratchPath.lineTo(0f, h)
    scratchPath.close()
    drawPath(
        scratchPath,
        color = if (isDark) Color(0xFF1F362C) else Color(0xFF91C79D),
    )

    scratchPath.reset()
    scratchPath.moveTo(0f, h * 0.78f)
    scratchPath.quadraticTo(w * 0.34f, h * 0.67f, w * 0.66f, h * 0.76f)
    scratchPath.quadraticTo(w * 0.86f, h * 0.82f, w, h * 0.73f)
    scratchPath.lineTo(w, h)
    scratchPath.lineTo(0f, h)
    scratchPath.close()
    drawPath(
        scratchPath,
        brush = Brush.verticalGradient(
            colors = if (isDark) DARK_MEADOW_GRADIENT else LIGHT_MEADOW_GRADIENT,
            startY = h * 0.68f,
            endY = h,
        ),
    )

    // Cozy soil garden bed mound in foreground center
    drawOval(
        color = if (isDark) Color(0xFF3E2D26) else Color(0xFF7D5A47),
        topLeft = Offset(w * 0.14f, h * 0.84f),
        size = Size(w * 0.72f, h * 0.24f),
    )

    // Stage 5: Cozy glowing miniature garden gazebo / cottage silhouette on the back hill
    if (stage >= 5) {
        val cx = w * 0.76f
        val cy = h * 0.66f
        val cw = 28.dp.toPx()
        val ch = 20.dp.toPx()
        drawRoundRect(
            color = if (isDark) Color(0xFF43333E) else Color(0xFFF6E7DC),
            topLeft = Offset(cx - cw / 2f, cy - ch),
            size = Size(cw, ch),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
        scratchPath.reset()
        scratchPath.moveTo(cx - cw * 0.64f, cy - ch + 2.dp.toPx())
        scratchPath.lineTo(cx, cy - ch - 12.dp.toPx())
        scratchPath.lineTo(cx + cw * 0.64f, cy - ch + 2.dp.toPx())
        scratchPath.close()
        drawPath(scratchPath, color = accent.copy(alpha = 0.85f))
        drawRoundRect(
            color = Color(0xFFFFD87D).copy(alpha = 0.78f + 0.22f * twinklePhase),
            topLeft = Offset(cx - 4.dp.toPx(), cy - ch * 0.65f),
            size = Size(8.dp.toPx(), 7.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        )
    }

    // Stage 4+: Climbing Rose Arch framing the heart of the garden
    if (stage >= 4) {
        scratchPath.reset()
        scratchPath.moveTo(w * 0.30f, h * 0.86f)
        scratchPath.quadraticTo(w * 0.50f, h * 0.16f, w * 0.70f, h * 0.86f)
        drawPath(
            scratchPath,
            color = if (isDark) Color(0xFF5D463D) else Color(0xFF8C6954),
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
        )
        GARDEN_ARCH_ROSES.forEachIndexed { idx, (rx, ry) ->
            val sway = sin((windPhase + idx * 0.8f).toDouble()).toFloat() * 1.4.dp.toPx()
            drawCircle(color = fertile.copy(alpha = 0.85f), radius = 4.dp.toPx(), center = Offset(w * rx + sway, h * ry + 2.dp.toPx()))
            drawCircle(
                color = if (idx % 2 == 0) accent else Color(0xFFF6A7B8),
                radius = 4.2.dp.toPx(),
                center = Offset(w * rx + sway, h * ry),
            )
            drawCircle(color = Color(0xFFFFE5A5), radius = 1.6.dp.toPx(), center = Offset(w * rx + sway, h * ry))
        }
    }

    // 4. Swaying Blades of Grass across the meadow
    val grassCount = 10 + stage * 3
    for (i in 0 until grassCount) {
        val gx = w * (0.06f + (i.toFloat() / grassCount) * 0.88f)
        val gy = h * (0.85f + (i % 3) * 0.03f)
        val sway = sin((windPhase + i * 0.55f).toDouble()).toFloat() * 3.dp.toPx()
        val gh = (8f + (i % 3) * 3.5f).dp.toPx()
        scratchPath.reset()
        scratchPath.moveTo(gx, gy)
        scratchPath.quadraticTo(gx + sway * 0.5f, gy - gh * 0.55f, gx + sway, gy - gh)
        drawPath(
            scratchPath,
            color = fertile.copy(alpha = if (isDark) 0.75f else 0.90f),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
        )
    }

    // 5. Progressive Living Plants & Flowers by Stage!
    drawGardenSprout(w * 0.44f, h * 0.88f, 16.dp.toPx(), windPhase, fertile, scratchPath)
    drawGardenSprout(w * 0.56f, h * 0.89f, 14.dp.toPx(), windPhase + 1.1f, fertile, scratchPath)

    if (stage >= 2) {
        drawGardenFlower(w * 0.26f, h * 0.88f, 28.dp.toPx(), windPhase + 0.5f, fertile, Color(0xFFFFF3E0), Color(0xFFF6C65B), 5, scratchPath)
        drawGardenFlower(w * 0.72f, h * 0.88f, 26.dp.toPx(), windPhase + 1.7f, fertile, accent, Color(0xFFFFE199), 5, scratchPath)
    }

    if (stage >= 3) {
        drawGardenFlower(w * 0.37f, h * 0.87f, 36.dp.toPx(), windPhase + 0.9f, fertile, Color(0xFFF48FB1), Color(0xFFFFE599), 6, scratchPath)
        drawGardenFlower(w * 0.50f, h * 0.86f, 42.dp.toPx(), windPhase + 0.2f, fertile, accent, Color(0xFFFFDF8E), 7, scratchPath)
        drawGardenFlower(w * 0.63f, h * 0.87f, 34.dp.toPx(), windPhase + 2.1f, fertile, Color(0xFFC5A3FF), Color(0xFFFFF0B8), 6, scratchPath)
        drawGardenFlower(w * 0.16f, h * 0.89f, 24.dp.toPx(), windPhase + 2.6f, fertile, Color(0xFFFFB78A), Color(0xFFFFEEAA), 5, scratchPath)
    }

    if (stage >= 4) {
        drawGardenFlower(w * 0.84f, h * 0.88f, 30.dp.toPx(), windPhase + 1.4f, fertile, Color(0xFFFF9EB5), Color(0xFFFFE599), 6, scratchPath)
        drawGardenFlower(w * 0.43f, h * 0.90f, 26.dp.toPx(), windPhase + 3.0f, fertile, Color(0xFF9AD9C8), Color(0xFFFFE599), 5, scratchPath)
    }

    // 6. Animated Fluttering Butterflies (Stage 3+: 1 butterfly; Stage 4+: 2 butterflies)
    if (stage >= 3) {
        val bx = w * (0.14f + 0.72f * ((ambientPhase + 0.1f) % 1f))
        val by = h * 0.36f + sin((ambientPhase * 4.0 * PI).toDouble()).toFloat() * 11.dp.toPx()
        val wingFlap = 0.45f + 0.55f * kotlin.math.abs(sin((windPhase * 3.5f).toDouble()).toFloat())
        drawButterfly(Offset(bx, by), wingFlap, Color(0xFFFFC2D4), Color(0xFFFFE6A7))
    }
    if (stage >= 4) {
        val bx2 = w * (0.86f - 0.70f * ((ambientPhase + 0.55f) % 1f))
        val by2 = h * 0.48f + cos((ambientPhase * 4.0 * PI).toDouble()).toFloat() * 9.dp.toPx()
        val wingFlap2 = 0.45f + 0.55f * kotlin.math.abs(cos((windPhase * 3.2f).toDouble()).toFloat())
        drawButterfly(Offset(bx2, by2), wingFlap2, Color(0xFFA9D6FF), Color(0xFFFFFFFF))
    }

    // 7. Glowing Drifting Fireflies (Stage 4+) & Floating Rose Petals (Stage 5)
    if (stage >= 4) {
        GARDEN_FIREFLY_COORDS.forEachIndexed { idx, (fx, fy) ->
            val dx = sin((windPhase + idx * 1.4f).toDouble()).toFloat() * 8.dp.toPx()
            val dy = cos((windPhase * 0.8f + idx * 1.9f).toDouble()).toFloat() * 5.dp.toPx()
            val glow = if (idx % 2 == 0) twinklePhase else (1.15f - twinklePhase).coerceIn(0.25f, 1f)
            val c = Offset(w * fx + dx, h * fy + dy)
            drawCircle(color = Color(0xFFFFE58A).copy(alpha = glow * 0.28f), radius = 6.5.dp.toPx(), center = c)
            drawCircle(color = Color(0xFFFFF6CC).copy(alpha = glow * 0.92f), radius = 2.dp.toPx(), center = c)
        }
    }
    if (stage >= 5) {
        for (p in 0 until 5) {
            val t = (ambientPhase + p * 0.21f) % 1f
            val px = w * (0.15f + p * 0.18f) + sin((t * 2.0 * PI + p).toDouble()).toFloat() * 14.dp.toPx()
            val py = h * (0.08f + t * 0.78f)
            val pAlpha = (sin((t * PI).toDouble()).toFloat()).coerceIn(0f, 1f) * 0.82f
            drawOval(
                color = accent.copy(alpha = pAlpha),
                topLeft = Offset(px, py),
                size = Size(5.dp.toPx(), 3.2.dp.toPx()),
            )
        }
    }
}

private fun DrawScope.drawGardenSprout(
    baseX: Float,
    baseY: Float,
    heightPx: Float,
    windPhase: Float,
    leafColor: Color,
    scratchPath: Path,
) {
    val sway = sin(windPhase.toDouble()).toFloat() * 2.5.dp.toPx()
    val tipX = baseX + sway
    val tipY = baseY - heightPx
    scratchPath.reset()
    scratchPath.moveTo(baseX, baseY)
    scratchPath.quadraticTo(baseX + sway * 0.4f, baseY - heightPx * 0.5f, tipX, tipY)
    drawPath(scratchPath, color = leafColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    drawOval(
        color = leafColor,
        topLeft = Offset(tipX - 6.dp.toPx(), tipY - 2.dp.toPx()),
        size = Size(6.5.dp.toPx(), 4.dp.toPx()),
    )
    drawOval(
        color = leafColor.copy(alpha = 0.88f),
        topLeft = Offset(tipX, tipY - 3.dp.toPx()),
        size = Size(6.5.dp.toPx(), 4.dp.toPx()),
    )
}

private fun DrawScope.drawGardenFlower(
    baseX: Float,
    baseY: Float,
    stemHeightPx: Float,
    windPhase: Float,
    stemColor: Color,
    petalColor: Color,
    centerColor: Color,
    petalCount: Int,
    scratchPath: Path,
) {
    val sway = sin(windPhase.toDouble()).toFloat() * 3.8.dp.toPx()
    val headX = baseX + sway
    val headY = baseY - stemHeightPx
    scratchPath.reset()
    scratchPath.moveTo(baseX, baseY)
    scratchPath.quadraticTo(baseX + sway * 0.45f, baseY - stemHeightPx * 0.55f, headX, headY)
    drawPath(scratchPath, color = stemColor, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
    // Side leaves
    drawOval(
        color = stemColor.copy(alpha = 0.9f),
        topLeft = Offset(baseX + sway * 0.25f - 7.dp.toPx(), baseY - stemHeightPx * 0.45f),
        size = Size(7.5.dp.toPx(), 4.dp.toPx()),
    )
    drawOval(
        color = stemColor.copy(alpha = 0.85f),
        topLeft = Offset(baseX + sway * 0.35f, baseY - stemHeightPx * 0.34f),
        size = Size(7.5.dp.toPx(), 4.dp.toPx()),
    )
    val petalR = 4.2.dp.toPx()
    val orbitR = 5.4.dp.toPx()
    for (i in 0 until petalCount) {
        val angle = (i * (2.0 * PI / petalCount)) + sway * 0.02
        drawCircle(
            color = petalColor.copy(alpha = 0.92f),
            radius = petalR,
            center = Offset(headX + (cos(angle) * orbitR).toFloat(), headY + (sin(angle) * orbitR).toFloat()),
        )
    }
    drawCircle(color = centerColor, radius = 3.4.dp.toPx(), center = Offset(headX, headY))
}

private fun DrawScope.drawButterfly(
    center: Offset,
    wingScale: Float,
    primaryColor: Color,
    accentColor: Color,
) {
    val wx = 6.dp.toPx() * wingScale
    val wy = 4.8.dp.toPx()
    drawOval(
        color = primaryColor.copy(alpha = 0.92f),
        topLeft = Offset(center.x - wx - 1.dp.toPx(), center.y - wy),
        size = Size(wx, wy * 1.4f),
    )
    drawOval(
        color = primaryColor.copy(alpha = 0.92f),
        topLeft = Offset(center.x + 1.dp.toPx(), center.y - wy),
        size = Size(wx, wy * 1.4f),
    )
    drawCircle(color = accentColor.copy(alpha = 0.85f), radius = 1.6.dp.toPx(), center = Offset(center.x - wx * 0.5f, center.y - wy * 0.3f))
    drawCircle(color = accentColor.copy(alpha = 0.85f), radius = 1.6.dp.toPx(), center = Offset(center.x + wx * 0.5f, center.y - wy * 0.3f))
    drawLine(
        color = Color(0xFF2B2226),
        start = Offset(center.x, center.y - 3.dp.toPx()),
        end = Offset(center.x, center.y + 3.5.dp.toPx()),
        strokeWidth = 1.4.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

package com.loveconnect.app.feature.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.loveconnect.core.common.model.VaultScope
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveSelectChip
import com.loveconnect.core.common.model.PhotoFilterPreset
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 10 Couple Collage Templates supporting 2 to 6 photos seamlessly. */
enum class CollageTemplate(val label: String) {
    SIDE_BY_SIDE("Split 2"),
    TOP_BOTTOM("Stack 2"),
    TRIO_HERO("Hero 3"),
    TRIO_SPLIT("Left 3"),
    FILM_STRIP("Film 3"),
    GRID_2X2("Grid 4"),
    FEATURE_1_3("Top + 3"),
    POLAROID_SCRAPBOOK("Polaroids"),
    MOSAIC_2X3("Mosaic 6"),
    HEART_FRAME("Heart"),
}

private val COLLAGE_BG_SWATCHES = listOf(
    Color(0xFF161215),
    Color(0xFFFDF8F5),
    Color(0xFFFFD6E0),
    Color(0xFFE7D8C9),
    Color(0xFF1E2B26),
    Color(0xFF231F30),
)

@Composable
fun CollageStudioScreen(
    bitmaps: List<Bitmap>,
    partnerName: String,
    allowChatSend: Boolean = true,
    onConfirmSend: suspend (
        jpegBytes: ByteArray,
        caption: String,
        overlayText: String,
        filter: PhotoFilterPreset,
        sendToChat: Boolean,
        sendToWidget: Boolean,
        scope: VaultScope,
        viewOnce: Boolean,
    ) -> Unit,
    onBack: () -> Unit,
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val scope = rememberCoroutineScope()

    var selectedTemplate by remember {
        mutableStateOf(
            when (bitmaps.size) {
                2 -> CollageTemplate.SIDE_BY_SIDE
                3 -> CollageTemplate.TRIO_HERO
                4 -> CollageTemplate.GRID_2X2
                else -> CollageTemplate.MOSAIC_2X3
            },
        )
    }
    var spacingPx by remember { mutableIntStateOf(16) }
    var cornerRadiusPx by remember { mutableIntStateOf(20) }
    var aspectMode by remember { mutableStateOf("4:5") }
    var orderedBitmaps by remember(bitmaps) { mutableStateOf(bitmaps) }
    var bgIdx by remember { mutableIntStateOf(0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var editorBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val (previewW, previewH) = when (aspectMode) {
        "1:1" -> 960 to 960
        "9:16" -> 720 to 1280
        "3:4" -> 900 to 1200
        else -> 900 to 1125
    }
    val previewAspect = previewW.toFloat() / previewH.toFloat()

    BackHandler {
        if (editorBitmap != null) editorBitmap = null else onBack()
    }

    val currentEditorBmp = editorBitmap
    if (currentEditorBmp != null) {
        // Render PhotoEditorSurface fullscreen directly with ZERO verticalScroll wrapper so controls never overlap!
        PhotoEditorSurface(
            sourceBitmap = currentEditorBmp,
            partnerName = partnerName,
            initialFilter = PhotoFilterPreset.NORMAL,
            defaultSendToChat = allowChatSend,
            defaultSendToWidget = false,
            onCancel = { editorBitmap = null },
            onConfirmSend = onConfirmSend,
        )
        return
    }

    LaunchedEffect(orderedBitmaps, selectedTemplate, spacingPx, cornerRadiusPx, aspectMode, bgIdx) {
        previewBitmap = withContext(Dispatchers.Default) {
            renderCollageBitmap(
                sources = orderedBitmaps,
                template = selectedTemplate,
                outW = previewW,
                outH = previewH,
                gapPx = spacingPx,
                bgArgb = COLLAGE_BG_SWATCHES[bgIdx].toArgb(),
                cornerRadius = cornerRadiusPx.toFloat(),
            )
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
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
                        .size(42.dp)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                        .clickable { tapFeedback(); onBack() },
                ) {
                    LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.width(LoveSpacing.Space100))
                Text(text = "Collage Studio (${bitmaps.size})", style = LoveTheme.type.heading5, color = colors.textPrimary)
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(Color(0xFF0E0B0D))
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                .padding(8.dp),
        ) {
            val bmp = previewBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Collage preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .aspectRatio(previewAspect)
                        .clip(RoundedCornerShape(LoveRadius.R16)),
                )
            }
        }

        // 10 Collage Templates Strip
        Text(text = "Choose template (10)", style = LoveTheme.type.caption4, color = colors.textSecondary)
        Row(
            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            CollageTemplate.entries.forEach { tpl ->
                LoveSelectChip(
                    label = tpl.label,
                    selected = selectedTemplate == tpl,
                    onClick = {
                        tapFeedback()
                        selectedTemplate = tpl
                    },
                )
            }
        }

        // Aspect Ratio + Shuffle Order + Corner Radius
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            listOf("4:5", "1:1", "3:4", "9:16").forEach { ratio ->
                LoveSelectChip(
                    label = ratio,
                    selected = aspectMode == ratio,
                    onClick = { tapFeedback(); aspectMode = ratio },
                )
            }
            listOf(0 to "Sharp", 20 to "Soft", 42 to "Round").forEach { (cr, lbl) ->
                LoveSelectChip(
                    label = lbl,
                    selected = cornerRadiusPx == cr,
                    onClick = { tapFeedback(); cornerRadiusPx = cr },
                )
            }
            LoveSelectChip(
                label = "Shuffle",
                selected = false,
                onClick = {
                    tapFeedback()
                    if (orderedBitmaps.size >= 2) {
                        orderedBitmaps = orderedBitmaps.drop(1) + orderedBitmaps.first()
                    }
                },
            )
        }

        // Frame Spacing & Background Color Swatches
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "None", 12 to "Slim", 24 to "Wide").forEach { (px, lbl) ->
                    LoveSelectChip(
                        label = lbl,
                        selected = spacingPx == px,
                        onClick = { tapFeedback(); spacingPx = px },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                COLLAGE_BG_SWATCHES.forEachIndexed { idx, sw ->
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(sw)
                            .border(
                                width = if (idx == bgIdx) 2.5.dp else 1.dp,
                                color = if (idx == bgIdx) colors.actionPrimary else colors.borderPrimary,
                                shape = CircleShape,
                            )
                            .clickable { tapFeedback(); bgIdx = idx },
                    )
                }
            }
        }

        LoveButton(
            text = "Next: Filters, Text & Doodles",
            leadingIcon = LoveIcons.Sparkle,
            variant = LoveButtonVariant.Primary,
            onClick = {
                tapFeedback()
                scope.launch {
                    val hiRes = withContext(Dispatchers.Default) {
                        renderCollageBitmap(
                            sources = orderedBitmaps,
                            template = selectedTemplate,
                            outW = (previewW * 1.6f).toInt(),
                            outH = (previewH * 1.6f).toInt(),
                            gapPx = (spacingPx * 1.6f).toInt(),
                            bgArgb = COLLAGE_BG_SWATCHES[bgIdx].toArgb(),
                            cornerRadius = (cornerRadiusPx * 1.6f),
                        )
                    }
                    editorBitmap = hiRes
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun renderCollageBitmap(
    sources: List<Bitmap>,
    template: CollageTemplate,
    outW: Int,
    outH: Int,
    gapPx: Int,
    bgArgb: Int,
    cornerRadius: Float = 16f,
): Bitmap {
    val safe = if (sources.isEmpty()) return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888) else sources
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(bgArgb)

    val w = outW.toFloat()
    val h = outH.toFloat()
    val g = gapPx.toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun pic(idx: Int): Bitmap = safe[idx % safe.size]

    fun drawCenterCrop(bmp: Bitmap, dst: RectF, radius: Float = cornerRadius) {
        if (dst.width() <= 1f || dst.height() <= 1f) return
        val save = canvas.save()
        if (radius > 0f) {
            val clipPath = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
            canvas.clipPath(clipPath)
        } else {
            canvas.clipRect(dst)
        }
        val bw = bmp.width.toFloat().coerceAtLeast(1f)
        val bh = bmp.height.toFloat().coerceAtLeast(1f)
        val scale = maxOf(dst.width() / bw, dst.height() / bh)
        val dw = bw * scale
        val dh = bh * scale
        val left = dst.centerX() - dw / 2f
        val top = dst.centerY() - dh / 2f
        canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), paint)
        canvas.restoreToCount(save)
    }

    when (template) {
        CollageTemplate.SIDE_BY_SIDE -> {
            val halfW = (w - g * 3f) / 2f
            drawCenterCrop(pic(0), RectF(g, g, g + halfW, h - g))
            drawCenterCrop(pic(1), RectF(g * 2f + halfW, g, w - g, h - g))
        }
        CollageTemplate.TOP_BOTTOM -> {
            val halfH = (h - g * 3f) / 2f
            drawCenterCrop(pic(0), RectF(g, g, w - g, g + halfH))
            drawCenterCrop(pic(1), RectF(g, g * 2f + halfH, w - g, h - g))
        }
        CollageTemplate.TRIO_HERO -> {
            val topH = (h - g * 3f) * 0.56f
            val botW = (w - g * 3f) / 2f
            drawCenterCrop(pic(0), RectF(g, g, w - g, g + topH))
            drawCenterCrop(pic(1), RectF(g, g * 2f + topH, g + botW, h - g))
            drawCenterCrop(pic(2), RectF(g * 2f + botW, g * 2f + topH, w - g, h - g))
        }
        CollageTemplate.TRIO_SPLIT -> {
            val leftW = (w - g * 3f) * 0.54f
            val rightH = (h - g * 3f) / 2f
            drawCenterCrop(pic(0), RectF(g, g, g + leftW, h - g))
            drawCenterCrop(pic(1), RectF(g * 2f + leftW, g, w - g, g + rightH))
            drawCenterCrop(pic(2), RectF(g * 2f + leftW, g * 2f + rightH, w - g, h - g))
        }
        CollageTemplate.FILM_STRIP -> {
            val stripH = (h - g * 4f) / 3f
            for (i in 0 until 3) {
                val top = g + i * (stripH + g)
                drawCenterCrop(pic(i), RectF(g, top, w - g, top + stripH))
            }
        }
        CollageTemplate.GRID_2X2 -> {
            val cw = (w - g * 3f) / 2f
            val ch = (h - g * 3f) / 2f
            for (r in 0 until 2) {
                for (c in 0 until 2) {
                    val left = g + c * (cw + g)
                    val top = g + r * (ch + g)
                    drawCenterCrop(pic(r * 2 + c), RectF(left, top, left + cw, top + ch))
                }
            }
        }
        CollageTemplate.FEATURE_1_3 -> {
            val topH = (h - g * 3f) * 0.60f
            val bw = (w - g * 4f) / 3f
            drawCenterCrop(pic(0), RectF(g, g, w - g, g + topH))
            for (i in 0 until 3) {
                val left = g + i * (bw + g)
                drawCenterCrop(pic(i + 1), RectF(left, g * 2f + topH, left + bw, h - g))
            }
        }
        CollageTemplate.POLAROID_SCRAPBOOK -> {
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFAF6F2.toInt() }
            val slots = listOf(
                Triple(RectF(w * 0.08f, h * 0.07f, w * 0.62f, h * 0.50f), -6f, 0),
                Triple(RectF(w * 0.36f, h * 0.16f, w * 0.92f, h * 0.59f), 5.5f, 1),
                Triple(RectF(w * 0.10f, h * 0.45f, w * 0.64f, h * 0.88f), 4f, 2),
                Triple(RectF(w * 0.38f, h * 0.50f, w * 0.92f, h * 0.93f), -4.5f, 3),
            )
            slots.take(safe.size.coerceAtMost(4)).forEach { (rect, deg, idx) ->
                val save = canvas.save()
                canvas.rotate(deg, rect.centerX(), rect.centerY())
                canvas.drawRoundRect(rect, 18f, 18f, cardPaint)
                val pad = rect.width() * 0.055f
                drawCenterCrop(pic(idx), RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.bottom - pad * 2.4f), radius = 8f)
                canvas.restoreToCount(save)
            }
        }
        CollageTemplate.MOSAIC_2X3 -> {
            val cw = (w - g * 3f) / 2f
            val ch = (h - g * 4f) / 3f
            for (r in 0 until 3) {
                for (c in 0 until 2) {
                    val left = g + c * (cw + g)
                    val top = g + r * (ch + g)
                    drawCenterCrop(pic(r * 2 + c), RectF(left, top, left + cw, top + ch))
                }
            }
        }
        CollageTemplate.HEART_FRAME -> {
            val cw = (w - g * 3f) / 2f
            val ch = (h - g * 3f) / 2f
            for (r in 0 until 2) {
                for (c in 0 until 2) {
                    val left = g + c * (cw + g)
                    val top = g + r * (ch + g)
                    drawCenterCrop(pic(r * 2 + c + 1), RectF(left, top, left + cw, top + ch))
                }
            }
            // Centered heart hero overlay with border
            val cx = w * 0.5f
            val cy = h * 0.5f
            val r = minOf(w, h) * 0.34f
            val heartPath = Path().apply {
                moveTo(cx, cy + r * 0.85f)
                cubicTo(cx - r * 1.32f, cy + r * 0.1f, cx - r * 1.12f, cy - r * 0.9f, cx, cy - r * 0.22f)
                cubicTo(cx + r * 1.12f, cy - r * 0.9f, cx + r * 1.32f, cy + r * 0.1f, cx, cy + r * 0.85f)
                close()
            }
            val save = canvas.save()
            canvas.clipPath(heartPath)
            drawCenterCrop(pic(0), RectF(cx - r * 1.2f, cy - r, cx + r * 1.2f, cy + r), radius = 0f)
            canvas.restoreToCount(save)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bgArgb
                style = Paint.Style.STROKE
                strokeWidth = (g.coerceAtLeast(8f))
            }
            canvas.drawPath(heartPath, borderPaint)
        }
    }
    return out
}

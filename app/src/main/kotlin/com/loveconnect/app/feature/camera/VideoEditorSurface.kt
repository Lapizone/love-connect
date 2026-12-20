package com.loveconnect.app.feature.camera

import android.net.Uri
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.loveconnect.core.common.model.PhotoFilterPreset
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class VideoToolMode {
    FILTERS,
    DRAW,
    STICKERS,
    TEXT,
}

/**
 * Full-screen Video Preview & Editing Studio shown right after holding the camera shutter button.
 * Supports live Filters, Freehand Doodles (Marker/Neon/Hearts/Sparkles), Stickers & Couple Badges,
 * Styled Text overlays, Mute/Unmute, View Once, and bakes edits into a real MP4 via Media3 Transformer.
 */
@Composable
fun VideoEditorSurface(
    videoFile: File,
    partnerName: String,
    defaultSendToChat: Boolean,
    defaultViewOnce: Boolean = false,
    onDiscard: () -> Unit,
    onSend: suspend (
        file: File,
        caption: String,
        filter: PhotoFilterPreset,
        muted: Boolean,
        sendToChat: Boolean,
        viewOnce: Boolean,
    ) -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val tapFeedback = LocalLoveTapFeedback.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var activeTool by remember { mutableStateOf(VideoToolMode.FILTERS) }
    var selectedFilter by remember { mutableStateOf(PhotoFilterPreset.NORMAL) }

    // Draw / Doodle state
    var brushType by remember { mutableStateOf(DoodleBrushType.NEON) }
    var brushColorIdx by remember { mutableIntStateOf(1) }
    var brushSizeLevel by remember { mutableIntStateOf(1) }
    val strokes = remember { mutableStateListOf<DoodleStroke>() }
    val activeDrawPoints = remember { mutableStateListOf<Pair<Float, Float>>() }

    // Stickers & Badges state
    val stickers = remember { mutableStateListOf<StickerOverlayItem>() }
    val stickerSizes = remember { mutableStateMapOf<Int, IntSize>() }
    var selectedStickerId by remember { mutableStateOf<Int?>(null) }
    var nextStickerId by remember { mutableIntStateOf(1) }

    // Styled Text state
    var overlayText by remember { mutableStateOf("") }
    var textStyleMode by remember { mutableStateOf(EditorTextStyleMode.PILL) }
    var textFont by remember { mutableStateOf(EditorTextFont.MODERN) }
    var textColorIdx by remember { mutableIntStateOf(0) }
    var textXFrac by remember { mutableFloatStateOf(0.5f) }
    var textYFrac by remember { mutableFloatStateOf(0.76f) }
    var textScale by remember { mutableFloatStateOf(1f) }
    var textBoxSize by remember { mutableStateOf(IntSize.Zero) }

    var caption by remember { mutableStateOf("") }
    var muted by remember { mutableStateOf(false) }
    var viewOnce by remember { mutableStateOf(defaultViewOnce) }
    var sendToChat by remember { mutableStateOf(defaultSendToChat) }
    var isSending by remember { mutableStateOf(false) }
    var exportPct by remember { mutableIntStateOf(0) }
    var stageSize by remember { mutableStateOf(IntSize(1, 1)) }

    val brushNormWidth = when (brushSizeLevel) {
        0 -> 0.008f
        2 -> 0.022f
        else -> 0.014f
    }
    val composeHeartPath = remember { Path() }
    val composeSparklePath = remember { Path() }

    val exoPlayer = remember(videoFile.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(videoFile)))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 1f
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C0B0E))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
    ) {
        // Top Bar: Discard | Tool Switchers | Mute | View Once
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(LoveRadius.R12))
                    .background(colors.surfacePrimary)
                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                    .clickable(enabled = !isSending) { tapFeedback(); onDiscard() },
            ) {
                LoveIcon(LoveIcons.Trash, contentDescription = "Discard video", tint = colors.error, size = 18.dp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                VideoToolIconPill(
                    iconRes = LoveIcons.Sparkle,
                    contentDescription = "Filters",
                    active = activeTool == VideoToolMode.FILTERS,
                    onClick = { tapFeedback(); activeTool = VideoToolMode.FILTERS },
                )
                VideoToolIconPill(
                    iconRes = LoveIcons.PaintBrush,
                    contentDescription = "Doodle draw",
                    active = activeTool == VideoToolMode.DRAW || strokes.isNotEmpty(),
                    highlighted = activeTool == VideoToolMode.DRAW,
                    onClick = { tapFeedback(); activeTool = VideoToolMode.DRAW; selectedStickerId = null },
                )
                VideoToolIconPill(
                    iconRes = LoveIcons.Smiley,
                    contentDescription = "Stickers",
                    active = activeTool == VideoToolMode.STICKERS || stickers.isNotEmpty(),
                    highlighted = activeTool == VideoToolMode.STICKERS,
                    onClick = { tapFeedback(); activeTool = VideoToolMode.STICKERS },
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                        .clip(RoundedCornerShape(LoveRadius.R12))
                        .background(
                            if (activeTool == VideoToolMode.TEXT) colors.actionPrimary
                            else if (overlayText.isNotBlank()) colors.actionPrimary.copy(alpha = 0.28f)
                            else colors.surfacePrimary,
                        )
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                        .clickable { tapFeedback(); activeTool = VideoToolMode.TEXT }
                        .padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = "Aa",
                        style = LoveTheme.type.title4,
                        color = if (activeTool == VideoToolMode.TEXT) colors.textOnAction else colors.textPrimary,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (muted) colors.actionPrimary else colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, CircleShape)
                        .clickable {
                            tapFeedback()
                            muted = !muted
                            exoPlayer.volume = if (muted) 0f else 1f
                        },
                ) {
                    LoveIcon(
                        iconRes = if (muted) LoveIcons.SpeakerSlash else LoveIcons.SpeakerHigh,
                        contentDescription = if (muted) "Unmute video" else "Mute video",
                        tint = if (muted) colors.textOnAction else Color.White,
                        size = 18.dp,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (viewOnce) colors.warning else colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, CircleShape)
                        .clickable { tapFeedback(); viewOnce = !viewOnce },
                ) {
                    LoveIcon(
                        iconRes = if (viewOnce) LoveIcons.EyeSlash else LoveIcons.Eye,
                        contentDescription = "View once",
                        tint = if (viewOnce) Color.Black else Color.White,
                        size = 18.dp,
                    )
                }
            }
        }

        // Video Stage with Live Filter Tint + Artistic Overlay + Doodles + Stickers + Styled Text
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R24))
                .background(Color.Black)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                .onSizeChanged { stageSize = it }
                .pointerInput(activeTool, stageSize, brushType, brushColorIdx, brushSizeLevel) {
                    if (activeTool == VideoToolMode.DRAW) {
                        detectDragGestures(
                            onDragStart = { start ->
                                activeDrawPoints.clear()
                                val w = stageSize.width.coerceAtLeast(1).toFloat()
                                val h = stageSize.height.coerceAtLeast(1).toFloat()
                                activeDrawPoints += (start.x / w).coerceIn(0f, 1f) to (start.y / h).coerceIn(0f, 1f)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = stageSize.width.coerceAtLeast(1).toFloat()
                                val h = stageSize.height.coerceAtLeast(1).toFloat()
                                val nx = (change.position.x / w).coerceIn(0f, 1f)
                                val ny = (change.position.y / h).coerceIn(0f, 1f)
                                val prev = activeDrawPoints.lastOrNull()
                                if (prev == null || hypot(((nx - prev.first) * w).toDouble(), ((ny - prev.second) * h).toDouble()) >= 4.0) {
                                    activeDrawPoints += nx to ny
                                }
                            },
                            onDragEnd = {
                                if (activeDrawPoints.isNotEmpty()) {
                                    strokes += DoodleStroke(
                                        brush = brushType,
                                        colorArgb = STUDIO_COLORS[brushColorIdx].toArgb(),
                                        widthNorm = brushNormWidth,
                                        points = activeDrawPoints.toList(),
                                    )
                                    activeDrawPoints.clear()
                                }
                            },
                            onDragCancel = { activeDrawPoints.clear() },
                        )
                    }
                }
                .pointerInput(activeTool, selectedStickerId, stageSize) {
                    if (activeTool != VideoToolMode.DRAW) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            val w = stageSize.width.coerceAtLeast(1).toFloat()
                            val h = stageSize.height.coerceAtLeast(1).toFloat()
                            val selId = selectedStickerId
                            if (selId != null) {
                                val idx = stickers.indexOfFirst { it.id == selId }
                                if (idx >= 0) {
                                    val cur = stickers[idx]
                                    stickers[idx] = cur.copy(
                                        xFrac = (cur.xFrac + pan.x / w).coerceIn(0.06f, 0.94f),
                                        yFrac = (cur.yFrac + pan.y / h).coerceIn(0.06f, 0.94f),
                                        scale = (cur.scale * zoom).coerceIn(0.5f, 3.0f),
                                        rotationDeg = cur.rotationDeg + rotation,
                                    )
                                }
                            } else if (overlayText.isNotBlank() && activeTool == VideoToolMode.TEXT) {
                                textXFrac = (textXFrac + pan.x / w).coerceIn(0.12f, 0.88f)
                                textYFrac = (textYFrac + pan.y / h).coerceIn(0.10f, 0.90f)
                                textScale = (textScale * zoom).coerceIn(0.65f, 2.0f)
                            }
                        }
                    }
                },
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = exoPlayer
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (selectedFilter != PhotoFilterPreset.NORMAL) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PhotoFilterEngine.livePreviewTintOverlay(selectedFilter)),
                )
                PhotoFilterArtisticOverlay(
                    preset = selectedFilter,
                    animated = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Live Doodles Layer
            ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                val allStrokes = if (activeDrawPoints.isNotEmpty()) {
                    strokes + DoodleStroke(brushType, STUDIO_COLORS[brushColorIdx].toArgb(), brushNormWidth, activeDrawPoints.toList())
                } else strokes
                val w = size.width
                val h = size.height
                val minD = minOf(w, h)
                allStrokes.forEach { st ->
                    if (st.points.isEmpty()) return@forEach
                    val bw = (st.widthNorm * minD).coerceIn(3f, 44f)
                    val col = Color(st.colorArgb)
                    when (st.brush) {
                        DoodleBrushType.MARKER -> {
                            drawPath(buildComposePath(st.points, w, h), col, style = Stroke(width = bw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        DoodleBrushType.NEON -> {
                            val p = buildComposePath(st.points, w, h)
                            drawPath(p, col.copy(alpha = 0.30f), style = Stroke(width = bw * 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(p, col.copy(alpha = 0.65f), style = Stroke(width = bw * 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(p, Color.White, style = Stroke(width = bw * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        DoodleBrushType.HEART_STAMP, DoodleBrushType.SPARKLE_STAMP -> {
                            val spacing = bw * 2.1f
                            var lx = Float.NaN
                            var ly = Float.NaN
                            st.points.forEach { (nx, ny) ->
                                val px = nx * w
                                val py = ny * h
                                if (lx.isNaN() || hypot((px - lx).toDouble(), (py - ly).toDouble()) >= spacing) {
                                    if (st.brush == DoodleBrushType.HEART_STAMP) {
                                        drawComposeHeart(composeHeartPath, Offset(px, py), bw * 1.05f, col)
                                    } else {
                                        drawComposeSparkle(composeSparklePath, Offset(px, py), bw * 1.25f, col)
                                    }
                                    lx = px
                                    ly = py
                                }
                            }
                        }
                    }
                }
            }

            // Live Stickers & Couple Badges
            stickers.forEach { item ->
                val isSelected = selectedStickerId == item.id && activeTool != VideoToolMode.DRAW
                val pxX = (stageSize.width * item.xFrac).roundToInt()
                val pxY = (stageSize.height * item.yFrac).roundToInt()
                val itemSz = stickerSizes[item.id] ?: IntSize(108, 68)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset { IntOffset(pxX - itemSz.width / 2, pxY - itemSz.height / 2) }
                        .onSizeChanged { stickerSizes[item.id] = it }
                        .graphicsLayer {
                            scaleX = item.scale
                            scaleY = item.scale
                            rotationZ = item.rotationDeg
                        }
                        .then(
                            if (isSelected) {
                                Modifier.border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(LoveRadius.R12))
                            } else Modifier,
                        )
                        .clickable(enabled = activeTool != VideoToolMode.DRAW) {
                            selectedStickerId = if (selectedStickerId == item.id) null else item.id
                            activeTool = VideoToolMode.STICKERS
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    if (item.isBadgePill) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(Color(item.badgeBgArgb))
                                .border(1.2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(LoveRadius.Full))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(text = item.content, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    } else {
                        Text(text = item.content, fontSize = 36.sp)
                    }
                }
            }

            // Live Styled Text Overlay
            if (overlayText.isNotBlank()) {
                val pxX = (stageSize.width * textXFrac).roundToInt()
                val pxY = (stageSize.height * textYFrac).roundToInt()
                val textColor = STUDIO_COLORS[textColorIdx]
                val halfW = if (textBoxSize.width > 0) textBoxSize.width / 2 else 110
                val halfH = if (textBoxSize.height > 0) textBoxSize.height / 2 else 28
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (pxX - halfW).coerceIn(6, (stageSize.width - halfW * 2).coerceAtLeast(6)),
                                (pxY - halfH).coerceIn(6, (stageSize.height - halfH * 2).coerceAtLeast(6)),
                            )
                        }
                        .onSizeChanged { textBoxSize = it }
                        .graphicsLayer { scaleX = textScale; scaleY = textScale }
                        .then(
                            when (textStyleMode) {
                                EditorTextStyleMode.PILL -> Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(Color(0xBF141215))
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                EditorTextStyleMode.TYPEWRITER -> Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xECFAF4E8))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                                EditorTextStyleMode.NEON -> Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(textColor.copy(alpha = 0.22f))
                                    .border(1.2.dp, textColor.copy(alpha = 0.85f), RoundedCornerShape(LoveRadius.Full))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                                EditorTextStyleMode.CLASSIC -> Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            },
                        )
                        .pointerInput(stageSize, activeTool) {
                            if (activeTool != VideoToolMode.DRAW) {
                                detectDragGestures { change, drag ->
                                    change.consume()
                                    textXFrac = (textXFrac + drag.x / stageSize.width.coerceAtLeast(1)).coerceIn(0.12f, 0.88f)
                                    textYFrac = (textYFrac + drag.y / stageSize.height.coerceAtLeast(1)).coerceIn(0.10f, 0.90f)
                                }
                            }
                        },
                ) {
                    Text(
                        text = overlayText,
                        color = if (textStyleMode == EditorTextStyleMode.TYPEWRITER && textColorIdx == 0) Color(0xFF2B2124) else textColor,
                        fontSize = 18.sp,
                        fontFamily = when {
                            textFont == EditorTextFont.EDITORIAL -> FontFamily.Serif
                            textFont == EditorTextFont.TYPEWRITER || textStyleMode == EditorTextStyleMode.TYPEWRITER -> FontFamily.Monospace
                            textFont == EditorTextFont.SCRIPT -> FontFamily.Cursive
                            else -> FontFamily.SansSerif
                        },
                        fontWeight = if (textFont == EditorTextFont.BOLD) FontWeight.ExtraBold else FontWeight.Bold,
                    )
                }
            }

            if (selectedStickerId != null && activeTool != VideoToolMode.DRAW) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(Color(0xCC24151A))
                        .border(1.dp, colors.error.copy(alpha = 0.7f), RoundedCornerShape(LoveRadius.Full))
                        .clickable {
                            val id = selectedStickerId
                            stickers.removeAll { it.id == id }
                            selectedStickerId = null
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    LoveIcon(LoveIcons.Trash, contentDescription = "Remove sticker", size = 14.dp, tint = colors.error)
                    Text(text = "Remove", style = LoveTheme.type.caption5, color = Color.White)
                }
            }
        }

        // Contextual Tool Tray
        when (activeTool) {
            VideoToolMode.FILTERS -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                ) {
                    PhotoFilterPreset.entries.forEach { preset ->
                        val active = preset == selectedFilter
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(if (active) colors.actionPrimary else colors.surfacePrimary)
                                .border(1.dp, if (active) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                                .clickable { tapFeedback(); selectedFilter = preset }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = preset.label,
                                style = LoveTheme.type.caption4,
                                color = if (active) colors.textOnAction else colors.textPrimary,
                            )
                        }
                    }
                }
            }
            VideoToolMode.DRAW -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            DoodleBrushType.entries.forEach { b ->
                                val sel = brushType == b
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(LoveRadius.Full))
                                        .background(if (sel) colors.actionPrimary else colors.surfaceSecondary)
                                        .clickable { tapFeedback(); brushType = b }
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = b.label,
                                        style = LoveTheme.type.caption5,
                                        color = if (sel) colors.textOnAction else colors.textPrimary,
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Undo",
                                style = LoveTheme.type.caption4,
                                color = if (strokes.isNotEmpty()) colors.textAccent else colors.textTertiary,
                                modifier = Modifier
                                    .clickable(enabled = strokes.isNotEmpty()) { tapFeedback(); strokes.removeAt(strokes.lastIndex) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                            Text(
                                text = "Clear",
                                style = LoveTheme.type.caption4,
                                color = if (strokes.isNotEmpty()) colors.error else colors.textTertiary,
                                modifier = Modifier
                                    .clickable(enabled = strokes.isNotEmpty()) { tapFeedback(); strokes.clear() }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            STUDIO_COLORS.forEachIndexed { idx, sw ->
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(sw)
                                        .border(
                                            width = if (idx == brushColorIdx) 2.5.dp else 1.dp,
                                            color = if (idx == brushColorIdx) colors.actionPrimary else colors.borderPrimary,
                                            shape = CircleShape,
                                        )
                                        .clickable { tapFeedback(); brushColorIdx = idx },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf("S" to 0, "M" to 1, "L" to 2).forEach { (lbl, lvl) ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(if (brushSizeLevel == lvl) colors.actionPrimary else colors.surfaceSecondary)
                                        .clickable { tapFeedback(); brushSizeLevel = lvl },
                                ) {
                                    Text(
                                        text = lbl,
                                        style = LoveTheme.type.caption5,
                                        color = if (brushSizeLevel == lvl) colors.textOnAction else colors.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            VideoToolMode.STICKERS -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    ) {
                        val todayStamp = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("MMM dd", Locale.US)).uppercase() }
                        (listOf(todayStamp to 0xDD2A2428.toInt()) + COUPLE_BADGES).forEach { (label, bgArgb) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(Color(bgArgb))
                                    .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(LoveRadius.Full))
                                    .clickable {
                                        tapFeedback()
                                        val id = nextStickerId++
                                        stickers += StickerOverlayItem(
                                            id = id,
                                            content = label,
                                            isBadgePill = true,
                                            badgeBgArgb = bgArgb,
                                            xFrac = (0.35f + (id % 3) * 0.14f),
                                            yFrac = (0.22f + (id % 4) * 0.12f),
                                        )
                                        selectedStickerId = id
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(text = label, style = LoveTheme.type.caption5, color = Color.White)
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    ) {
                        EMOJI_STICKERS.forEach { emoji ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceSecondary)
                                    .clickable {
                                        tapFeedback()
                                        val id = nextStickerId++
                                        stickers += StickerOverlayItem(
                                            id = id,
                                            content = emoji,
                                            isBadgePill = false,
                                            xFrac = (0.28f + (id % 4) * 0.15f),
                                            yFrac = (0.24f + (id % 3) * 0.16f),
                                        )
                                        selectedStickerId = id
                                    },
                            ) {
                                Text(text = emoji, fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
            VideoToolMode.TEXT -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    OutlinedTextField(
                        value = overlayText,
                        onValueChange = { if (it.length <= 46) overlayText = it },
                        placeholder = { Text("Type text on video (drag or pinch)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        shape = RoundedCornerShape(LoveRadius.R12),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        EditorTextFont.entries.forEach { fontOpt ->
                            val sel = textFont == fontOpt
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(if (sel) colors.actionPrimary else colors.surfaceSecondary)
                                    .clickable { tapFeedback(); textFont = fontOpt }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = fontOpt.label,
                                    style = LoveTheme.type.caption5,
                                    color = if (sel) colors.textOnAction else colors.textPrimary,
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            EditorTextStyleMode.entries.forEach { mode ->
                                val sel = textStyleMode == mode
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(LoveRadius.Full))
                                        .background(if (sel) colors.actionPrimary else colors.surfaceSecondary)
                                        .clickable { tapFeedback(); textStyleMode = mode }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = LoveTheme.type.caption5,
                                        color = if (sel) colors.textOnAction else colors.textPrimary,
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            STUDIO_COLORS.take(6).forEachIndexed { idx, sw ->
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(sw)
                                        .border(
                                            width = if (idx == textColorIdx) 2.2.dp else 1.dp,
                                            color = if (idx == textColorIdx) colors.actionPrimary else colors.borderPrimary,
                                            shape = CircleShape,
                                        )
                                        .clickable { tapFeedback(); textColorIdx = idx },
                                )
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = caption,
            onValueChange = { caption = it.take(120) },
            placeholder = { Text("Add a caption for your video...") },
            singleLine = true,
            shape = RoundedCornerShape(LoveRadius.R12),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            LoveButton(
                text = if (sendToChat) "Chat ✓" else "Vault only",
                variant = if (sendToChat) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                enabled = !isSending,
                onClick = { tapFeedback(); sendToChat = !sendToChat },
                modifier = Modifier.weight(0.9f),
            )
            val sendLabel = when {
                isSending && exportPct in 1..99 -> "Exporting $exportPct%..."
                isSending -> "Sending..."
                sendToChat -> "Send to $partnerName"
                else -> "Save video"
            }
            LoveButton(
                text = sendLabel,
                leadingIcon = if (isSending) null else LoveIcons.Send,
                variant = LoveButtonVariant.Primary,
                enabled = !isSending,
                onClick = {
                    isSending = true
                    exportPct = 0
                    exoPlayer.pause()
                    scope.launch {
                        val spec = VideoEditSpec(
                            filter = selectedFilter,
                            doodles = strokes.toList(),
                            stickers = stickers.toList(),
                            overlayText = overlayText,
                            textStyleMode = textStyleMode,
                            textFont = textFont,
                            textColorArgb = STUDIO_COLORS[textColorIdx].toArgb(),
                            textXFraction = textXFrac,
                            textYFraction = textYFrac,
                            textScale = textScale,
                            muted = muted,
                        )
                        val exportFile = VideoExportBaker.bakeEditedVideo(context, videoFile, spec) { pct ->
                            exportPct = pct
                        }
                        try {
                            onSend(exportFile, caption.trim(), selectedFilter, muted, sendToChat, viewOnce)
                        } finally {
                            if (exportFile != videoFile) {
                                runCatching { exportFile.delete() }
                            }
                            isSending = false
                        }
                    }
                },
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}

@Composable
private fun VideoToolIconPill(
    iconRes: Int,
    contentDescription: String,
    active: Boolean,
    highlighted: Boolean = active,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(LoveRadius.R12))
            .background(
                when {
                    highlighted -> colors.actionPrimary
                    active -> colors.actionPrimary.copy(alpha = 0.28f)
                    else -> colors.surfacePrimary
                },
            )
            .border(1.dp, if (highlighted) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
            .clickable { onClick() },
    ) {
        LoveIcon(
            iconRes = iconRes,
            contentDescription = contentDescription,
            tint = if (highlighted) colors.textOnAction else colors.textPrimary,
            size = 18.dp,
        )
    }
}

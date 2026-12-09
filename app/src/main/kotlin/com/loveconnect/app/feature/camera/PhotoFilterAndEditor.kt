package com.loveconnect.app.feature.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loveconnect.core.common.model.PhotoFilterPreset
import com.loveconnect.core.common.model.VaultScope
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * ColorMatrix presets powering BOTH live camera preview tinting AND hardware-baked output JPEG filters!
 */
object PhotoFilterEngine {

    fun androidColorMatrix(preset: PhotoFilterPreset): ColorMatrix = when (preset) {
        PhotoFilterPreset.NORMAL -> ColorMatrix()
        PhotoFilterPreset.WARM_FILM -> ColorMatrix(
            floatArrayOf(
                1.10f, 0.04f, 0f, 0f, 10f,
                0f, 1.03f, 0f, 0f, 6f,
                0f, 0f, 0.88f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.ROSY_GLOW -> ColorMatrix(
            floatArrayOf(
                1.14f, 0.03f, 0.04f, 0f, 14f,
                0f, 0.96f, 0.02f, 0f, 4f,
                0.02f, 0f, 1.04f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.GOLDEN_HOUR -> ColorMatrix(
            floatArrayOf(
                1.18f, 0.06f, 0f, 0f, 16f,
                0.02f, 1.06f, 0f, 0f, 8f,
                0f, 0f, 0.82f, 0f, -10f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.SOFT_DREAMY -> ColorMatrix(
            floatArrayOf(
                0.96f, 0.08f, 0.06f, 0f, 18f,
                0.04f, 0.98f, 0.06f, 0f, 16f,
                0.04f, 0.06f, 1.02f, 0f, 20f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.VINTAGE_BW -> ColorMatrix().apply {
            setSaturation(0f)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1.12f, 0f, 0f, 0f, -8f,
                        0f, 1.10f, 0f, 0f, -8f,
                        0f, 0f, 1.04f, 0f, -10f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
        PhotoFilterPreset.COOL_NIGHT -> ColorMatrix(
            floatArrayOf(
                0.88f, 0f, 0.04f, 0f, -6f,
                0f, 0.96f, 0.04f, 0f, 0f,
                0.04f, 0.04f, 1.18f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }

    fun composeColorFilter(preset: PhotoFilterPreset): ColorFilter? {
        if (preset == PhotoFilterPreset.NORMAL) return null
        return ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(androidColorMatrix(preset).array))
    }

    /**
     * Live translucent veil tint over CameraX PreviewView so ALL in-app cameras visibly preview the active filter!
     */
    fun livePreviewTintOverlay(preset: PhotoFilterPreset): Color = when (preset) {
        PhotoFilterPreset.NORMAL -> Color.Transparent
        PhotoFilterPreset.WARM_FILM -> Color(0x28FFB76B)
        PhotoFilterPreset.ROSY_GLOW -> Color(0x30F28CA4)
        PhotoFilterPreset.GOLDEN_HOUR -> Color(0x32FFA83E)
        PhotoFilterPreset.SOFT_DREAMY -> Color(0x28FFF2FA)
        PhotoFilterPreset.VINTAGE_BW -> Color(0x451D1B1A)
        PhotoFilterPreset.COOL_NIGHT -> Color(0x304A76C5)
    }

    /**
     * Bakes the chosen filter, draggable styled text pill, and optional sticker onto a fresh JPEG ByteArray.
     */
    suspend fun bakeEditedPhotoToJpeg(
        source: Bitmap,
        filter: PhotoFilterPreset,
        overlayText: String,
        textColorArgb: Int,
        textXFraction: Float,
        textYFraction: Float,
        stickerEmoji: String,
        stickerXFraction: Float,
        stickerYFraction: Float,
        maxDim: Int = 1440,
        quality: Int = 86,
    ): ByteArray = withContext(Dispatchers.Default) {
        val scale = minOf(1f, maxDim.toFloat() / maxOf(source.width, source.height).coerceAtLeast(1))
        val outW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val outH = (source.height * scale).roundToInt().coerceAtLeast(1)
        val outBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(outBmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            if (filter != PhotoFilterPreset.NORMAL) {
                paint.colorFilter = ColorMatrixColorFilter(androidColorMatrix(filter))
            }
            canvas.drawBitmap(source, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), paint)

            val cleanText = overlayText.trim()
            if (cleanText.isNotEmpty()) {
                val textSizePx = (minOf(outW, outH) * 0.056f).coerceIn(28f, 72f)
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textColorArgb
                    textSize = textSizePx
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val textWidth = textPaint.measureText(cleanText)
                val padX = textSizePx * 0.65f
                val padY = textSizePx * 0.42f
                val cx = (outW * textXFraction.coerceIn(0.15f, 0.85f))
                val cy = (outH * textYFraction.coerceIn(0.12f, 0.88f))
                val bgRect = RectF(
                    (cx - textWidth / 2f - padX).coerceAtLeast(12f),
                    (cy - textSizePx * 0.78f - padY * 0.6f).coerceAtLeast(12f),
                    (cx + textWidth / 2f + padX).coerceAtMost(outW - 12f),
                    (cy + textSizePx * 0.34f + padY * 0.6f).coerceAtMost(outH - 12f),
                )
                val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xAA161416.toInt()
                }
                canvas.drawRoundRect(bgRect, textSizePx * 0.55f, textSizePx * 0.55f, pillPaint)
                canvas.drawText(cleanText, bgRect.centerX(), cy, textPaint)
            }

            if (stickerEmoji.isNotBlank()) {
                val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = (minOf(outW, outH) * 0.13f).coerceIn(56f, 150f)
                    textAlign = Paint.Align.CENTER
                }
                val sx = outW * stickerXFraction.coerceIn(0.12f, 0.88f)
                val sy = outH * stickerYFraction.coerceIn(0.15f, 0.88f)
                canvas.drawText(stickerEmoji, sx, sy, emojiPaint)
            }

            val baos = ByteArrayOutputStream()
            outBmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            baos.toByteArray()
        } finally {
            outBmp.recycle()
        }
    }
}

private val EDITOR_TEXT_COLORS = listOf(
    Color(0xFFFFFFFF),
    Color(0xFFFFD1DC),
    Color(0xFFF6D6A8),
    Color(0xFFA7E3C6),
    Color(0xFFB5CEFF),
)

private val EDITOR_STICKERS = listOf("", "❤️", "✨", "💋", "🎀", "🥹", "🌙", "🔥", "🌸")

/**
 * Unified Photo Filter, Styled Text & Sticker Editor Overlay used for BOTH:
 *  - In-App Camera captures (Chat, Widget, Vault)
 *  - Picked Gallery photos in Chat!
 */
@Composable
fun PhotoEditorSurface(
    sourceBitmap: Bitmap,
    initialFilter: PhotoFilterPreset = PhotoFilterPreset.NORMAL,
    defaultSendToChat: Boolean = true,
    defaultSendToWidget: Boolean = false,
    defaultViewOnce: Boolean = false,
    partnerName: String = "Partner",
    onCancel: () -> Unit,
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
) {
    val colors = LoveTheme.colors
    val tapFeedback = LocalLoveTapFeedback.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var selectedFilter by remember { mutableStateOf(initialFilter) }
    var overlayText by remember { mutableStateOf("") }
    var textColorIdx by remember { mutableIntStateOf(0) }
    var textXFrac by remember { mutableFloatStateOf(0.5f) }
    var textYFrac by remember { mutableFloatStateOf(0.76f) }

    var sticker by remember { mutableStateOf("") }
    var stickerXFrac by remember { mutableFloatStateOf(0.78f) }
    var stickerYFrac by remember { mutableFloatStateOf(0.24f) }

    var caption by remember { mutableStateOf("") }
    var sendToChat by remember { mutableStateOf(defaultSendToChat) }
    var sendToWidget by remember { mutableStateOf(defaultSendToWidget) }
    var viewOnce by remember { mutableStateOf(defaultViewOnce) }
    var showTextControls by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var previewSize by remember { mutableStateOf(IntSize(1, 1)) }

    val imageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0D0F))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
        verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
    ) {
        // Top Action Bar: Retake/Cancel + Text Tool + View Once
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            LoveButton(
                text = "Back",
                leadingIcon = LoveIcons.ArrowLeft,
                variant = LoveButtonVariant.Secondary,
                enabled = !isSaving,
                onClick = onCancel,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                        .clip(RoundedCornerShape(LoveRadius.R12))
                        .background(if (showTextControls || overlayText.isNotBlank()) colors.actionPrimary else colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                        .clickable {
                            tapFeedback()
                            showTextControls = !showTextControls
                        }
                        .padding(horizontal = LoveSpacing.Space100),
                ) {
                    Text(
                        text = "Aa",
                        style = LoveTheme.type.title3,
                        color = if (showTextControls || overlayText.isNotBlank()) colors.textOnAction else colors.textPrimary,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                        .clip(RoundedCornerShape(LoveRadius.R12))
                        .background(if (viewOnce) colors.actionPrimary else colors.surfacePrimary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                        .clickable {
                            tapFeedback()
                            viewOnce = !viewOnce
                        },
                ) {
                    LoveIcon(
                        iconRes = if (viewOnce) LoveIcons.EyeSlash else LoveIcons.Eye,
                        contentDescription = "View once",
                        tint = if (viewOnce) colors.textOnAction else colors.textPrimary,
                        size = 18.dp,
                    )
                }
            }
        }

        // Filtered Image Preview + Draggable Text & Sticker Layers
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(LoveRadius.R24))
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                .onSizeChanged { previewSize = it },
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "Photo preview",
                contentScale = ContentScale.Crop,
                colorFilter = PhotoFilterEngine.composeColorFilter(selectedFilter),
                modifier = Modifier.fillMaxSize(),
            )

            if (overlayText.isNotBlank()) {
                val pxX = (previewSize.width * textXFrac).roundToInt()
                val pxY = (previewSize.height * textYFrac).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset((pxX - 110).coerceIn(8, (previewSize.width - 80).coerceAtLeast(8)), (pxY - 36).coerceIn(8, (previewSize.height - 60).coerceAtLeast(8))) }
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(Color(0xB3161416))
                        .pointerInput(previewSize) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                textXFrac = (textXFrac + drag.x / previewSize.width.coerceAtLeast(1)).coerceIn(0.15f, 0.85f)
                                textYFrac = (textYFrac + drag.y / previewSize.height.coerceAtLeast(1)).coerceIn(0.12f, 0.88f)
                            }
                        }
                        .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space75),
                ) {
                    Text(
                        text = overlayText,
                        color = EDITOR_TEXT_COLORS[textColorIdx],
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (sticker.isNotBlank()) {
                val sx = (previewSize.width * stickerXFrac).roundToInt()
                val sy = (previewSize.height * stickerYFrac).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset((sx - 32).coerceIn(4, (previewSize.width - 56).coerceAtLeast(4)), (sy - 32).coerceIn(4, (previewSize.height - 56).coerceAtLeast(4))) }
                        .pointerInput(previewSize) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                stickerXFrac = (stickerXFrac + drag.x / previewSize.width.coerceAtLeast(1)).coerceIn(0.12f, 0.88f)
                                stickerYFrac = (stickerYFrac + drag.y / previewSize.height.coerceAtLeast(1)).coerceIn(0.12f, 0.88f)
                            }
                        },
                ) {
                    Text(text = sticker, fontSize = 38.sp)
                }
            }
        }

        // Filter Strip (7 curated photographic filters)
        Row(
            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            PhotoFilterPreset.entries.forEach { preset ->
                val active = preset == selectedFilter
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(if (active) colors.actionPrimary else colors.surfacePrimary)
                        .border(1.dp, if (active) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                        .clickable {
                            tapFeedback()
                            selectedFilter = preset
                        }
                        .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                ) {
                    Text(
                        text = preset.label,
                        style = LoveTheme.type.caption4,
                        color = if (active) colors.textOnAction else colors.textPrimary,
                    )
                }
            }
        }

        // Collapsible Styled Text & Sticker Editor Panel
        if (showTextControls) {
            Column(
                verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(colors.surfacePrimary)
                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                    .padding(LoveSpacing.Space100),
            ) {
                OutlinedTextField(
                    value = overlayText,
                    onValueChange = { if (it.length <= 42) overlayText = it },
                    placeholder = { Text("Type text onto photo (drag to move)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            showTextControls = false
                        },
                    ),
                    shape = RoundedCornerShape(LoveRadius.R12),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                        EDITOR_TEXT_COLORS.forEachIndexed { idx, swatch ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (idx == textColorIdx) 2.5.dp else 1.dp,
                                        color = if (idx == textColorIdx) colors.actionPrimary else colors.borderPrimary,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        tapFeedback()
                                        textColorIdx = idx
                                    },
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space50),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        EDITOR_STICKERS.forEach { st ->
                            val picked = sticker == st
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (picked) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                    .border(1.dp, if (picked) colors.borderAction else colors.borderSubtle, CircleShape)
                                    .clickable {
                                        tapFeedback()
                                        sticker = st
                                    },
                            ) {
                                Text(text = st.ifBlank { "×" }, fontSize = 16.sp, color = colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Send Destination Toggles: Chat | Partner's Widget
        Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
            LoveButton(
                text = if (sendToChat) "Chat ✓" else "Chat",
                leadingIcon = LoveIcons.Chat,
                variant = if (sendToChat) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                onClick = { sendToChat = !sendToChat },
                modifier = Modifier.weight(1f),
            )
            LoveButton(
                text = if (sendToWidget) "Widget ✓" else "Widget",
                leadingIcon = LoveIcons.Sparkle,
                variant = if (sendToWidget) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                onClick = { sendToWidget = !sendToWidget },
                modifier = Modifier.weight(1f),
            )
        }

        OutlinedTextField(
            value = caption,
            onValueChange = { if (it.length <= 64) caption = it },
            placeholder = { Text("Add a short caption...") },
            singleLine = true,
            shape = RoundedCornerShape(LoveRadius.R16),
            modifier = Modifier.fillMaxWidth(),
        )

        if (errorMsg != null) {
            Text(text = errorMsg!!, style = LoveTheme.type.caption4, color = colors.error)
        }

        val ctaLabel = when {
            isSaving -> "Sending..."
            sendToWidget && sendToChat -> "Send to Chat & Widget"
            sendToWidget -> "Send to $partnerName's Widget"
            sendToChat -> "Send to $partnerName"
            else -> "Save to Vault"
        }
        LoveButton(
            text = ctaLabel,
            leadingIcon = LoveIcons.Send,
            enabled = !isSaving,
            onClick = {
                scope.launch {
                    isSaving = true
                    errorMsg = null
                    runCatching {
                        val jpeg = PhotoFilterEngine.bakeEditedPhotoToJpeg(
                            source = sourceBitmap,
                            filter = selectedFilter,
                            overlayText = overlayText,
                            textColorArgb = EDITOR_TEXT_COLORS[textColorIdx].toArgb(),
                            textXFraction = textXFrac,
                            textYFraction = textYFrac,
                            stickerEmoji = sticker,
                            stickerXFraction = stickerXFrac,
                            stickerYFraction = stickerYFrac,
                        )
                        onConfirmSend(
                            jpeg,
                            caption,
                            overlayText,
                            selectedFilter,
                            sendToChat,
                            sendToWidget,
                            VaultScope.SHARED,
                            viewOnce,
                        )
                    }.onFailure { err ->
                        errorMsg = "Could not send photo: ${err.message ?: "please retry"}"
                        isSaving = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

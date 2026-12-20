package com.loveconnect.app.feature.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.HardwareRenderer
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class DoodleBrushType(val label: String) {
    MARKER("Marker"),
    NEON("Neon"),
    HEART_STAMP("Hearts"),
    SPARKLE_STAMP("Sparkles"),
}

data class DoodleStroke(
    val brush: DoodleBrushType,
    val colorArgb: Int,
    val widthNorm: Float, // normalized to min(width, height)
    val points: List<Pair<Float, Float>>, // normalized [0f..1f] x,y
)

enum class EditorTextStyleMode(val label: String) {
    PILL("Pill"),
    NEON("Neon"),
    TYPEWRITER("Tape"),
    CLASSIC("Classic"),
}

enum class EditorTextFont(val label: String) {
    MODERN("Modern"),
    EDITORIAL("Serif"),
    TYPEWRITER("Mono"),
    SCRIPT("Script"),
    BOLD("Bold"),
}

data class StickerOverlayItem(
    val id: Int,
    val content: String,
    val isBadgePill: Boolean = false,
    val badgeBgArgb: Int = 0xD9E85D82.toInt(),
    val xFrac: Float = 0.5f,
    val yFrac: Float = 0.36f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
)

private enum class EditorToolMode {
    FILTERS,
    ADJUST,
    DRAW,
    STICKERS,
    TEXT,
}

private enum class AdjustParam(val label: String) {
    BRIGHTNESS("Bright"),
    CONTRAST("Contrast"),
    SATURATION("Sat"),
    WARMTH("Warmth"),
    VIGNETTE("Vignette"),
}

data class PhotoAdjustments(
    val brightness: Float = 0f,     // -1f..1f
    val contrast: Float = 0f,       // -0.5f..0.5f
    val saturation: Float = 0f,     // -1f..1f
    val warmth: Float = 0f,         // -1f..1f
    val vignette: Float = 0f,       // 0f..1f
    val rotationQuarterTurns: Int = 0,
    val flipHorizontal: Boolean = false,
) {
    val hasColorChanges: Boolean
        get() = kotlin.math.abs(brightness) > 0.005f ||
            kotlin.math.abs(contrast) > 0.005f ||
            kotlin.math.abs(saturation) > 0.005f ||
            kotlin.math.abs(warmth) > 0.005f

    val hasGeometryChanges: Boolean
        get() = (rotationQuarterTurns % 4) != 0 || flipHorizontal

    val isDefault: Boolean
        get() = !hasColorChanges && vignette <= 0.01f && !hasGeometryChanges
}

/**
 * Meta-Style Photographic Filter Engine:
 *  - Powers real-time GPU RenderEffect / AGSL RuntimeShader preview on TextureView CameraX + Compose Images (API 31+/33+)
 *  - Provides artistic photographic overlays (Heart Bokeh, Polaroid Frame, 35mm Film Light Leak + Grain, Retro VHS REC + scanlines, Starburst)
 *  - Bakes every filter, AGSL shader, artistic frame, doodle stroke (Marker, Neon, Hearts, Sparkles), multi-sticker/badge, and styled text
 *    with 1:1 coordinate fidelity onto the final JPEG!
 */
object PhotoFilterEngine {

    private const val AGSL_RETRO_VHS = """
        uniform shader content;
        uniform float2 resolution;
        half4 main(float2 fragCoord) {
            float shift = max(2.0, resolution.x * 0.0055);
            half r = content.eval(float2(fragCoord.x + shift, fragCoord.y)).r;
            half g = content.eval(fragCoord).g;
            half b = content.eval(float2(fragCoord.x - shift, fragCoord.y)).b;
            half a = content.eval(fragCoord).a;
            float scan = sin(fragCoord.y * 1.45) * 0.055;
            half3 col = half3(r, g, b) * half(0.95 - scan);
            // subtle warm VHS chroma lift
            col.r = min(1.0, col.r * 1.06 + 0.02);
            col.b = min(1.0, col.b * 1.08 + 0.02);
            return half4(col, a);
        }
    """

    private const val AGSL_COMIC_SKETCH = """
        uniform shader content;
        uniform float2 resolution;
        half luma(half3 c) { return dot(c, half3(0.299, 0.587, 0.114)); }
        half4 main(float2 p) {
            float d = max(1.2, resolution.x * 0.0018);
            half tl = luma(content.eval(p + float2(-d, -d)).rgb);
            half tc = luma(content.eval(p + float2(0.0, -d)).rgb);
            half tr = luma(content.eval(p + float2(d, -d)).rgb);
            half ml = luma(content.eval(p + float2(-d, 0.0)).rgb);
            half mr = luma(content.eval(p + float2(d, 0.0)).rgb);
            half bl = luma(content.eval(p + float2(-d, d)).rgb);
            half bc = luma(content.eval(p + float2(0.0, d)).rgb);
            half br = luma(content.eval(p + float2(d, d)).rgb);
            half gx = -tl - 2.0 * ml - bl + tr + 2.0 * mr + br;
            half gy = -tl - 2.0 * tc - tr + bl + 2.0 * bc + br;
            half edge = clamp(length(float2(gx, gy)) * 2.1, 0.0, 1.0);
            half4 src = content.eval(p);
            half3 poster = floor(src.rgb * 5.0 + 0.35) / 5.0;
            half3 warmPaper = mix(poster, half3(0.98, 0.95, 0.91), 0.20);
            half3 inked = mix(warmPaper, half3(0.14, 0.10, 0.12), smoothstep(0.28, 0.72, edge));
            return half4(inked, src.a);
        }
    """

    private const val AGSL_DREAMY_HALATION = """
        uniform shader content;
        uniform float2 resolution;
        half4 main(float2 p) {
            float r = max(2.2, resolution.x * 0.0042);
            half4 c0 = content.eval(p);
            half3 blur = (
                content.eval(p + float2(r, 0.0)).rgb +
                content.eval(p + float2(-r, 0.0)).rgb +
                content.eval(p + float2(0.0, r)).rgb +
                content.eval(p + float2(0.0, -r)).rgb +
                content.eval(p + float2(r * 0.7, r * 0.7)).rgb +
                content.eval(p + float2(-r * 0.7, -r * 0.7)).rgb
            ) / 6.0;
            half3 bloom = max(blur - half3(0.45), half3(0.0)) * 0.65;
            half3 outCol = mix(c0.rgb, blur, 0.22) + bloom * half3(1.08, 0.96, 1.04);
            return half4(clamp(outCol, 0.0, 1.0), c0.a);
        }
    """

    fun androidColorMatrix(preset: PhotoFilterPreset): ColorMatrix = when (preset) {
        PhotoFilterPreset.NORMAL -> ColorMatrix()
        PhotoFilterPreset.HEART_BOKEH -> ColorMatrix(
            floatArrayOf(
                1.14f, 0.04f, 0.04f, 0f, 12f,
                0f, 0.99f, 0.02f, 0f, 6f,
                0.03f, 0.02f, 1.06f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.RETRO_VHS -> ColorMatrix(
            floatArrayOf(
                1.08f, 0.02f, 0.04f, 0f, 6f,
                0f, 0.96f, 0.02f, 0f, 2f,
                0.04f, 0f, 1.12f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.POLAROID -> ColorMatrix(
            floatArrayOf(
                1.12f, 0.05f, 0f, 0f, 10f,
                0.02f, 1.04f, 0f, 0f, 8f,
                0f, 0.02f, 0.90f, 0f, 4f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.KODAK_35MM -> ColorMatrix(
            floatArrayOf(
                1.15f, 0.06f, 0f, 0f, 8f,
                0.02f, 1.04f, 0f, 0f, 4f,
                0f, 0.02f, 0.86f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.SOFT_DREAMY -> ColorMatrix(
            floatArrayOf(
                1.00f, 0.06f, 0.06f, 0f, 16f,
                0.04f, 1.00f, 0.06f, 0f, 14f,
                0.04f, 0.06f, 1.04f, 0f, 18f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.STARBURST -> ColorMatrix(
            floatArrayOf(
                1.06f, 0.02f, 0.03f, 0f, 8f,
                0.02f, 1.05f, 0.02f, 0f, 6f,
                0.02f, 0.02f, 1.10f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        PhotoFilterPreset.COMIC_SKETCH -> ColorMatrix(
            floatArrayOf(
                1.28f, 0f, 0f, 0f, -24f,
                0f, 1.24f, 0f, 0f, -22f,
                0f, 0f, 1.18f, 0f, -18f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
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
        PhotoFilterPreset.VINTAGE_BW -> ColorMatrix().apply {
            setSaturation(0f)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1.14f, 0f, 0f, 0f, -10f,
                        0f, 1.12f, 0f, 0f, -10f,
                        0f, 0f, 1.06f, 0f, -12f,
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

    fun buildAdjustmentColorMatrix(adj: PhotoAdjustments): ColorMatrix {
        val m = ColorMatrix()
        if (kotlin.math.abs(adj.saturation) > 0.005f) {
            m.setSaturation((1f + adj.saturation).coerceIn(0f, 2f))
        }
        val c = (1f + adj.contrast).coerceIn(0.4f, 1.8f)
        val cOffset = 128f * (1f - c)
        val bOffset = adj.brightness * 120f
        val wR = (1f + adj.warmth * 0.25f).coerceIn(0.65f, 1.35f)
        val wB = (1f - adj.warmth * 0.25f).coerceIn(0.65f, 1.35f)
        m.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c * wR, 0f, 0f, 0f, cOffset + bOffset,
                    0f, c, 0f, 0f, cOffset + bOffset,
                    0f, 0f, c * wB, 0f, cOffset + bOffset,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
        return m
    }

    fun buildCombinedColorMatrix(preset: PhotoFilterPreset, adj: PhotoAdjustments): ColorMatrix {
        val base = androidColorMatrix(preset)
        if (adj.hasColorChanges) {
            base.postConcat(buildAdjustmentColorMatrix(adj))
        }
        return base
    }

    fun composeColorFilter(preset: PhotoFilterPreset, adj: PhotoAdjustments = PhotoAdjustments()): ColorFilter? {
        if (preset == PhotoFilterPreset.NORMAL && !adj.hasColorChanges) return null
        return ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(buildCombinedColorMatrix(preset, adj).array))
    }

    fun transformBitmap(source: Bitmap, adj: PhotoAdjustments): Bitmap {
        val turns = ((adj.rotationQuarterTurns % 4) + 4) % 4
        if (turns == 0 && !adj.flipHorizontal) return source
        val matrix = android.graphics.Matrix().apply {
            if (adj.flipHorizontal) postScale(-1f, 1f, source.width / 2f, source.height / 2f)
            if (turns != 0) postRotate(turns * 90f)
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun livePreviewTintOverlay(preset: PhotoFilterPreset): Color = when (preset) {
        PhotoFilterPreset.NORMAL -> Color.Transparent
        PhotoFilterPreset.HEART_BOKEH -> Color(0x22FF80A8)
        PhotoFilterPreset.RETRO_VHS -> Color(0x168A56E8)
        PhotoFilterPreset.POLAROID -> Color(0x1CFFCE8C)
        PhotoFilterPreset.KODAK_35MM -> Color(0x24FFA44E)
        PhotoFilterPreset.SOFT_DREAMY -> Color(0x28FFF2FA)
        PhotoFilterPreset.STARBURST -> Color(0x18B5D1FF)
        PhotoFilterPreset.COMIC_SKETCH -> Color(0x14F5EFE6)
        PhotoFilterPreset.WARM_FILM -> Color(0x28FFB76B)
        PhotoFilterPreset.ROSY_GLOW -> Color(0x2CF28CA4)
        PhotoFilterPreset.GOLDEN_HOUR -> Color(0x30FFA83E)
        PhotoFilterPreset.VINTAGE_BW -> Color(0x451D1B1A)
        PhotoFilterPreset.COOL_NIGHT -> Color(0x2E4A76C5)
    }

    /**
     * Builds a hardware GPU Compose RenderEffect for BOTH TextureView CameraX preview AND Photo Editor!
     * Uses real AGSL RuntimeShaders on Android 13+ (API 33+) and ColorFilterEffect on Android 12 (API 31+).
     */
    fun composeRenderEffect(preset: PhotoFilterPreset, widthPx: Float, heightPx: Float): ComposeRenderEffect? {
        if (preset == PhotoFilterPreset.NORMAL) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return buildAndroidRenderEffectApi33(preset, widthPx.coerceAtLeast(16f), heightPx.coerceAtLeast(16f))
                ?.asComposeRenderEffect()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return buildAndroidRenderEffectApi31(preset)?.asComposeRenderEffect()
        }
        return null
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildAndroidRenderEffectApi31(preset: PhotoFilterPreset): AndroidRenderEffect? {
        if (preset == PhotoFilterPreset.NORMAL) return null
        val colorFx = AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(androidColorMatrix(preset)))
        return if (preset == PhotoFilterPreset.SOFT_DREAMY) {
            AndroidRenderEffect.createChainEffect(
                AndroidRenderEffect.createBlurEffect(2.4f, 2.4f, Shader.TileMode.CLAMP),
                colorFx,
            )
        } else {
            colorFx
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun buildAndroidRenderEffectApi33(
        preset: PhotoFilterPreset,
        widthPx: Float,
        heightPx: Float,
    ): AndroidRenderEffect? = runCatching {
        when (preset) {
            PhotoFilterPreset.NORMAL -> null
            PhotoFilterPreset.RETRO_VHS -> {
                val shader = RuntimeShader(AGSL_RETRO_VHS).apply {
                    setFloatUniform("resolution", widthPx, heightPx)
                }
                AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
            }
            PhotoFilterPreset.COMIC_SKETCH -> {
                val shader = RuntimeShader(AGSL_COMIC_SKETCH).apply {
                    setFloatUniform("resolution", widthPx, heightPx)
                }
                AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
            }
            PhotoFilterPreset.SOFT_DREAMY -> {
                val shader = RuntimeShader(AGSL_DREAMY_HALATION).apply {
                    setFloatUniform("resolution", widthPx, heightPx)
                }
                AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
            }
            else -> AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(androidColorMatrix(preset)))
        }
    }.getOrNull()

    /**
     * Offscreen GPU HardwareRenderer bake for AGSL RuntimeShader filters on Android 13+.
     * Never passes RuntimeShader to a software Canvas; guarantees deterministic cleanup of every GPU handle.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun tryBakeGpuShaderBitmapApi33(
        source: Bitmap,
        preset: PhotoFilterPreset,
        outW: Int,
        outH: Int,
    ): Bitmap? {
        if (preset !in setOf(PhotoFilterPreset.RETRO_VHS, PhotoFilterPreset.COMIC_SKETCH, PhotoFilterPreset.SOFT_DREAMY)) {
            return null
        }
        val fx = buildAndroidRenderEffectApi33(preset, outW.toFloat(), outH.toFloat()) ?: return null
        var reader: ImageReader? = null
        var renderer: HardwareRenderer? = null
        var node: RenderNode? = null
        return try {
            reader = ImageReader.newInstance(
                outW,
                outH,
                PixelFormat.RGBA_8888,
                2,
                HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
            )
            node = RenderNode("lc_agsl_bake").apply {
                setPosition(0, 0, outW, outH)
                setRenderEffect(fx)
                val rec = beginRecording(outW, outH)
                try {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    rec.drawBitmap(source, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), p)
                } finally {
                    endRecording()
                }
            }
            renderer = HardwareRenderer().apply {
                setSurface(reader.surface)
                setContentRoot(node)
                setOpaque(true)
            }
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            val image = reader.acquireNextImage() ?: return null
            image.use { img ->
                val hb = img.hardwareBuffer ?: return null
                hb.use { buf ->
                    val hwBmp = Bitmap.wrapHardwareBuffer(buf, null) ?: return null
                    try {
                        hwBmp.copy(Bitmap.Config.ARGB_8888, true)
                    } finally {
                        hwBmp.recycle()
                    }
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { node?.discardDisplayList() }
            runCatching { renderer?.destroy() }
            runCatching { reader?.close() }
        }
    }

    /**
     * Bakes the chosen filter (GPU AGSL on API 33+ or Canvas fallback), artistic frame/bokeh/grain overlay,
     * all freehand doodle strokes, all draggable/scalable/rotatable stickers & couple badges, and styled text
     * onto a crisp JPEG ByteArray.
     */
    suspend fun bakeEditedPhotoToJpeg(
        source: Bitmap,
        filter: PhotoFilterPreset,
        doodles: List<DoodleStroke> = emptyList(),
        stickers: List<StickerOverlayItem> = emptyList(),
        overlayText: String = "",
        textStyleMode: EditorTextStyleMode = EditorTextStyleMode.PILL,
        textFont: EditorTextFont = EditorTextFont.MODERN,
        textColorArgb: Int = 0xFFFFFFFF.toInt(),
        textXFraction: Float = 0.5f,
        textYFraction: Float = 0.78f,
        textScale: Float = 1f,
        adjustments: PhotoAdjustments = PhotoAdjustments(),
        maxDim: Int = 1440,
        quality: Int = 88,
    ): ByteArray = withContext(Dispatchers.Default) {
        val orientedSource = transformBitmap(source, adjustments)
        val recycleOriented = orientedSource !== source
        try {
            val scale = minOf(1f, maxDim.toFloat() / maxOf(orientedSource.width, orientedSource.height).coerceAtLeast(1))
            val outW = (orientedSource.width * scale).roundToInt().coerceAtLeast(1)
            val outH = (orientedSource.height * scale).roundToInt().coerceAtLeast(1)

            val gpuBase = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                tryBakeGpuShaderBitmapApi33(orientedSource, filter, outW, outH)
            } else null

            val outBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(outBmp)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                if (gpuBase != null) {
                    if (adjustments.hasColorChanges) {
                        paint.colorFilter = ColorMatrixColorFilter(buildAdjustmentColorMatrix(adjustments))
                    }
                    canvas.drawBitmap(gpuBase, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), paint)
                    gpuBase.recycle()
                } else {
                    if (filter != PhotoFilterPreset.NORMAL || adjustments.hasColorChanges) {
                        paint.colorFilter = ColorMatrixColorFilter(buildCombinedColorMatrix(filter, adjustments))
                    }
                    canvas.drawBitmap(orientedSource, null, RectF(0f, 0f, outW.toFloat(), outH.toFloat()), paint)
                }

                // 0) Adjustable vignette overlay
                if (adjustments.vignette > 0.01f) {
                    val alpha = (adjustments.vignette * 190f).toInt().coerceIn(0, 210)
                    drawBakedVignette(canvas, outW.toFloat(), outH.toFloat(), android.graphics.Color.argb(alpha, 0, 0, 0))
                }

                // 1) Artistic photographic effect layers (Polaroid frame, Heart Bokeh, VHS overlay, 35mm light leak + grain, Starburst)
                drawBakedFilterEffects(canvas, filter, outW.toFloat(), outH.toFloat())

                // 2) Freehand Meta-Style Doodles (Marker, Neon 2-pass glow, Heart stamps, Sparkle stamps)
                drawBakedDoodles(canvas, doodles, outW.toFloat(), outH.toFloat())

                // 3) Multiple Stickers & Illustrated Couple Badges
                drawBakedStickers(canvas, stickers, outW.toFloat(), outH.toFloat())

                // 4) Styled Text Overlay (Pill / Neon / Typewriter / Classic)
                val cleanText = overlayText.trim()
                if (cleanText.isNotEmpty()) {
                    drawBakedStyledText(
                        canvas = canvas,
                        text = cleanText,
                        style = textStyleMode,
                        font = textFont,
                        colorArgb = textColorArgb,
                        xFrac = textXFraction,
                        yFrac = textYFraction,
                        textScale = textScale,
                        w = outW.toFloat(),
                        h = outH.toFloat(),
                    )
                }

                val baos = ByteArrayOutputStream()
                outBmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                baos.toByteArray()
            } finally {
                outBmp.recycle()
            }
        } finally {
            if (recycleOriented) orientedSource.recycle()
        }
    }

    internal fun drawBakedFilterEffects(canvas: Canvas, filter: PhotoFilterPreset, w: Float, h: Float) {
        val minD = minOf(w, h)
        when (filter) {
            PhotoFilterPreset.HEART_BOKEH -> {
                val spots = listOf(
                    Triple(0.14f, 0.16f, 0.085f),
                    Triple(0.86f, 0.19f, 0.095f),
                    Triple(0.22f, 0.80f, 0.075f),
                    Triple(0.82f, 0.76f, 0.090f),
                    Triple(0.09f, 0.50f, 0.062f),
                    Triple(0.91f, 0.46f, 0.070f),
                    Triple(0.50f, 0.10f, 0.056f),
                )
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                spots.forEachIndexed { i, (xf, yf, rf) ->
                    val cx = w * xf
                    val cy = h * yf
                    val r = minD * rf
                    p.color = if (i % 2 == 0) 0x55FF8FB5.toInt() else 0x48FFD992.toInt()
                    drawAndroidHeart(canvas, cx, cy, r, p)
                    p.color = 0x33FFFFFF
                    drawAndroidHeart(canvas, cx, cy, r * 0.58f, p)
                }
                drawBakedVignette(canvas, w, h, 0x443B1024)
            }
            PhotoFilterPreset.RETRO_VHS -> {
                val scanPaint = Paint().apply {
                    color = 0x26000000
                    strokeWidth = (h / 220f).coerceAtLeast(1.5f)
                }
                var y = 0f
                val step = (h / 95f).coerceAtLeast(5f)
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, scanPaint)
                    y += step
                }
                // Iconic REC ● indicator + camcorder date stamp
                val recPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE83A4E.toInt() }
                val r = minD * 0.015f
                canvas.drawCircle(w * 0.08f, h * 0.065f, r, recPaint)
                val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xE6FFFFFF.toInt()
                    textSize = minD * 0.036f
                    typeface = Typeface.MONOSPACE
                    setShadowLayer(4f, 2f, 2f, 0xAA000000.toInt())
                }
                canvas.drawText("REC", w * 0.11f, h * 0.077f, monoPaint)
                val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("MMM dd yyyy", Locale.US)).uppercase()
                canvas.drawText("PLAY ▸ $stamp", w * 0.07f, h * 0.94f, monoPaint)
            }
            PhotoFilterPreset.POLAROID -> {
                val padSide = w * 0.055f
                val padTop = h * 0.048f
                val padBottom = h * 0.155f
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFAF6EE.toInt() }
                canvas.drawRect(0f, 0f, w, padTop, framePaint)
                canvas.drawRect(0f, 0f, padSide, h, framePaint)
                canvas.drawRect(w - padSide, 0f, w, h, framePaint)
                canvas.drawRect(0f, h - padBottom, w, h, framePaint)
                val innerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x22000000
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                }
                canvas.drawRect(padSide, padTop, w - padSide, h - padBottom, innerBorder)
                val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF4A3D39.toInt()
                    textSize = minD * 0.040f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.CENTER
                }
                val dateLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US))
                canvas.drawText("$dateLabel  ♥", w * 0.5f, h - padBottom * 0.42f, stampPaint)
            }
            PhotoFilterPreset.KODAK_35MM -> {
                // Warm amber left-edge film light leak
                val leakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w * 0.34f, h * 0.25f,
                        intArrayOf(0x66FF7B33, 0x26FFB35C, 0x00FFAA44),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, w * 0.45f, h, leakPaint)
                // Film date stamp in glowing orange LED digits
                val ledPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xDDFF7E2E.toInt()
                    textSize = minD * 0.036f
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.RIGHT
                    setShadowLayer(8f, 0f, 0f, 0xCCFF5A1F.toInt())
                }
                val ledDate = LocalDate.now().format(DateTimeFormatter.ofPattern("''yy  MM  dd", Locale.US))
                canvas.drawText(ledDate, w * 0.93f, h * 0.94f, ledPaint)
                drawBakedVignette(canvas, w, h, 0x4A1D120A)
            }
            PhotoFilterPreset.STARBURST -> {
                val stars = listOf(
                    Triple(0.18f, 0.20f, 0.055f),
                    Triple(0.84f, 0.16f, 0.068f),
                    Triple(0.74f, 0.32f, 0.040f),
                    Triple(0.14f, 0.72f, 0.048f),
                    Triple(0.86f, 0.78f, 0.060f),
                    Triple(0.32f, 0.12f, 0.034f),
                )
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FFF8D8.toInt() }
                stars.forEach { (xf, yf, rf) ->
                    drawAndroidSparkle(canvas, w * xf, h * yf, minD * rf, p)
                }
            }
            PhotoFilterPreset.ROSY_GLOW, PhotoFilterPreset.GOLDEN_HOUR, PhotoFilterPreset.VINTAGE_BW, PhotoFilterPreset.COOL_NIGHT -> {
                drawBakedVignette(canvas, w, h, 0x44160E12)
            }
            else -> Unit
        }
    }

    internal fun drawBakedVignette(canvas: Canvas, w: Float, h: Float, edgeColor: Int) {
        val vignette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f, h * 0.5f, maxOf(w, h) * 0.72f,
                intArrayOf(0x00000000, 0x00000000, edgeColor),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, vignette)
    }

    internal fun drawBakedDoodles(canvas: Canvas, doodles: List<DoodleStroke>, w: Float, h: Float) {
        val minD = minOf(w, h)
        doodles.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            val baseW = (stroke.widthNorm * minD).coerceIn(4f, 64f)
            when (stroke.brush) {
                DoodleBrushType.MARKER -> {
                    val path = buildAndroidPath(stroke.points, w, h)
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorArgb
                        style = Paint.Style.STROKE
                        strokeWidth = baseW
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    canvas.drawPath(path, p)
                }
                DoodleBrushType.NEON -> {
                    val path = buildAndroidPath(stroke.points, w, h)
                    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorArgb
                        style = Paint.Style.STROKE
                        strokeWidth = baseW * 1.9f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        setShadowLayer(baseW * 1.5f, 0f, 0f, stroke.colorArgb)
                    }
                    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFFFFFFFF.toInt()
                        style = Paint.Style.STROKE
                        strokeWidth = baseW * 0.52f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    canvas.drawPath(path, glowPaint)
                    canvas.drawPath(path, corePaint)
                }
                DoodleBrushType.HEART_STAMP, DoodleBrushType.SPARKLE_STAMP -> {
                    val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = stroke.colorArgb }
                    val spacing = baseW * 2.1f
                    var lastX = Float.NaN
                    var lastY = Float.NaN
                    stroke.points.forEach { (nx, ny) ->
                        val px = nx * w
                        val py = ny * h
                        if (lastX.isNaN() || hypot((px - lastX).toDouble(), (py - lastY).toDouble()) >= spacing) {
                            if (stroke.brush == DoodleBrushType.HEART_STAMP) {
                                drawAndroidHeart(canvas, px, py, baseW * 1.05f, stampPaint)
                            } else {
                                drawAndroidSparkle(canvas, px, py, baseW * 1.25f, stampPaint)
                            }
                            lastX = px
                            lastY = py
                        }
                    }
                }
            }
        }
    }

    private fun buildAndroidPath(points: List<Pair<Float, Float>>, w: Float, h: Float): android.graphics.Path {
        val p = android.graphics.Path()
        val first = points.first()
        p.moveTo(first.first * w, first.second * h)
        if (points.size == 1) {
            p.lineTo(first.first * w + 0.5f, first.second * h + 0.5f)
            return p
        }
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val midX = (prev.first + cur.first) * 0.5f * w
            val midY = (prev.second + cur.second) * 0.5f * h
            p.quadTo(prev.first * w, prev.second * h, midX, midY)
        }
        val last = points.last()
        p.lineTo(last.first * w, last.second * h)
        return p
    }

    internal fun drawBakedStickers(canvas: Canvas, stickers: List<StickerOverlayItem>, w: Float, h: Float) {
        val minD = minOf(w, h)
        stickers.forEach { item ->
            val sx = w * item.xFrac.coerceIn(0.05f, 0.95f)
            val sy = h * item.yFrac.coerceIn(0.05f, 0.95f)
            canvas.save()
            canvas.translate(sx, sy)
            canvas.rotate(item.rotationDeg)
            canvas.scale(item.scale.coerceIn(0.45f, 3.2f), item.scale.coerceIn(0.45f, 3.2f))
            if (item.isBadgePill) {
                val txtSize = (minD * 0.042f).coerceIn(24f, 58f)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFFFFFFF.toInt()
                    textSize = txtSize
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val tw = tp.measureText(item.content)
                val padX = txtSize * 0.72f
                val padY = txtSize * 0.44f
                val rect = RectF(-tw / 2f - padX, -txtSize * 0.72f - padY * 0.45f, tw / 2f + padX, txtSize * 0.30f + padY * 0.45f)
                val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = item.badgeBgArgb }
                val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xCCFFFFFF.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                }
                canvas.drawRoundRect(rect, txtSize * 0.65f, txtSize * 0.65f, bgP)
                canvas.drawRoundRect(rect, txtSize * 0.65f, txtSize * 0.65f, borderP)
                canvas.drawText(item.content, 0f, txtSize * 0.08f, tp)
            } else {
                val ep = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = (minD * 0.135f).coerceIn(58f, 155f)
                    textAlign = Paint.Align.CENTER
                }
                val fm = ep.fontMetrics
                val baselineOffset = -(fm.ascent + fm.descent) / 2f
                canvas.drawText(item.content, 0f, baselineOffset, ep)
            }
            canvas.restore()
        }
    }

    internal fun drawBakedStyledText(
        canvas: Canvas,
        text: String,
        style: EditorTextStyleMode,
        font: EditorTextFont = EditorTextFont.MODERN,
        colorArgb: Int,
        xFrac: Float,
        yFrac: Float,
        textScale: Float,
        w: Float,
        h: Float,
    ) {
        val minD = minOf(w, h)
        val textSizePx = (minD * 0.056f * textScale.coerceIn(0.6f, 2.2f)).coerceIn(26f, 118f)
        val cx = w * xFrac.coerceIn(0.12f, 0.88f)
        val cy = h * yFrac.coerceIn(0.10f, 0.90f)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            textSize = textSizePx
            typeface = when {
                font == EditorTextFont.EDITORIAL -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                font == EditorTextFont.TYPEWRITER || style == EditorTextStyleMode.TYPEWRITER -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                font == EditorTextFont.SCRIPT -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                font == EditorTextFont.BOLD -> Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD)
                else -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            textAlign = Paint.Align.CENTER
        }
        val tw = tp.measureText(text)
        val padX = textSizePx * 0.62f
        val padY = textSizePx * 0.38f
        val rect = RectF(
            (cx - tw / 2f - padX).coerceAtLeast(12f),
            (cy - textSizePx * 0.78f - padY * 0.55f).coerceAtLeast(12f),
            (cx + tw / 2f + padX).coerceAtMost(w - 12f),
            (cy + textSizePx * 0.34f + padY * 0.55f).coerceAtMost(h - 12f),
        )
        when (style) {
            EditorTextStyleMode.PILL -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xBF141215.toInt() }
                canvas.drawRoundRect(rect, textSizePx * 0.55f, textSizePx * 0.55f, bg)
                canvas.drawText(text, rect.centerX(), cy, tp)
            }
            EditorTextStyleMode.NEON -> {
                tp.setShadowLayer(textSizePx * 0.42f, 0f, 0f, colorArgb)
                canvas.drawText(text, rect.centerX(), cy, tp)
                tp.color = 0xFFFFFFFF.toInt()
                tp.setShadowLayer(textSizePx * 0.14f, 0f, 0f, colorArgb)
                canvas.drawText(text, rect.centerX(), cy, tp)
            }
            EditorTextStyleMode.TYPEWRITER -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xECFAF4E8.toInt() }
                canvas.drawRoundRect(rect, 10f, 10f, bg)
                tp.color = if (colorArgb == 0xFFFFFFFF.toInt()) 0xFF2B2124.toInt() else colorArgb
                canvas.drawText(text, rect.centerX(), cy, tp)
            }
            EditorTextStyleMode.CLASSIC -> {
                tp.setShadowLayer(10f, 0f, 4f, 0xCC000000.toInt())
                canvas.drawText(text, rect.centerX(), cy, tp)
            }
        }
    }

    private fun drawAndroidHeart(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val path = android.graphics.Path().apply {
            moveTo(cx, cy + r * 0.85f)
            cubicTo(cx - r * 1.3f, cy + r * 0.1f, cx - r * 1.1f, cy - r * 0.9f, cx, cy - r * 0.2f)
            cubicTo(cx + r * 1.1f, cy - r * 0.9f, cx + r * 1.3f, cy + r * 0.1f, cx, cy + r * 0.85f)
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun drawAndroidSparkle(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val path = android.graphics.Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx, cy, cx + r, cy)
            quadTo(cx, cy, cx, cy + r)
            quadTo(cx, cy, cx - r, cy)
            quadTo(cx, cy, cx, cy - r)
            close()
        }
        canvas.drawPath(path, paint)
    }
}

/**
 * Live artistic Compose overlay shared between the CameraX live viewfinder AND the Photo Editor preview!
 */
@Composable
fun PhotoFilterArtisticOverlay(
    preset: PhotoFilterPreset,
    animated: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (preset == PhotoFilterPreset.NORMAL) return
    val reducedMotion = LoveTheme.reducedMotion || !animated
    val phase = if (reducedMotion) {
        0f
    } else {
        val inf = rememberInfiniteTransition(label = "filter_fx_anim")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
            label = "filter_phase",
        ).value
    }
    val heartPath = remember { Path() }
    val starPath = remember { Path() }

    Box(modifier = modifier) {
        ComposeCanvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minD = minOf(w, h)
            when (preset) {
                PhotoFilterPreset.HEART_BOKEH -> {
                    val spots = listOf(
                        Triple(0.14f, 0.16f, 0.082f),
                        Triple(0.86f, 0.19f, 0.092f),
                        Triple(0.22f, 0.80f, 0.072f),
                        Triple(0.82f, 0.76f, 0.088f),
                        Triple(0.09f, 0.50f, 0.060f),
                        Triple(0.91f, 0.46f, 0.068f),
                        Triple(0.50f, 0.11f, 0.054f),
                    )
                    spots.forEachIndexed { i, (xf, yf, rf) ->
                        val driftY = if (reducedMotion) 0f else sin((phase + i * 0.9f).toDouble()).toFloat() * h * 0.015f
                        val c = Offset(w * xf, h * yf + driftY)
                        val r = minD * rf
                        val col = if (i % 2 == 0) Color(0x55FF8FB5) else Color(0x48FFD992)
                        drawComposeHeart(heartPath, c, r, col)
                        drawComposeHeart(heartPath, c, r * 0.55f, Color(0x33FFFFFF))
                    }
                }
                PhotoFilterPreset.RETRO_VHS -> {
                    val step = (h / 72f).coerceAtLeast(6f)
                    var y = 0f
                    while (y < h) {
                        drawLine(Color(0x28000000), Offset(0f, y), Offset(w, y), strokeWidth = 1.6f)
                        y += step
                    }
                    val pulse = if (reducedMotion) 1f else (0.5f + 0.5f * sin((phase * 2f).toDouble()).toFloat())
                    drawCircle(
                        color = Color(0xFFE83A4E).copy(alpha = 0.45f + pulse * 0.55f),
                        radius = minD * 0.015f,
                        center = Offset(w * 0.08f, h * 0.065f),
                    )
                }
                PhotoFilterPreset.POLAROID -> {
                    val padSide = w * 0.055f
                    val padTop = h * 0.048f
                    val padBottom = h * 0.155f
                    val cream = Color(0xFFFAF6EE)
                    drawRect(cream, Offset.Zero, Size(w, padTop))
                    drawRect(cream, Offset.Zero, Size(padSide, h))
                    drawRect(cream, Offset(w - padSide, 0f), Size(padSide, h))
                    drawRect(cream, Offset(0f, h - padBottom), Size(w, padBottom))
                }
                PhotoFilterPreset.KODAK_35MM -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0x62FF7B33), Color(0x22FFB35C), Color.Transparent),
                            start = Offset.Zero,
                            end = Offset(w * 0.42f, h * 0.30f),
                        ),
                        size = Size(w * 0.48f, h),
                    )
                }
                PhotoFilterPreset.STARBURST -> {
                    val stars = listOf(
                        Triple(0.18f, 0.20f, 0.055f),
                        Triple(0.84f, 0.16f, 0.068f),
                        Triple(0.74f, 0.32f, 0.040f),
                        Triple(0.14f, 0.72f, 0.048f),
                        Triple(0.86f, 0.78f, 0.060f),
                        Triple(0.32f, 0.12f, 0.034f),
                    )
                    stars.forEachIndexed { idx, (xf, yf, rf) ->
                        val tw = if (reducedMotion) 1f else (0.65f + 0.35f * sin((phase * 1.8f + idx).toDouble()).toFloat())
                        drawComposeSparkle(starPath, Offset(w * xf, h * yf), minD * rf * tw, Color(0xE6FFF8D8).copy(alpha = tw))
                    }
                }
                else -> Unit
            }
        }
        // Subtle text accents for Polaroid & VHS in live preview
        if (preset == PhotoFilterPreset.POLAROID) {
            val dateLabel = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US)) }
            Text(
                text = "$dateLabel  ♥",
                color = Color(0xFF4A3D39),
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp),
            )
        } else if (preset == PhotoFilterPreset.RETRO_VHS) {
            Text(
                text = "REC",
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 36.dp, top = 16.dp),
            )
        }
    }
}

internal fun DrawScope.drawComposeHeart(path: Path, center: Offset, r: Float, color: Color) {
    val hx = center.x
    val hy = center.y
    path.reset()
    path.moveTo(hx, hy + r * 0.85f)
    path.cubicTo(hx - r * 1.3f, hy + r * 0.1f, hx - r * 1.1f, hy - r * 0.9f, hx, hy - r * 0.2f)
    path.cubicTo(hx + r * 1.1f, hy - r * 0.9f, hx + r * 1.3f, hy + r * 0.1f, hx, hy + r * 0.85f)
    path.close()
    drawPath(path, color)
}

internal fun DrawScope.drawComposeSparkle(path: Path, center: Offset, r: Float, color: Color) {
    path.reset()
    path.moveTo(center.x, center.y - r)
    path.quadraticTo(center.x, center.y, center.x + r, center.y)
    path.quadraticTo(center.x, center.y, center.x, center.y + r)
    path.quadraticTo(center.x, center.y, center.x - r, center.y)
    path.quadraticTo(center.x, center.y, center.x, center.y - r)
    path.close()
    drawPath(path, color)
}

internal val STUDIO_COLORS = listOf(
    Color(0xFFFFFFFF),
    Color(0xFFFF6B9D),
    Color(0xFFFFD166),
    Color(0xFF72EFDD),
    Color(0xFFA78BFA),
    Color(0xFFFF8C61),
    Color(0xFF80ED99),
    Color(0xFF1F1A1D),
)

internal val EMOJI_STICKERS = listOf(
    "❤️", "✨", "💋", "🎀", "🥹", "🌙", "🔥", "🌸", "🧸", "💍", "🥂", "💌", "🐶", "🍓",
)

internal val COUPLE_BADGES = listOf(
    "DATE NIGHT" to 0xDDE85D82.toInt(),
    "MY FAVORITE" to 0xDD8C5AE8.toInt(),
    "MISS U ♥" to 0xDDE86B5D.toInt(),
    "COZY VIBES" to 0xDD4D8B6F.toInt(),
    "WITH U" to 0xDD3F78C8.toInt(),
)

/**
 * Unified Meta-Style Photo Studio used for BOTH In-App Camera captures (Chat, Widget, Vault) AND Gallery picks!
 *  - Aspect-ratio locked preview stage so doodle/sticker/text coordinates bake 1:1 with zero crop drift!
 *  - 13 rich filters (AGSL GPU + artistic overlays)
 *  - Freehand Doodle Studio (Marker, Neon Glow, Heart Stamp, Sparkle Stamp, Undo/Clear)
 *  - Multi-Sticker & Couple Badge Studio (drag, pinch-scale, rotate, tap-select, delete)
 *  - 4 Styled Text modes (Pill, Neon, Tape, Classic)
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

    var activeTool by remember { mutableStateOf(EditorToolMode.FILTERS) }
    var selectedFilter by remember { mutableStateOf(initialFilter) }
    var adjustments by remember { mutableStateOf(PhotoAdjustments()) }
    var activeAdjustParam by remember { mutableStateOf(AdjustParam.BRIGHTNESS) }

    // Draw / Doodle state
    var brushType by remember { mutableStateOf(DoodleBrushType.NEON) }
    var brushColorIdx by remember { mutableIntStateOf(1) }
    var brushSizeLevel by remember { mutableIntStateOf(1) } // 0=S, 1=M, 2=L
    val strokes = remember { mutableStateListOf<DoodleStroke>() }
    val activeDrawPoints = remember { mutableStateListOf<Pair<Float, Float>>() }

    // Multi-Sticker & Couple Badge state
    val stickers = remember { mutableStateListOf<StickerOverlayItem>() }
    val stickerSizes = remember { androidx.compose.runtime.mutableStateMapOf<Int, IntSize>() }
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
    var sendToChat by remember { mutableStateOf(defaultSendToChat) }
    var sendToWidget by remember { mutableStateOf(defaultSendToWidget) }
    var viewOnce by remember { mutableStateOf(defaultViewOnce) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var stageSize by remember { mutableStateOf(IntSize(1, 1)) }

    val orientedBitmap = remember(sourceBitmap, adjustments.rotationQuarterTurns, adjustments.flipHorizontal) {
        PhotoFilterEngine.transformBitmap(sourceBitmap, adjustments)
    }
    val imageBitmap = remember(orientedBitmap) { orientedBitmap.asImageBitmap() }
    val imageAspect = remember(orientedBitmap) {
        (orientedBitmap.width.toFloat() / orientedBitmap.height.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 2.2f)
    }
    val brushNormWidth = when (brushSizeLevel) {
        0 -> 0.008f
        2 -> 0.022f
        else -> 0.014f
    }

    val composeHeartPath = remember { Path() }
    val composeSparklePath = remember { Path() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C0B0E))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
        verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
    ) {
        // Top Meta-Style Studio Bar: Back | Filters / Draw / Stickers / Aa | View Once
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            EditorIconPill(
                iconRes = LoveIcons.ArrowLeft,
                contentDescription = "Back",
                active = false,
                onClick = { if (!isSaving) onCancel() },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EditorIconPill(
                    iconRes = LoveIcons.Sparkle,
                    contentDescription = "Filters",
                    active = activeTool == EditorToolMode.FILTERS,
                    onClick = { tapFeedback(); activeTool = EditorToolMode.FILTERS },
                )
                EditorIconPill(
                    iconRes = LoveIcons.Sliders,
                    contentDescription = "Adjust & rotate",
                    active = activeTool == EditorToolMode.ADJUST || !adjustments.isDefault,
                    highlighted = activeTool == EditorToolMode.ADJUST,
                    onClick = { tapFeedback(); activeTool = EditorToolMode.ADJUST },
                )
                EditorIconPill(
                    iconRes = LoveIcons.PaintBrush,
                    contentDescription = "Doodle draw",
                    active = activeTool == EditorToolMode.DRAW || strokes.isNotEmpty(),
                    highlighted = activeTool == EditorToolMode.DRAW,
                    onClick = { tapFeedback(); activeTool = EditorToolMode.DRAW; selectedStickerId = null },
                )
                EditorIconPill(
                    iconRes = LoveIcons.Smiley,
                    contentDescription = "Stickers & badges",
                    active = activeTool == EditorToolMode.STICKERS || stickers.isNotEmpty(),
                    highlighted = activeTool == EditorToolMode.STICKERS,
                    onClick = { tapFeedback(); activeTool = EditorToolMode.STICKERS },
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 42.dp, minHeight = 42.dp)
                        .clip(RoundedCornerShape(LoveRadius.R12))
                        .background(
                            if (activeTool == EditorToolMode.TEXT) colors.actionPrimary
                            else if (overlayText.isNotBlank()) colors.actionPrimary.copy(alpha = 0.30f)
                            else colors.surfacePrimary,
                        )
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                        .clickable { tapFeedback(); activeTool = EditorToolMode.TEXT }
                        .padding(horizontal = 10.dp),
                ) {
                    Text(
                        text = "Aa",
                        style = LoveTheme.type.title4,
                        color = if (activeTool == EditorToolMode.TEXT) colors.textOnAction else colors.textPrimary,
                    )
                }
                EditorIconPill(
                    iconRes = if (viewOnce) LoveIcons.EyeSlash else LoveIcons.Eye,
                    contentDescription = "View once",
                    active = viewOnce,
                    highlighted = viewOnce,
                    onClick = { tapFeedback(); viewOnce = !viewOnce },
                )
            }
        }

        // Aspect-Ratio Locked Stage (1:1 WYSIWYG — zero crop drift between preview & exported JPEG!)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val gpuRenderEffect = remember(selectedFilter, stageSize, adjustments.hasColorChanges) {
                if (adjustments.hasColorChanges) null
                else PhotoFilterEngine.composeRenderEffect(selectedFilter, stageSize.width.toFloat(), stageSize.height.toFloat())
            }
            val fallbackColorFilter = if (gpuRenderEffect == null) {
                PhotoFilterEngine.composeColorFilter(selectedFilter, adjustments)
            } else null

            Box(
                modifier = Modifier
                    .aspectRatio(imageAspect, matchHeightConstraintsFirst = imageAspect < 1f)
                    .clip(RoundedCornerShape(LoveRadius.R24))
                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R24))
                    .onSizeChanged { stageSize = it }
                    .pointerInput(activeTool, stageSize, brushType, brushColorIdx, brushSizeLevel) {
                        if (activeTool == EditorToolMode.DRAW) {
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
                    // Unrotated parent transform handler for selected sticker or text -> ZERO rotation drift!
                    .pointerInput(activeTool, selectedStickerId, stageSize) {
                        if (activeTool != EditorToolMode.DRAW) {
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
                                } else if (overlayText.isNotBlank() && activeTool == EditorToolMode.TEXT) {
                                    textXFrac = (textXFrac + pan.x / w).coerceIn(0.12f, 0.88f)
                                    textYFrac = (textYFrac + pan.y / h).coerceIn(0.10f, 0.90f)
                                    textScale = (textScale * zoom).coerceIn(0.65f, 2.0f)
                                }
                            }
                        }
                    },
            ) {
                // 1) Base photo with real GPU RenderEffect / AGSL shader (or combined ColorMatrix fallback)
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Edited photo",
                    contentScale = ContentScale.Fit,
                    colorFilter = fallbackColorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { renderEffect = gpuRenderEffect },
                )

                // 1b) Live adjustable vignette overlay
                if (adjustments.vignette > 0.01f) {
                    ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                        val edgeAlpha = (adjustments.vignette * 0.75f).coerceIn(0f, 0.85f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = edgeAlpha)),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = maxOf(size.width, size.height) * 0.68f,
                            ),
                        )
                    }
                }

                // 2) Live Artistic Filter Overlay (Heart Bokeh, Polaroid, VHS, 35mm, Starburst)
                PhotoFilterArtisticOverlay(
                    preset = selectedFilter,
                    animated = true,
                    modifier = Modifier.fillMaxSize(),
                )

                // 3) Freehand Meta-Style Doodles Canvas (completed strokes + live stroke)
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
                                val path = buildComposePath(st.points, w, h)
                                drawPath(path, col, style = Stroke(width = bw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                            DoodleBrushType.NEON -> {
                                val path = buildComposePath(st.points, w, h)
                                drawPath(path, col.copy(alpha = 0.30f), style = Stroke(width = bw * 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                drawPath(path, col.copy(alpha = 0.65f), style = Stroke(width = bw * 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                drawPath(path, Color.White, style = Stroke(width = bw * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round))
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

                // 4) Multiple Independent Stickers & Couple Badges (measured half-size centering = 1:1 WYSIWYG!)
                stickers.forEach { item ->
                    val isSelected = selectedStickerId == item.id && activeTool != EditorToolMode.DRAW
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
                            .clickable(enabled = activeTool != EditorToolMode.DRAW) {
                                selectedStickerId = if (selectedStickerId == item.id) null else item.id
                                activeTool = EditorToolMode.STICKERS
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
                                Text(
                                    text = item.content,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        } else {
                            Text(text = item.content, fontSize = 36.sp)
                        }
                    }
                }

                // 5) Styled Text Overlay (measured half-size centering = 1:1 WYSIWYG!)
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
                            .graphicsLayer {
                                scaleX = textScale
                                scaleY = textScale
                            }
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
                                if (activeTool != EditorToolMode.DRAW) {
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

                // Helpful quick delete button if a sticker is selected
                if (selectedStickerId != null && activeTool != EditorToolMode.DRAW) {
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
        }

        // Dynamic Contextual Tool Tray (Filters | Draw | Stickers | Text)
        when (activeTool) {
            EditorToolMode.FILTERS -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    PhotoFilterPreset.entries.forEach { preset ->
                        val active = preset == selectedFilter
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(if (active) colors.actionPrimary else colors.surfacePrimary)
                                .border(1.dp, if (active) colors.actionPrimary else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                                .clickable {
                                    tapFeedback()
                                    selectedFilter = preset
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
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
            EditorToolMode.ADJUST -> {
                val (currentVal, valueRange, displayLabel) = when (activeAdjustParam) {
                    AdjustParam.BRIGHTNESS -> Triple(adjustments.brightness, -1f..1f, "${(adjustments.brightness * 100).toInt()}%")
                    AdjustParam.CONTRAST -> Triple(adjustments.contrast, -0.5f..0.5f, "${(adjustments.contrast * 200).toInt()}%")
                    AdjustParam.SATURATION -> Triple(adjustments.saturation, -1f..1f, "${(adjustments.saturation * 100).toInt()}%")
                    AdjustParam.WARMTH -> Triple(adjustments.warmth, -1f..1f, "${(adjustments.warmth * 100).toInt()}%")
                    AdjustParam.VIGNETTE -> Triple(adjustments.vignette, 0f..1f, "${(adjustments.vignette * 100).toInt()}%")
                }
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        AdjustParam.entries.forEach { param ->
                            val sel = activeAdjustParam == param
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(if (sel) colors.actionPrimary else colors.surfaceSecondary)
                                    .clickable { tapFeedback(); activeAdjustParam = param }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = param.label,
                                    style = LoveTheme.type.caption5,
                                    color = if (sel) colors.textOnAction else colors.textPrimary,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(colors.surfaceSecondary)
                                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                                .clickable {
                                    tapFeedback()
                                    adjustments = adjustments.copy(rotationQuarterTurns = (adjustments.rotationQuarterTurns + 1) % 4)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text("Rotate", style = LoveTheme.type.caption5, color = colors.textPrimary)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(if (adjustments.flipHorizontal) colors.surfaceAccentSubtle else colors.surfaceSecondary)
                                .border(1.dp, if (adjustments.flipHorizontal) colors.borderAction else colors.borderPrimary, RoundedCornerShape(LoveRadius.Full))
                                .clickable {
                                    tapFeedback()
                                    adjustments = adjustments.copy(flipHorizontal = !adjustments.flipHorizontal)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text("Flip", style = LoveTheme.type.caption5, color = colors.textPrimary)
                        }
                        if (!adjustments.isDefault) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(LoveRadius.Full))
                                    .background(colors.surfaceSecondary)
                                    .clickable { tapFeedback(); adjustments = PhotoAdjustments() }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text("Reset", style = LoveTheme.type.caption5, color = colors.error)
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Slider(
                            value = currentVal,
                            valueRange = valueRange,
                            onValueChange = { next ->
                                adjustments = when (activeAdjustParam) {
                                    AdjustParam.BRIGHTNESS -> adjustments.copy(brightness = next)
                                    AdjustParam.CONTRAST -> adjustments.copy(contrast = next)
                                    AdjustParam.SATURATION -> adjustments.copy(saturation = next)
                                    AdjustParam.WARMTH -> adjustments.copy(warmth = next)
                                    AdjustParam.VIGNETTE -> adjustments.copy(vignette = next)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = displayLabel,
                            style = LoveTheme.type.monoCaption,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
            EditorToolMode.DRAW -> {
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
                                    .clickable(enabled = strokes.isNotEmpty()) {
                                        tapFeedback()
                                        strokes.removeAt(strokes.lastIndex)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                            Text(
                                text = "Clear",
                                style = LoveTheme.type.caption4,
                                color = if (strokes.isNotEmpty()) colors.error else colors.textTertiary,
                                modifier = Modifier
                                    .clickable(enabled = strokes.isNotEmpty()) {
                                        tapFeedback()
                                        strokes.clear()
                                    }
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
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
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
            EditorToolMode.STICKERS -> {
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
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
            EditorToolMode.TEXT -> {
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
                        placeholder = { Text("Type text on photo (drag or pinch)") },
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

        // Send Destinations + Caption + Send CTA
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
                            doodles = strokes.toList(),
                            stickers = stickers.toList(),
                            overlayText = overlayText,
                            textStyleMode = textStyleMode,
                            textFont = textFont,
                            textColorArgb = STUDIO_COLORS[textColorIdx].toArgb(),
                            textXFraction = textXFrac,
                            textYFraction = textYFrac,
                            textScale = textScale,
                            adjustments = adjustments,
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

internal fun buildComposePath(points: List<Pair<Float, Float>>, w: Float, h: Float): Path {
    val path = Path()
    val first = points.first()
    path.moveTo(first.first * w, first.second * h)
    if (points.size == 1) {
        path.lineTo(first.first * w + 0.5f, first.second * h + 0.5f)
        return path
    }
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val cur = points[i]
        val midX = (prev.first + cur.first) * 0.5f * w
        val midY = (prev.second + cur.second) * 0.5f * h
        path.quadraticTo(prev.first * w, prev.second * h, midX, midY)
    }
    val last = points.last()
    path.lineTo(last.first * w, last.second * h)
    return path
}

@Composable
private fun EditorIconPill(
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
            .defaultMinSize(minWidth = 42.dp, minHeight = 42.dp)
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

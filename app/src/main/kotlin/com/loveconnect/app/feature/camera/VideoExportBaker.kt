package com.loveconnect.app.feature.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.loveconnect.core.common.model.PhotoFilterPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class VideoEditSpec(
    val filter: PhotoFilterPreset = PhotoFilterPreset.NORMAL,
    val doodles: List<DoodleStroke> = emptyList(),
    val stickers: List<StickerOverlayItem> = emptyList(),
    val overlayText: String = "",
    val textStyleMode: EditorTextStyleMode = EditorTextStyleMode.PILL,
    val textFont: EditorTextFont = EditorTextFont.MODERN,
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val textXFraction: Float = 0.5f,
    val textYFraction: Float = 0.78f,
    val textScale: Float = 1f,
    val muted: Boolean = false,
) {
    val hasVisualEdits: Boolean
        get() = filter != PhotoFilterPreset.NORMAL ||
            doodles.isNotEmpty() ||
            stickers.isNotEmpty() ||
            overlayText.isNotBlank()

    val hasEdits: Boolean
        get() = hasVisualEdits || muted
}

/**
 * Bakes live filter ColorMatrices, artistic overlays (Polaroid, Heart Bokeh, VHS, 35mm, Starburst),
 * freehand doodles, stickers/couple badges, styled text, and mute state into a real MP4 via
 * Media3 Transformer 1.11.1. Gracefully falls back to the original file on any codec error.
 */
object VideoExportBaker {

    private const val TAG = "VideoExportBaker"
    private const val MAX_OVERLAY_DIM = 1080

    @OptIn(UnstableApi::class)
    suspend fun bakeEditedVideo(
        context: Context,
        inputFile: File,
        spec: VideoEditSpec,
        onProgress: (Int) -> Unit = {},
    ): File {
        if (!spec.hasEdits || !inputFile.exists()) return inputFile

        val (ovW, ovH) = withContext(Dispatchers.IO) { resolveOverlayDimensions(inputFile) }
        val videoEffects = mutableListOf<Effect>()
        var overlayBmp: Bitmap? = null

        if (spec.filter != PhotoFilterPreset.NORMAL) {
            val a = PhotoFilterEngine.androidColorMatrix(spec.filter).array
            // OpenGL 4x4 column-major matrix from Android 4x5 row-major ColorMatrix
            val m4 = floatArrayOf(
                a[0], a[5], a[10], 0f,
                a[1], a[6], a[11], 0f,
                a[2], a[7], a[12], 0f,
                a[4] / 255f, a[9] / 255f, a[14] / 255f, 1f,
            )
            videoEffects += RgbMatrix { _, _ -> m4 }
        }

        if (spec.hasVisualEdits) {
            val bmp = withContext(Dispatchers.Default) {
                Bitmap.createBitmap(ovW, ovH, Bitmap.Config.ARGB_8888).also { b ->
                    val canvas = Canvas(b)
                    val wf = ovW.toFloat()
                    val hf = ovH.toFloat()
                    if (spec.filter != PhotoFilterPreset.NORMAL) {
                        PhotoFilterEngine.drawBakedFilterEffects(canvas, spec.filter, wf, hf)
                    }
                    if (spec.doodles.isNotEmpty()) {
                        PhotoFilterEngine.drawBakedDoodles(canvas, spec.doodles, wf, hf)
                    }
                    if (spec.stickers.isNotEmpty()) {
                        PhotoFilterEngine.drawBakedStickers(canvas, spec.stickers, wf, hf)
                    }
                    val cleanText = spec.overlayText.trim()
                    if (cleanText.isNotEmpty()) {
                        PhotoFilterEngine.drawBakedStyledText(
                            canvas = canvas,
                            text = cleanText,
                            style = spec.textStyleMode,
                            font = spec.textFont,
                            colorArgb = spec.textColorArgb,
                            xFrac = spec.textXFraction,
                            yFrac = spec.textYFraction,
                            textScale = spec.textScale,
                            w = wf,
                            h = hf,
                        )
                    }
                }
            }
            overlayBmp = bmp
            videoEffects += OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(bmp)))
        }

        val outputFile = File(context.cacheDir, "baked_vid_${System.currentTimeMillis()}.mp4")
        val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(inputFile)))
            .setRemoveAudio(spec.muted)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        return try {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<File> { cont ->
                    val transformer = Transformer.Builder(context).build()
                    val progressHolder = ProgressHolder()
                    val poller = launch {
                        while (isActive) {
                            val state = runCatching { transformer.getProgress(progressHolder) }.getOrDefault(Transformer.PROGRESS_STATE_UNAVAILABLE)
                            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                                onProgress(progressHolder.progress.coerceIn(0, 99))
                            }
                            delay(150L)
                        }
                    }

                    transformer.addListener(
                        object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                poller.cancel()
                                onProgress(100)
                                if (cont.isActive) {
                                    cont.resume(if (outputFile.exists() && outputFile.length() > 0L) outputFile else inputFile)
                                }
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException,
                            ) {
                                poller.cancel()
                                Log.w(TAG, "Transformer export failed, falling back to original video", exportException)
                                runCatching { outputFile.delete() }
                                if (cont.isActive) {
                                    cont.resume(inputFile)
                                }
                            }
                        },
                    )

                    cont.invokeOnCancellation {
                        poller.cancel()
                        runCatching { transformer.cancel() }
                        runCatching { outputFile.delete() }
                    }

                    runCatching {
                        transformer.start(editedItem, outputFile.absolutePath)
                    }.onFailure { err ->
                        poller.cancel()
                        Log.w(TAG, "Transformer failed to start, using original video", err)
                        runCatching { outputFile.delete() }
                        if (cont.isActive) cont.resume(inputFile)
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Video bake threw unexpectedly, using original video", t)
            runCatching { outputFile.delete() }
            inputFile
        } finally {
            runCatching { overlayBmp?.recycle() }
        }
    }

    private fun resolveOverlayDimensions(file: File): Pair<Int, Int> {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(file.absolutePath)
            val rawW = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
            val rawH = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
            val rot = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val dispW = if (rot == 90 || rot == 270) rawH else rawW
            val dispH = if (rot == 90 || rot == 270) rawW else rawH
            val maxD = maxOf(dispW, dispH).coerceAtLeast(1)
            val scale = minOf(1f, MAX_OVERLAY_DIM.toFloat() / maxD.toFloat())
            val w = (dispW * scale).roundToInt().coerceAtLeast(64)
            val h = (dispH * scale).roundToInt().coerceAtLeast(64)
            w to h
        } catch (_: Throwable) {
            720 to 1280
        } finally {
            runCatching { mmr.release() }
        }
    }
}

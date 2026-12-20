package com.loveconnect.app.feature.call

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import androidx.compose.ui.graphics.RenderEffect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Compose-native WebRTC TextureView renderer powered by `EglRenderer`.
 * Unlike `SurfaceViewRenderer`, `TextureView` participates directly in Compose's layer tree,
 * so `Modifier.clip(RoundedCornerShape(...))` clips ALL 4 corners with ZERO overflow, supports
 * smooth drag gestures, feed swapping, and live GPU `RenderEffect` video filters.
 */
@Composable
fun WebRtcTextureVideoView(
    rendererName: String,
    eglContext: EglBase.Context,
    mirror: Boolean,
    renderEffect: RenderEffect? = null,
    onAttach: (VideoSink) -> Unit,
    onDetach: (VideoSink, () -> Unit) -> Unit,
    onFirstFrameRendered: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val latestOnFirstFrame by rememberUpdatedState(onFirstFrameRendered)
    val released = remember(rendererName) { AtomicBoolean(false) }
    val firstFrameFired = remember(rendererName) { AtomicBoolean(false) }
    var videoW by remember(rendererName) { mutableIntStateOf(0) }
    var videoH by remember(rendererName) { mutableIntStateOf(0) }
    var activeSurface by remember(rendererName) { mutableStateOf<Surface?>(null) }

    val eglRenderer = remember(rendererName, eglContext) {
        EglRenderer("LC_$rendererName").also { r ->
            r.init(eglContext, EglBase.CONFIG_PLAIN, GlRectDrawer())
            r.setMirror(mirror)
        }
    }

    var viewRef by remember(rendererName) { mutableStateOf<TextureView?>(null) }

    fun updateAspectFillMatrix(tv: TextureView, frameW: Int, frameH: Int) {
        val viewW = tv.width.toFloat()
        val viewH = tv.height.toFloat()
        if (viewW <= 0f || viewH <= 0f || frameW <= 0 || frameH <= 0) return
        val frameAspect = frameW.toFloat() / frameH.toFloat()
        val viewAspect = viewW / viewH
        val scaleX: Float
        val scaleY: Float
        if (frameAspect > viewAspect) {
            scaleX = frameAspect / viewAspect
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewAspect / frameAspect
        }
        val m = Matrix()
        m.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        tv.setTransform(m)
    }

    val videoSink = remember(rendererName, eglRenderer) {
        object : VideoSink {
            override fun onFrame(frame: VideoFrame) {
                if (released.get()) return
                val rotW = frame.rotatedWidth
                val rotH = frame.rotatedHeight
                if (rotW != videoW || rotH != videoH) {
                    videoW = rotW
                    videoH = rotH
                    mainHandler.post {
                        viewRef?.let { tv -> updateAspectFillMatrix(tv, rotW, rotH) }
                    }
                }
                if (firstFrameFired.compareAndSet(false, true)) {
                    mainHandler.post { latestOnFirstFrame() }
                }
                eglRenderer.onFrame(frame)
            }
        }
    }

    DisposableEffect(rendererName, eglRenderer) {
        Log.d("CallVideo", "[$rendererName] TextureView attach")
        onAttach(videoSink)
        onDispose {
            if (released.compareAndSet(false, true)) {
                onDetach(videoSink) {
                    mainHandler.post {
                        Log.d("CallVideo", "[$rendererName] TextureView release")
                        runCatching { eglRenderer.releaseEglSurface {} }
                        runCatching { eglRenderer.release() }
                        runCatching { activeSurface?.release() }
                        activeSurface = null
                    }
                }
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = true
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
                        if (released.get()) return
                        val s = Surface(surfaceTexture)
                        activeSurface = s
                        runCatching { eglRenderer.createEglSurface(s) }
                        if (videoW > 0 && videoH > 0) {
                            updateAspectFillMatrix(this@apply, videoW, videoH)
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
                        if (videoW > 0 && videoH > 0) {
                            updateAspectFillMatrix(this@apply, videoW, videoH)
                        }
                    }

                    override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                        val s = activeSurface
                        activeSurface = null
                        runCatching { eglRenderer.releaseEglSurface {} }
                        s?.release()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                }
                viewRef = this
            }
        },
        update = { tv ->
            eglRenderer.setMirror(mirror)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                tv.setRenderEffect(renderEffect?.asAndroidRenderEffect())
            }
            if (videoW > 0 && videoH > 0) {
                updateAspectFillMatrix(tv, videoW, videoH)
            }
        },
        modifier = modifier,
    )
}

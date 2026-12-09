package com.loveconnect.app.feature.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.model.PhotoFilterPreset
import com.loveconnect.core.database.prefs.CoupleProfilePrefs
import com.loveconnect.core.designsystem.components.LocalLoveTapFeedback
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Meta-Style Creative In-App Camera + Photo Studio:
 *  - Uses PreviewView.ImplementationMode.COMPATIBLE (TextureView) so real GPU RenderEffect / AGSL shaders
 *    and artistic live overlays (Heart Bokeh, Polaroid, Retro VHS, 35mm Film, Starburst, Sketch) run LIVE at 60fps!
 *  - Interactive camera animations: Countdown Timer (Off/3s/5s), Tap-to-Focus Heart Reticle, Double-Tap Flip with 3D spin!
 *  - Feeds straight into PhotoEditorSurface (Filters, Freehand Doodles, Multi-Stickers/Badges, 4 Styled Text modes).
 *  - Every widget snap is automatically archived into the Shared Vault on both phones so moments never vanish!
 */
@Composable
fun InAppCameraScreen(
    repository: LoveRepository,
    defaultSendToChat: Boolean = true,
    defaultSendToWidget: Boolean = false,
    onSetFlagSecure: (Boolean) -> Unit = {},
    onDone: () -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val tapFeedback = LocalLoveTapFeedback.current
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = CoupleProfilePrefs())

    DisposableEffect(profile.flagSecureVault) {
        onSetFlagSecure(profile.flagSecureVault)
        onDispose { onSetFlagSecure(false) }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }

    var useBackCamera by remember { mutableStateOf(true) }
    var flashOn by remember { mutableStateOf(false) }
    var viewOnce by remember { mutableStateOf(false) }
    var timerSeconds by remember { mutableIntStateOf(0) } // 0, 3, 5
    var countdownRemaining by remember { mutableIntStateOf(0) }
    var activeFilter by remember { mutableStateOf(PhotoFilterPreset.NORMAL) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var capturedFile by remember { mutableStateOf<File?>(null) }
    var editableBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var isDisposed by remember { mutableStateOf(false) }
    var viewfinderSize by remember { mutableStateOf(IntSize(1, 1)) }

    // Tap-to-Focus Heart Reticle state
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var focusNonce by remember { mutableIntStateOf(0) }
    val flipSpinAnim = remember { Animatable(0f) }

    LaunchedEffect(focusNonce) {
        if (focusTapOffset == null) return@LaunchedEffect
        delay(850L)
        focusTapOffset = null
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching { decodeUprightBitmapFromStream({ context.contentResolver.openInputStream(uri) }, 1440) }.getOrNull()
                }
                if (bmp != null) {
                    editableBitmap = bmp
                } else {
                    statusError = "Could not open that photo"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            context.cacheDir.listFiles { f -> f.name.startsWith("lc_cam_") && f.name.endsWith(".jpg") }
                ?.forEach { runCatching { it.delete() } }
        }
        if (!hasCameraPermission) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed = true
            runCatching { boundProvider?.unbindAll() }
            capturedFile?.let { runCatching { it.delete() } }
            editableBitmap = null
        }
    }

    LaunchedEffect(capturedFile) {
        val f = capturedFile ?: return@LaunchedEffect
        val bmp = withContext(Dispatchers.IO) {
            runCatching { decodeUprightBitmapFromStream({ f.inputStream() }, 1440) }.getOrNull()
        }
        runCatching { f.delete() }
        capturedFile = null
        if (bmp != null) {
            editableBitmap = bmp
        } else {
            statusError = "Could not load captured photo"
        }
    }

    fun triggerLensFlip() {
        useBackCamera = !useBackCamera
        tapFeedback()
        scope.launch {
            flipSpinAnim.snapTo(0f)
            flipSpinAnim.animateTo(180f, tween(280))
            flipSpinAnim.snapTo(0f)
        }
    }

    fun capturePhotoNow() {
        if (isCapturing) return
        isCapturing = true
        statusError = null
        repository.sfx.playShutter()
        repository.haptics.tick()
        scope.launch {
            showShutterFlash = true
            delay(140L)
            showShutterFlash = false
        }
        val tempFile = File(context.cacheDir, "lc_cam_${System.currentTimeMillis()}.jpg")
        val outOpts = ImageCapture.OutputFileOptions.Builder(tempFile).build()
        imageCapture.takePicture(
            outOpts,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isCapturing = false
                    if (isDisposed) {
                        runCatching { tempFile.delete() }
                    } else {
                        capturedFile = tempFile
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturing = false
                    runCatching { tempFile.delete() }
                    statusError = "Capture failed: ${exception.message ?: "try flipping lens"}"
                }
            },
        )
    }

    fun startShutterOrCountdown() {
        if (isCapturing || countdownRemaining > 0) return
        if (timerSeconds <= 0) {
            capturePhotoNow()
            return
        }
        scope.launch {
            for (sec in timerSeconds downTo 1) {
                countdownRemaining = sec
                repository.haptics.tick()
                repository.sfx.playTap()
                delay(1_000L)
                if (isDisposed || editableBitmap != null) {
                    countdownRemaining = 0
                    return@launch
                }
            }
            countdownRemaining = 0
            capturePhotoNow()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0B)),
    ) {
        val editing = editableBitmap
        if (editing != null && !editing.isRecycled) {
            PhotoEditorSurface(
                sourceBitmap = editing,
                initialFilter = activeFilter,
                defaultSendToChat = defaultSendToChat,
                defaultSendToWidget = defaultSendToWidget,
                defaultViewOnce = viewOnce,
                partnerName = profile.partnerName,
                onCancel = {
                    editableBitmap = null
                },
                onConfirmSend = { jpeg, caption, overlayText, filter, toChat, toWidget, vaultScope, isViewOnce ->
                    repository.sendEditedPhoto(
                        renderedJpegBytes = jpeg,
                        scope = vaultScope,
                        caption = caption,
                        overlayText = overlayText,
                        filterId = filter.id,
                        sendToChat = toChat,
                        sendToWidget = toWidget,
                        viewOnce = isViewOnce,
                    )
                    onDone()
                },
            )
        } else if (!hasCameraPermission) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(LoveSpacing.Space300),
            ) {
                LoveIcon(iconRes = LoveIcons.Camera, contentDescription = null, tint = colors.textAccent, size = 48.dp)
                Spacer(modifier = Modifier.height(LoveSpacing.Space200))
                Text(text = "Love Connect Camera", style = LoveTheme.type.heading5, color = Color.White)
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                Text(
                    text = "Allow camera access to snap filtered moments, doodles, and stickers for Chat and your partner's Widget.",
                    style = LoveTheme.type.body5,
                    color = Color(0xFFB8B0B2),
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space200))
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100)) {
                    LoveButton(text = "Back", variant = LoveButtonVariant.Secondary, onClick = onDone)
                    LoveButton(
                        text = "Allow camera",
                        leadingIcon = LoveIcons.Camera,
                        onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                    )
                }
            }
        } else {
            val previewView = remember {
                PreviewView(context).apply {
                    // TextureView mode enables real live GPU RenderEffect / AGSL shaders on the CameraX viewfinder!
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            }

            DisposableEffect(Unit) {
                onDispose { runCatching { boundProvider?.unbindAll() } }
            }

            LaunchedEffect(useBackCamera, flashOn) {
                imageCapture.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                val providerFuture = ProcessCameraProvider.getInstance(context)
                providerFuture.addListener({
                    if (isDisposed || editableBitmap != null) return@addListener
                    runCatching {
                        val provider = providerFuture.get()
                        boundProvider = provider
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val selector = if (useBackCamera) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                        provider.unbindAll()
                        boundCamera = provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                    }.onFailure {
                        statusError = "Camera preview unavailable on this lens"
                    }
                }, ContextCompat.getMainExecutor(context))
            }

            val liveGpuEffect = remember(activeFilter, viewfinderSize) {
                PhotoFilterEngine.composeRenderEffect(
                    activeFilter,
                    viewfinderSize.width.toFloat(),
                    viewfinderSize.height.toFloat(),
                )
            }

            // Live Viewfinder with GPU RenderEffect + Tap-to-Focus Heart Reticle + Double-Tap Flip!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { viewfinderSize = it }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { tapOffset ->
                                focusTapOffset = tapOffset
                                focusNonce++
                                repository.haptics.tick()
                                runCatching {
                                    val point = previewView.meteringPointFactory.createPoint(tapOffset.x, tapOffset.y)
                                    val action = FocusMeteringAction.Builder(point)
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    boundCamera?.cameraControl?.startFocusAndMetering(action)
                                }
                            },
                            onDoubleTap = { triggerLensFlip() },
                        )
                    },
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            renderEffect = liveGpuEffect
                            rotationY = flipSpinAnim.value
                            cameraDistance = 16f * density
                        },
                )

                // Subtle color veil fallback ONLY on pre-API-31 devices where RenderEffect isn't available
                if (liveGpuEffect == null) {
                    val liveTint = PhotoFilterEngine.livePreviewTintOverlay(activeFilter)
                    if (liveTint != Color.Transparent) {
                        Box(modifier = Modifier.fillMaxSize().background(liveTint))
                    }
                }

                // Live Animated Artistic Filter Overlay (Heart Bokeh, Polaroid, VHS REC + scanlines, 35mm leak, Starburst)
                PhotoFilterArtisticOverlay(
                    preset = activeFilter,
                    animated = true,
                    modifier = Modifier.fillMaxSize(),
                )

                // Tap-to-Focus Blooming Heart Reticle
                val focusPt = focusTapOffset
                AnimatedVisibility(
                    visible = focusPt != null,
                    enter = scaleIn(initialScale = 1.45f, animationSpec = spring(Spring.DampingRatioMediumBouncy)) + fadeIn(tween(110)),
                    exit = scaleOut(targetScale = 0.78f, animationSpec = tween(180)) + fadeOut(tween(180)),
                    modifier = if (focusPt != null) {
                        Modifier.offset { IntOffset((focusPt.x - 36.dp.toPx()).roundToInt(), (focusPt.y - 36.dp.toPx()).roundToInt()) }
                    } else Modifier,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(2.dp, colors.actionPrimary.copy(alpha = 0.90f), CircleShape)
                            .background(colors.actionPrimary.copy(alpha = 0.14f)),
                    ) {
                        LoveIcon(LoveIcons.Heart, contentDescription = null, size = 20.dp, tint = Color.White.copy(alpha = 0.92f))
                    }
                }
            }

            // Giant Spring-Bouncing Countdown Digit Overlay (3... 2... 1...)
            AnimatedVisibility(
                visible = countdownRemaining > 0,
                enter = scaleIn(initialScale = 0.45f, animationSpec = spring(Spring.DampingRatioLowBouncy)) + fadeIn(tween(120)),
                exit = scaleOut(targetScale = 1.35f, animationSpec = tween(140)) + fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(124.dp)
                        .clip(CircleShape)
                        .background(Color(0x99141016))
                        .border(2.5.dp, colors.actionPrimary, CircleShape),
                ) {
                    Text(
                        text = countdownRemaining.toString(),
                        color = Color.White,
                        fontSize = 58.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            // Crisp shutter flash pulse
            AnimatedVisibility(
                visible = showShutterFlash,
                enter = fadeIn(tween(50)),
                exit = fadeOut(tween(180)),
            ) {
                Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.72f)))
            }

            // Top Camera Bar: Close | Filter/Mode Pill | Timer + Flash
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space100),
            ) {
                CameraRoundButton(
                    iconRes = LoveIcons.Close,
                    contentDescription = "Close camera",
                    onClick = { tapFeedback(); onDone() },
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(LoveRadius.Full))
                        .background(Color(0x99161416))
                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(LoveRadius.Full))
                        .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space50),
                ) {
                    Text(
                        text = if (defaultSendToWidget && activeFilter == PhotoFilterPreset.NORMAL) "Widget snap · Auto-Vault" else activeFilter.label,
                        style = LoveTheme.type.caption3,
                        color = Color.White,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Countdown Timer Toggle (Off -> 3s -> 5s)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                            .clip(CircleShape)
                            .background(if (timerSeconds > 0) colors.actionPrimary else Color(0xFF1E1B1D).copy(alpha = 0.85f))
                            .border(1.dp, if (timerSeconds > 0) colors.actionPrimary else Color(0xFF3E383B), CircleShape)
                            .clickable {
                                tapFeedback()
                                timerSeconds = when (timerSeconds) {
                                    0 -> 3
                                    3 -> 5
                                    else -> 0
                                }
                            },
                    ) {
                        if (timerSeconds > 0) {
                            Text(
                                text = "${timerSeconds}s",
                                style = LoveTheme.type.caption3,
                                color = colors.textOnAction,
                            )
                        } else {
                            LoveIcon(
                                iconRes = LoveIcons.Clock,
                                contentDescription = "Countdown timer",
                                tint = Color.White,
                                size = 19.dp,
                            )
                        }
                    }
                    CameraRoundButton(
                        iconRes = LoveIcons.Lightning,
                        contentDescription = if (flashOn) "Flash on" else "Flash off",
                        active = flashOn,
                        onClick = { flashOn = !flashOn; tapFeedback() },
                    )
                }
            }

            if (statusError != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(LoveRadius.R16))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(LoveSpacing.Space200),
                ) {
                    Text(text = statusError!!, style = LoveTheme.type.body5, color = Color.White)
                }
            }

            // Bottom Live Filter Strip + Animated Shutter Controls
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space100),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = LoveSpacing.Space200),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = LoveSpacing.Space200),
                ) {
                    PhotoFilterPreset.entries.forEach { preset ->
                        val active = preset == activeFilter
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(LoveRadius.Full))
                                .background(if (active) colors.actionPrimary else Color(0xB3161416))
                                .border(1.dp, if (active) colors.actionPrimary else Color(0x44FFFFFF), RoundedCornerShape(LoveRadius.Full))
                                .clickable {
                                    tapFeedback()
                                    activeFilter = preset
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = preset.label,
                                style = LoveTheme.type.caption4,
                                color = if (active) colors.textOnAction else Color.White,
                            )
                        }
                    }
                }

                val shutterScale by animateFloatAsState(
                    targetValue = if (isCapturing || countdownRemaining > 0) 0.88f else 1f,
                    animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                    label = "shutter_scale",
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LoveSpacing.Space200),
                ) {
                    CameraRoundButton(
                        iconRes = LoveIcons.Images,
                        contentDescription = "Pick photo to edit",
                        onClick = {
                            tapFeedback()
                            galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(78.dp)
                            .graphicsLayer { scaleX = shutterScale; scaleY = shutterScale }
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .clickable(enabled = !isCapturing && countdownRemaining == 0) {
                                startShutterOrCountdown()
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(colors.actionPrimary),
                        )
                    }

                    CameraRoundButton(
                        iconRes = LoveIcons.CameraRotate,
                        contentDescription = "Flip camera lens",
                        onClick = { triggerLensFlip() },
                    )
                }
            }
        }
    }
}

internal fun decodeUprightBitmapFromStream(openStream: () -> java.io.InputStream?, maxDim: Int): Bitmap? {
    val orientation = runCatching {
        openStream()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val opened = openStream()?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: false
    if (!opened || bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    val srcMax = maxOf(bounds.outWidth, bounds.outHeight)
    while (srcMax / (sample * 2) >= maxDim) {
        sample *= 2
    }
    val decoded = openStream()?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null

    val matrix = Matrix()
    val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
    if (scale < 1f) matrix.postScale(scale, scale)
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
    }
    return if (!matrix.isIdentity) {
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
            if (it !== decoded) decoded.recycle()
        }
    } else decoded
}

@Composable
private fun CameraRoundButton(
    iconRes: Int,
    contentDescription: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
            .clip(CircleShape)
            .background(if (active) colors.actionPrimary else Color(0xFF1E1B1D).copy(alpha = 0.85f))
            .border(1.dp, if (active) colors.actionPrimary else Color(0xFF3E383B), CircleShape)
            .clickable { onClick() },
    ) {
        LoveIcon(
            iconRes = iconRes,
            contentDescription = contentDescription,
            tint = if (active) colors.textOnAction else Color.White,
            size = 20.dp,
        )
    }
}

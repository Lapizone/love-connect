package com.loveconnect.app.feature.call

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.model.ActiveCallState
import com.loveconnect.core.common.model.CallStatus
import com.loveconnect.core.common.model.CallType
import com.loveconnect.core.common.model.PokePattern
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

@Composable
fun CallOverlayHost(
    repository: LoveRepository,
    isInSystemPip: Boolean,
    onEnterSystemPip: () -> Unit,
) {
    val callState by repository.callState.collectAsStateWithLifecycle()
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = com.loveconnect.core.database.prefs.CoupleProfilePrefs())
    val context = LocalContext.current

    var pendingAutoAccept by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        repository.callManager.onPermissionsUpdated()
        if (pendingAutoAccept) {
            pendingAutoAccept = false
            repository.acceptIncomingCall()
        }
    }

    // Ensure audio (and camera for video) permissions are requested cleanly on active call
    LaunchedEffect(callState.status, callState.callType) {
        if (callState.status == CallStatus.RINGING_OUTGOING || callState.status == CallStatus.RINGING_INCOMING) {
            val needed = buildList {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    add(Manifest.permission.RECORD_AUDIO)
                }
                if (callState.callType == CallType.VIDEO &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.CAMERA)
                }
            }
            if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
        }
    }

    if (callState.status == CallStatus.IDLE) return

    var partnerAvatarBmp by remember(profile.partnerAvatarPath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(profile.partnerAvatarPath) {
        partnerAvatarBmp = if (profile.partnerAvatarPath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(profile.partnerAvatarPath)
                    if (f.exists() && f.length() > 0L) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
                }.getOrNull()
            }
        } else null
    }

    // Android System Picture-in-Picture mode: TextureView + identity-checked detach prevents black screens
    if (isInSystemPip) {
        if (callState.status == CallStatus.ENDED) {
            LaunchedEffect(Unit) { repository.callManager.dismissCallEnded() }
            return
        }
        SystemCallPipSurface(
            repository = repository,
            state = callState,
            partnerName = profile.partnerName,
            partnerAvatarBmp = partnerAvatarBmp,
        )
        return
    }

    if (callState.status == CallStatus.ENDED) {
        LaunchedEffect(callState.endedSummary) {
            delay(30_000L)
            repository.callManager.dismissCallEnded()
        }
        CallEndedSummaryScreen(
            state = callState,
            partnerName = profile.partnerName,
            partnerAvatarBmp = partnerAvatarBmp,
            onCallBack = {
                val type = callState.endedSummary?.callType ?: callState.callType
                repository.callManager.dismissCallEnded()
                repository.startCall(type)
            },
            onClose = { repository.callManager.dismissCallEnded() },
        )
        return
    }

    // Draggable In-App Floating PiP so the user can navigate Us, Chat, Atlas, Space, etc. while staying on call
    if (callState.isMinimizedPip && callState.status != CallStatus.RINGING_INCOMING) {
        FloatingInAppCallPip(
            repository = repository,
            state = callState,
            partnerName = profile.partnerName,
            partnerAvatarBmp = partnerAvatarBmp,
            onExpand = { repository.callManager.setMinimizedPip(false) },
            onToggleMute = { repository.callManager.toggleMute() },
            onEnd = { repository.endOrDeclineCall() },
        )
        return
    }

    if (callState.isSleepMode) {
        SleepCallBedsideScreen(
            state = callState,
            partnerName = profile.partnerName,
            onWake = { repository.callManager.toggleSleepMode() },
            onToggleMute = { repository.callManager.toggleMute() },
            onEnd = { repository.endOrDeclineCall() },
        )
        return
    }

    FullScreenCallSurface(
        repository = repository,
        state = callState,
        partnerName = profile.partnerName,
        partnerAvatarBmp = partnerAvatarBmp,
        onEnterSystemPip = onEnterSystemPip,
        onAcceptWithPermissions = {
            val needed = buildList {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    add(Manifest.permission.RECORD_AUDIO)
                }
                if (callState.callType == CallType.VIDEO &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.CAMERA)
                }
            }
            if (needed.isEmpty()) {
                repository.acceptIncomingCall()
            } else {
                pendingAutoAccept = true
                permLauncher.launch(needed.toTypedArray())
            }
        },
    )
}

@Composable
private fun SystemCallPipSurface(
    repository: LoveRepository,
    state: ActiveCallState,
    partnerName: String,
    partnerAvatarBmp: ImageBitmap?,
) {
    val colors = LoveTheme.colors
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.status, state.startedAtEpochMs) {
        while (state.status == CallStatus.CONNECTED) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val durationLabel = remember(nowMs, state.startedAtEpochMs, state.status) {
        if (state.status != CallStatus.CONNECTED || state.startedAtEpochMs == 0L) {
            state.statusNote.ifBlank { "Live" }
        } else {
            val sec = ((nowMs - state.startedAtEpochMs) / 1000L).coerceAtLeast(0L)
            "%02d:%02d".format(sec / 60, sec % 60)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF100E10)),
    ) {
        // Fallback partner badge behind video (visible while first frame arrives or for voice calls)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.surfacePrimary)
                    .border(1.5.dp, colors.actionPrimary, CircleShape),
            ) {
                if (partnerAvatarBmp != null) {
                    Image(
                        bitmap = partnerAvatarBmp,
                        contentDescription = partnerName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = partnerName.take(1).uppercase(),
                        style = LoveTheme.type.title2,
                        color = colors.textPrimary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = partnerName,
                style = LoveTheme.type.caption2,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = durationLabel,
                style = LoveTheme.type.monoCaption,
                color = colors.success,
                maxLines = 1,
            )
        }

        // Live remote video TextureView on top when video call
        if (state.callType == CallType.VIDEO) {
            WebRtcTextureVideoView(
                rendererName = "sys_pip_remote",
                eglContext = repository.callManager.sharedEglContext(),
                mirror = false,
                onAttach = { repository.callManager.attachRemoteRenderer(it) },
                onDetach = { sink, onDone -> repository.callManager.detachRemoteRenderer(sink, onDone) },
                modifier = Modifier.fillMaxSize(),
            )
            // Subtle bottom name + timer scrim inside System PiP
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                        ),
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.success),
                )
                Text(
                    text = "$partnerName · $durationLabel",
                    style = LoveTheme.type.caption5,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FullScreenCallSurface(
    repository: LoveRepository,
    state: ActiveCallState,
    partnerName: String,
    partnerAvatarBmp: ImageBitmap?,
    onEnterSystemPip: () -> Unit,
    onAcceptWithPermissions: () -> Unit,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var heartbeatFlash by remember { mutableStateOf(false) }
    var hasRemoteVideoFrame by remember(state.callId) { mutableStateOf(false) }

    LaunchedEffect(state.status, state.startedAtEpochMs) {
        while (state.status == CallStatus.CONNECTED) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val durationLabel = remember(nowMs, state.startedAtEpochMs, state.status) {
        if (state.status != CallStatus.CONNECTED || state.startedAtEpochMs == 0L) {
            state.statusNote.ifBlank { "Connecting..." }
        } else {
            val sec = ((nowMs - state.startedAtEpochMs) / 1000L).coerceAtLeast(0L)
            "%02d:%02d".format(sec / 60, sec % 60)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
        label = "pulse_r",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0D0E)),
    ) {
        // Remote WebRTC Video Renderer (TextureView -> clean HWUI scaling + smooth System/In-App PiP handoff)
        if (state.callType == CallType.VIDEO && state.status == CallStatus.CONNECTED) {
            WebRtcTextureVideoView(
                rendererName = "full_remote",
                eglContext = repository.callManager.sharedEglContext(),
                mirror = false,
                onAttach = { repository.callManager.attachRemoteRenderer(it) },
                onDetach = { sink, onDone -> repository.callManager.detachRemoteRenderer(sink, onDone) },
                onFirstFrameRendered = { hasRemoteVideoFrame = true },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top Bar: Call Type pill + In-App PiP + Android System Pop-Out + Sleep Call
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = LoveSpacing.Space200, vertical = if (isLandscape) LoveSpacing.Space100 else LoveSpacing.Space200),
        ) {
            LoveStatusPill(
                label = if (state.callType == CallType.VIDEO) "Video call" else "Voice call",
                iconRes = if (state.callType == CallType.VIDEO) LoveIcons.Video else LoveIcons.Phone,
                tone = colors.success,
            )
            if (state.status != CallStatus.RINGING_INCOMING) {
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                    CallTopActionPill(
                        iconRes = LoveIcons.Minimize,
                        label = "In-app",
                        contentDescription = "Minimize call inside Love Connect",
                        onClick = { repository.callManager.setMinimizedPip(true) },
                    )
                    if (state.callType == CallType.VIDEO || state.status == CallStatus.CONNECTED) {
                        CallTopActionPill(
                            iconRes = LoveIcons.NavigationArrow,
                            label = "PiP",
                            contentDescription = "Pop out into Android Picture-in-Picture",
                            onClick = { onEnterSystemPip() },
                        )
                    }
                    CallTopIconButton(
                        iconRes = LoveIcons.Moon,
                        contentDescription = "Sleep call mode",
                        onClick = { repository.callManager.toggleSleepMode() },
                    )
                }
            }
        }

        // Center Partner Presence Emblem (for Voice calls, Ringing, or while Video first frame arrives)
        if (state.callType == CallType.VOICE || state.status != CallStatus.CONNECTED || !hasRemoteVideoFrame) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center),
            ) {
                val outerSize = if (isLandscape) 120.dp else 168.dp
                val avatarSize = if (isLandscape) 80.dp else 104.dp
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(outerSize)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val base = size.minDimension / 2f
                        drawCircle(
                            color = colors.actionPrimary.copy(alpha = 0.22f),
                            radius = base * pulseRadius,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                        drawCircle(
                            color = colors.actionPrimary.copy(alpha = 0.12f),
                            radius = base * (pulseRadius * 0.84f),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(avatarSize)
                            .clip(CircleShape)
                            .background(colors.surfacePrimary)
                            .border(2.dp, colors.actionPrimary, CircleShape),
                    ) {
                        if (partnerAvatarBmp != null) {
                            Image(
                                bitmap = partnerAvatarBmp,
                                contentDescription = partnerName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = partnerName.take(1).uppercase(),
                                style = LoveTheme.type.heading3,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(if (isLandscape) LoveSpacing.Space75 else LoveSpacing.Space200))
                Text(
                    text = partnerName,
                    style = LoveTheme.type.heading4,
                    color = Color.White,
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space50))
                Text(
                    text = durationLabel,
                    style = LoveTheme.type.monoBody,
                    color = Color(0xFFD8D0D2),
                )
                if (heartbeatFlash) {
                    Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                    LoveStatusPill(
                        label = "Heartbeat pulse sent",
                        iconRes = LoveIcons.Heart,
                        tone = colors.textAccent,
                    )
                }
            }
        }

        // Local Self-Preview Camera Frame (TextureView clipped natively by Compose RoundedCornerShape -> ZERO sharp corner overflow!)
        if (state.callType == CallType.VIDEO && state.isVideoEnabled && state.status != CallStatus.RINGING_INCOMING) {
            val previewShape = RoundedCornerShape(LoveRadius.R16)
            val previewW = if (isLandscape) 152.dp else 114.dp
            val previewH = if (isLandscape) 100.dp else 158.dp
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = if (isLandscape) 64.dp else 84.dp, end = LoveSpacing.Space200)
                    .size(width = previewW, height = previewH)
                    .shadow(10.dp, previewShape)
                    .clip(previewShape)
                    .background(Color(0xFF1D1A1C))
                    .border(2.dp, colors.borderAction, previewShape),
            ) {
                WebRtcTextureVideoView(
                    rendererName = "full_local",
                    eglContext = repository.callManager.sharedEglContext(),
                    mirror = state.isFrontCamera,
                    onAttach = { repository.callManager.attachLocalRenderer(it) },
                    onDetach = { sink, onDone -> repository.callManager.detachLocalRenderer(sink, onDone) },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(previewShape),
                )
                // Crisp inner frame highlight so rounded border always reads cleanly over bright lighting
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(2.dp, colors.borderAction, previewShape),
                )
            }
        }

        // Bottom Controls Dock
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    horizontal = LoveSpacing.Space200,
                    vertical = if (isLandscape) LoveSpacing.Space100 else LoveSpacing.Space300,
                ),
        ) {
            if (state.callType == CallType.VIDEO && state.status == CallStatus.CONNECTED) {
                Text(
                    text = "$partnerName · $durationLabel",
                    style = LoveTheme.type.monoCaption,
                    color = Color(0xFFEAE4E6),
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space75))
            }

            if (state.status == CallStatus.RINGING_INCOMING) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LoveButton(
                        text = "Decline",
                        leadingIcon = LoveIcons.PhoneDisconnect,
                        variant = LoveButtonVariant.Danger,
                        onClick = { repository.endOrDeclineCall() },
                        modifier = Modifier.weight(1f),
                    )
                    LoveButton(
                        text = if (state.callType == CallType.VIDEO) "Accept video" else "Accept call",
                        leadingIcon = if (state.callType == CallType.VIDEO) LoveIcons.Video else LoveIcons.Phone,
                        variant = LoveButtonVariant.Primary,
                        onClick = onAcceptWithPermissions,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(LoveRadius.R24))
                        .background(Color(0xFF1B191B).copy(alpha = 0.94f))
                        .border(1.dp, Color(0xFF332D30), RoundedCornerShape(LoveRadius.R24))
                        .padding(vertical = LoveSpacing.Space100, horizontal = LoveSpacing.Space75),
                ) {
                    CallControlCircle(
                        iconRes = if (state.isMuted) LoveIcons.MicrophoneSlash else LoveIcons.Microphone,
                        label = if (state.isMuted) "Unmute" else "Mute",
                        active = state.isMuted,
                        onClick = { repository.callManager.toggleMute() },
                    )
                    if (state.callType == CallType.VIDEO) {
                        CallControlCircle(
                            iconRes = if (state.isVideoEnabled) LoveIcons.Video else LoveIcons.VideoSlash,
                            label = if (state.isVideoEnabled) "Cam" else "Off",
                            active = !state.isVideoEnabled,
                            onClick = { repository.callManager.toggleVideo() },
                        )
                        CallControlCircle(
                            iconRes = LoveIcons.CameraRotate,
                            label = "Flip",
                            active = false,
                            onClick = { repository.callManager.flipCamera() },
                        )
                    } else {
                        CallControlCircle(
                            iconRes = LoveIcons.SpeakerHigh,
                            label = "Speaker",
                            active = state.isSpeakerOn,
                            onClick = { repository.callManager.toggleSpeaker() },
                        )
                    }
                    CallControlCircle(
                        iconRes = LoveIcons.Heart,
                        label = "Pulse",
                        active = heartbeatFlash,
                        onClick = {
                            scope.launch {
                                heartbeatFlash = true
                                repository.sendPoke(PokePattern.HEARTBEAT, "Heartbeat during our call")
                                delay(1600L)
                                heartbeatFlash = false
                            }
                        },
                    )
                    CallControlCircle(
                        iconRes = LoveIcons.PhoneDisconnect,
                        label = "End",
                        active = false,
                        isDestructive = true,
                        onClick = { repository.endOrDeclineCall() },
                    )
                }
            }
        }
    }
}

/**
 * Draggable Floating In-App Picture-in-Picture Call Window.
 * Leaves the entire app interactive underneath so both partners can browse Us, Chat, Atlas,
 * Calendar, Vault, or Games while keeping the live video/voice call visible on top.
 */
@Composable
private fun FloatingInAppCallPip(
    repository: LoveRepository,
    state: ActiveCallState,
    partnerName: String,
    partnerAvatarBmp: ImageBitmap?,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onEnd: () -> Unit,
) {
    val colors = LoveTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val isVideo = state.callType == CallType.VIDEO

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.status, state.startedAtEpochMs) {
        while (state.status == CallStatus.CONNECTED) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val durationLabel = remember(nowMs, state.startedAtEpochMs, state.status) {
        if (state.status != CallStatus.CONNECTED || state.startedAtEpochMs == 0L) {
            "Live"
        } else {
            val sec = ((nowMs - state.startedAtEpochMs) / 1000L).coerceAtLeast(0L)
            "%02d:%02d".format(sec / 60, sec % 60)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val cardWidthDp = if (isVideo) 142.dp else 232.dp
        val cardHeightDp = if (isVideo) 202.dp else 68.dp
        val marginPx = with(density) { 14.dp.toPx() }
        val maxX = with(density) { (maxWidth - cardWidthDp).toPx() }.coerceAtLeast(marginPx)
        val clampedMaxX = (maxX - marginPx).coerceAtLeast(marginPx)
        val maxY = with(density) { (maxHeight - cardHeightDp - 84.dp).toPx() }.coerceAtLeast(marginPx)

        val offsetX = remember { Animatable(clampedMaxX) }
        val offsetY = remember { Animatable(with(density) { 64.dp.toPx() }.coerceIn(marginPx, maxY)) }

        LaunchedEffect(clampedMaxX, maxY) {
            offsetX.snapTo(offsetX.value.coerceIn(marginPx, clampedMaxX))
            offsetY.snapTo(offsetY.value.coerceIn(marginPx, maxY))
        }

        val shape = RoundedCornerShape(LoveRadius.R16)

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                .size(width = cardWidthDp, height = cardHeightDp)
                .shadow(14.dp, shape)
                .clip(shape)
                .background(Color(0xFF151315))
                .border(1.5.dp, colors.actionPrimary, shape)
                .pointerInput(clampedMaxX, maxY) {
                    detectDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val midX = (marginPx + clampedMaxX) / 2f
                                val snapX = if (offsetX.value < midX) marginPx else clampedMaxX
                                offsetX.animateTo(
                                    snapX,
                                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                                )
                            }
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            offsetX.snapTo((offsetX.value + dragAmount.x).coerceIn(marginPx, clampedMaxX))
                            offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(marginPx, maxY))
                        }
                    }
                }
                .clickable { onExpand() },
        ) {
            if (isVideo) {
                // Fallback partner emblem beneath live video
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(colors.surfacePrimary)
                            .border(1.5.dp, colors.actionPrimary, CircleShape),
                    ) {
                        if (partnerAvatarBmp != null) {
                            Image(
                                bitmap = partnerAvatarBmp,
                                contentDescription = partnerName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = partnerName.take(1).uppercase(),
                                style = LoveTheme.type.title2,
                                color = colors.textPrimary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = partnerName,
                        style = LoveTheme.type.caption4,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Live Remote WebRTC TextureView inside the rounded In-App PiP card
                if (state.status == CallStatus.CONNECTED) {
                    WebRtcTextureVideoView(
                        rendererName = "inapp_pip_remote",
                        eglContext = repository.callManager.sharedEglContext(),
                        mirror = false,
                        onAttach = { repository.callManager.attachRemoteRenderer(it) },
                        onDetach = { sink, onDone -> repository.callManager.detachRemoteRenderer(sink, onDone) },
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(shape),
                    )
                }

                // Top status strip
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                            ),
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colors.success),
                        )
                        Text(
                            text = durationLabel,
                            style = LoveTheme.type.monoCaption,
                            color = Color.White,
                        )
                    }
                    Text(
                        text = "Tap",
                        style = LoveTheme.type.caption5,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }

                // Bottom quick Mute + End controls inside the PiP window
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)),
                            ),
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (state.isMuted) colors.actionPrimary else Color(0xFF2A2528).copy(alpha = 0.92f))
                            .clickable { onToggleMute() },
                    ) {
                        LoveIcon(
                            iconRes = if (state.isMuted) LoveIcons.MicrophoneSlash else LoveIcons.Microphone,
                            contentDescription = "Mute",
                            tint = if (state.isMuted) colors.textOnAction else Color.White,
                            size = 16.dp,
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.error)
                            .clickable { onEnd() },
                    ) {
                        LoveIcon(
                            iconRes = LoveIcons.PhoneDisconnect,
                            contentDescription = "End call",
                            tint = Color.White,
                            size = 16.dp,
                        )
                    }
                }
            } else {
                // Sleek floating voice call pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.surfacePrimary)
                                .border(1.5.dp, colors.success, CircleShape),
                        ) {
                            if (partnerAvatarBmp != null) {
                                Image(
                                    bitmap = partnerAvatarBmp,
                                    contentDescription = partnerName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                LoveIcon(
                                    iconRes = LoveIcons.Phone,
                                    contentDescription = null,
                                    tint = colors.success,
                                    size = 18.dp,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = partnerName,
                                style = LoveTheme.type.title4,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$durationLabel · Tap",
                                style = LoveTheme.type.caption5,
                                color = colors.success,
                                maxLines = 1,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (state.isMuted) colors.actionPrimary else Color(0xFF2A2528))
                                .clickable { onToggleMute() },
                        ) {
                            LoveIcon(
                                iconRes = if (state.isMuted) LoveIcons.MicrophoneSlash else LoveIcons.Microphone,
                                contentDescription = "Toggle mute",
                                tint = if (state.isMuted) colors.textOnAction else Color.White,
                                size = 16.dp,
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.error)
                                .clickable { onEnd() },
                        ) {
                            LoveIcon(
                                iconRes = LoveIcons.PhoneDisconnect,
                                contentDescription = "End call",
                                tint = Color.White,
                                size = 16.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepCallBedsideScreen(
    state: ActiveCallState,
    partnerName: String,
    onWake: () -> Unit,
    onToggleMute: () -> Unit,
    onEnd: () -> Unit,
) {
    val use24Hour = LocalUse24HourTime.current
    var clockStr by remember { mutableStateOf("") }
    LaunchedEffect(use24Hour) {
        while (true) {
            clockStr = LoveTimeFormatter.formatEpochTime(System.currentTimeMillis(), use24Hour)
            delay(15_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { onWake() }
            .padding(LoveSpacing.Space300),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center),
        ) {
            Text(
                text = clockStr,
                style = LoveTheme.type.monoHero,
                color = Color(0xFF524A4D),
            )
            Spacer(modifier = Modifier.height(LoveSpacing.Space100))
            Text(
                text = "Sleep call with $partnerName · ${if (state.isMuted) "Mic muted" else "Mic live"}",
                style = LoveTheme.type.caption2,
                color = Color(0xFF423B3E),
            )
            Spacer(modifier = Modifier.height(LoveSpacing.Space75))
            Text(
                text = "Tap anywhere to wake screen",
                style = LoveTheme.type.caption5,
                color = Color(0xFF312C2E),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        ) {
            CallTopIconButton(
                iconRes = if (state.isMuted) LoveIcons.MicrophoneSlash else LoveIcons.Microphone,
                contentDescription = "Toggle mute",
                onClick = onToggleMute,
            )
            CallTopIconButton(
                iconRes = LoveIcons.PhoneDisconnect,
                contentDescription = "End sleep call",
                onClick = onEnd,
            )
        }
    }
}

@Composable
private fun CallTopActionPill(
    iconRes: Int,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(LoveRadius.R12))
            .background(Color(0xFF1F1C1E).copy(alpha = 0.92f))
            .border(1.dp, Color(0xFF383235), RoundedCornerShape(LoveRadius.R12))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        LoveIcon(iconRes = iconRes, contentDescription = contentDescription, tint = Color.White, size = 16.dp)
        Text(text = label, style = LoveTheme.type.caption4, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun CallTopIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
            .clip(RoundedCornerShape(LoveRadius.R12))
            .background(Color(0xFF1F1C1E).copy(alpha = 0.92f))
            .border(1.dp, Color(0xFF383235), RoundedCornerShape(LoveRadius.R12))
            .clickable { onClick() },
    ) {
        LoveIcon(iconRes = iconRes, contentDescription = contentDescription, tint = Color.White, size = 18.dp)
    }
}

@Composable
private fun CallControlCircle(
    iconRes: Int,
    label: String,
    active: Boolean,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LoveTheme.colors
    val bg = when {
        isDestructive -> colors.error
        active -> colors.actionPrimary
        else -> Color(0xFF282426)
    }
    val fg = when {
        isDestructive -> Color.White
        active -> colors.textOnAction
        else -> Color.White
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(bg)
                .clickable { onClick() },
        ) {
            LoveIcon(iconRes = iconRes, contentDescription = label, tint = fg, size = 22.dp)
        }
        Spacer(modifier = Modifier.height(LoveSpacing.Space25))
        Text(text = label, style = LoveTheme.type.caption5, color = Color(0xFFC9C0C3))
    }
}

@Composable
private fun CallEndedSummaryScreen(
    state: ActiveCallState,
    partnerName: String,
    partnerAvatarBmp: ImageBitmap?,
    onCallBack: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LoveTheme.colors
    val summary = state.endedSummary
    val callType = summary?.callType ?: state.callType
    val durationSec = summary?.durationSec ?: 0L
    val subtitle = if (durationSec > 0L) {
        "${summary?.reason ?: "Call ended"} · %02d:%02d".format(durationSec / 60, durationSec % 60)
    } else {
        summary?.reason ?: "Call ended"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0D0E))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(LoveSpacing.Space300),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape)
                    .background(colors.surfacePrimary)
                    .border(2.5.dp, colors.actionPrimary, CircleShape),
            ) {
                if (partnerAvatarBmp != null) {
                    Image(
                        bitmap = partnerAvatarBmp,
                        contentDescription = partnerName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = partnerName.take(1).uppercase(),
                        style = LoveTheme.type.heading2,
                        color = colors.textPrimary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(LoveSpacing.Space200))
            Text(
                text = partnerName,
                style = LoveTheme.type.heading4,
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(LoveSpacing.Space50))
            Text(
                text = subtitle,
                style = LoveTheme.type.monoBody,
                color = Color(0xFFD0C7CA),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(bottom = LoveSpacing.Space200),
        ) {
            LoveButton(
                text = "Close",
                leadingIcon = LoveIcons.Close,
                variant = LoveButtonVariant.Secondary,
                onClick = onClose,
                modifier = Modifier.weight(1f),
            )
            LoveButton(
                text = "Call back",
                leadingIcon = if (callType == CallType.VIDEO) LoveIcons.Video else LoveIcons.Phone,
                variant = LoveButtonVariant.Primary,
                onClick = onCallBack,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Hardware-accelerated TextureView backed by WebRTC's EglRenderer.
 * Unlike SurfaceViewRenderer (which uses a separate SurfaceFlinger overlay plane that ignores
 * rounded outline clipping and goes black during PiP transitions), TextureView renders directly
 * into HWUI so rounded corners, draggable In-App PiP, and Android System PiP composite cleanly.
 */
@Composable
private fun WebRtcTextureVideoView(
    rendererName: String,
    eglContext: EglBase.Context,
    mirror: Boolean,
    onAttach: (VideoSink) -> Unit,
    onDetach: (VideoSink, () -> Unit) -> Unit,
    onFirstFrameRendered: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val initialized = remember(rendererName, eglContext) { AtomicBoolean(false) }
    val released = remember(rendererName, eglContext) { AtomicBoolean(false) }
    val firstFrameSeen = remember(rendererName, eglContext) { AtomicBoolean(false) }
    val latestOnFirstFrame by rememberUpdatedState(onFirstFrameRendered)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val eglRenderer = remember(rendererName, eglContext) { EglRenderer(rendererName) }
    val frameSink = remember(eglRenderer) {
        VideoSink { frame: VideoFrame ->
            if (firstFrameSeen.compareAndSet(false, true)) {
                mainHandler.post { latestOnFirstFrame() }
            }
            eglRenderer.onFrame(frame)
        }
    }
    var pendingSurface by remember(rendererName, eglContext) { mutableStateOf<Triple<SurfaceTexture, Int, Int>?>(null) }

    DisposableEffect(eglRenderer) {
        if (initialized.compareAndSet(false, true) && !released.get()) {
            runCatching {
                eglRenderer.init(eglContext, EglBase.CONFIG_PLAIN, GlRectDrawer())
                eglRenderer.setMirror(mirror)
                pendingSurface?.let { (st, w, h) ->
                    eglRenderer.createEglSurface(st)
                    if (w > 0 && h > 0) eglRenderer.setLayoutAspectRatio(w.toFloat() / h.toFloat())
                }
            }
            onAttach(frameSink)
        }
        onDispose {
            pendingSurface = null
            if (released.compareAndSet(false, true)) {
                onDetach(frameSink) {
                    if (initialized.get()) {
                        runCatching { eglRenderer.release() }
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
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        if (released.get()) return
                        pendingSurface = Triple(surface, width, height)
                        if (initialized.get()) {
                            runCatching {
                                eglRenderer.createEglSurface(surface)
                                if (width > 0 && height > 0) {
                                    eglRenderer.setLayoutAspectRatio(width.toFloat() / height.toFloat())
                                }
                            }
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                        if (released.get()) return
                        pendingSurface = Triple(surface, width, height)
                        if (initialized.get() && width > 0 && height > 0) {
                            runCatching { eglRenderer.setLayoutAspectRatio(width.toFloat() / height.toFloat()) }
                        }
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        pendingSurface = null
                        if (initialized.get() && !released.get()) {
                            val latch = CountDownLatch(1)
                            runCatching {
                                eglRenderer.releaseEglSurface { latch.countDown() }
                                latch.await(300L, TimeUnit.MILLISECONDS)
                            }
                        }
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
                if (!released.get() && isAvailable && surfaceTexture != null) {
                    val st = surfaceTexture!!
                    pendingSurface = Triple(st, width, height)
                    if (initialized.get()) {
                        runCatching {
                            eglRenderer.createEglSurface(st)
                            if (width > 0 && height > 0) {
                                eglRenderer.setLayoutAspectRatio(width.toFloat() / height.toFloat())
                            }
                        }
                    }
                }
            }
        },
        update = { view ->
            if (initialized.get() && !released.get()) {
                runCatching {
                    eglRenderer.setMirror(mirror)
                    if (view.width > 0 && view.height > 0) {
                        eglRenderer.setLayoutAspectRatio(view.width.toFloat() / view.height.toFloat())
                    }
                }
            }
        },
        modifier = modifier,
    )
}

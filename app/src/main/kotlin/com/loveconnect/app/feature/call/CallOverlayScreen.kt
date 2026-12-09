package com.loveconnect.app.feature.call

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.model.ActiveCallState
import com.loveconnect.core.common.model.CallStatus
import com.loveconnect.core.common.model.CallType
import com.loveconnect.core.common.model.PokePattern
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
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import java.io.File
import com.loveconnect.core.common.time.LoveTimeFormatter
import com.loveconnect.core.designsystem.components.LocalUse24HourTime
import java.util.Date
import java.util.Locale

@Composable
fun CallOverlayHost(
    repository: LoveRepository,
    isInSystemPip: Boolean,
    onEnterSystemPip: () -> Unit,
) {
    val callState by repository.callState.collectAsStateWithLifecycle()
    val profile by repository.profileFlow.collectAsStateWithLifecycle(initialValue = com.loveconnect.core.database.prefs.CoupleProfilePrefs())
    val context = LocalContext.current

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        repository.callManager.onPermissionsUpdated()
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

    // In Android System PiP mode, render ONLY the live remote video cleanly without overlapping banner chrome
    if (isInSystemPip) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E0D0E)),
        ) {
            if (callState.callType == CallType.VIDEO) {
                WebRtcSurfaceView(
                    eglContext = repository.callManager.sharedEglContext(),
                    mirror = false,
                    zOrderMediaOverlay = false,
                    onAttach = { repository.callManager.attachRemoteRenderer(it) },
                    onDetach = { repository.callManager.attachRemoteRenderer(null) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = profile.partnerName,
                    style = LoveTheme.type.title3,
                    color = Color.White,
                )
            }
        }
        return
    }

    if (callState.isMinimizedPip && callState.status != CallStatus.RINGING_INCOMING) {
        MinimizedCallPipBanner(
            state = callState,
            partnerName = profile.partnerName,
            onExpand = { repository.callManager.setMinimizedPip(false) },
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
        partnerAvatarPath = profile.partnerAvatarPath,
        onEnterSystemPip = onEnterSystemPip,
    )
}

@Composable
private fun FullScreenCallSurface(
    repository: LoveRepository,
    state: ActiveCallState,
    partnerName: String,
    partnerAvatarPath: String,
    onEnterSystemPip: () -> Unit,
) {
    val colors = LoveTheme.colors
    val scope = rememberCoroutineScope()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var heartbeatFlash by remember { mutableStateOf(false) }
    var partnerAvatarBmp by remember(partnerAvatarPath) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(partnerAvatarPath) {
        partnerAvatarBmp = if (partnerAvatarPath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(partnerAvatarPath)
                    if (f.exists() && f.length() > 0L) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
                }.getOrNull()
            }
        } else null
    }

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
        // Remote WebRTC Video Renderer (when in Video call and connected)
        if (state.callType == CallType.VIDEO && state.status == CallStatus.CONNECTED) {
            WebRtcSurfaceView(
                eglContext = repository.callManager.sharedEglContext(),
                mirror = false,
                onAttach = { repository.callManager.attachRemoteRenderer(it) },
                onDetach = { repository.callManager.attachRemoteRenderer(null) },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top Bar: Call Type pill + Minimize PiP + Sleep Call toggle
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space200),
        ) {
            LoveStatusPill(
                label = if (state.callType == CallType.VIDEO) "Video call" else "Voice call",
                iconRes = if (state.callType == CallType.VIDEO) LoveIcons.Video else LoveIcons.Phone,
                tone = colors.success,
            )
            if (state.status != CallStatus.RINGING_INCOMING) {
                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                    CallTopIconButton(
                        iconRes = LoveIcons.Moon,
                        contentDescription = "Sleep call mode",
                        onClick = { repository.callManager.toggleSleepMode() },
                    )
                    CallTopIconButton(
                        iconRes = LoveIcons.Minimize,
                        contentDescription = "Minimize to PiP",
                        onClick = {
                            if (state.callType == CallType.VIDEO && state.status == CallStatus.CONNECTED) {
                                onEnterSystemPip()
                            } else {
                                repository.callManager.setMinimizedPip(true)
                            }
                        },
                    )
                }
            }
        }

        // Center Partner Presence Emblem (for Voice calls, Ringing, or while Video connects)
        if (state.callType == CallType.VOICE || state.status != CallStatus.CONNECTED) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(168.dp)) {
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
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(colors.surfacePrimary)
                            .border(2.dp, colors.actionPrimary, CircleShape),
                    ) {
                        if (partnerAvatarBmp != null) {
                            Image(
                                bitmap = partnerAvatarBmp!!,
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
                Spacer(modifier = Modifier.height(LoveSpacing.Space200))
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

        // Local Self-Preview PiP (in Video Calls when camera enabled — hardware-clipped inside rounded border!)
        if (state.callType == CallType.VIDEO && state.isVideoEnabled && state.status != CallStatus.RINGING_INCOMING) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 84.dp, end = LoveSpacing.Space200)
                    .size(width = 112.dp, height = 156.dp)
                    .clip(RoundedCornerShape(LoveRadius.R16))
                    .background(Color(0xFF1D1A1C))
                    .border(1.5.dp, colors.borderAction, RoundedCornerShape(LoveRadius.R16))
                    .padding(1.5.dp),
            ) {
                WebRtcSurfaceView(
                    eglContext = repository.callManager.sharedEglContext(),
                    mirror = state.isFrontCamera,
                    zOrderMediaOverlay = true,
                    cornerRadius = LoveRadius.R16 - 1.5.dp,
                    borderColorArgb = colors.borderAction.toArgb(),
                    onAttach = { repository.callManager.attachLocalRenderer(it) },
                    onDetach = { repository.callManager.attachLocalRenderer(null) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Bottom Controls Dock
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space300),
        ) {
            if (state.callType == CallType.VIDEO && state.status == CallStatus.CONNECTED) {
                Text(
                    text = "$partnerName · $durationLabel",
                    style = LoveTheme.type.monoCaption,
                    color = Color(0xFFEAE4E6),
                )
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))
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
                        onClick = { repository.acceptIncomingCall() },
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
private fun MinimizedCallPipBanner(
    state: ActiveCallState,
    partnerName: String,
    onExpand: () -> Unit,
    onEnd: () -> Unit,
) {
    val colors = LoveTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space75),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LoveRadius.R16))
                .background(colors.surfacePrimary)
                .border(1.dp, colors.actionPrimary, RoundedCornerShape(LoveRadius.R16))
                .clickable { onExpand() }
                .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space75),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LoveIcon(
                    iconRes = if (state.callType == CallType.VIDEO) LoveIcons.Video else LoveIcons.Phone,
                    contentDescription = null,
                    tint = colors.success,
                    size = 18.dp,
                )
                Spacer(modifier = Modifier.width(LoveSpacing.Space75))
                Column {
                    Text(
                        text = "On call with $partnerName",
                        style = LoveTheme.type.title4,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Tap to return",
                        style = LoveTheme.type.caption5,
                        color = colors.success,
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
                    .clip(CircleShape)
                    .background(colors.error)
                    .clickable { onEnd() },
            ) {
                LoveIcon(
                    iconRes = LoveIcons.PhoneDisconnect,
                    contentDescription = "End call",
                    tint = Color.White,
                    size = 18.dp,
                )
            }
        }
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
            .defaultMinSize(minWidth = LoveSpacing.MinTouchTarget, minHeight = LoveSpacing.MinTouchTarget)
            .clip(RoundedCornerShape(LoveRadius.R12))
            .background(Color(0xFF1F1C1E))
            .border(1.dp, Color(0xFF383235), RoundedCornerShape(LoveRadius.R12))
            .clickable { onClick() },
    ) {
        LoveIcon(iconRes = iconRes, contentDescription = contentDescription, tint = Color.White, size = 20.dp)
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
private fun WebRtcSurfaceView(
    eglContext: org.webrtc.EglBase.Context,
    mirror: Boolean,
    zOrderMediaOverlay: Boolean = false,
    cornerRadius: Dp = 0.dp,
    borderColorArgb: Int = 0,
    onAttach: (SurfaceViewRenderer) -> Unit,
    onDetach: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val radiusPx = with(density) { cornerRadius.toPx() }
    val strokePx = with(density) { 1.5.dp.toPx().toInt().coerceAtLeast(1) }
    var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            onDetach()
            runCatching { rendererRef?.release() }
            rendererRef = null
        }
    }
    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setMirror(mirror)
                setZOrderMediaOverlay(zOrderMediaOverlay)
                setEnableHardwareScaler(true)
                if (radiusPx > 0f) {
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                        }
                    }
                    clipToOutline = true
                    if (borderColorArgb != 0) {
                        foreground = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            this.cornerRadius = radiusPx
                            setColor(android.graphics.Color.TRANSPARENT)
                            setStroke(strokePx, borderColorArgb)
                        }
                    }
                }
                rendererRef = this
                onAttach(this)
            }
        },
        update = { view -> view.setMirror(mirror) },
        modifier = modifier,
    )
}

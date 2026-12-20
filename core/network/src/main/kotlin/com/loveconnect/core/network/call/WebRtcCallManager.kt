package com.loveconnect.core.network.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import androidx.core.content.ContextCompat
import com.loveconnect.core.common.model.ActiveCallState
import com.loveconnect.core.common.model.CallStatus
import com.loveconnect.core.common.model.CallType
import com.loveconnect.core.common.model.EndedCallSummary
import com.loveconnect.core.network.push.CloudflarePushRelayClient
import com.loveconnect.core.network.push.IceServerConfig
import com.loveconnect.core.network.sync.FirebaseCoupleSyncEngine
import com.loveconnect.core.network.sync.SyncedCallSignalDto
import com.loveconnect.core.network.sync.SyncedIceCandidateDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Hardened Native End-to-End Encrypted (DTLS-SRTP) WebRTC Voice & Video Call Manager ($0/month):
 *  - Serializes ALL native WebRTC handle mutations & disposals onto a single-threaded dispatcher
 *    guarded by a monotonic `callGeneration` token (zero JNI use-after-free or setup/hangup races).
 *  - Buffers early ICE candidates until `setRemoteDescription` completes, then drains them safely.
 *  - Enforces strict native teardown order (detach sinks -> stop/dispose capturer -> close/dispose PC
 *    -> dispose tracks & sources -> dispose SurfaceTextureHelper).
 *  - Verifies runtime mic/camera permissions before capture, supports post-grant live track recovery,
 *    uses modern API 31+ AudioManager communication devices, and promotes `CallForegroundService`.
 */
class WebRtcCallManager(
    private val context: Context,
    private val syncEngine: FirebaseCoupleSyncEngine,
    private val pushRelay: CloudflarePushRelayClient,
) {
    private val rtcDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "love-connect-webrtc").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val rtcScope = CoroutineScope(rtcDispatcher + SupervisorJob())
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _callState = MutableStateFlow(ActiveCallState())
    val callState: StateFlow<ActiveCallState> = _callState.asStateFlow()
    private val _endedCallEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val endedCallEvents: SharedFlow<String> = _endedCallEvents.asSharedFlow()

    private val eglLock = Any()
    private var eglBase: EglBase? = null
    private var cachedEglContext: EglBase.Context? = null
    private var factory: PeerConnectionFactory? = null

    // All mutable fields below are exclusively accessed on rtcDispatcher
    private val generationCounter = AtomicLong(0L)
    @Volatile private var activeGeneration = 0L
    private val endedCallIds = LinkedHashSet<String>()
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localRenderer: VideoSink? = null
    private var remoteRenderer: VideoSink? = null

    private var pendingIncomingSignal: SyncedCallSignalDto? = null
    private var iceCollectorJob: Job? = null
    private var disconnectWatchdogJob: Job? = null
    private var answerApplied = false
    private var remoteDescriptionSet = false
    private var pendingRemoteIce = mutableListOf<IceCandidate>()
    private var audioFocusRequest: AudioFocusRequest? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    @Volatile var noiseCancellationLevel: Int = 2
    @Volatile var voiceClarityEnabled: Boolean = true
    @Volatile var voiceClarityBoost: Int = 60
    @Volatile var hdVideoEnabled: Boolean = true

    fun updateAudioVideoSettings(
        noiseCancelLevel: Int,
        clarityEnabled: Boolean,
        clarityBoost: Int,
        hdVideo: Boolean,
    ) {
        noiseCancellationLevel = noiseCancelLevel.coerceIn(0, 3)
        voiceClarityEnabled = clarityEnabled
        voiceClarityBoost = clarityBoost.coerceIn(0, 100)
        hdVideoEnabled = hdVideo
        rtcScope.launch {
            applyVoiceClarityEffect()
        }
    }

    private fun applyVoiceClarityEffect() {
        runCatching {
            val am = context.getSystemService(AudioManager::class.java)
            val sessionId = am?.generateAudioSessionId() ?: return
            if (!voiceClarityEnabled || voiceClarityBoost <= 0) {
                loudnessEnhancer?.enabled = false
                return
            }
            val enhancer = loudnessEnhancer ?: LoudnessEnhancer(0).also { loudnessEnhancer = it }
            val gainMb = (voiceClarityBoost * 6).coerceIn(0, 600)
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = true
        }
    }

    fun sharedEglContext(): EglBase.Context {
        synchronized(eglLock) {
            if (eglBase == null) eglBase = EglBase.create()
            if (cachedEglContext == null) cachedEglContext = eglBase!!.eglBaseContext
            return cachedEglContext!!
        }
    }

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        val initOpts = PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOpts)
        val eglCtx = sharedEglContext()
        val adm = runCatching {
            JavaAudioDeviceModule.builder(context.applicationContext)
                .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setUseHardwareAcousticEchoCanceler(JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
                .setUseHardwareNoiseSuppressor(
                    noiseCancellationLevel >= 1 && JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported(),
                )
                .createAudioDeviceModule()
        }.getOrNull()
        val builder = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglCtx, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglCtx))
        if (adm != null) {
            builder.setAudioDeviceModule(adm)
        }
        return builder.createPeerConnectionFactory()
            .also { factory = it }
    }

    fun attachLocalRenderer(renderer: VideoSink?) {
        rtcScope.launch {
            localRenderer?.let { prev -> if (prev !== renderer) runCatching { localVideoTrack?.removeSink(prev) } }
            localRenderer = renderer
            if (renderer != null) {
                runCatching { localVideoTrack?.addSink(renderer) }
            }
        }
    }

    /** Identity-checked detach so an unmounting view NEVER clears a newly mounted PiP/expanded renderer! */
    fun detachLocalRenderer(renderer: VideoSink, onDetached: (() -> Unit)? = null) {
        rtcScope.launch {
            runCatching { localVideoTrack?.removeSink(renderer) }
            if (localRenderer === renderer) {
                localRenderer = null
            }
            onDetached?.invoke()
        }
    }

    fun attachRemoteRenderer(renderer: VideoSink?) {
        rtcScope.launch {
            remoteRenderer?.let { prev -> if (prev !== renderer) runCatching { remoteVideoTrack?.removeSink(prev) } }
            remoteRenderer = renderer
            if (renderer != null) {
                runCatching { remoteVideoTrack?.addSink(renderer) }
            }
        }
    }

    /** Identity-checked detach so entering/exiting System PiP or In-App PiP NEVER goes black! */
    fun detachRemoteRenderer(renderer: VideoSink, onDetached: (() -> Unit)? = null) {
        rtcScope.launch {
            runCatching { remoteVideoTrack?.removeSink(renderer) }
            if (remoteRenderer === renderer) {
                remoteRenderer = null
            }
            onDetached?.invoke()
        }
    }

    /**
     * Called by UI if mic/camera permissions are granted while a call is already active,
     * promoting CallForegroundService and attaching any previously deferred tracks.
     */
    fun onPermissionsUpdated() {
        rtcScope.launch {
            val st = _callState.value
            if (st.status == CallStatus.IDLE) return@launch
            val pc = peerConnection ?: return@launch
            val f = runCatching { ensureFactory() }.getOrNull() ?: return@launch
            if (localAudioTrack == null && hasMicPermission()) {
                attachLocalAudioTrack(f, pc, muted = st.isMuted)
            }
            if (st.callType == CallType.VIDEO && localVideoTrack == null && hasCameraPermission() && !st.isSleepMode) {
                attachLocalVideoTrack(f, pc, enabled = st.isVideoEnabled)
            }
            if (hasMicPermission()) {
                CallForegroundService.startSafely(
                    context = context,
                    isVideo = st.callType == CallType.VIDEO && st.isVideoEnabled,
                    statusText = if (st.isSleepMode) "Sleep call · Mic live" else "Call active",
                )
            }
        }
    }

    fun startOutgoingCall(
        callType: CallType,
        workerBaseUrl: String,
        coupleId: String,
        partnerUid: String,
        onNotifyPartnerPush: suspend (callId: String, callType: CallType) -> Unit,
    ) {
        rtcScope.launch {
            val currentStatus = _callState.value.status
            if (currentStatus != CallStatus.IDLE && currentStatus != CallStatus.ENDED) return@launch
            val gen = generationCounter.incrementAndGet()
            activeGeneration = gen
            val callId = "call_" + UUID.randomUUID().toString().replace("-", "").take(12)
            answerApplied = false
            remoteDescriptionSet = false
            pendingRemoteIce.clear()

            _callState.value = ActiveCallState(
                callId = callId,
                callType = callType,
                status = CallStatus.RINGING_OUTGOING,
                isOutgoing = true,
                isVideoEnabled = callType == CallType.VIDEO,
                isSpeakerOn = callType == CallType.VIDEO,
                statusNote = "Ringing partner...",
            )

            configureAudioForCall(speakerOn = callType == CallType.VIDEO)
            CallForegroundService.startSafely(
                context = context,
                isVideo = callType == CallType.VIDEO,
                statusText = "Calling partner...",
            )

            val iceServers = fetchIceList(workerBaseUrl, coupleId)
            if (activeGeneration != gen) return@launch

            val pc = createPeerConnectionInternal(gen, callId, iceServers, callType == CallType.VIDEO)
            if (pc == null) {
                _callState.update { it.copy(statusNote = "Could not start WebRTC media") }
                endOrDeclineCallInternal()
                return@launch
            }

            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", (callType == CallType.VIDEO).toString()))
            }

            pc.createOffer(
                object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription) {
                        rtcScope.launch {
                            if (activeGeneration != gen || peerConnection !== pc) return@launch
                            pc.setLocalDescription(
                                object : SimpleSdpObserver() {
                                    override fun onSetSuccess() {
                                        rtcScope.launch {
                                            if (activeGeneration != gen || peerConnection !== pc) return@launch
                                            ioScope.launch {
                                                if (activeGeneration != gen) return@launch
                                                syncEngine.publishCallOffer(callId, callType.name, desc.description)
                                                if (activeGeneration != gen) {
                                                    syncEngine.updateCallStatus(callId, "ENDED")
                                                    return@launch
                                                }
                                                onNotifyPartnerPush(callId, callType)
                                                if (partnerUid.isNotBlank()) {
                                                    collectRemoteIce(gen, callId, partnerUid)
                                                }
                                            }
                                        }
                                    }

                                    override fun onSetFailure(error: String?) {
                                        rtcScope.launch {
                                            if (activeGeneration == gen) {
                                                _callState.update { it.copy(statusNote = "Local SDP setup failed") }
                                                endOrDeclineCallInternal()
                                            }
                                        }
                                    }
                                },
                                desc,
                            )
                        }
                    }

                    override fun onCreateFailure(error: String?) {
                        rtcScope.launch {
                            if (activeGeneration == gen) {
                                _callState.update { it.copy(statusNote = "Call setup failed") }
                                endOrDeclineCallInternal()
                            }
                        }
                    }
                },
                constraints,
            )
        }
    }

    private fun markCallTerminated(callId: String) {
        if (callId.isBlank()) return
        endedCallIds.add(callId)
        while (endedCallIds.size > 32) {
            val first = endedCallIds.firstOrNull() ?: break
            endedCallIds.remove(first)
        }
    }

    fun handleRemoteCallEnded(callId: String) {
        rtcScope.launch {
            markCallTerminated(callId)
            val current = _callState.value
            if (current.status != CallStatus.IDLE && (callId.isBlank() || current.callId == callId)) {
                cleanupLocalStateInternal()
            } else if (pendingIncomingSignal?.callId == callId) {
                pendingIncomingSignal = null
            }
        }
    }

    fun handleIncomingSignal(signal: SyncedCallSignalDto, myUid: String) {
        rtcScope.launch {
            val current = _callState.value
            // Unconditionally terminate active/ringing call when EITHER caller or callee signals ENDED/DECLINED
            if (signal.status == "ENDED" || signal.status == "DECLINED") {
                markCallTerminated(signal.callId)
                if (pendingIncomingSignal?.callId == signal.callId) {
                    pendingIncomingSignal = null
                }
                if (current.callId == signal.callId && current.status != CallStatus.IDLE) {
                    cleanupLocalStateInternal()
                }
                return@launch
            }

            if (signal.callerUid == myUid) {
                if (current.callId != signal.callId) return@launch
                if (signal.status == "ANSWERED") {
                    val sdp = signal.answerSdp ?: return@launch
                    val pc = peerConnection ?: return@launch
                    if (!answerApplied) {
                        answerApplied = true
                        val gen = activeGeneration
                        _callState.update {
                            it.copy(
                                status = CallStatus.CONNECTING,
                                statusNote = "Connecting...",
                            )
                        }
                        pc.setRemoteDescription(
                            object : SimpleSdpObserver() {
                                override fun onSetSuccess() {
                                    rtcScope.launch {
                                        if (activeGeneration != gen || peerConnection !== pc) return@launch
                                        remoteDescriptionSet = true
                                        drainPendingRemoteIce(pc)
                                    }
                                }

                                override fun onSetFailure(error: String?) {
                                    rtcScope.launch {
                                        if (activeGeneration == gen) {
                                            _callState.update { it.copy(statusNote = "Failed to apply partner answer") }
                                            endOrDeclineCallInternal()
                                        }
                                    }
                                }
                            },
                            SessionDescription(SessionDescription.Type.ANSWER, sdp),
                        )
                    }
                }
                return@launch
            }

            if (signal.status == "RINGING" &&
                (current.status == CallStatus.IDLE || current.status == CallStatus.ENDED) &&
                signal.callId !in endedCallIds
            ) {
                pendingIncomingSignal = signal
                val type = runCatching { CallType.valueOf(signal.callType) }.getOrDefault(CallType.VOICE)
                _callState.value = ActiveCallState(
                    callId = signal.callId,
                    callType = type,
                    status = CallStatus.RINGING_INCOMING,
                    isOutgoing = false,
                    isVideoEnabled = type == CallType.VIDEO,
                    isSpeakerOn = type == CallType.VIDEO,
                    statusNote = if (type == CallType.VIDEO) "Incoming video call" else "Incoming voice call",
                )
            }
        }
    }

    fun acceptIncomingCall(workerBaseUrl: String, coupleId: String) {
        rtcScope.launch {
            val signal = pendingIncomingSignal ?: return@launch
            val offerSdp = signal.offerSdp ?: return@launch
            val type = runCatching { CallType.valueOf(signal.callType) }.getOrDefault(CallType.VOICE)
            val gen = generationCounter.incrementAndGet()
            activeGeneration = gen
            remoteDescriptionSet = false
            pendingRemoteIce.clear()

            _callState.update {
                it.copy(
                    status = CallStatus.CONNECTING,
                    statusNote = "Connecting...",
                )
            }

            configureAudioForCall(speakerOn = type == CallType.VIDEO)
            CallForegroundService.startSafely(
                context = context,
                isVideo = type == CallType.VIDEO,
                statusText = "Call connected",
            )

            val iceServers = fetchIceList(workerBaseUrl, coupleId)
            if (activeGeneration != gen) return@launch

            val pc = createPeerConnectionInternal(gen, signal.callId, iceServers, type == CallType.VIDEO)
            if (pc == null) {
                endOrDeclineCallInternal()
                return@launch
            }

            collectRemoteIce(gen, signal.callId, signal.callerUid)

            pc.setRemoteDescription(
                object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        rtcScope.launch {
                            if (activeGeneration != gen || peerConnection !== pc) return@launch
                            remoteDescriptionSet = true
                            drainPendingRemoteIce(pc)
                            val constraints = MediaConstraints().apply {
                                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", (type == CallType.VIDEO).toString()))
                            }
                            pc.createAnswer(
                                object : SimpleSdpObserver() {
                                    override fun onCreateSuccess(desc: SessionDescription) {
                                        rtcScope.launch {
                                            if (activeGeneration != gen || peerConnection !== pc) return@launch
                                            pc.setLocalDescription(
                                                object : SimpleSdpObserver() {
                                                    override fun onSetSuccess() {
                                                        rtcScope.launch {
                                                            if (activeGeneration != gen || peerConnection !== pc) return@launch
                                                            ioScope.launch {
                                                                if (activeGeneration != gen) return@launch
                                                                syncEngine.publishCallAnswer(signal.callId, desc.description)
                                                            }
                                                        }
                                                    }

                                                    override fun onSetFailure(error: String?) {
                                                        rtcScope.launch {
                                                            if (activeGeneration == gen) {
                                                                _callState.update { it.copy(statusNote = "Answer setup failed") }
                                                                endOrDeclineCallInternal()
                                                            }
                                                        }
                                                    }
                                                },
                                                desc,
                                            )
                                        }
                                    }

                                    override fun onCreateFailure(error: String?) {
                                        rtcScope.launch {
                                            if (activeGeneration == gen) {
                                                _callState.update { it.copy(statusNote = "Could not answer call") }
                                                endOrDeclineCallInternal()
                                            }
                                        }
                                    }
                                },
                                constraints,
                            )
                        }
                    }

                    override fun onSetFailure(error: String?) {
                        rtcScope.launch {
                            if (activeGeneration == gen) {
                                _callState.update { it.copy(statusNote = "Incompatible remote offer") }
                                endOrDeclineCallInternal()
                            }
                        }
                    }
                },
                SessionDescription(SessionDescription.Type.OFFER, offerSdp),
            )
        }
    }

    fun endOrDeclineCall() {
        rtcScope.launch { endOrDeclineCallInternal() }
    }

    private fun endOrDeclineCallInternal() {
        val current = _callState.value
        val nextStatus = if (current.status == CallStatus.RINGING_INCOMING) "DECLINED" else "ENDED"
        val callId = current.callId
        markCallTerminated(callId)
        if (callId.isNotBlank()) {
            ioScope.launch {
                syncEngine.updateCallStatus(callId, nextStatus)
                delay(15_000L)
                syncEngine.pruneTerminalCall(callId)
            }
        }
        cleanupLocalStateInternal()
    }

    fun toggleMute() {
        rtcScope.launch {
            val muted = !_callState.value.isMuted
            runCatching { localAudioTrack?.setEnabled(!muted) }
            _callState.update { it.copy(isMuted = muted) }
        }
    }

    fun toggleSpeaker() {
        rtcScope.launch {
            val next = !_callState.value.isSpeakerOn
            setSpeakerphone(next)
            _callState.update { it.copy(isSpeakerOn = next) }
        }
    }

    fun toggleVideo() {
        rtcScope.launch {
            val enabled = !_callState.value.isVideoEnabled
            runCatching { localVideoTrack?.setEnabled(enabled) }
            _callState.update { it.copy(isVideoEnabled = enabled, isSleepMode = if (enabled) false else it.isSleepMode) }
        }
    }

    fun flipCamera() {
        rtcScope.launch {
            runCatching {
                videoCapturer?.switchCamera(null)
                _callState.update { it.copy(isFrontCamera = !it.isFrontCamera) }
            }
        }
    }

    fun toggleSleepMode() {
        rtcScope.launch {
            val nextSleep = !_callState.value.isSleepMode
            if (nextSleep) {
                runCatching { localVideoTrack?.setEnabled(false) }
                CallForegroundService.startSafely(context, isVideo = false, statusText = "Sleep call · OLED dimmed · Mic live")
            }
            _callState.update {
                it.copy(
                    isSleepMode = nextSleep,
                    isVideoEnabled = if (nextSleep) false else it.isVideoEnabled,
                    statusNote = if (nextSleep) "Sleep call · OLED dimmed · Mic live" else "Connected",
                )
            }
        }
    }

    fun setMinimizedPip(minimized: Boolean) {
        _callState.update { it.copy(isMinimizedPip = minimized) }
    }

    fun dismissCallEnded() {
        rtcScope.launch {
            if (_callState.value.status == CallStatus.ENDED) {
                _callState.value = ActiveCallState()
            }
        }
    }

    private suspend fun fetchIceList(workerBaseUrl: String, coupleId: String): List<PeerConnection.IceServer> {
        val token = syncEngine.getFirebaseIdToken().orEmpty()
        val configs: List<IceServerConfig> = pushRelay.fetchIceServers(workerBaseUrl, token, coupleId)
        return configs.mapNotNull { cfg ->
            if (cfg.urls.isEmpty()) return@mapNotNull null
            val b = PeerConnection.IceServer.builder(cfg.urls)
            if (!cfg.username.isNullOrBlank()) b.setUsername(cfg.username)
            if (!cfg.credential.isNullOrBlank()) b.setPassword(cfg.credential)
            b.createIceServer()
        }
    }

    private fun createPeerConnectionInternal(
        gen: Long,
        callId: String,
        iceServers: List<PeerConnection.IceServer>,
        enableVideo: Boolean,
    ): PeerConnection? {
        val f = runCatching { ensureFactory() }.getOrNull() ?: return null
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val observer = object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                ioScope.launch {
                    syncEngine.pushIceCandidate(
                        callId,
                        SyncedIceCandidateDto(
                            sdpMid = candidate.sdpMid ?: "0",
                            sdpMLineIndex = candidate.sdpMLineIndex,
                            sdp = candidate.sdp,
                        ),
                    )
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    rtcScope.launch {
                        if (activeGeneration != gen) return@launch
                        track.setEnabled(true)
                        remoteVideoTrack = track
                        remoteRenderer?.let { runCatching { track.addSink(it) } }
                    }
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                rtcScope.launch {
                    if (activeGeneration != gen) return@launch
                    when (state) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> {
                            disconnectWatchdogJob?.cancel()
                            disconnectWatchdogJob = null
                            ensureRemoteVideoAttachedLocked()
                            configureAdaptiveVideoBitrate()
                            applyVoiceClarityEffect()
                            _callState.update {
                                it.copy(
                                    status = CallStatus.CONNECTED,
                                    startedAtEpochMs = if (it.startedAtEpochMs == 0L) System.currentTimeMillis() else it.startedAtEpochMs,
                                    statusNote = if (it.isSleepMode) "Sleep call · OLED dimmed · Mic live" else "Connected",
                                )
                            }
                        }
                        PeerConnection.IceConnectionState.DISCONNECTED -> {
                            _callState.update { it.copy(statusNote = "Partner disconnected...") }
                            disconnectWatchdogJob?.cancel()
                            disconnectWatchdogJob = rtcScope.launch {
                                delay(4_500L)
                                if (activeGeneration == gen) {
                                    cleanupLocalStateInternal()
                                }
                            }
                        }
                        PeerConnection.IceConnectionState.FAILED,
                        PeerConnection.IceConnectionState.CLOSED -> {
                            cleanupLocalStateInternal()
                        }
                        else -> Unit
                    }
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                rtcScope.launch {
                    if (activeGeneration != gen) return@launch
                    when (newState) {
                        PeerConnection.PeerConnectionState.CONNECTED -> {
                            disconnectWatchdogJob?.cancel()
                            disconnectWatchdogJob = null
                            ensureRemoteVideoAttachedLocked()
                            _callState.update {
                                it.copy(
                                    status = CallStatus.CONNECTED,
                                    startedAtEpochMs = if (it.startedAtEpochMs == 0L) System.currentTimeMillis() else it.startedAtEpochMs,
                                    statusNote = if (it.isSleepMode) "Sleep call · OLED dimmed · Mic live" else "Connected",
                                )
                            }
                        }
                        PeerConnection.PeerConnectionState.CLOSED,
                        PeerConnection.PeerConnectionState.FAILED -> {
                            cleanupLocalStateInternal()
                        }
                        else -> Unit
                    }
                }
            }

            override fun onSignalingChange(s: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionReceivingChange(b: Boolean) = Unit
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) = Unit
            override fun onAddStream(s: MediaStream?) = Unit
            override fun onRemoveStream(s: MediaStream?) = Unit
            override fun onDataChannel(d: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(r: RtpReceiver?, s: Array<out MediaStream>?) {
                val track = r?.track()
                if (track is VideoTrack) {
                    rtcScope.launch {
                        if (activeGeneration != gen) return@launch
                        track.setEnabled(true)
                        if (remoteVideoTrack !== track) {
                            remoteVideoTrack = track
                            remoteRenderer?.let { runCatching { track.addSink(it) } }
                        }
                    }
                }
            }
        }

        val pc = f.createPeerConnection(rtcConfig, observer) ?: return null
        peerConnection = pc

        if (hasMicPermission()) {
            attachLocalAudioTrack(f, pc, muted = false)
        }
        if (enableVideo && hasCameraPermission()) {
            attachLocalVideoTrack(f, pc, enabled = true)
        }
        return pc
    }

    private fun attachLocalAudioTrack(f: PeerConnectionFactory, pc: PeerConnection, muted: Boolean) {
        runCatching {
            val nc = noiseCancellationLevel.coerceIn(0, 3)
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", (nc >= 1).toString()))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", (nc >= 1).toString()))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression2", (nc >= 2).toString()))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", (nc >= 2).toString()))
                mandatory.add(MediaConstraints.KeyValuePair("googTypingNoiseDetection", (nc >= 3).toString()))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", voiceClarityEnabled.toString()))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl2", (voiceClarityEnabled && nc >= 2).toString()))
            }
            val aSrc = f.createAudioSource(audioConstraints)
            val aTrack = f.createAudioTrack("LC_AUDIO", aSrc)
            aTrack.setEnabled(!muted)
            audioSource = aSrc
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("LC_STREAM"))
            applyVoiceClarityEffect()
        }
    }

    private fun configureAdaptiveVideoBitrate() {
        runCatching {
            val pc = peerConnection ?: return
            val videoSender = pc.senders.firstOrNull { it.track()?.kind() == "video" } ?: return
            val params = videoSender.parameters ?: return
            params.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
            val maxBps = if (hdVideoEnabled) 3_500_000 else 1_200_000
            params.encodings.forEach { enc ->
                enc.maxBitrateBps = maxBps
                enc.minBitrateBps = 300_000
                enc.maxFramerate = 30
            }
            videoSender.parameters = params
        }
    }

    private fun ensureRemoteVideoAttachedLocked() {
        val pc = peerConnection ?: return
        if (remoteVideoTrack == null) {
            val found = pc.receivers.firstNotNullOfOrNull { it.track() as? VideoTrack }
            if (found != null) {
                found.setEnabled(true)
                remoteVideoTrack = found
            }
        }
        val track = remoteVideoTrack ?: return
        track.setEnabled(true)
        remoteRenderer?.let { sink ->
            runCatching {
                track.removeSink(sink)
                track.addSink(sink)
            }
        }
    }

    private fun attachLocalVideoTrack(f: PeerConnectionFactory, pc: PeerConnection, enabled: Boolean) {
        val capturer = createCameraCapturer() ?: return
        var helper: SurfaceTextureHelper? = null
        var vSrc: VideoSource? = null
        runCatching {
            val h = SurfaceTextureHelper.create("LC_CaptureThread", sharedEglContext())
            helper = h
            val vs = f.createVideoSource(capturer.isScreencast)
            vSrc = vs
            val targetW = if (hdVideoEnabled) 1920 else 1280
            val targetH = if (hdVideoEnabled) 1080 else 720
            vs.adaptOutputFormat(targetW, targetH, targetH, targetW, 30)
            capturer.initialize(h, context.applicationContext, vs.capturerObserver)
            runCatching { capturer.startCapture(targetW, targetH, 30) }.recoverCatching {
                vs.adaptOutputFormat(1280, 720, 720, 1280, 30)
                capturer.startCapture(1280, 720, 30)
            }.onFailure {
                vs.adaptOutputFormat(640, 480, 480, 640, 24)
                runCatching { capturer.startCapture(640, 480, 24) }.onFailure {
                    capturer.startCapture(480, 640, 15)
                }
            }
            val vTrack = f.createVideoTrack("LC_VIDEO", vs)
            vTrack.setEnabled(enabled)
            videoCapturer = capturer
            surfaceTextureHelper = h
            videoSource = vs
            localVideoTrack = vTrack
            localRenderer?.let { runCatching { vTrack.addSink(it) } }
            pc.addTrack(vTrack, listOf("LC_STREAM"))
            configureAdaptiveVideoBitrate()
        }.onFailure {
            runCatching { capturer.stopCapture() }
            runCatching { capturer.dispose() }
            runCatching { vSrc?.dispose() }
            runCatching { helper?.dispose() }
            _callState.update { st -> st.copy(statusNote = "Camera unavailable") }
        }
    }

    private fun createCameraCapturer(): CameraVideoCapturer? {
        if (Camera2Enumerator.isSupported(context)) {
            val cam2 = Camera2Enumerator(context)
            val dev2 = cam2.deviceNames.firstOrNull { cam2.isFrontFacing(it) } ?: cam2.deviceNames.firstOrNull()
            if (dev2 != null) {
                runCatching { cam2.createCapturer(dev2, null) }.getOrNull()?.let { return it }
            }
        }
        val cam1 = Camera1Enumerator(true)
        val dev1 = cam1.deviceNames.firstOrNull { cam1.isFrontFacing(it) } ?: cam1.deviceNames.firstOrNull()
        return if (dev1 != null) runCatching { cam1.createCapturer(dev1, null) }.getOrNull() else null
    }

    private fun collectRemoteIce(gen: Long, callId: String, partnerUid: String) {
        iceCollectorJob?.cancel()
        iceCollectorJob = ioScope.launch {
            syncEngine.observePartnerIceCandidates(callId, partnerUid).collect { cand ->
                val ice = IceCandidate(cand.sdpMid, cand.sdpMLineIndex, cand.sdp)
                rtcScope.launch {
                    if (activeGeneration != gen) return@launch
                    val pc = peerConnection ?: return@launch
                    if (remoteDescriptionSet) {
                        runCatching { pc.addIceCandidate(ice) }
                    } else {
                        pendingRemoteIce.add(ice)
                    }
                }
            }
        }
    }

    private fun drainPendingRemoteIce(pc: PeerConnection) {
        if (pendingRemoteIce.isEmpty()) return
        val copy = pendingRemoteIce.toList()
        pendingRemoteIce.clear()
        copy.forEach { ice -> runCatching { pc.addIceCandidate(ice) } }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun configureAudioForCall(speakerOn: Boolean) {
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
            loudnessEnhancer = null
        }

        runCatching {
            val am = context.getSystemService(AudioManager::class.java)
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            setSpeakerphone(speakerOn)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun setSpeakerphone(enabled: Boolean) {
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
            loudnessEnhancer = null
        }

        runCatching {
            val am = context.getSystemService(AudioManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enabled) {
                    val speaker = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    if (speaker != null) {
                        am.setCommunicationDevice(speaker)
                    } else {
                        am.isSpeakerphoneOn = true
                    }
                } else {
                    am.clearCommunicationDevice()
                }
            } else {
                am.isSpeakerphoneOn = enabled
            }
        }
    }

    /**
     * Strict native WebRTC disposal order:
     *  1. Invalidate generation, cancel ICE collector, stop Call FGS.
     *  2. Detach renderers from video tracks BEFORE disposing anything.
     *  3. Stop & dispose camera capturer.
     *  4. Close & dispose PeerConnection BEFORE disposing tracks/sources.
     *  5. Dispose local tracks, sources, and SurfaceTextureHelper last.
     *  6. Restore AudioManager communication routing & abandon focus.
     */
    private fun cleanupLocalStateInternal() {
        val prevState = _callState.value
        activeGeneration = generationCounter.incrementAndGet()
        iceCollectorJob?.cancel()
        iceCollectorJob = null
        disconnectWatchdogJob?.cancel()
        disconnectWatchdogJob = null
        CallForegroundService.stopSafely(context)
        pendingIncomingSignal = null
        answerApplied = false
        remoteDescriptionSet = false
        pendingRemoteIce.clear()

        localRenderer?.let { r -> runCatching { localVideoTrack?.removeSink(r) } }
        remoteRenderer?.let { r -> runCatching { remoteVideoTrack?.removeSink(r) } }
        remoteVideoTrack = null

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
            loudnessEnhancer = null
        }

        runCatching {
            val am = context.getSystemService(AudioManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = false
            }
            am.mode = AudioManager.MODE_NORMAL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            }
        }
        val wasActiveCall = prevState.status != CallStatus.IDLE && prevState.status != CallStatus.ENDED
        if (wasActiveCall) {
            val durationSec = if (prevState.startedAtEpochMs > 0L) {
                ((System.currentTimeMillis() - prevState.startedAtEpochMs) / 1000L).coerceAtLeast(0L)
            } else {
                0L
            }
            val reason = when {
                prevState.status == CallStatus.RINGING_INCOMING -> "Missed call"
                prevState.startedAtEpochMs == 0L -> "No answer"
                else -> "Call ended"
            }
            _callState.value = ActiveCallState(
                callType = prevState.callType,
                status = CallStatus.ENDED,
                endedSummary = EndedCallSummary(
                    callId = prevState.callId,
                    callType = prevState.callType,
                    isOutgoing = prevState.isOutgoing,
                    durationSec = durationSec,
                    reason = reason,
                ),
            )
            _endedCallEvents.tryEmit(prevState.callId)
        } else {
            _callState.value = ActiveCallState()
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}

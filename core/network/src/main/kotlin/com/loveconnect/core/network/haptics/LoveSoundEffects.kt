package com.loveconnect.core.network.haptics

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.SoundPool
import android.net.Uri
import android.os.SystemClock
import com.loveconnect.core.common.model.PokePattern
import com.loveconnect.core.common.model.SfxSoundPack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class SfxPlaybackRoute {
    MEDIA,
    NOTIFICATION,
    SYSTEM,
    MUTED,
}

/**
 * Ultra-responsive, polyphonic $0-asset procedural SFX synthesizer backed by pre-warmed dual-stream SoundPools:
 *  - Dynamically routes playback to USAGE_MEDIA when Media volume > 0, or automatically falls back to
 *    USAGE_NOTIFICATION / USAGE_ASSISTANCE_SONIFICATION when Media volume is 0 and the ringer is Normal
 *    (preventing silent taps when a user keeps Media volume muted while Ring/Notification volume is up).
 *  - Pre-renders 44.1 kHz 16-bit WAV clips once into cacheDir/love_sfx_v3 so taps have < 10 ms latency,
 *    never clip on OEM/MediaTek AudioTrack HAL latency, and support rapid polyphonic tapping.
 *  - Every sound pack (Soft Chimes, Warm Kalimba, Music Box, Playful Pop) has a distinct harmonic timbre
 *    across taps, long-press reactions, messages, wheel ticks, shutters, dog barks/treats, and streaks.
 */
class LoveSoundEffects(private val appContext: Context? = null) {

    private enum class SfxClip {
        TAP,
        LONG_PRESS,
        REACTION,
        MSG_SENT,
        MSG_RECEIVED,
        WHEEL_TICK,
        CELEBRATION,
        PREVIEW,
        SHUTTER,
        PET_BARK,
        PET_HAPPY,
        PET_TREAT,
        STREAK_SPARK,
    }

    private val executor = ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(4),
        { r -> Thread(r, "love-connect-sfx").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardOldestPolicy(),
    )

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var soundPack: SfxSoundPack = SfxSoundPack.SOFT_CHIMES

    private val ringScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val ringLock = Any()
    private var ringPlayer: MediaPlayer? = null
    private var ringbackJob: Job? = null

    private val lastTapAtMs = AtomicLong(0L)
    private val poolsInitialized = AtomicBoolean(false)

    @Volatile
    private var mediaPool: SoundPool? = null
    @Volatile
    private var notifPool: SoundPool? = null
    @Volatile
    private var systemPool: SoundPool? = null

    private val mediaSoundIds = ConcurrentHashMap<String, Int>()
    private val notifSoundIds = ConcurrentHashMap<String, Int>()
    private val systemSoundIds = ConcurrentHashMap<String, Int>()
    private val loadedMediaIds = ConcurrentHashMap.newKeySet<Int>()
    private val loadedNotifIds = ConcurrentHashMap.newKeySet<Int>()
    private val loadedSystemIds = ConcurrentHashMap.newKeySet<Int>()

    init {
        if (appContext != null) {
            ringScope.launch { ensureSoundPoolsLoaded() }
        }
    }

    private fun clipKey(pack: SfxSoundPack, clip: SfxClip): String = "${pack.name}_${clip.name}"

    private fun ensureSoundPoolsLoaded() {
        val ctx = appContext ?: return
        if (!poolsInitialized.compareAndSet(false, true)) return
        runCatching {
            val mp = SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .build()
                .apply { setOnLoadCompleteListener { _, id, status -> if (status == 0) loadedMediaIds.add(id) } }

            val np = SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .build()
                .apply { setOnLoadCompleteListener { _, id, status -> if (status == 0) loadedNotifIds.add(id) } }

            val sp = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .build()
                .apply { setOnLoadCompleteListener { _, id, status -> if (status == 0) loadedSystemIds.add(id) } }

            mediaPool = mp
            notifPool = np
            systemPool = sp

            val cacheDir = File(ctx.cacheDir, "love_sfx_v4").apply { mkdirs() }
            val activePacks = SfxSoundPack.entries.filter { it != SfxSoundPack.SILENT }

            fun writeWavAtomically(target: File, pcm: ShortArray) {
                val tmp = File(target.parentFile, "${target.name}.tmp")
                FileOutputStream(tmp).use { it.write(buildWavBytes(pcm, SAMPLE_RATE)) }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }

            // Pack-specific clips (22.05 kHz keeps total SoundPool heap ~320 KB, far below Android's 1 MB pool cap)
            val perPackClips = listOf(
                SfxClip.TAP,
                SfxClip.LONG_PRESS,
                SfxClip.REACTION,
                SfxClip.MSG_SENT,
                SfxClip.MSG_RECEIVED,
                SfxClip.WHEEL_TICK,
                SfxClip.CELEBRATION,
                SfxClip.PREVIEW,
            )
            activePacks.forEach { pack ->
                perPackClips.forEach { clip ->
                    val key = clipKey(pack, clip)
                    val wavFile = File(cacheDir, "$key.wav")
                    if (!wavFile.exists() || wavFile.length() < 128L) {
                        val pcm = synthesizeClip(pack, clip)
                        if (pcm.isNotEmpty()) {
                            writeWavAtomically(wavFile, pcm)
                        }
                    }
                    if (wavFile.exists() && wavFile.length() > 44L) {
                        mediaSoundIds[key] = mp.load(wavFile.absolutePath, 1)
                        notifSoundIds[key] = np.load(wavFile.absolutePath, 1)
                        systemSoundIds[key] = sp.load(wavFile.absolutePath, 1)
                    }
                }
            }

            // Pack-independent specialty clips (shutter, puppy, streak)
            val sharedClips = listOf(SfxClip.SHUTTER, SfxClip.PET_BARK, SfxClip.PET_HAPPY, SfxClip.PET_TREAT, SfxClip.STREAK_SPARK)
            sharedClips.forEach { clip ->
                val key = clipKey(SfxSoundPack.SOFT_CHIMES, clip)
                val wavFile = File(cacheDir, "$key.wav")
                if (!wavFile.exists() || wavFile.length() < 128L) {
                    val pcm = synthesizeClip(SfxSoundPack.SOFT_CHIMES, clip)
                    if (pcm.isNotEmpty()) {
                        writeWavAtomically(wavFile, pcm)
                    }
                }
                if (wavFile.exists() && wavFile.length() > 44L) {
                    mediaSoundIds[key] = mp.load(wavFile.absolutePath, 1)
                    notifSoundIds[key] = np.load(wavFile.absolutePath, 1)
                    systemSoundIds[key] = sp.load(wavFile.absolutePath, 1)
                }
            }
        }
    }

    fun release() {
        stopCallRinging()
        runCatching { mediaPool?.release() }
        runCatching { notifPool?.release() }
        runCatching { systemPool?.release() }
        mediaPool = null
        notifPool = null
        systemPool = null
    }

    /**
     * Returns true when both Media volume and Notification/Ring volume are silenced on the device.
     */
    fun isDeviceAudioMuted(): Boolean = resolvePlaybackRoute() == SfxPlaybackRoute.MUTED

    private fun resolvePlaybackRoute(): SfxPlaybackRoute {
        val ctx = appContext ?: return SfxPlaybackRoute.MEDIA
        return runCatching {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return SfxPlaybackRoute.MEDIA
            val musicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val notifVol = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
            val ringVol = am.getStreamVolume(AudioManager.STREAM_RING)
            val ringerNormal = am.ringerMode == AudioManager.RINGER_MODE_NORMAL
            choosePlaybackRoute(musicVol, notifVol, ringVol, ringerNormal)
        }.getOrDefault(SfxPlaybackRoute.MEDIA)
    }

    fun playTap() {
        val now = SystemClock.elapsedRealtime()
        val prev = lastTapAtMs.get()
        if (now - prev < 60L) return
        if (!lastTapAtMs.compareAndSet(prev, now)) return
        playClip(soundPack, SfxClip.TAP, volumeScale = 0.88f)
    }

    fun playSoftScreenTap() {
        val now = SystemClock.elapsedRealtime()
        val prev = lastTapAtMs.get()
        if (now - prev < 75L) return
        if (!lastTapAtMs.compareAndSet(prev, now)) return
        playClip(soundPack, SfxClip.TAP, volumeScale = 0.65f)
    }

    fun playLongPressPop() {
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(soundPack, SfxClip.LONG_PRESS, volumeScale = 0.95f)
    }

    fun playReactionPop() {
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(soundPack, SfxClip.REACTION, volumeScale = 0.95f)
    }

    fun playPackPreview(pack: SfxSoundPack) {
        if (pack == SfxSoundPack.SILENT) return
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(pack, SfxClip.PREVIEW, force = true, volumeScale = 1.0f)
    }

    fun playMessageSent() {
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(soundPack, SfxClip.MSG_SENT, volumeScale = 0.92f)
    }

    fun playMessageReceived() = playClip(soundPack, SfxClip.MSG_RECEIVED, volumeScale = 0.96f)

    fun playShutter() {
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(SfxSoundPack.SOFT_CHIMES, SfxClip.SHUTTER, volumeScale = 0.95f)
    }

    fun playWheelTick() = playClip(soundPack, SfxClip.WHEEL_TICK, volumeScale = 0.78f)

    fun playCelebration() {
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(soundPack, SfxClip.CELEBRATION, volumeScale = 0.98f)
    }

    fun playPetBark() {
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(SfxSoundPack.SOFT_CHIMES, SfxClip.PET_BARK, volumeScale = 0.95f)
    }

    fun playPetHappy() {
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(SfxSoundPack.SOFT_CHIMES, SfxClip.PET_HAPPY, volumeScale = 0.92f)
    }

    fun playPetTreat() {
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(SfxSoundPack.SOFT_CHIMES, SfxClip.PET_TREAT, volumeScale = 0.94f)
    }

    fun playStreakSpark() {
        lastTapAtMs.set(SystemClock.elapsedRealtime())
        playClip(SfxSoundPack.SOFT_CHIMES, SfxClip.STREAK_SPARK, volumeScale = 0.96f)
    }

    private fun playClip(
        pack: SfxSoundPack,
        clip: SfxClip,
        force: Boolean = false,
        volumeScale: Float = 0.92f,
    ) {
        if (!force && (!enabled || soundPack == SfxSoundPack.SILENT)) return
        if (pack == SfxSoundPack.SILENT) return
        val route = resolvePlaybackRoute()
        if (!force && route == SfxPlaybackRoute.MUTED) return
        val effectiveRoute = if (route == SfxPlaybackRoute.MUTED) SfxPlaybackRoute.MEDIA else route

        val key = clipKey(pack, clip)
        val playedViaPool = when (effectiveRoute) {
            SfxPlaybackRoute.MEDIA -> {
                val sid = mediaSoundIds[key]
                val pool = mediaPool
                if (sid != null && pool != null && sid in loadedMediaIds) {
                    pool.play(sid, volumeScale, volumeScale, 1, 0, 1.0f) != 0
                } else false
            }
            SfxPlaybackRoute.NOTIFICATION -> {
                val sid = notifSoundIds[key]
                val pool = notifPool
                val vol = (volumeScale * 0.85f).coerceIn(0.25f, 1.0f)
                if (sid != null && pool != null && sid in loadedNotifIds) {
                    pool.play(sid, vol, vol, 1, 0, 1.0f) != 0
                } else false
            }
            SfxPlaybackRoute.SYSTEM -> {
                val sid = systemSoundIds[key]
                val pool = systemPool
                if (sid != null && pool != null && sid in loadedSystemIds) {
                    pool.play(sid, 1.0f, 1.0f, 1, 0, 1.0f) != 0
                } else false
            }
            SfxPlaybackRoute.MUTED -> false
        }

        if (!playedViaPool) {
            playViaAudioTrackAsync(route = effectiveRoute, force = force) { synthesizeClip(pack, clip) }
        }
    }

    /**
     * Starts continuous real incoming call ringing using the user's chosen ringtone URI
     * (falling back to Android's default ringtone, or procedural chime loop if unavailable).
     */
    fun startIncomingCallRing(context: Context, customRingtoneUri: String = "") {
        synchronized(ringLock) {
            stopCallRingingLocked()
            val uri = customRingtoneUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val startedMedia = if (uri != null) {
                val mp = MediaPlayer()
                try {
                    mp.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    mp.setDataSource(context.applicationContext, uri)
                    mp.isLooping = true
                    mp.prepare()
                    mp.start()
                    ringPlayer = mp
                    true
                } catch (_: Throwable) {
                    runCatching { mp.release() }
                    false
                }
            } else false

            if (!startedMedia) {
                ringbackJob = ringScope.launch {
                    while (isActive) {
                        playCallRingPulse(force = true)
                        delay(1_850L)
                    }
                }
            }
        }
    }

    /**
     * Plays a gentle outgoing ringback cadence while waiting for partner to answer.
     */
    fun startOutgoingRingback() {
        synchronized(ringLock) {
            stopCallRingingLocked()
            ringbackJob = ringScope.launch {
                while (isActive) {
                    playViaAudioTrackAsync(route = SfxPlaybackRoute.MEDIA, force = true) {
                        buildSwellChord(listOf(440.0, 480.0), durationMs = 520, volume = 0.34f)
                    }
                    delay(2_200L)
                }
            }
        }
    }

    fun stopCallRinging() {
        synchronized(ringLock) {
            stopCallRingingLocked()
        }
    }

    private fun stopCallRingingLocked() {
        ringbackJob?.cancel()
        ringbackJob = null
        ringPlayer?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        ringPlayer = null
    }

    fun playCallRingPulse(force: Boolean = false) = playViaAudioTrackAsync(route = SfxPlaybackRoute.NOTIFICATION, force = force) {
        concat(
            buildChord(listOf(523.25, 659.25, 783.99), durationMs = 170, volume = 0.65f),
            silence(90),
            buildChord(listOf(659.25, 783.99, 1046.5), durationMs = 220, volume = 0.62f),
        )
    }

    fun playCallEnd() = playViaAudioTrackAsync(route = resolvePlaybackRoute()) {
        concat(
            buildTone(freqHz = 523.25, durationMs = 90, volume = 0.56f, decay = 5.5),
            buildTone(freqHz = 349.23, durationMs = 150, volume = 0.50f, decay = 4.5),
        )
    }

    fun playPoke(pattern: PokePattern) = playViaAudioTrackAsync(route = resolvePlaybackRoute()) {
        when (pattern) {
            PokePattern.HEARTBEAT -> concat(
                buildSweep(startHz = 160.0, endHz = 66.0, durationMs = 115, volume = 0.85f),
                silence(85),
                buildSweep(startHz = 140.0, endHz = 58.0, durationMs = 135, volume = 0.80f),
            )
            PokePattern.WARM_SQUEEZE -> buildSwellChord(listOf(349.23, 440.0, 523.25), durationMs = 380, volume = 0.66f)
            PokePattern.GENTLE_TAP -> concat(
                buildHarmonicBell(freqHz = 620.0, overtoneRatio = 2.0, durationMs = 68, volume = 0.64f, decay = 7.5),
                silence(60),
                buildHarmonicBell(freqHz = 783.99, overtoneRatio = 2.0, durationMs = 82, volume = 0.66f, decay = 6.5),
            )
            PokePattern.CHECK_CHAT -> concat(
                buildHarmonicBell(freqHz = 523.25, overtoneRatio = 2.0, durationMs = 70, volume = 0.64f, decay = 6.5),
                silence(35),
                buildHarmonicBell(freqHz = 783.99, overtoneRatio = 2.0, durationMs = 110, volume = 0.68f, decay = 5.5),
            )
            PokePattern.THINKING_OF_YOU -> concat(
                buildHarmonicBell(freqHz = 587.33, overtoneRatio = 2.0, durationMs = 95, volume = 0.64f, decay = 5.5),
                buildHarmonicBell(freqHz = 880.0, overtoneRatio = 2.0, durationMs = 155, volume = 0.68f, decay = 4.5),
            )
            PokePattern.URGENT_REACH -> concat(
                buildChord(listOf(659.25, 880.0, 1046.5), durationMs = 130, volume = 0.74f),
                silence(55),
                buildChord(listOf(659.25, 880.0, 1046.5), durationMs = 170, volume = 0.74f),
            )
        }
    }

    private fun synthesizeClip(pack: SfxSoundPack, clip: SfxClip): ShortArray {
        val raw = when (clip) {
            SfxClip.TAP -> when (pack) {
                SfxSoundPack.SOFT_CHIMES -> buildHarmonicBell(freqHz = 698.46, overtoneRatio = 2.0, durationMs = 92, volume = 0.72f, decay = 6.2)
                SfxSoundPack.WARM_KALIMBA -> buildKalimbaPluck(freqHz = 392.0, durationMs = 104, volume = 0.80f)
                SfxSoundPack.MUSIC_BOX -> buildHarmonicBell(freqHz = 1174.66, overtoneRatio = 2.5, durationMs = 96, volume = 0.66f, decay = 6.5)
                SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 320.0, endHz = 880.0, durationMs = 82, volume = 0.80f)
                SfxSoundPack.SILENT -> ShortArray(0)
            }
            SfxClip.LONG_PRESS -> when (pack) {
                SfxSoundPack.WARM_KALIMBA -> concat(
                    buildKalimbaPluck(freqHz = 392.0, durationMs = 68, volume = 0.76f),
                    buildKalimbaPluck(freqHz = 523.25, durationMs = 95, volume = 0.80f),
                )
                SfxSoundPack.MUSIC_BOX -> concat(
                    buildHarmonicBell(freqHz = 1046.5, overtoneRatio = 2.5, durationMs = 58, volume = 0.64f, decay = 7.0),
                    buildHarmonicBell(freqHz = 1567.98, overtoneRatio = 2.5, durationMs = 95, volume = 0.68f, decay = 5.8),
                )
                SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 260.0, endHz = 1040.0, durationMs = 98, volume = 0.84f)
                SfxSoundPack.SOFT_CHIMES -> concat(
                    buildHarmonicBell(freqHz = 523.25, overtoneRatio = 2.0, durationMs = 66, volume = 0.68f, decay = 6.5),
                    buildHarmonicBell(freqHz = 783.99, overtoneRatio = 2.0, durationMs = 100, volume = 0.74f, decay = 5.5),
                )
                SfxSoundPack.SILENT -> ShortArray(0)
            }
            SfxClip.REACTION -> when (pack) {
                SfxSoundPack.WARM_KALIMBA -> buildKalimbaPluck(freqHz = 587.33, durationMs = 105, volume = 0.80f)
                SfxSoundPack.MUSIC_BOX -> concat(
                    buildHarmonicBell(freqHz = 1318.5, overtoneRatio = 2.5, durationMs = 58, volume = 0.62f, decay = 7.0),
                    buildHarmonicBell(freqHz = 1760.0, overtoneRatio = 2.5, durationMs = 100, volume = 0.68f, decay = 5.5),
                )
                SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 360.0, endHz = 1160.0, durationMs = 90, volume = 0.84f)
                SfxSoundPack.SOFT_CHIMES -> buildBubblePop(startHz = 480.0, endHz = 1020.0, durationMs = 92, volume = 0.74f)
                SfxSoundPack.SILENT -> ShortArray(0)
            }
            SfxClip.MSG_SENT -> when (pack) {
                SfxSoundPack.WARM_KALIMBA -> concat(
                    buildKalimbaPluck(freqHz = 392.0, durationMs = 70, volume = 0.76f),
                    buildKalimbaPluck(freqHz = 523.25, durationMs = 110, volume = 0.80f),
                )
                SfxSoundPack.MUSIC_BOX -> concat(
                    buildHarmonicBell(freqHz = 1046.5, overtoneRatio = 2.5, durationMs = 65, volume = 0.62f, decay = 6.5),
                    buildHarmonicBell(freqHz = 1567.98, overtoneRatio = 2.5, durationMs = 115, volume = 0.68f, decay = 5.0),
                )
                SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 340.0, endHz = 960.0, durationMs = 88, volume = 0.80f)
                SfxSoundPack.SOFT_CHIMES -> concat(
                    buildHarmonicBell(freqHz = 523.25, overtoneRatio = 2.0, durationMs = 72, volume = 0.68f, decay = 6.2),
                    buildHarmonicBell(freqHz = 783.99, overtoneRatio = 2.0, durationMs = 112, volume = 0.72f, decay = 5.2),
                )
                SfxSoundPack.SILENT -> ShortArray(0)
            }
            SfxClip.MSG_RECEIVED -> when (pack) {
                SfxSoundPack.WARM_KALIMBA -> concat(
                    buildKalimbaPluck(freqHz = 440.0, durationMs = 78, volume = 0.78f),
                    buildKalimbaPluck(freqHz = 659.25, durationMs = 125, volume = 0.82f),
                )
                SfxSoundPack.MUSIC_BOX -> concat(
                    buildHarmonicBell(freqHz = 1318.5, overtoneRatio = 2.5, durationMs = 75, volume = 0.66f, decay = 5.8),
                    buildHarmonicBell(freqHz = 1760.0, overtoneRatio = 2.5, durationMs = 125, volume = 0.70f, decay = 4.8),
                )
                SfxSoundPack.PLAYFUL_POP -> concat(
                    buildBubblePop(startHz = 380.0, endHz = 860.0, durationMs = 68, volume = 0.76f),
                    silence(24),
                    buildBubblePop(startHz = 520.0, endHz = 1120.0, durationMs = 86, volume = 0.82f),
                )
                SfxSoundPack.SOFT_CHIMES -> concat(
                    buildHarmonicBell(freqHz = 659.25, overtoneRatio = 2.0, durationMs = 82, volume = 0.72f, decay = 5.8),
                    buildHarmonicBell(freqHz = 880.0, overtoneRatio = 2.0, durationMs = 130, volume = 0.76f, decay = 4.8),
                )
                SfxSoundPack.SILENT -> ShortArray(0)
            }
            SfxClip.WHEEL_TICK -> when (pack) {
                SfxSoundPack.WARM_KALIMBA -> buildKalimbaPluck(freqHz = 480.0, durationMs = 46, volume = 0.66f)
                SfxSoundPack.MUSIC_BOX -> buildHarmonicBell(freqHz = 1480.0, overtoneRatio = 2.5, durationMs = 44, volume = 0.56f, decay = 10.0)
                SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 460.0, endHz = 780.0, durationMs = 42, volume = 0.68f)
                SfxSoundPack.SOFT_CHIMES -> buildHarmonicBell(freqHz = 920.0, overtoneRatio = 2.0, durationMs = 46, volume = 0.62f, decay = 10.0)
                SfxSoundPack.SILENT -> ShortArray(0)
            }
            SfxClip.CELEBRATION -> when (pack) {
                SfxSoundPack.WARM_KALIMBA -> concat(
                    buildKalimbaPluck(freqHz = 392.0, durationMs = 75, volume = 0.76f),
                    buildKalimbaPluck(freqHz = 493.88, durationMs = 75, volume = 0.76f),
                    buildKalimbaPluck(freqHz = 587.33, durationMs = 85, volume = 0.78f),
                    buildKalimbaPluck(freqHz = 783.99, durationMs = 175, volume = 0.82f),
                )
                SfxSoundPack.MUSIC_BOX -> concat(
                    buildHarmonicBell(freqHz = 1046.5, overtoneRatio = 2.5, durationMs = 72, volume = 0.64f, decay = 5.5),
                    buildHarmonicBell(freqHz = 1318.5, overtoneRatio = 2.5, durationMs = 72, volume = 0.64f, decay = 5.5),
                    buildHarmonicBell(freqHz = 1567.98, overtoneRatio = 2.5, durationMs = 85, volume = 0.66f, decay = 5.0),
                    buildHarmonicBell(freqHz = 2093.0, overtoneRatio = 2.0, durationMs = 175, volume = 0.70f, decay = 4.2),
                )
                else -> concat(
                    buildHarmonicBell(freqHz = 523.25, overtoneRatio = 2.0, durationMs = 78, volume = 0.70f, decay = 5.5),
                    buildHarmonicBell(freqHz = 659.25, overtoneRatio = 2.0, durationMs = 78, volume = 0.70f, decay = 5.5),
                    buildHarmonicBell(freqHz = 783.99, overtoneRatio = 2.0, durationMs = 88, volume = 0.72f, decay = 5.0),
                    buildHarmonicBell(freqHz = 1174.66, overtoneRatio = 2.0, durationMs = 185, volume = 0.76f, decay = 4.0),
                )
            }
            SfxClip.PREVIEW -> when (pack) {
                SfxSoundPack.SOFT_CHIMES -> concat(
                    buildHarmonicBell(freqHz = 587.33, overtoneRatio = 2.0, durationMs = 85, volume = 0.74f, decay = 5.8),
                    buildHarmonicBell(freqHz = 880.0, overtoneRatio = 2.0, durationMs = 135, volume = 0.78f, decay = 4.8),
                )
                SfxSoundPack.WARM_KALIMBA -> concat(
                    buildKalimbaPluck(freqHz = 329.63, durationMs = 85, volume = 0.80f),
                    buildKalimbaPluck(freqHz = 440.0, durationMs = 130, volume = 0.84f),
                )
                SfxSoundPack.MUSIC_BOX -> concat(
                    buildHarmonicBell(freqHz = 1046.5, overtoneRatio = 2.5, durationMs = 72, volume = 0.64f, decay = 6.2),
                    buildHarmonicBell(freqHz = 1318.5, overtoneRatio = 2.5, durationMs = 72, volume = 0.64f, decay = 6.2),
                    buildHarmonicBell(freqHz = 1567.98, overtoneRatio = 2.5, durationMs = 140, volume = 0.70f, decay = 4.8),
                )
                SfxSoundPack.PLAYFUL_POP -> concat(
                    buildBubblePop(startHz = 280.0, endHz = 760.0, durationMs = 68, volume = 0.80f),
                    silence(32),
                    buildBubblePop(startHz = 420.0, endHz = 1100.0, durationMs = 84, volume = 0.84f),
                )
                SfxSoundPack.SILENT -> ShortArray(0)
            }
            SfxClip.SHUTTER -> concat(
                buildTone(freqHz = 1320.0, durationMs = 32, volume = 0.70f, decay = 11.0),
                silence(18),
                buildTone(freqHz = 880.0, durationMs = 46, volume = 0.64f, decay = 9.5),
            )
            // Cute puppy double-yip chirp (warm playful upward-downward bark synth)
            SfxClip.PET_BARK -> concat(
                buildSweep(startHz = 420.0, endHz = 860.0, durationMs = 62, volume = 0.74f),
                silence(44),
                buildSweep(startHz = 480.0, endHz = 980.0, durationMs = 72, volume = 0.78f),
            )
            // Happy puppy sparkle arpeggio on belly rub / petting
            SfxClip.PET_HAPPY -> concat(
                buildBubblePop(startHz = 440.0, endHz = 740.0, durationMs = 58, volume = 0.72f),
                buildHarmonicBell(freqHz = 880.0, overtoneRatio = 2.0, durationMs = 85, volume = 0.66f, decay = 6.2),
                buildHarmonicBell(freqHz = 1174.66, overtoneRatio = 2.0, durationMs = 115, volume = 0.68f, decay = 5.2),
            )
            // Crunchy treat nibble + happy chime
            SfxClip.PET_TREAT -> concat(
                buildKalimbaPluck(freqHz = 520.0, durationMs = 42, volume = 0.74f),
                silence(28),
                buildKalimbaPluck(freqHz = 660.0, durationMs = 42, volume = 0.74f),
                silence(28),
                buildHarmonicBell(freqHz = 987.77, overtoneRatio = 2.0, durationMs = 120, volume = 0.70f, decay = 5.0),
            )
            // Warm glowing streak ignition shimmer
            SfxClip.STREAK_SPARK -> concat(
                buildSweep(startHz = 360.0, endHz = 920.0, durationMs = 80, volume = 0.72f),
                buildChord(listOf(587.33, 880.0, 1174.66), durationMs = 175, volume = 0.74f),
            )
        }
        return if (raw.isEmpty()) raw else concat(raw, silence(18))
    }

    private fun playViaAudioTrackAsync(
        route: SfxPlaybackRoute,
        force: Boolean = false,
        builder: () -> ShortArray,
    ) {
        if (!force && (!enabled || soundPack == SfxSoundPack.SILENT || route == SfxPlaybackRoute.MUTED)) return
        val effectiveRoute = if (route == SfxPlaybackRoute.MUTED) SfxPlaybackRoute.MEDIA else route
        executor.execute {
            runCatching {
                val rawSamples = builder()
                if (rawSamples.isEmpty()) return@runCatching
                val sampleRate = SAMPLE_RATE
                val usage = when (effectiveRoute) {
                    SfxPlaybackRoute.MEDIA -> AudioAttributes.USAGE_MEDIA
                    SfxPlaybackRoute.NOTIFICATION -> AudioAttributes.USAGE_NOTIFICATION
                    SfxPlaybackRoute.SYSTEM -> AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
                    SfxPlaybackRoute.MUTED -> AudioAttributes.USAGE_MEDIA
                }
                val minBufBytes = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(rawSamples.size * 2)
                val targetSamples = (minBufBytes / 2).coerceAtLeast(rawSamples.size)
                val paddedSamples = if (rawSamples.size < targetSamples) {
                    ShortArray(targetSamples).also { rawSamples.copyInto(it) }
                } else {
                    rawSamples
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(paddedSamples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                try {
                    if (track.state != AudioTrack.STATE_INITIALIZED) return@runCatching
                    track.write(paddedSamples, 0, paddedSamples.size)
                    track.play()
                    // Generous 180ms hardware output drain tail so MediaTek/OEM HAL latency never clips the sound!
                    val sleepMs = ((rawSamples.size * 1000L) / sampleRate) + 180L
                    Thread.sleep(sleepMs.coerceAtMost(900L))
                } finally {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
            }
        }
    }

    private fun buildHarmonicBell(
        freqHz: Double,
        overtoneRatio: Double,
        durationMs: Int,
        volume: Float,
        decay: Double,
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / count.coerceAtLeast(1)
            val env = exp(-decay * p) * (1.0 - exp(-55.0 * p))
            val overtoneEnv = exp(-decay * 1.8 * p)
            val wave = sin(2.0 * PI * freqHz * t) * 0.72 +
                sin(2.0 * PI * freqHz * overtoneRatio * t) * 0.28 * overtoneEnv
            val sample = wave * env * volume
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun buildKalimbaPluck(freqHz: Double, durationMs: Int, volume: Float): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / count.coerceAtLeast(1)
            val bodyEnv = exp(-5.0 * p) * (1.0 - exp(-70.0 * p))
            val woodClick = sin(2.0 * PI * freqHz * 4.2 * t) * exp(-28.0 * p) * 0.30
            val fundamental = sin(2.0 * PI * freqHz * t) * 0.78 + sin(2.0 * PI * freqHz * 2.0 * t) * 0.22 * exp(-10.0 * p)
            val sample = (fundamental * bodyEnv + woodClick) * volume
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun buildBubblePop(startHz: Double, endHz: Double, durationMs: Int, volume: Float): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        var phase = 0.0
        return ShortArray(count) { i ->
            val p = i.toDouble() / count.coerceAtLeast(1)
            val curvedP = p * p
            val freq = startHz + (endHz - startHz) * curvedP
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = sin(PI * p) * exp(-1.6 * p)
            val sample = sin(phase) * env * volume
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun buildTone(freqHz: Double, durationMs: Int, volume: Float, decay: Double): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val progress = i.toDouble() / count.coerceAtLeast(1)
            val env = exp(-decay * progress) * (1.0 - exp(-45.0 * progress))
            val sample = sin(2.0 * PI * freqHz * t) * env * volume
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun buildSweep(startHz: Double, endHz: Double, durationMs: Int, volume: Float): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        var phase = 0.0
        return ShortArray(count) { i ->
            val p = i.toDouble() / count.coerceAtLeast(1)
            val freq = startHz + (endHz - startHz) * p
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = sin(PI * p) * exp(-2.2 * p)
            val sample = sin(phase) * env * volume
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun buildChord(freqs: List<Double>, durationMs: Int, volume: Float): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val scale = volume / freqs.size.coerceAtLeast(1)
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / count.coerceAtLeast(1)
            val env = exp(-4.0 * p) * (1.0 - exp(-35.0 * p))
            var sum = 0.0
            for (f in freqs) sum += sin(2.0 * PI * f * t)
            val sample = sum * env * scale
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun buildSwellChord(freqs: List<Double>, durationMs: Int, volume: Float): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val scale = volume / freqs.size.coerceAtLeast(1)
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / count.coerceAtLeast(1)
            val env = sin(PI * p) * sin(PI * p)
            var sum = 0.0
            for (f in freqs) sum += sin(2.0 * PI * f * t)
            val sample = sum * env * scale
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun silence(durationMs: Int): ShortArray = ShortArray((SAMPLE_RATE * durationMs) / 1000)

    private fun concat(vararg chunks: ShortArray): ShortArray {
        val total = chunks.sumOf { it.size }
        val out = ShortArray(total)
        var pos = 0
        for (c in chunks) {
            c.copyInto(out, pos)
            pos += c.size
        }
        return out
    }

    companion object {
        private const val SAMPLE_RATE = 22_050

        /**
         * Pure audio stream routing decision (unit-tested):
         *  - Prefers Media when Media volume > 0 (works even on Vibrate mode when user turned Media up).
         *  - Automatically falls back to Notification (or System) when Media volume is 0 and Ringer is Normal.
         *  - Returns MUTED only when both Media is 0 and Ringer is silent/vibrate.
         */
        fun choosePlaybackRoute(
            musicVol: Int,
            notifVol: Int,
            ringVol: Int,
            ringerNormal: Boolean,
        ): SfxPlaybackRoute = when {
            musicVol > 0 -> SfxPlaybackRoute.MEDIA
            ringerNormal && notifVol > 0 -> SfxPlaybackRoute.NOTIFICATION
            ringerNormal && ringVol > 0 -> SfxPlaybackRoute.SYSTEM
            else -> SfxPlaybackRoute.MUTED
        }

        /**
         * Encodes 16-bit mono PCM samples into a standards-compliant 44-byte RIFF/WAVE header + payload
         * for zero-latency Android SoundPool loading.
         */
        fun buildWavBytes(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
            val dataBytes = samples.size * 2
            val totalSize = 44 + dataBytes
            val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("RIFF".toByteArray(Charsets.US_ASCII))
            buf.putInt(36 + dataBytes)
            buf.put("WAVE".toByteArray(Charsets.US_ASCII))
            buf.put("fmt ".toByteArray(Charsets.US_ASCII))
            buf.putInt(16) // PCM chunk size
            buf.putShort(1) // PCM format
            buf.putShort(1) // Mono
            buf.putInt(sampleRate)
            buf.putInt(sampleRate * 2) // Byte rate
            buf.putShort(2) // Block align
            buf.putShort(16) // Bits per sample
            buf.put("data".toByteArray(Charsets.US_ASCII))
            buf.putInt(dataBytes)
            for (s in samples) {
                buf.putShort(s)
            }
            return buf.array()
        }
    }
}

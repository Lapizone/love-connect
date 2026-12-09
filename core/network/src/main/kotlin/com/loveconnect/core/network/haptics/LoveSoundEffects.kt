package com.loveconnect.core.network.haptics

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import com.loveconnect.core.common.model.PokePattern
import com.loveconnect.core.common.model.SfxSoundPack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Rich, unmistakable $0-asset procedural PCM Sound Effects (SFX) synthesizer:
 *  - Routes tactile UI sounds through USAGE_MEDIA so custom sound packs are crisp and clearly audible
 *    (instead of being muted under Android's quiet STREAM_SYSTEM touch-click channel).
 *  - Every sound pack (Soft Chimes, Warm Kalimba, Music Box, Playful Pop) has a distinct harmonic timbre
 *    across taps, long-press reactions, messages, wheel ticks, shutters, and celebrations.
 */
class LoveSoundEffects(private val appContext: Context? = null) {
    private val executor = ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(2),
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

    fun playTap() = playAsync {
        when (soundPack) {
            SfxSoundPack.SOFT_CHIMES -> buildHarmonicBell(freqHz = 659.25, overtoneRatio = 2.0, durationMs = 58, volume = 0.56f, decay = 7.5)
            SfxSoundPack.WARM_KALIMBA -> buildKalimbaPluck(freqHz = 349.23, durationMs = 68, volume = 0.64f)
            SfxSoundPack.MUSIC_BOX -> buildHarmonicBell(freqHz = 1174.66, overtoneRatio = 2.5, durationMs = 62, volume = 0.50f, decay = 8.0)
            SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 310.0, endHz = 780.0, durationMs = 54, volume = 0.62f)
            SfxSoundPack.SILENT -> ShortArray(0)
        }
    }

    fun playLongPressPop() = playAsync {
        when (soundPack) {
            SfxSoundPack.WARM_KALIMBA -> concat(
                buildKalimbaPluck(freqHz = 392.0, durationMs = 55, volume = 0.62f),
                buildKalimbaPluck(freqHz = 523.25, durationMs = 75, volume = 0.64f),
            )
            SfxSoundPack.MUSIC_BOX -> concat(
                buildHarmonicBell(freqHz = 1046.5, overtoneRatio = 2.5, durationMs = 45, volume = 0.48f, decay = 8.5),
                buildHarmonicBell(freqHz = 1567.98, overtoneRatio = 2.5, durationMs = 75, volume = 0.52f, decay = 7.0),
            )
            SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 260.0, endHz = 960.0, durationMs = 82, volume = 0.68f)
            SfxSoundPack.SOFT_CHIMES -> concat(
                buildHarmonicBell(freqHz = 523.25, overtoneRatio = 2.0, durationMs = 52, volume = 0.54f, decay = 7.5),
                buildHarmonicBell(freqHz = 783.99, overtoneRatio = 2.0, durationMs = 80, volume = 0.58f, decay = 6.5),
            )
            SfxSoundPack.SILENT -> ShortArray(0)
        }
    }

    fun playReactionPop() = playAsync {
        when (soundPack) {
            SfxSoundPack.WARM_KALIMBA -> buildKalimbaPluck(freqHz = 587.33, durationMs = 85, volume = 0.66f)
            SfxSoundPack.MUSIC_BOX -> concat(
                buildHarmonicBell(freqHz = 1318.5, overtoneRatio = 2.5, durationMs = 45, volume = 0.48f, decay = 8.0),
                buildHarmonicBell(freqHz = 1760.0, overtoneRatio = 2.5, durationMs = 80, volume = 0.52f, decay = 6.5),
            )
            SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 360.0, endHz = 1120.0, durationMs = 76, volume = 0.68f)
            SfxSoundPack.SOFT_CHIMES -> buildBubblePop(startHz = 480.0, endHz = 960.0, durationMs = 78, volume = 0.58f)
            SfxSoundPack.SILENT -> ShortArray(0)
        }
    }

    fun playPackPreview(pack: SfxSoundPack) {
        if (pack == SfxSoundPack.SILENT) return
        playAsync(force = true) {
            when (pack) {
                SfxSoundPack.SOFT_CHIMES -> concat(
                    buildHarmonicBell(freqHz = 587.33, overtoneRatio = 2.0, durationMs = 75, volume = 0.58f, decay = 6.0),
                    buildHarmonicBell(freqHz = 880.0, overtoneRatio = 2.0, durationMs = 115, volume = 0.60f, decay = 5.0),
                )
                SfxSoundPack.WARM_KALIMBA -> concat(
                    buildKalimbaPluck(freqHz = 329.63, durationMs = 75, volume = 0.66f),
                    buildKalimbaPluck(freqHz = 440.0, durationMs = 110, volume = 0.68f),
                )
                SfxSoundPack.MUSIC_BOX -> concat(
                    buildHarmonicBell(freqHz = 1046.5, overtoneRatio = 2.5, durationMs = 65, volume = 0.50f, decay = 6.5),
                    buildHarmonicBell(freqHz = 1318.5, overtoneRatio = 2.5, durationMs = 65, volume = 0.50f, decay = 6.5),
                    buildHarmonicBell(freqHz = 1567.98, overtoneRatio = 2.5, durationMs = 120, volume = 0.54f, decay = 5.0),
                )
                SfxSoundPack.PLAYFUL_POP -> concat(
                    buildBubblePop(startHz = 280.0, endHz = 720.0, durationMs = 58, volume = 0.64f),
                    silence(28),
                    buildBubblePop(startHz = 420.0, endHz = 1040.0, durationMs = 72, volume = 0.68f),
                )
                SfxSoundPack.SILENT -> ShortArray(0)
            }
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
                    playAsync(force = true) {
                        buildSwellChord(listOf(440.0, 480.0), durationMs = 520, volume = 0.28f)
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

    fun playMessageSent() = playAsync {
        when (soundPack) {
            SfxSoundPack.WARM_KALIMBA -> concat(
                buildKalimbaPluck(freqHz = 392.0, durationMs = 60, volume = 0.62f),
                buildKalimbaPluck(freqHz = 523.25, durationMs = 90, volume = 0.64f),
            )
            SfxSoundPack.MUSIC_BOX -> concat(
                buildHarmonicBell(freqHz = 1046.5, overtoneRatio = 2.5, durationMs = 55, volume = 0.48f, decay = 7.0),
                buildHarmonicBell(freqHz = 1567.98, overtoneRatio = 2.5, durationMs = 95, volume = 0.52f, decay = 5.5),
            )
            SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 340.0, endHz = 920.0, durationMs = 74, volume = 0.64f)
            SfxSoundPack.SOFT_CHIMES -> concat(
                buildHarmonicBell(freqHz = 523.25, overtoneRatio = 2.0, durationMs = 62, volume = 0.54f, decay = 6.8),
                buildHarmonicBell(freqHz = 783.99, overtoneRatio = 2.0, durationMs = 92, volume = 0.56f, decay = 5.6),
            )
            SfxSoundPack.SILENT -> ShortArray(0)
        }
    }

    fun playMessageReceived() = playAsync {
        when (soundPack) {
            SfxSoundPack.WARM_KALIMBA -> concat(
                buildKalimbaPluck(freqHz = 440.0, durationMs = 68, volume = 0.64f),
                buildKalimbaPluck(freqHz = 659.25, durationMs = 110, volume = 0.66f),
            )
            SfxSoundPack.MUSIC_BOX -> concat(
                buildHarmonicBell(freqHz = 1318.5, overtoneRatio = 2.5, durationMs = 65, volume = 0.50f, decay = 6.0),
                buildHarmonicBell(freqHz = 1760.0, overtoneRatio = 2.5, durationMs = 115, volume = 0.54f, decay = 5.0),
            )
            SfxSoundPack.PLAYFUL_POP -> concat(
                buildBubblePop(startHz = 380.0, endHz = 820.0, durationMs = 55, volume = 0.60f),
                silence(24),
                buildBubblePop(startHz = 520.0, endHz = 1080.0, durationMs = 72, volume = 0.64f),
            )
            SfxSoundPack.SOFT_CHIMES -> concat(
                buildHarmonicBell(freqHz = 659.25, overtoneRatio = 2.0, durationMs = 72, volume = 0.56f, decay = 6.0),
                buildHarmonicBell(freqHz = 880.0, overtoneRatio = 2.0, durationMs = 115, volume = 0.58f, decay = 5.0),
            )
            SfxSoundPack.SILENT -> ShortArray(0)
        }
    }

    fun playShutter() = playAsync {
        // Crisp two-stage mechanical shutter click
        concat(
            buildTone(freqHz = 1320.0, durationMs = 24, volume = 0.58f, decay = 13.0),
            silence(18),
            buildTone(freqHz = 880.0, durationMs = 34, volume = 0.50f, decay = 11.0),
        )
    }

    fun playWheelTick() = playAsync {
        when (soundPack) {
            SfxSoundPack.WARM_KALIMBA -> buildKalimbaPluck(freqHz = 460.0, durationMs = 28, volume = 0.46f)
            SfxSoundPack.MUSIC_BOX -> buildHarmonicBell(freqHz = 1480.0, overtoneRatio = 2.5, durationMs = 26, volume = 0.40f, decay = 12.0)
            SfxSoundPack.PLAYFUL_POP -> buildBubblePop(startHz = 460.0, endHz = 740.0, durationMs = 26, volume = 0.48f)
            SfxSoundPack.SOFT_CHIMES -> buildHarmonicBell(freqHz = 920.0, overtoneRatio = 2.0, durationMs = 28, volume = 0.44f, decay = 12.0)
            SfxSoundPack.SILENT -> ShortArray(0)
        }
    }

    fun playCelebration() = playAsync {
        when (soundPack) {
            SfxSoundPack.WARM_KALIMBA -> concat(
                buildKalimbaPluck(freqHz = 392.0, durationMs = 70, volume = 0.62f),
                buildKalimbaPluck(freqHz = 493.88, durationMs = 70, volume = 0.62f),
                buildKalimbaPluck(freqHz = 587.33, durationMs = 80, volume = 0.64f),
                buildKalimbaPluck(freqHz = 783.99, durationMs = 165, volume = 0.66f),
            )
            SfxSoundPack.MUSIC_BOX -> concat(
                buildHarmonicBell(freqHz = 1046.5, overtoneRatio = 2.5, durationMs = 70, volume = 0.50f, decay = 5.5),
                buildHarmonicBell(freqHz = 1318.5, overtoneRatio = 2.5, durationMs = 70, volume = 0.50f, decay = 5.5),
                buildHarmonicBell(freqHz = 1567.98, overtoneRatio = 2.5, durationMs = 80, volume = 0.52f, decay = 5.0),
                buildHarmonicBell(freqHz = 2093.0, overtoneRatio = 2.0, durationMs = 165, volume = 0.54f, decay = 4.2),
            )
            else -> concat(
                buildHarmonicBell(freqHz = 523.25, overtoneRatio = 2.0, durationMs = 75, volume = 0.56f, decay = 5.5),
                buildHarmonicBell(freqHz = 659.25, overtoneRatio = 2.0, durationMs = 75, volume = 0.56f, decay = 5.5),
                buildHarmonicBell(freqHz = 783.99, overtoneRatio = 2.0, durationMs = 85, volume = 0.58f, decay = 5.0),
                buildHarmonicBell(freqHz = 1174.66, overtoneRatio = 2.0, durationMs = 175, volume = 0.60f, decay = 4.0),
            )
        }
    }

    fun playCallRingPulse(force: Boolean = false) = playAsync(force = force) {
        concat(
            buildChord(listOf(523.25, 659.25, 783.99), durationMs = 160, volume = 0.56f),
            silence(90),
            buildChord(listOf(659.25, 783.99, 1046.5), durationMs = 210, volume = 0.54f),
        )
    }

    fun playCallEnd() = playAsync {
        concat(
            buildTone(freqHz = 523.25, durationMs = 80, volume = 0.48f, decay = 6.0),
            buildTone(freqHz = 349.23, durationMs = 130, volume = 0.44f, decay = 5.0),
        )
    }

    fun playPoke(pattern: PokePattern) = playAsync {
        when (pattern) {
            PokePattern.HEARTBEAT -> concat(
                buildSweep(startHz = 155.0, endHz = 68.0, durationMs = 110, volume = 0.78f),
                silence(85),
                buildSweep(startHz = 135.0, endHz = 58.0, durationMs = 130, volume = 0.72f),
            )
            PokePattern.WARM_SQUEEZE -> concat(
                buildSwellChord(listOf(349.23, 440.0, 523.25), durationMs = 360, volume = 0.58f),
            )
            PokePattern.GENTLE_TAP -> concat(
                buildHarmonicBell(freqHz = 620.0, overtoneRatio = 2.0, durationMs = 48, volume = 0.54f, decay = 8.5),
                silence(65),
                buildHarmonicBell(freqHz = 740.0, overtoneRatio = 2.0, durationMs = 58, volume = 0.56f, decay = 7.5),
            )
            PokePattern.CHECK_CHAT -> concat(
                buildHarmonicBell(freqHz = 523.25, overtoneRatio = 2.0, durationMs = 58, volume = 0.56f, decay = 7.0),
                silence(35),
                buildHarmonicBell(freqHz = 783.99, overtoneRatio = 2.0, durationMs = 95, volume = 0.58f, decay = 6.0),
            )
            PokePattern.THINKING_OF_YOU -> concat(
                buildHarmonicBell(freqHz = 587.33, overtoneRatio = 2.0, durationMs = 88, volume = 0.56f, decay = 5.5),
                buildHarmonicBell(freqHz = 880.0, overtoneRatio = 2.0, durationMs = 145, volume = 0.58f, decay = 4.5),
            )
            PokePattern.URGENT_REACH -> concat(
                buildChord(listOf(659.25, 880.0, 1046.5), durationMs = 120, volume = 0.68f),
                silence(55),
                buildChord(listOf(659.25, 880.0, 1046.5), durationMs = 160, volume = 0.68f),
            )
        }
    }

    private fun isPhoneSilentOrVibrate(): Boolean {
        val ctx = appContext ?: return false
        return runCatching {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            am.ringerMode != AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(false)
    }

    private fun playAsync(force: Boolean = false, builder: () -> ShortArray) {
        if (!force && (!enabled || soundPack == SfxSoundPack.SILENT || isPhoneSilentOrVibrate())) return
        executor.execute {
            runCatching {
                val rawSamples = builder()
                if (rawSamples.isEmpty()) return@runCatching
                val sampleRate = SAMPLE_RATE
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
                            .setUsage(AudioAttributes.USAGE_MEDIA)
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
                    val sleepMs = ((rawSamples.size * 1000L) / sampleRate) + 32L
                    Thread.sleep(sleepMs.coerceAtMost(700L))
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
            val bodyEnv = exp(-5.2 * p) * (1.0 - exp(-70.0 * p))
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
            val env = sin(PI * p) * exp(-1.8 * p)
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
            val env = sin(PI * p) * exp(-2.5 * p)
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
            val env = exp(-4.2 * p) * (1.0 - exp(-35.0 * p))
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
    }
}

package com.loveconnect.app.feature.chat

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Compact AAC-LC (.m4a) voice note recorder for Chat.
 */
class VoiceMessageRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    fun start(onMaxDurationReached: (() -> Unit)? = null): Boolean {
        stopSilently()
        val file = File(context.cacheDir, "voice_rec_${System.currentTimeMillis()}.m4a")
        var mr: MediaRecorder? = null
        return runCatching {
            val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr = instance
            instance.setAudioSource(MediaRecorder.AudioSource.MIC)
            instance.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            instance.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            instance.setAudioSamplingRate(44_100)
            instance.setAudioEncodingBitRate(64_000)
            instance.setMaxDuration(120_000)
            instance.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    onMaxDurationReached?.invoke()
                }
            }
            instance.setOutputFile(file.absolutePath)
            instance.prepare()
            instance.start()
            recorder = instance
            outputFile = file
            startedAtMs = System.currentTimeMillis()
            true
        }.getOrElse {
            runCatching { mr?.release() }
            runCatching { file.delete() }
            false
        }
    }

    fun currentAmplitudeNormalized(): Float {
        val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (amp / 22_000f).coerceIn(0.08f, 1f)
    }

    fun elapsedMs(): Long = if (startedAtMs > 0L) (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L) else 0L

    fun stop(): Pair<File, Long>? {
        val file = outputFile
        val elapsed = elapsedMs()
        val mr = recorder
        recorder = null
        outputFile = null
        startedAtMs = 0L
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        return if (file != null && file.exists() && file.length() > 256L && elapsed >= 450L) {
            file to elapsed
        } else {
            runCatching { file?.delete() }
            null
        }
    }

    fun cancel() {
        val file = outputFile
        stopSilently()
        runCatching { file?.delete() }
    }

    private fun stopSilently() {
        val mr = recorder
        recorder = null
        outputFile = null
        startedAtMs = 0L
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
    }
}

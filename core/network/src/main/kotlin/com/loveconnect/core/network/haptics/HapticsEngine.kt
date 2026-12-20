package com.loveconnect.core.network.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.loveconnect.core.common.model.PokePattern

/**
 * Physical haptic feedback engine for tactile Pokes (Heartbeat lub-dub, Warm squeeze, Gentle tap),
 * long-press reaction pops, and crisp button confirmations.
 */
class HapticsEngine(private val context: Context) {

    @Volatile
    var enabled: Boolean = true

    private fun vibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun playPoke(pattern: PokePattern) {
        if (!enabled && pattern != PokePattern.URGENT_REACH) return
        val v = vibrator() ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val effect = if (v.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(pattern.timingsMs, pattern.amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(pattern.timingsMs, -1)
            }
            v.vibrate(effect)
        }
    }

    fun tick() {
        if (!enabled) return
        val v = vibrator() ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            } else if (v.hasAmplitudeControl()) {
                VibrationEffect.createOneShot(18L, 175)
            } else {
                VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            v.vibrate(effect)
        }
    }

    fun lightTap() {
        if (!enabled) return
        val v = vibrator() ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val effect = if (v.hasAmplitudeControl()) {
                VibrationEffect.createOneShot(14L, 140)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
            } else {
                VibrationEffect.createOneShot(14L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            v.vibrate(effect)
        }
    }

    fun longPressPop() {
        if (!enabled) return
        val v = vibrator() ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            } else if (v.hasAmplitudeControl()) {
                VibrationEffect.createOneShot(28L, 220)
            } else {
                VibrationEffect.createOneShot(28L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            v.vibrate(effect)
        }
    }

    fun error() {
        if (!enabled) return
        val v = vibrator() ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val timings = longArrayOf(0L, 35L, 50L, 45L)
            val amps = intArrayOf(0, 220, 0, 255)
            val effect = if (v.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amps, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            v.vibrate(effect)
        }
    }
}

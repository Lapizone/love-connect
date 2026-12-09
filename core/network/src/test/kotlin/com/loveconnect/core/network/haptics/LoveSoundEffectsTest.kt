package com.loveconnect.core.network.haptics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoveSoundEffectsTest {

    @Test
    fun `choosePlaybackRoute falls back to notification when media volume is muted and ringer is normal`() {
        // Exact state observed on Lapizone GT 30: STREAM_MUSIC = 0, STREAM_RING/NOTIFICATION = 14, Ringer = NORMAL
        assertEquals(
            SfxPlaybackRoute.NOTIFICATION,
            LoveSoundEffects.choosePlaybackRoute(musicVol = 0, notifVol = 14, ringVol = 14, ringerNormal = true),
        )
        assertEquals(
            SfxPlaybackRoute.SYSTEM,
            LoveSoundEffects.choosePlaybackRoute(musicVol = 0, notifVol = 0, ringVol = 10, ringerNormal = true),
        )
        // Media volume > 0 wins even if phone is on Vibrate
        assertEquals(
            SfxPlaybackRoute.MEDIA,
            LoveSoundEffects.choosePlaybackRoute(musicVol = 6, notifVol = 0, ringVol = 0, ringerNormal = false),
        )
        // Both muted -> stay quietly muted
        assertEquals(
            SfxPlaybackRoute.MUTED,
            LoveSoundEffects.choosePlaybackRoute(musicVol = 0, notifVol = 10, ringVol = 10, ringerNormal = false),
        )
    }

    @Test
    fun `buildWavBytes creates valid RIFF WAVE 16-bit mono header and payload`() {
        val pcm = ShortArray(100) { (it * 100).toShort() }
        val wav = LoveSoundEffects.buildWavBytes(pcm, sampleRate = 44_100)
        assertEquals(44 + 200, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
        assertTrue(wav.size > 44)
    }
}

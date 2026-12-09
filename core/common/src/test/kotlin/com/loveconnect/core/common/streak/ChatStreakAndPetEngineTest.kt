package com.loveconnect.core.common.streak

import com.loveconnect.core.common.pet.CouplePetEngine
import com.loveconnect.core.common.pet.CouplePetState
import com.loveconnect.core.common.pet.PetAccessory
import com.loveconnect.core.common.pet.PetBreedCoat
import com.loveconnect.core.common.pet.PetStage
import com.loveconnect.core.common.pet.PetTreat
import com.loveconnect.core.common.pet.PetTrick
import com.loveconnect.core.common.time.LoveTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ChatStreakAndPetEngineTest {

    @Test
    fun `chat streak grows across consecutive days and earns shield at 14 days`() {
        var st = ChatStreakState(shieldsAvailable = 1)
        val start = LocalDate.of(2026, 12, 1)
        val baseMs = 1_796_000_000_000L

        for (d in 0 until 14) {
            val day = start.plusDays(d.toLong())
            st = ChatStreakEngine.recordMessage(st, "uid_a", day, baseMs + d * 86_400_000L)
            st = ChatStreakEngine.recordMessage(st, "uid_b", day, baseMs + d * 86_400_000L + 5000L)
        }
        assertEquals(14, st.currentDays)
        assertEquals(14, st.longestDays)
        assertEquals(2, st.shieldsAvailable)
        assertEquals(ChatStreakTier.BLAZING_ROSE, ChatStreakEngine.tierForDays(st.currentDays))
        assertTrue(ChatStreakEngine.bothChattedToday(st, start.plusDays(13).toString()))
    }

    @Test
    fun `flame shield auto-protects a single missed day and rekindle restores a break within 48h`() {
        val day1 = LocalDate.of(2026, 12, 1)
        val protected = ChatStreakState(
            currentDays = 10,
            longestDays = 10,
            lastActiveDayIso = day1.toString(),
            shieldsAvailable = 1,
        )
        // Skip Dec 2, message on Dec 3 -> Flame Shield absorbs the 1-day gap!
        val afterShield = ChatStreakEngine.recordMessage(protected, "uid_a", day1.plusDays(2), 1_796_200_000_000L)
        assertEquals(11, afterShield.currentDays)
        assertEquals(0, afterShield.shieldsAvailable)

        // Now with 0 shields, skip 2 days -> breaks and saves brokenFromDays for 48h Rekindle
        val brokenAt = 1_796_500_000_000L
        val broken = ChatStreakEngine.recordMessage(afterShield, "uid_a", day1.plusDays(5), brokenAt)
        assertEquals(1, broken.currentDays)
        assertEquals(11, broken.brokenFromDays)
        assertTrue(ChatStreakEngine.canRekindle(broken, brokenAt + 3_600_000L))

        val restored = ChatStreakEngine.requestRekindle(broken, "uid_b", day1.plusDays(5), brokenAt + 3_600_000L)
        assertEquals(12, restored.currentDays)
        assertEquals(0, restored.brokenFromDays)
        assertFalse(ChatStreakEngine.canRekindle(restored, brokenAt + 7_200_000L))
    }

    @Test
    fun `streak flame tiers evolve through all TikTok-style relationship milestones`() {
        assertEquals(ChatStreakTier.DORMANT, ChatStreakEngine.tierForDays(0))
        assertEquals(ChatStreakTier.KINDLING, ChatStreakEngine.tierForDays(1))
        assertEquals(ChatStreakTier.WARM_EMBER, ChatStreakEngine.tierForDays(3))
        assertEquals(ChatStreakTier.BLAZING_ROSE, ChatStreakEngine.tierForDays(7))
        assertEquals(ChatStreakTier.HEARTFLAME, ChatStreakEngine.tierForDays(30))
        assertEquals(ChatStreakTier.HOLLOW_VIOLET, ChatStreakEngine.tierForDays(100))
        assertEquals(ChatStreakTier.CELESTIAL_BLUE, ChatStreakEngine.tierForDays(200))
        assertEquals(ChatStreakTier.ETERNAL_AURORA, ChatStreakEngine.tierForDays(365))
    }

    @Test
    fun `couple pet lazy decay floors gently and awards co-parent harmony bonus`() {
        val today = LocalDate.of(2026, 12, 9)
        val anchor = today.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val initial = CouplePetState(
            name = "Mochi",
            adoptedAtEpochMs = anchor,
            bondXp = 15,
            bellyAtAnchor = 80f,
            moodAtAnchor = 85f,
            energyAtAnchor = 50f,
            anchorEpochMs = anchor,
        )
        // After 48 hours of neglect, pet NEVER dies — floors gently at Belly 20, Mood 30, Energy 100
        val decayed = CouplePetEngine.computeLiveStats(initial, nowEpochMs = anchor + 48L * 3_600_000L, today = today.plusDays(2), hourOfDay = 14)
        assertEquals(20, decayed.belly)
        assertEquals(30, decayed.mood)
        assertEquals(100, decayed.energy)

        // Partner A feeds, Partner B pets on same day -> triggers +25 Co-Parent Harmony Bonus & evolves Tiny -> Bouncy Pup!
        val outA = CouplePetEngine.feedTreat(initial, "uid_a", "Sam", nowEpochMs = anchor + 1000L, today = today)
        assertFalse(outA.triggeredCoopBonus)
        assertEquals(12, outA.xpGained)

        val outB = CouplePetEngine.petBelly(outA.state, "uid_b", "Alex", nowEpochMs = anchor + 2000L, today = today)
        assertTrue(outB.triggeredCoopBonus)
        assertEquals(8 + 25, outB.xpGained)
        assertNotNull(outB.evolvedTo)
        assertEquals(PetStage.BOUNCY_PUP, outB.evolvedTo)
        assertTrue(PetAccessory.HEART_BANDANA in CouplePetEngine.unlockedAccessories(PetStage.BOUNCY_PUP))
    }

    @Test
    fun `couple pet grows automatically each day and discreet health dialogue avoids clinical terms`() {
        val zone = ZoneId.of("UTC")
        val day1 = LocalDate.of(2026, 12, 1)
        val adoptedMs = day1.atStartOfDay(zone).toInstant().toEpochMilli()
        val state = CouplePetState(adoptedAtEpochMs = adoptedMs, bondXp = 10)

        assertEquals(PetStage.TINY_PUP, CouplePetEngine.stageFor(state, CouplePetEngine.ageDays(state, day1, zone)))
        assertEquals(PetStage.BOUNCY_PUP, CouplePetEngine.stageFor(state, CouplePetEngine.ageDays(state, day1.plusDays(1), zone)))
        assertEquals(PetStage.PLAYFUL_PUP, CouplePetEngine.stageFor(state, CouplePetEngine.ageDays(state, day1.plusDays(3), zone)))
        assertEquals(PetStage.FLUFFY_JUNIOR, CouplePetEngine.stageFor(state, CouplePetEngine.ageDays(state, day1.plusDays(6), zone)))
        assertEquals(PetStage.LOYAL_COMPANION, CouplePetEngine.stageFor(state, CouplePetEngine.ageDays(state, day1.plusDays(13), zone)))
        assertEquals(PetStage.SOULMATE_HOUND, CouplePetEngine.stageFor(state, CouplePetEngine.ageDays(state, day1.plusDays(29), zone)))
        assertTrue(PetTrick.ROYAL_DANCE in CouplePetEngine.unlockedTricks(PetStage.SOULMATE_HOUND))

        val discreet = CouplePetEngine.pickDialogue(
            trigger = "pill_logged",
            route = "health",
            stage = PetStage.PLAYFUL_PUP,
            ageDays = 5,
            petName = "Mochi",
            partnerName = "Alex",
            streakDays = 5,
            visualMood = com.loveconnect.core.common.pet.PetMoodVisual.HAPPY,
            hourOfDay = 20,
            discreetHealth = true,
        )
        assertFalse(discreet.contains("pill", ignoreCase = true))
    }

    @Test
    fun `whatsapp style day dividers and full message tap timestamp format cleanly`() {
        val today = LocalDate.of(2026, 12, 9)
        assertEquals("Today", LoveTimeFormatter.formatChatDayDivider(today, today))
        assertEquals("Yesterday", LoveTimeFormatter.formatChatDayDivider(today.minusDays(1), today))
        assertEquals("Mon, Dec 7", LoveTimeFormatter.formatChatDayDivider(LocalDate.of(2026, 12, 7), today))
        assertEquals("Dec 7, 2025", LoveTimeFormatter.formatChatDayDivider(LocalDate.of(2025, 12, 7), today))

        val zone = ZoneId.of("UTC")
        val epoch = LocalDate.of(2026, 12, 9).atTime(20, 15).atZone(zone).toInstant().toEpochMilli()
        assertEquals("Wed, Dec 9, 2026 · 8:15 PM", LoveTimeFormatter.formatFullDateTime(epoch, use24Hour = false, zoneId = zone))
        assertEquals("Wed, Dec 9, 2026 · 20:15", LoveTimeFormatter.formatFullDateTime(epoch, use24Hour = true, zoneId = zone))
    }

    @Test
    fun `couple pet 3-slot wardrobe migrates legacy accessory and supports treats fetch belly combo and paw mail`() {
        val today = LocalDate.of(2026, 12, 10)
        val now = today.atTime(14, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        // Legacy single-slot save migrates cleanly into neckwear slot
        val legacyState = CouplePetState(
            name = "Mochi",
            coatId = PetBreedCoat.GOLDEN_SUN.id,
            adoptedAtEpochMs = now,
            equippedAccessoryId = PetAccessory.HEART_BANDANA.id,
            anchorEpochMs = now,
        )
        val migrated = CouplePetEngine.resolveEquippedSlots(legacyState)
        assertEquals(null, migrated.headwear)
        assertEquals(PetAccessory.HEART_BANDANA, migrated.neckwear)
        assertEquals(null, migrated.eyewearAura)

        // Multi-slot explicit outfits override legacy field cleanly
        val styled = legacyState.copy(
            equippedHeadwearId = PetAccessory.COZY_BERET.id,
            equippedNeckwearId = PetAccessory.HEART_BANDANA.id,
            equippedEyewearId = PetAccessory.ROUND_GLASSES.id,
        )
        val slots = CouplePetEngine.resolveEquippedSlots(styled)
        assertEquals(PetAccessory.COZY_BERET, slots.headwear)
        assertEquals(PetAccessory.HEART_BANDANA, slots.neckwear)
        assertEquals(PetAccessory.ROUND_GLASSES, slots.eyewearAura)

        // Specific treats, belly combo, fetch high score, and paw-mail delivery
        val afterTreat = CouplePetEngine.feedSpecificTreat(styled, "uid_a", "Sam", PetTreat.HONEY_PANCAKE, now + 1000L, today)
        assertEquals(15, afterTreat.xpGained)

        val afterCombo = CouplePetEngine.recordBellyCombo(afterTreat.state, "uid_a", "Sam", comboCount = 8, now + 2000L, today)
        assertEquals(1, afterCombo.state.totalBellyCombos)
        assertEquals(16, afterCombo.xpGained)

        val afterFetch = CouplePetEngine.recordFetchScore(afterCombo.state, "uid_b", "Alex", score = 14, now + 3000L, today)
        assertEquals(14, afterFetch.state.fetchBestScore)
        assertTrue(afterFetch.triggeredCoopBonus)

        val afterDelivery = CouplePetEngine.sendLoveDelivery(afterFetch.state, "uid_b", "Alex", "Drink water baby!", now + 4000L, today)
        assertEquals("Drink water baby!", afterDelivery.state.lastDeliveryNote)

        val merged = CouplePetEngine.merge(afterCombo.state, afterDelivery.state)
        assertEquals(14, merged.fetchBestScore)
        assertEquals("Drink water baby!", merged.lastDeliveryNote)
        assertTrue(CouplePetEngine.drawPuppyFortune(3, "Alex", "Mochi").prompt.isNotBlank())
    }
}

package com.loveconnect.core.common.pet

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Six visible growth stages for the shared couple dog companion.
 * Grows automatically each calendar day AND accelerates as both partners feed, pet, and play together.
 */
enum class PetStage(
    val level: Int,
    val title: String,
    val minDays: Int,
    val minXp: Int,
    val sizeScale: Float,
    val perkSummary: String,
) {
    TINY_PUP(1, "Tiny Pup", 1, 0, 0.90f, "Velvet puppy ears, Rose Bow & starter collar"),
    BOUNCY_PUP(2, "Bouncy Pup", 2, 40, 0.95f, "Heart Bandana, Cozy Beret & Round Glasses"),
    PLAYFUL_PUP(3, "Playful Pup", 4, 110, 1.00f, "Perky ears, Sprout Leaf, Knit Scarf & Heart Shades"),
    FLUFFY_JUNIOR(4, "Fluffy Junior", 7, 220, 1.05f, "Plush chest ruff, Flower Crown, Bowtie & Heart Aura"),
    LOYAL_COMPANION(5, "Loyal Companion", 14, 450, 1.10f, "Glossy coat, Star Crown, Love Cape & Heart Fetch"),
    SOULMATE_HOUND(6, "Soulmate Hound", 30, 900, 1.15f, "Soulmate Halo, Starlight Aura & Royal Dance"),
}

enum class PetEarStyle {
    POINTED_PLUSH,
    FLOPPY_VELVET,
}

enum class PetBreedCoat(
    val id: String,
    val label: String,
    val primaryHex: Long,
    val highlightHex: Long,
    val shadowHex: Long,
    val bellyHex: Long,
    val earHex: Long,
    val earStyle: PetEarStyle = PetEarStyle.POINTED_PLUSH,
) {
    SHIBA_CREAM(
        id = "shiba_cream",
        label = "Cream Shiba",
        primaryHex = 0xFFE9AF72,
        highlightHex = 0xFFF7CFA0,
        shadowHex = 0xFFC78446,
        bellyHex = 0xFFFFF5E6,
        earHex = 0xFFCC8547,
        earStyle = PetEarStyle.POINTED_PLUSH,
    ),
    CORGI_TOAST(
        id = "corgi_toast",
        label = "Honey Corgi",
        primaryHex = 0xFFDD8A42,
        highlightHex = 0xFFF3B474,
        shadowHex = 0xFFB06122,
        bellyHex = 0xFFFFF8EE,
        earHex = 0xFFB56326,
        earStyle = PetEarStyle.POINTED_PLUSH,
    ),
    GOLDEN_SUN(
        id = "golden_sun",
        label = "Sunny Golden",
        primaryHex = 0xFFF0C46B,
        highlightHex = 0xFFFFDF9B,
        shadowHex = 0xFFC8943D,
        bellyHex = 0xFFFFF8E4,
        earHex = 0xFFD0983E,
        earStyle = PetEarStyle.FLOPPY_VELVET,
    ),
    POODLE_CLOUD(
        id = "poodle_cloud",
        label = "Cloud Bichon",
        primaryHex = 0xFFF7EFEA,
        highlightHex = 0xFFFFFFFF,
        shadowHex = 0xFFD9C7BE,
        bellyHex = 0xFFFFFFFF,
        earHex = 0xFFE3CFC6,
        earStyle = PetEarStyle.FLOPPY_VELVET,
    ),
    HUSKY_MOON(
        id = "husky_moon",
        label = "Moon Husky",
        primaryHex = 0xFF77869C,
        highlightHex = 0xFF9FB0C7,
        shadowHex = 0xFF515E73,
        bellyHex = 0xFFF4F7FC,
        earHex = 0xFF475266,
        earStyle = PetEarStyle.POINTED_PLUSH,
    ),
    DACHSHUND_MOCHA(
        id = "dachshund_mocha",
        label = "Mocha Pup",
        primaryHex = 0xFF7D5340,
        highlightHex = 0xFFA2715A,
        shadowHex = 0xFF563527,
        bellyHex = 0xFFEBC59E,
        earHex = 0xFF5A3728,
        earStyle = PetEarStyle.FLOPPY_VELVET,
    ),
    ;

    companion object {
        fun fromId(id: String): PetBreedCoat = entries.firstOrNull { it.id == id } ?: SHIBA_CREAM
    }
}

enum class PetAccessorySlot(val label: String) {
    HEADWEAR("Headwear"),
    NECKWEAR("Neck & Outfit"),
    EYEWEAR_AURA("Glasses & Aura"),
}

enum class PetAccessory(
    val id: String,
    val label: String,
    val minStage: PetStage,
    val slot: PetAccessorySlot,
) {
    NONE("none", "Natural", PetStage.TINY_PUP, PetAccessorySlot.HEADWEAR),

    // Headwear slot
    TINY_BOW("tiny_bow", "Rose Bow", PetStage.TINY_PUP, PetAccessorySlot.HEADWEAR),
    COZY_BERET("cozy_beret", "Cozy Beret", PetStage.BOUNCY_PUP, PetAccessorySlot.HEADWEAR),
    SPROUT_LEAF("sprout_leaf", "Sprout Leaf", PetStage.PLAYFUL_PUP, PetAccessorySlot.HEADWEAR),
    FLOWER_CROWN("flower_crown", "Flower Crown", PetStage.FLUFFY_JUNIOR, PetAccessorySlot.HEADWEAR),
    STAR_CROWN("star_crown", "Star Crown", PetStage.LOYAL_COMPANION, PetAccessorySlot.HEADWEAR),
    ANGEL_HALO("angel_halo", "Soulmate Halo", PetStage.SOULMATE_HOUND, PetAccessorySlot.HEADWEAR),

    // Neckwear / Outfit slot
    PEARL_BELL("pearl_bell", "Gold Bell", PetStage.TINY_PUP, PetAccessorySlot.NECKWEAR),
    HEART_BANDANA("heart_bandana", "Heart Bandana", PetStage.BOUNCY_PUP, PetAccessorySlot.NECKWEAR),
    COZY_SCARF("cozy_scarf", "Knit Scarf", PetStage.PLAYFUL_PUP, PetAccessorySlot.NECKWEAR),
    VELVET_BOWTIE("velvet_bowtie", "Velvet Bowtie", PetStage.FLUFFY_JUNIOR, PetAccessorySlot.NECKWEAR),
    LOVE_CAPE("love_cape", "Love Cape", PetStage.LOYAL_COMPANION, PetAccessorySlot.NECKWEAR),

    // Eyewear & Aura slot
    SPARKLE_CHEEKS("sparkle_cheeks", "Sparkle Blush", PetStage.TINY_PUP, PetAccessorySlot.EYEWEAR_AURA),
    ROUND_GLASSES("round_glasses", "Round Glasses", PetStage.BOUNCY_PUP, PetAccessorySlot.EYEWEAR_AURA),
    HEART_SHADES("heart_shades", "Heart Shades", PetStage.PLAYFUL_PUP, PetAccessorySlot.EYEWEAR_AURA),
    HEART_AURA("heart_aura", "Heart Aura", PetStage.FLUFFY_JUNIOR, PetAccessorySlot.EYEWEAR_AURA),
    STAR_AURA("star_aura", "Starlight Aura", PetStage.SOULMATE_HOUND, PetAccessorySlot.EYEWEAR_AURA),
    ;

    companion object {
        fun fromId(id: String): PetAccessory = entries.firstOrNull { it.id == id } ?: NONE
        fun forSlot(slot: PetAccessorySlot): List<PetAccessory> =
            entries.filter { it != NONE && it.slot == slot }
    }
}

data class EquippedPetSlots(
    val headwear: PetAccessory?,
    val neckwear: PetAccessory?,
    val eyewearAura: PetAccessory?,
)

enum class PetTreat(
    val id: String,
    val label: String,
    val shortNote: String,
    val bellyBoost: Float,
    val moodBoost: Float,
    val energyBoost: Float,
    val xpBonus: Int,
    val reactionLine: String,
) {
    STRAWBERRY_CUP(
        id = "strawberry_cup",
        label = "Berry Cup",
        shortNote = "+28 belly · +18 mood",
        bellyBoost = 28f,
        moodBoost = 18f,
        energyBoost = 8f,
        xpBonus = 12,
        reactionLine = "Mmm!! Whipped berry cream on my nose!",
    ),
    MATCHA_BISCUIT(
        id = "matcha_biscuit",
        label = "Matcha Bone",
        shortNote = "+34 belly · +10 energy",
        bellyBoost = 34f,
        moodBoost = 12f,
        energyBoost = 10f,
        xpBonus = 12,
        reactionLine = "Cronch cronch! Cozy matcha biscuit heaven!",
    ),
    HEART_BONE(
        id = "heart_bone",
        label = "Heart Cookie",
        shortNote = "+38 belly · +14 XP",
        bellyBoost = 38f,
        moodBoost = 14f,
        energyBoost = 6f,
        xpBonus = 14,
        reactionLine = "A heart cookie baked with love! Wagging extra fast!",
    ),
    HONEY_PANCAKE(
        id = "honey_pancake",
        label = "Honey Cake",
        shortNote = "+42 belly · +20 mood",
        bellyBoost = 42f,
        moodBoost = 20f,
        energyBoost = 12f,
        xpBonus = 15,
        reactionLine = "Fluffy honey pancake!! Best breakfast ever!",
    ),
    PUPPUCCINO(
        id = "puppuccino",
        label = "Puppuccino",
        shortNote = "+24 mood · +22 energy",
        bellyBoost = 20f,
        moodBoost = 24f,
        energyBoost = 22f,
        xpBonus = 14,
        reactionLine = "Foam mustache unlocked!! Zoomies charged to 100%!",
    ),
    ;

    companion object {
        fun fromId(id: String): PetTreat = entries.firstOrNull { it.id == id } ?: STRAWBERRY_CUP
    }
}

enum class PetTrick(
    val id: String,
    val label: String,
    val minStage: PetStage,
    val reactionLine: String,
) {
    HAPPY_HOP("hop", "Happy hop", PetStage.TINY_PUP, "Boing! Did you see how high I jumped?!"),
    TAIL_TURBO("wag", "Turbo wag", PetStage.TINY_PUP, "Tail propeller at 100% power! Lift-off!"),
    SPIN_AROUND("spin", "Spin around", PetStage.BOUNCY_PUP, "Wheee! 360 dizzy pup spin!"),
    PLAY_BOW("bow", "Play bow", PetStage.PLAYFUL_PUP, "Front paws down! Let's play!"),
    ROLLOVER("roll", "Roll over", PetStage.FLUFFY_JUNIOR, "Ta-da! Belly up for extra rubs!"),
    HEART_FETCH("fetch", "Heart fetch", PetStage.LOYAL_COMPANION, "Caught a floating heart just for you two!"),
    ROYAL_DANCE("dance", "Royal dance", PetStage.SOULMATE_HOUND, "Starlight wiggle dance unlocked!"),
}

enum class PetMoodVisual {
    ECSTATIC,
    HAPPY,
    CURIOUS,
    HUNGRY,
    SLEEPY,
}

data class PuppyFortune(
    val category: String,
    val prompt: String,
)

@Serializable
data class PartnerPetCareDto(
    val lastFedAtMs: Long = 0L,
    val lastPettedAtMs: Long = 0L,
    val lastTrickAtMs: Long = 0L,
    val lastCareDayIso: String = "",
    val totalActions: Int = 0,
)

@Serializable
data class CouplePetState(
    val name: String = "Mochi",
    val coatId: String = PetBreedCoat.SHIBA_CREAM.id,
    val adoptedAtEpochMs: Long = 0L,
    val bondXp: Int = 15,
    val bellyAtAnchor: Float = 84f,
    val moodAtAnchor: Float = 88f,
    val energyAtAnchor: Float = 96f,
    val anchorEpochMs: Long = 0L,
    val equippedAccessoryId: String = PetAccessory.NONE.id,
    val equippedHeadwearId: String = "",
    val equippedNeckwearId: String = "",
    val equippedEyewearId: String = "",
    val fetchBestScore: Int = 0,
    val totalBellyCombos: Int = 0,
    val lastDeliveryNote: String = "",
    val lastDeliveryFromUid: String = "",
    val lastDeliveryFromName: String = "",
    val lastDeliveryEpochMs: Long = 0L,
    val lastCoopBonusDayIso: String = "",
    val lastActionByUid: String = "",
    val lastActionByName: String = "",
    val lastActionSummary: String = "",
    val lastActionEpochMs: Long = 0L,
    val byUid: Map<String, PartnerPetCareDto> = emptyMap(),
    val updatedAtEpochMs: Long = 0L,
)

data class LivePetStats(
    val belly: Int,
    val mood: Int,
    val energy: Int,
    val ageDays: Int,
    val stage: PetStage,
    val visualMood: PetMoodVisual,
    val xpToNextStage: Int,
    val stageProgress: Float,
    val coopHarmonyToday: Boolean,
)

object CouplePetEngine {

    private const val BELLY_DECAY_PER_HOUR = 3.5f
    private const val MOOD_DECAY_PER_HOUR = 2.6f
    private const val ENERGY_REGEN_PER_HOUR = 10.0f
    private const val MIN_BELLY_FLOOR = 20f
    private const val MIN_MOOD_FLOOR = 30f

    /**
     * Resolves the 3 independent wardrobe slots while transparently migrating any legacy
     * single-slot [CouplePetState.equippedAccessoryId] from v1.0.3 saves.
     */
    fun resolveEquippedSlots(state: CouplePetState): EquippedPetSlots {
        val hasExplicitSlots = state.equippedHeadwearId.isNotBlank() ||
            state.equippedNeckwearId.isNotBlank() ||
            state.equippedEyewearId.isNotBlank()

        if (hasExplicitSlots) {
            val head = PetAccessory.fromId(state.equippedHeadwearId)
                .takeIf { it != PetAccessory.NONE && it.slot == PetAccessorySlot.HEADWEAR }
            val neck = PetAccessory.fromId(state.equippedNeckwearId)
                .takeIf { it != PetAccessory.NONE && it.slot == PetAccessorySlot.NECKWEAR }
            val eye = PetAccessory.fromId(state.equippedEyewearId)
                .takeIf { it != PetAccessory.NONE && it.slot == PetAccessorySlot.EYEWEAR_AURA }
            return EquippedPetSlots(headwear = head, neckwear = neck, eyewearAura = eye)
        }

        val legacy = PetAccessory.fromId(state.equippedAccessoryId)
        if (legacy == PetAccessory.NONE) {
            return EquippedPetSlots(headwear = null, neckwear = null, eyewearAura = null)
        }
        return EquippedPetSlots(
            headwear = legacy.takeIf { it.slot == PetAccessorySlot.HEADWEAR },
            neckwear = legacy.takeIf { it.slot == PetAccessorySlot.NECKWEAR },
            eyewearAura = legacy.takeIf { it.slot == PetAccessorySlot.EYEWEAR_AURA },
        )
    }

    fun ageDays(
        state: CouplePetState,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Int {
        if (state.adoptedAtEpochMs <= 0L) return 1
        val adopted = Instant.ofEpochMilli(state.adoptedAtEpochMs).atZone(zoneId).toLocalDate()
        return (ChronoUnit.DAYS.between(adopted, today).toInt() + 1).coerceAtLeast(1)
    }

    fun stageFor(state: CouplePetState, ageDays: Int): PetStage {
        val byDay = PetStage.entries.last { ageDays >= it.minDays }
        val byXp = PetStage.entries.last { state.bondXp >= it.minXp }
        return if (byDay.level >= byXp.level) byDay else byXp
    }

    fun computeLiveStats(
        state: CouplePetState,
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
        hourOfDay: Int = Instant.ofEpochMilli(nowEpochMs).atZone(ZoneId.systemDefault()).hour,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): LivePetStats {
        val anchor = if (state.anchorEpochMs > 0L) state.anchorEpochMs else nowEpochMs
        val hoursElapsed = ((nowEpochMs - anchor).coerceAtLeast(0L) / 3_600_000f).coerceAtMost(72f)

        val belly = (state.bellyAtAnchor - hoursElapsed * BELLY_DECAY_PER_HOUR).coerceIn(MIN_BELLY_FLOOR, 100f).toInt()
        val mood = (state.moodAtAnchor - hoursElapsed * MOOD_DECAY_PER_HOUR).coerceIn(MIN_MOOD_FLOOR, 100f).toInt()
        val energy = (state.energyAtAnchor + hoursElapsed * ENERGY_REGEN_PER_HOUR).coerceIn(10f, 100f).toInt()

        val days = ageDays(state, today, zoneId)
        val stage = stageFor(state, days)
        val nextStage = PetStage.entries.firstOrNull { it.level == stage.level + 1 }
        val xpNeeded = if (nextStage != null) (nextStage.minXp - state.bondXp).coerceAtLeast(0) else 0
        val stageProg = if (nextStage == null) {
            1f
        } else {
            val xpSpan = (nextStage.minXp - stage.minXp).coerceAtLeast(1)
            val xpFrac = ((state.bondXp - stage.minXp).toFloat() / xpSpan).coerceIn(0f, 1f)
            val daySpan = (nextStage.minDays - stage.minDays).coerceAtLeast(1)
            val dayFrac = ((days - stage.minDays).toFloat() / daySpan).coerceIn(0f, 1f)
            maxOf(xpFrac, dayFrac).coerceIn(0.05f, 1f)
        }

        val isLateNight = hourOfDay >= 23 || hourOfDay < 6
        val visualMood = when {
            isLateNight || energy < 25 -> PetMoodVisual.SLEEPY
            belly < 36 -> PetMoodVisual.HUNGRY
            mood >= 82 && belly >= 65 -> PetMoodVisual.ECSTATIC
            mood >= 60 -> PetMoodVisual.HAPPY
            else -> PetMoodVisual.CURIOUS
        }
        val todayIso = today.toString()
        val coopToday = state.lastCoopBonusDayIso == todayIso ||
            state.byUid.values.count { it.lastCareDayIso == todayIso } >= 2

        return LivePetStats(
            belly = belly,
            mood = mood,
            energy = energy,
            ageDays = days,
            stage = stage,
            visualMood = visualMood,
            xpToNextStage = xpNeeded,
            stageProgress = stageProg,
            coopHarmonyToday = coopToday,
        )
    }

    fun unlockedAccessories(stage: PetStage): List<PetAccessory> =
        PetAccessory.entries.filter { stage.level >= it.minStage.level }

    fun unlockedTricks(stage: PetStage): List<PetTrick> =
        PetTrick.entries.filter { stage.level >= it.minStage.level }

    data class CareOutcome(
        val state: CouplePetState,
        val xpGained: Int,
        val triggeredCoopBonus: Boolean,
        val evolvedTo: PetStage?,
    )

    fun feedTreat(
        state: CouplePetState,
        actorUid: String,
        actorName: String,
        treatName: String = "crunchy biscuit",
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
    ): CareOutcome = applyCareAction(
        state = state,
        actorUid = actorUid,
        actorName = actorName,
        bellyDelta = 32f,
        moodDelta = 12f,
        energyDelta = 8f,
        baseXp = 12,
        summary = "$actorName fed ${state.name} a $treatName",
        nowEpochMs = nowEpochMs,
        today = today,
        isFeed = true,
    )

    fun feedSpecificTreat(
        state: CouplePetState,
        actorUid: String,
        actorName: String,
        treat: PetTreat,
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
    ): CareOutcome = applyCareAction(
        state = state,
        actorUid = actorUid,
        actorName = actorName,
        bellyDelta = treat.bellyBoost,
        moodDelta = treat.moodBoost,
        energyDelta = treat.energyBoost,
        baseXp = treat.xpBonus,
        summary = "$actorName gave ${state.name} a ${treat.label.lowercase()}",
        nowEpochMs = nowEpochMs,
        today = today,
        isFeed = true,
    )

    fun petBelly(
        state: CouplePetState,
        actorUid: String,
        actorName: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
    ): CareOutcome = applyCareAction(
        state = state,
        actorUid = actorUid,
        actorName = actorName,
        bellyDelta = 0f,
        moodDelta = 18f,
        energyDelta = 4f,
        baseXp = 8,
        summary = "$actorName gave ${state.name} belly rubs",
        nowEpochMs = nowEpochMs,
        today = today,
        isPet = true,
    )

    fun recordBellyCombo(
        state: CouplePetState,
        actorUid: String,
        actorName: String,
        comboCount: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
    ): CareOutcome {
        val clamped = comboCount.coerceIn(1, 20)
        val out = applyCareAction(
            state = state,
            actorUid = actorUid,
            actorName = actorName,
            bellyDelta = 0f,
            moodDelta = (14f + clamped * 1.5f).coerceAtMost(32f),
            energyDelta = 6f,
            baseXp = (8 + clamped).coerceAtMost(22),
            summary = "$actorName hit a ${clamped}x belly rub combo on ${state.name}",
            nowEpochMs = nowEpochMs,
            today = today,
            isPet = true,
        )
        return out.copy(state = out.state.copy(totalBellyCombos = out.state.totalBellyCombos + 1))
    }

    fun playTrick(
        state: CouplePetState,
        actorUid: String,
        actorName: String,
        trick: PetTrick,
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
    ): CareOutcome = applyCareAction(
        state = state,
        actorUid = actorUid,
        actorName = actorName,
        bellyDelta = -4f,
        moodDelta = 20f,
        energyDelta = -8f,
        baseXp = 10,
        summary = "$actorName played ${trick.label.lowercase()} with ${state.name}",
        nowEpochMs = nowEpochMs,
        today = today,
        isTrick = true,
    )

    fun recordFetchScore(
        state: CouplePetState,
        actorUid: String,
        actorName: String,
        score: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
    ): CareOutcome {
        val clamped = score.coerceIn(0, 60)
        val out = applyCareAction(
            state = state,
            actorUid = actorUid,
            actorName = actorName,
            bellyDelta = -5f,
            moodDelta = (16f + clamped).coerceAtMost(34f),
            energyDelta = -10f,
            baseXp = (8 + clamped).coerceAtMost(28),
            summary = "$actorName caught $clamped hearts playing Fetch with ${state.name}",
            nowEpochMs = nowEpochMs,
            today = today,
            isTrick = true,
        )
        return out.copy(state = out.state.copy(fetchBestScore = maxOf(out.state.fetchBestScore, clamped)))
    }

    fun sendLoveDelivery(
        state: CouplePetState,
        actorUid: String,
        actorName: String,
        note: String,
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
    ): CareOutcome {
        val clean = note.trim().take(120)
        val out = applyCareAction(
            state = state,
            actorUid = actorUid,
            actorName = actorName,
            bellyDelta = 0f,
            moodDelta = 15f,
            energyDelta = -2f,
            baseXp = 12,
            summary = "$actorName sent a paw-mail note via ${state.name}",
            nowEpochMs = nowEpochMs,
            today = today,
            isTrick = true,
        )
        return out.copy(
            state = out.state.copy(
                lastDeliveryNote = clean,
                lastDeliveryFromUid = actorUid,
                lastDeliveryFromName = actorName,
                lastDeliveryEpochMs = nowEpochMs,
            ),
        )
    }

    fun awardPassiveCoupleXp(
        state: CouplePetState,
        xp: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): CouplePetState {
        val adopted = if (state.adoptedAtEpochMs > 0L) state.adoptedAtEpochMs else nowEpochMs
        return state.copy(
            adoptedAtEpochMs = adopted,
            bondXp = state.bondXp + xp.coerceAtLeast(1),
            updatedAtEpochMs = maxOf(state.updatedAtEpochMs, nowEpochMs),
        )
    }

    private fun applyCareAction(
        state: CouplePetState,
        actorUid: String,
        actorName: String,
        bellyDelta: Float,
        moodDelta: Float,
        energyDelta: Float,
        baseXp: Int,
        summary: String,
        nowEpochMs: Long,
        today: LocalDate,
        isFeed: Boolean = false,
        isPet: Boolean = false,
        isTrick: Boolean = false,
    ): CareOutcome {
        val adopted = if (state.adoptedAtEpochMs > 0L) state.adoptedAtEpochMs else nowEpochMs
        val live = computeLiveStats(state.copy(adoptedAtEpochMs = adopted), nowEpochMs, today)
        val beforeStage = live.stage
        val todayIso = today.toString()

        val prevActor = state.byUid[actorUid] ?: PartnerPetCareDto()
        val updatedActor = prevActor.copy(
            lastFedAtMs = if (isFeed) nowEpochMs else prevActor.lastFedAtMs,
            lastPettedAtMs = if (isPet) nowEpochMs else prevActor.lastPettedAtMs,
            lastTrickAtMs = if (isTrick) nowEpochMs else prevActor.lastTrickAtMs,
            lastCareDayIso = todayIso,
            totalActions = prevActor.totalActions + 1,
        )
        val updatedByUid = state.byUid + (actorUid to updatedActor)
        val bothCaredToday = updatedByUid.values.count { it.lastCareDayIso == todayIso } >= 2
        val triggeredCoop = bothCaredToday && state.lastCoopBonusDayIso != todayIso
        val totalXpGain = baseXp + if (triggeredCoop) 25 else 0

        val next = state.copy(
            adoptedAtEpochMs = adopted,
            bondXp = state.bondXp + totalXpGain,
            bellyAtAnchor = (live.belly + bellyDelta).coerceIn(MIN_BELLY_FLOOR, 100f),
            moodAtAnchor = (live.mood + moodDelta).coerceIn(MIN_MOOD_FLOOR, 100f),
            energyAtAnchor = (live.energy + energyDelta).coerceIn(10f, 100f),
            anchorEpochMs = nowEpochMs,
            lastCoopBonusDayIso = if (triggeredCoop) todayIso else state.lastCoopBonusDayIso,
            lastActionByUid = actorUid,
            lastActionByName = actorName,
            lastActionSummary = summary,
            lastActionEpochMs = nowEpochMs,
            byUid = updatedByUid,
            updatedAtEpochMs = maxOf(state.updatedAtEpochMs, nowEpochMs),
        )
        val afterStage = stageFor(next, ageDays(next, today))
        return CareOutcome(
            state = next,
            xpGained = totalXpGain,
            triggeredCoopBonus = triggeredCoop,
            evolvedTo = if (afterStage.level > beforeStage.level) afterStage else null,
        )
    }

    fun merge(local: CouplePetState, remote: CouplePetState): CouplePetState {
        val latest = if (remote.updatedAtEpochMs >= local.updatedAtEpochMs) remote else local
        val mergedByUid = (local.byUid.keys + remote.byUid.keys).associateWith { uid ->
            val a = local.byUid[uid]
            val b = remote.byUid[uid]
            when {
                a == null -> b!!
                b == null -> a
                b.totalActions >= a.totalActions -> b
                else -> a
            }
        }
        val earliestAdopted = listOf(local.adoptedAtEpochMs, remote.adoptedAtEpochMs)
            .filter { it > 0L }
            .minOrNull() ?: 0L
        val latestDelivery = if (remote.lastDeliveryEpochMs >= local.lastDeliveryEpochMs) remote else local
        return latest.copy(
            adoptedAtEpochMs = earliestAdopted,
            bondXp = maxOf(local.bondXp, remote.bondXp),
            fetchBestScore = maxOf(local.fetchBestScore, remote.fetchBestScore),
            totalBellyCombos = maxOf(local.totalBellyCombos, remote.totalBellyCombos),
            lastDeliveryNote = latestDelivery.lastDeliveryNote,
            lastDeliveryFromUid = latestDelivery.lastDeliveryFromUid,
            lastDeliveryFromName = latestDelivery.lastDeliveryFromName,
            lastDeliveryEpochMs = latestDelivery.lastDeliveryEpochMs,
            lastCoopBonusDayIso = maxOf(local.lastCoopBonusDayIso, remote.lastCoopBonusDayIso),
            byUid = mergedByUid,
            updatedAtEpochMs = maxOf(local.updatedAtEpochMs, remote.updatedAtEpochMs),
        )
    }

    fun drawPuppyFortune(seed: Int, partnerName: String, petName: String = "Mochi"): PuppyFortune {
        val p = partnerName.ifBlank { "your love" }
        val deck = listOf(
            PuppyFortune("Sweet Dare", "Send $p a 1-sentence compliment about something tiny you noticed recently."),
            PuppyFortune("Cozy Quest", "Snap a quick photo of what is right in front of you and send it to $p's widget!"),
            PuppyFortune("Paw Fortune", "$petName predicts an unplanned laugh together within the next 24 hours."),
            PuppyFortune("Mini Dare", "Send $p a Heartbeat poke right now with a 3-word secret message."),
            PuppyFortune("Date Spark", "Pick the next dessert or snack you two are sharing and drop it on your Calendar."),
            PuppyFortune("Paw Fortune", "Your cozy streak energy is magnetic today. Extra hugs are guaranteed."),
            PuppyFortune("Sweet Dare", "Tell $p the exact moment today when they crossed your mind."),
            PuppyFortune("Cozy Quest", "Record a quick voice note or call $p just to hear their laugh for 30 seconds."),
            PuppyFortune("Mini Dare", "Write a 1-line sticky note on Notes & Tasks for $p to discover later."),
            PuppyFortune("Paw Fortune", "$petName sniffed the future: one of you owes the other a shoulder massage tonight."),
            PuppyFortune("Sweet Dare", "Send your absolute favorite meme GIF to $p in Chat with zero context."),
            PuppyFortune("Date Spark", "Drop a pin on Atlas for a place you still want to visit together this year."),
            PuppyFortune("Mini Dare", "Give $p a silly new nickname for the next 2 hours and commit to it."),
            PuppyFortune("Paw Fortune", "Lucky paws! Whatever small stress you have today melts faster when you share it with $p."),
            PuppyFortune("Sweet Dare", "Tell $p one small thing they do that always makes you feel safe."),
            PuppyFortune("Cozy Quest", "Drink a full glass of water right now and remind $p to hydrate too!"),
            PuppyFortune("Mini Dare", "Take a goofy selfie with Heart Bokeh or Retro VHS filter and send it in Chat."),
            PuppyFortune("Paw Fortune", "$petName's ears perked up: tonight is prime cuddle-and-snack weather."),
            PuppyFortune("Date Spark", "Plan a 20-minute phone-free walk or movie snack break together."),
            PuppyFortune("Sweet Dare", "Replay your favorite memory with $p in one text message right now."),
        )
        return deck[Math.floorMod(seed, deck.size)]
    }

    /**
     * Context-aware, stage-evolving dialogue engine with 120+ rich, warm, playful lines.
     * Respects discreet health privacy (never leaks clinical terms when discreet is enabled).
     */
    fun pickDialogue(
        trigger: String,
        route: String,
        stage: PetStage,
        ageDays: Int,
        petName: String,
        partnerName: String,
        streakDays: Int,
        visualMood: PetMoodVisual,
        hourOfDay: Int,
        discreetHealth: Boolean = true,
        recentLines: Set<String> = emptySet(),
        seed: Int = 0,
    ): String {
        val pName = partnerName.ifBlank { "your love" }
        val pool = mutableListOf<String>()

        when (trigger) {
            "pet_tap" -> {
                pool += "Arf! That spot behind my ears is magic!"
                pool += "Wag wag! I'm Day $ageDays big now!"
                pool += "Boop! Nose boops recharge my happiness!"
                pool += "Tippy taps! Hold me to play Fetch or rub my belly!"
                pool += "You tapped my snoot! That's 100 years of good luck!"
                pool += "Hehe! I was just waiting for you to poke me!"
                pool += "*happy sneeze* Ready for snacks whenever you are!"
                pool += "Double-tap me for a surprise trick!"
                if (visualMood == PetMoodVisual.HUNGRY) {
                    pool += "My tummy did a tiny grumble... berry cup maybe?"
                    pool += "Long-press me for the Snack Bar! I promise extra wags!"
                }
                if (visualMood == PetMoodVisual.SLEEPY) {
                    pool += "*big yawn* Five more minutes of cuddles..."
                    pool += "Sleepy tail thump... goodnight kisses soon?"
                }
                if (stage.level >= PetStage.BOUNCY_PUP.level) {
                    pool += "Hold me to open my Snack Bar, Wardrobe & Fetch game!"
                    pool += "Psst... I can deliver a secret paw-mail note to $pName!"
                    pool += "Try rubbing my belly inside my cozy drawer!"
                }
                if (stage.level >= PetStage.PLAYFUL_PUP.level) {
                    pool += "My ears perked up! Did someone say date night?"
                    pool += "Bet I can catch more hearts in Fetch than last time!"
                    pool += "Have you drawn today's Puppy Fortune yet?"
                }
                if (stage.level >= PetStage.FLUFFY_JUNIOR.level) {
                    pool += "I saved an extra fluffy tail wag for you and $pName!"
                    pool += "Guess who's my favorite couple? Spoiler: it's you two!"
                    pool += "Look at my fluffy chest ruff! Co-parenting works!"
                }
                if (stage.level >= PetStage.LOYAL_COMPANION.level) {
                    pool += "Day $ageDays together! Look how big and glossy I've grown!"
                    pool += "Send $pName a surprise poke, I'll be your hype pup!"
                }
                if (stage.level >= PetStage.SOULMATE_HOUND.level) {
                    pool += "Official Soulmate Hound reporting for royal cuddles!"
                    pool += "My starlight aura shines brightest when you two are smiling!"
                }
            }
            "screen_tap" -> {
                pool += "Ooh! Sparkly tap! I almost caught it!"
                pool += "I saw that tap! *curious head tilt*"
                pool += "Chase the sparkles! *tippy taps*"
                pool += "Boop! Sparkles everywhere!"
                pool += "Ooh, busy paws! Need a paw-sistant?"
                when (route) {
                    "chat" -> {
                        pool += "Ooh, typing something sweet for $pName?"
                        pool += "Send a silly GIF! Make $pName giggle!"
                        pool += "I'm guarding your chat flame right here!"
                    }
                    "home" -> {
                        pool += "Checking in on $pName? My tail approves!"
                        pool += "Tap that heartbeat button! I love the lub-dub!"
                        pool += "Every moment you two check in gives me happy zoomies!"
                    }
                    "atlas" -> {
                        pool += "Ooh, scouting our next cozy date spot?"
                        pool += "Bring me along! I promise to sit nicely under the table!"
                    }
                    "calendar" -> {
                        pool += "Ooh, marking a special day on the calendar?"
                        pool += "Don't forget snacks for that date!"
                    }
                    "games", "rituals" -> {
                        pool += "Ooh game time! I'm rooting for BOTH of you!"
                        pool += "Spin the wheel! Bet it lands on cuddles!"
                    }
                    "notes_tasks" -> {
                        pool += "Leaving a sweet sticky note for $pName?"
                    }
                }
            }
            "message_sent" -> {
                if (streakDays >= 3) {
                    pool += "Day $streakDays flame!! Keep that fire glowing!"
                    pool += "$streakDays days strong! You two are unstoppable!"
                } else {
                    pool += "Message zoomed straight to $pName!"
                    pool += "Special delivery! Zooming across the clouds!"
                }
                pool += "Tail wag boost! Love seeing you two chat!"
                pool += "I bet $pName's phone just lit up with a smile!"
                if (stage.level >= PetStage.PLAYFUL_PUP.level) {
                    pool += "That message earned me happy zoomies!"
                }
            }
            "poke_sent" -> {
                pool += "Lub-dub! Sending warm puppy vibes too!"
                pool += "Poke delivered! Bet $pName just smiled!"
                pool += "Heartbeat boost! *thump thump wag*"
                pool += "I tagged along on that poke with an extra kiss!"
            }
            "pill_logged" -> {
                if (discreetHealth) {
                    pool += "Daily check-in complete! Good job, proud pup!"
                    pool += "All checked off for today! Gold star for you!"
                    pool += "Routine streak protected! *proud little bark*"
                } else {
                    pool += "Daily pill logged and synced! Proud of you!"
                    pool += "Right on time! Both of you are all synced up!"
                }
            }
            "treat_fed" -> {
                pool += "Nom nom nom! My tail is spinning like a helicopter!"
                pool += "Best chef in the world! Save one for $pName too!"
                pool += "Crumbs on my whiskers! Totally worth it!"
            }
            "belly_combo" -> {
                pool += "HEHEHE! My back leg is thumping automatically!!"
                pool += "Peak belly rub bliss achieved! Never stop!"
                pool += "Purring? Wait I'm a dog! Still feels amazing!"
            }
            "fetch_win" -> {
                pool += "I caught SO many hearts! Best game of Fetch ever!"
                pool += "*pant pant* Ready for round two whenever you are!"
            }
            "love_delivery" -> {
                pool += "Courier pup on duty! Sprinting to $pName with your note!"
                pool += "Paw-mail sealed with a nose boop and sent!"
            }
            "route_enter" -> {
                when (route) {
                    "home" -> {
                        when {
                            hourOfDay in 5..11 -> {
                                pool += "Good morning! Ready to brighten $pName's day?"
                                pool += "Morning stretch! *big puppy bow* Coffee & cuddles time?"
                                pool += "Rise and shine! Did $pName sleep well?"
                            }
                            hourOfDay in 12..17 -> {
                                pool += "Afternoon check-in! Have you both had water today?"
                                pool += "Home sweet home! Hold me for snacks, Fetch & outfits!"
                                pool += "Sunbeam nap weather... or time to poke $pName!"
                            }
                            hourOfDay in 18..21 -> {
                                pool += "Evening cozy hours! How was your day?"
                                pool += "Dinner & wind-down time! Tell $pName your favorite moment today!"
                                pool += "$petName is Day $ageDays old! Hold me to play Fetch!"
                            }
                            else -> {
                                pool += "Cozy late-night check-in... *sleepy tail wag*"
                                pool += "Moonlight hours... don't forget goodnight wishes for $pName!"
                                pool += "Snuggling under the blanket with you two tonight..."
                            }
                        }
                        if (stage.level >= PetStage.BOUNCY_PUP.level) {
                            pool += "$petName is Day $ageDays old! Hold me for treats & Fetch!"
                        }
                    }
                    "chat" -> {
                        if (streakDays >= 30) {
                            pool += "WHOA! $streakDays-day Heartflame!! Legendary couple energy!"
                        } else if (streakDays >= 7) {
                            pool += "$streakDays-day flame blazing bright! You two are goals!"
                        } else if (streakDays >= 1) {
                            pool += "Day $streakDays streak glowing! Drag the flame anywhere you like!"
                        } else {
                            pool += "Say hi to $pName to ignite your chat streak flame!"
                        }
                        pool += "Pro tip: long-press any bubble to pop an animated reaction!"
                        pool += "Tap any message to peek at its exact time & seen status!"
                    }
                    "atlas" -> {
                        pool += "Where are we adventuring next? Bring treats!"
                        pool += "Sniffing out your favorite memory spots on Atlas!"
                        pool += "Every pin here smells like a good story!"
                    }
                    "space" -> {
                        pool += "Ooh, Our Space! Games, gallery, calendar, or notes?"
                        pool += "So many cozy rooms built just for you two!"
                        pool += "Want to check the shared calendar or spin the date wheel?"
                    }
                    "health" -> {
                        if (discreetHealth) {
                            pool += "Cozy self-care corner! Everything stays synced gently."
                            pool += "Taking care of each other is the sweetest love language."
                        } else {
                            pool += "Cycle & care check! Both phones stay synced live."
                            pool += "Daily wellness check! I'm cheering right beside you."
                        }
                    }
                    "calendar" -> {
                        pool += "Counting down to your next birthday, monthsary & date!"
                        pool += "Tomorrow's plans will show up on Us automatically!"
                        pool += "Every special day deserves a little confetti!"
                    }
                    "notes_tasks" -> {
                        pool += "Teamwork makes the dream work! *proud bark*"
                        pool += "Leave a secret compliment note for $pName to find!"
                    }
                    "games", "rituals" -> {
                        pool += "Ooh, play time! Spin the wheel or answer today's Q!"
                        pool += "I bet you two answer today's question the exact same way!"
                    }
                    "theme_studio" -> {
                        pool += "Oooh fresh colors! Do my outfits match the vibe?"
                        pool += "New wallpaper? Hold me to match my hat to your theme!"
                    }
                    "settings" -> {
                        pool += "Tuning the chimes & vibes? Tap me to test my bark!"
                        pool += "Everything tuned just the way you two like it!"
                    }
                    else -> {
                        pool += "Right behind you! *happy tippy taps*"
                        pool += "Lead the way! I've got my leash ready!"
                    }
                }
            }
            else -> {
                when (visualMood) {
                    PetMoodVisual.HUNGRY -> {
                        pool += "Psst... my tummy rumbled! Hold me for a Honey Pancake?"
                        pool += "Snack o'clock? I do my best tricks for Berry Cups!"
                    }
                    PetMoodVisual.SLEEPY -> {
                        pool += "Zzz... dreaming of puppuccinos and cuddles..."
                        pool += "*soft snore* ...waking up only for $pName..."
                    }
                    PetMoodVisual.ECSTATIC -> {
                        pool += "Best day ever! *happy zoomies around the screen*"
                        pool += "My heart meter is overflowing!! Arf arf!"
                    }
                    else -> {
                        pool += "Day $ageDays with you two is my favorite day yet!"
                        pool += "Long-press me anytime to play Fetch or send paw-mail!"
                    }
                }
            }
        }

        if (pool.isEmpty()) return "Woof! Happy to be here with you!"
        val fresh = pool.filter { it !in recentLines }
        val candidates = if (fresh.isNotEmpty()) fresh else pool
        return candidates[Math.floorMod(seed, candidates.size)]
    }
}

package com.loveconnect.core.common.pet

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Six visible growth stages for the shared couple dog companion.
 * Grows automatically each calendar day AND accelerates as both partners feed, pet, and play together!
 */
enum class PetStage(
    val level: Int,
    val title: String,
    val minDays: Int,
    val minXp: Int,
    val sizeScale: Float,
    val perkSummary: String,
) {
    TINY_PUP(1, "Tiny Pup", 1, 0, 0.90f, "Floppy ears & wobbly baby hops"),
    BOUNCY_PUP(2, "Bouncy Pup", 2, 40, 0.95f, "Unlocks Heart Bandana & zoomie hops"),
    PLAYFUL_PUP(3, "Playful Pup", 4, 110, 1.00f, "Perky twitchy ears, Spin & Play-Bow tricks"),
    FLUFFY_JUNIOR(4, "Fluffy Junior", 7, 220, 1.05f, "Fluffy ruff, Sprout Leaf, Glasses & Rollover"),
    LOYAL_COMPANION(5, "Loyal Companion", 14, 450, 1.10f, "Glossy coat, Flower Crown & Heart-Fetch"),
    SOULMATE_HOUND(6, "Soulmate Hound", 30, 900, 1.15f, "Radiant aura, Star Crown & Royal Dance"),
}

enum class PetBreedCoat(
    val id: String,
    val label: String,
    val primaryHex: Long,
    val bellyHex: Long,
    val earHex: Long,
) {
    SHIBA_CREAM("shiba_cream", "Cream Shiba", 0xFFE8B478, 0xFFFFF4E3, 0xFFC78649),
    CORGI_TOAST("corgi_toast", "Honey Corgi", 0xFFD98B48, 0xFFFFF7EC, 0xFFB06328),
    POODLE_CLOUD("poodle_cloud", "Cloud Pup", 0xFFF5ECE8, 0xFFFFFFFF, 0xFFD8C4BE),
    HUSKY_MOON("husky_moon", "Moon Husky", 0xFF7D8A9C, 0xFFF3F6FA, 0xFF495363),
    ;

    companion object {
        fun fromId(id: String): PetBreedCoat = entries.firstOrNull { it.id == id } ?: SHIBA_CREAM
    }
}

enum class PetAccessory(
    val id: String,
    val label: String,
    val minStage: PetStage,
) {
    NONE("none", "Natural", PetStage.TINY_PUP),
    HEART_BANDANA("heart_bandana", "Heart Bandana", PetStage.BOUNCY_PUP),
    SPROUT_LEAF("sprout_leaf", "Sprout Leaf", PetStage.PLAYFUL_PUP),
    ROUND_GLASSES("round_glasses", "Round Glasses", PetStage.FLUFFY_JUNIOR),
    FLOWER_CROWN("flower_crown", "Flower Crown", PetStage.LOYAL_COMPANION),
    STAR_CROWN("star_crown", "Star Crown", PetStage.SOULMATE_HOUND),
    ;

    companion object {
        fun fromId(id: String): PetAccessory = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class PetTrick(
    val id: String,
    val label: String,
    val minStage: PetStage,
    val reactionLine: String,
) {
    HAPPY_HOP("hop", "Happy hop", PetStage.TINY_PUP, "Boing! Did you see how high I jumped?!"),
    TAIL_TURBO("wag", "Turbo wag", PetStage.TINY_PUP, "Tail propeller at 100% power!"),
    SPIN_AROUND("spin", "Spin around", PetStage.PLAYFUL_PUP, "Wheee! 360 dizzy pup spin!"),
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

    fun ageDays(
        state: CouplePetState,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Int {
        if (state.adoptedAtEpochMs <= 0L) return 1
        val adopted = Instant.ofEpochMilli(state.adoptedAtEpochMs).atZone(zoneId).toLocalDate()
        return (ChronoUnit.DAYS.between(adopted, today).toInt() + 1).coerceAtLeast(1)
    }

    /**
     * Stage grows BOTH with daily calendar age AND shared Bond XP so raising the pup every day
     * visibly unlocks new looks, tricks, accessories, and deeper dialogues!
     */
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
        return latest.copy(
            adoptedAtEpochMs = earliestAdopted,
            bondXp = maxOf(local.bondXp, remote.bondXp),
            lastCoopBonusDayIso = maxOf(local.lastCoopBonusDayIso, remote.lastCoopBonusDayIso),
            byUid = mergedByUid,
            updatedAtEpochMs = maxOf(local.updatedAtEpochMs, remote.updatedAtEpochMs),
        )
    }

    /**
     * Context-aware, stage-evolving dialogue selector.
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
                pool += "Arf! That tickles! Tap me again!"
                pool += "Wag wag! I'm Day $ageDays big now!"
                pool += "Belly rubs make me grow stronger!"
                if (stage.level >= PetStage.BOUNCY_PUP.level) {
                    pool += "Double-tap me to see my favorite trick!"
                    pool += "Hold me to open my snack & wardrobe bag!"
                }
                if (stage.level >= PetStage.FLUFFY_JUNIOR.level) {
                    pool += "I saved an extra tail wag for you and $pName!"
                    pool += "Guess who's my favorite couple? Spoiler: it's you two!"
                }
                if (stage.level >= PetStage.LOYAL_COMPANION.level) {
                    pool += "Day $ageDays together! Look how fluffy I've grown!"
                    pool += "Psst, send $pName a surprise poke, I'll cheer!"
                }
                if (stage.level >= PetStage.SOULMATE_HOUND.level) {
                    pool += "Official Soulmate Hound reporting for cuddles!"
                }
            }
            "screen_tap" -> {
                pool += "Ooh! Sparkly tap!"
                pool += "I saw that tap! Boop!"
                pool += "Chase the sparkles! *tippy taps*"
                if (route == "chat") {
                    pool += "Ooh, typing something sweet for $pName?"
                } else if (route == "home") {
                    pool += "Checking in on $pName? My tail approves!"
                } else if (route == "atlas") {
                    pool += "Ooh, planning our next date spot?"
                } else if (route == "games" || route == "rituals") {
                    pool += "Ooh game time! I'm rooting for both of you!"
                }
            }
            "message_sent" -> {
                pool += if (streakDays >= 3) "Day $streakDays flame!! Keep it glowing!" else "Message zoomed straight to $pName!"
                pool += "Tail wag boost! Love seeing you two chat!"
                if (stage.level >= PetStage.PLAYFUL_PUP.level) {
                    pool += "That message earned me happy zoomies!"
                }
            }
            "poke_sent" -> {
                pool += "Lub-dub! Sending warm puppy vibes too!"
                pool += "Poke delivered! Bet $pName just smiled!"
            }
            "pill_logged" -> {
                pool += if (discreetHealth) "Daily check-in complete! Good job, proud pup!" else "Daily pill logged! Proud of you!"
            }
            "route_enter" -> {
                when (route) {
                    "home" -> {
                        if (hourOfDay in 5..11) pool += "Good morning! Ready to brighten $pName's day?"
                        else if (hourOfDay >= 22 || hourOfDay < 5) pool += "Cozy late-night check-in... *sleepy wag*"
                        else pool += "Home sweet home! Tap me anytime to play!"
                        if (stage.level >= PetStage.PLAYFUL_PUP.level) {
                            pool += "$petName is Day $ageDays old! Tap & hold for treats!"
                        }
                    }
                    "chat" -> {
                        if (streakDays >= 7) pool += "Whoa, $streakDays-day flame! You two are unstoppable!"
                        else if (streakDays >= 1) pool += "Day $streakDays streak burning bright!"
                        else pool += "Say hi to $pName to spark your streak flame!"
                    }
                    "atlas" -> {
                        pool += "Where are we adventuring next? Bring snacks!"
                        pool += "Sniffing out new favorite places on your Atlas!"
                    }
                    "space" -> {
                        pool += "Ooh, Our Space! Games, gallery, or notes today?"
                        pool += "So many cozy rooms to explore together!"
                    }
                    "health" -> {
                        pool += if (discreetHealth) "Cozy self-care corner! I'm right beside you." else "Wellness & daily routine check! You've got this."
                    }
                    "calendar" -> {
                        pool += "Counting down to your next special date!"
                    }
                    "notes_tasks" -> {
                        pool += "Teamwork makes the dream work! *proud bark*"
                    }
                    "games", "rituals" -> {
                        pool += "Ooh, play time! Spin the wheel or answer today's Q!"
                    }
                    "theme_studio" -> {
                        pool += "Oooh fresh colors! Do I match the vibe?"
                    }
                    "settings" -> {
                        pool += "Tuning the chimes & vibes? Tap me to test my bark!"
                    }
                    else -> pool += "Right behind you! *happy paws*"
                }
            }
            else -> {
                when (visualMood) {
                    PetMoodVisual.HUNGRY -> pool += "Psst... my tummy rumbled! Hold me for a biscuit?"
                    PetMoodVisual.SLEEPY -> pool += "Zzz... dreaming of treats and cuddles..."
                    PetMoodVisual.ECSTATIC -> pool += "Best day ever! *happy zoomies*"
                    else -> pool += "Day $ageDays with you two is the best!"
                }
            }
        }

        if (pool.isEmpty()) return "Woof! Happy to be here with you!"
        val fresh = pool.filter { it !in recentLines }
        val candidates = if (fresh.isNotEmpty()) fresh else pool
        return candidates[Math.floorMod(seed, candidates.size)]
    }
}

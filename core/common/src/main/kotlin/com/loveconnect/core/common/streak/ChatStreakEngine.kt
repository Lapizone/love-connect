package com.loveconnect.core.common.streak

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class ChatStreakTier(
    val minDays: Int,
    val title: String,
    val subtitle: String,
    val levelIndex: Int,
) {
    DORMANT(0, "Unlit spark", "Send a message to light your flame", 0),
    KINDLING(1, "Kindling Spark", "Warming up your daily rhythm", 1),
    WARM_EMBER(3, "Warm Ember", "3+ days, your flame is catching!", 2),
    BLAZING_ROSE(7, "Blazing Rose", "1 week+, dancing twin tongues", 3),
    HEARTFLAME(30, "Heartflame", "1 month+, glowing heart inside the fire", 4),
    HOLLOW_VIOLET(100, "Hollow Violet", "100+ days, iconic amethyst prestige halo", 5),
    CELESTIAL_BLUE(200, "Celestial Blue", "200+ days, electric sapphire starfire", 6),
    ETERNAL_AURORA(365, "Eternal Aurora", "1 year+, prismatic crowned phoenix flame", 7),
}

@Serializable
data class ChatStreakState(
    val currentDays: Int = 0,
    val longestDays: Int = 0,
    val lastActiveDayIso: String = "",
    val lastMutualDayIso: String = "",
    val lastMessageDayByUid: Map<String, String> = emptyMap(),
    val shieldsAvailable: Int = 1,
    val lastShieldEarnedAtDay: Int = 0,
    val brokenFromDays: Int = 0,
    val brokenAtEpochMs: Long = 0L,
    val rekindleRequestedByUids: Set<String> = emptySet(),
    val lastFreeRestoreEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

object ChatStreakEngine {

    private const val REKINDLE_WINDOW_MS = 48L * 60L * 60L * 1000L
    private const val FREE_RESTORE_COOLDOWN_MS = 30L * 24L * 60L * 60L * 1000L
    private val MILESTONES = listOf(1, 3, 7, 14, 30, 50, 100, 200, 365)

    fun tierForDays(days: Int): ChatStreakTier = when {
        days >= 365 -> ChatStreakTier.ETERNAL_AURORA
        days >= 200 -> ChatStreakTier.CELESTIAL_BLUE
        days >= 100 -> ChatStreakTier.HOLLOW_VIOLET
        days >= 30 -> ChatStreakTier.HEARTFLAME
        days >= 7 -> ChatStreakTier.BLAZING_ROSE
        days >= 3 -> ChatStreakTier.WARM_EMBER
        days >= 1 -> ChatStreakTier.KINDLING
        else -> ChatStreakTier.DORMANT
    }

    fun nextMilestoneFor(days: Int): Int =
        MILESTONES.firstOrNull { it > days } ?: (((days / 100) + 1) * 100)

    fun bothChattedToday(state: ChatStreakState, todayIso: String): Boolean =
        state.lastMessageDayByUid.values.count { it == todayIso } >= 2 ||
            state.lastMutualDayIso == todayIso

    /**
     * Evaluates the live streak display on `today` (handling expired gaps cleanly without mutating).
     */
    fun effectiveDays(state: ChatStreakState, today: LocalDate): Int {
        if (state.currentDays <= 0 || state.lastActiveDayIso.isBlank()) return 0
        val last = runCatching { LocalDate.parse(state.lastActiveDayIso) }.getOrNull() ?: return state.currentDays
        val gap = ChronoUnit.DAYS.between(last, today)
        return when {
            gap <= 1L -> state.currentDays
            gap == 2L && state.shieldsAvailable > 0 -> state.currentDays
            else -> 0
        }
    }

    /**
     * True when the couple has an active streak from yesterday that still needs a message today
     * and the day is getting late (18:00+), so the flame gently smolders as a warm reminder.
     */
    fun isAtRisk(state: ChatStreakState, today: LocalDate, currentHour24: Int): Boolean {
        val eff = effectiveDays(state, today)
        if (eff <= 0) return false
        val todayIso = today.toString()
        if (state.lastActiveDayIso == todayIso) return false
        return currentHour24 >= 18
    }

    fun canRekindle(state: ChatStreakState, nowEpochMs: Long): Boolean {
        if (state.brokenFromDays < 2 || state.brokenAtEpochMs <= 0L) return false
        val within48h = (nowEpochMs - state.brokenAtEpochMs) in 0L..REKINDLE_WINDOW_MS
        val cooldownReady = state.lastFreeRestoreEpochMs == 0L ||
            (nowEpochMs - state.lastFreeRestoreEpochMs) >= FREE_RESTORE_COOLDOWN_MS
        return within48h && cooldownReady
    }

    /**
     * Records a new chat message sent or received and updates the couple's daily streak,
     * Flame Shields (+1 every 14 streak days, max 2), and mutual-today indicator.
     */
    fun recordMessage(
        state: ChatStreakState,
        senderUid: String,
        today: LocalDate,
        nowEpochMs: Long,
    ): ChatStreakState {
        val todayIso = today.toString()
        val updatedByUid = state.lastMessageDayByUid + (senderUid to todayIso)
        val isMutualToday = updatedByUid.values.count { it == todayIso } >= 2
        val newMutualIso = if (isMutualToday) todayIso else state.lastMutualDayIso

        if (state.lastActiveDayIso == todayIso && state.currentDays > 0) {
            return state.copy(
                lastMutualDayIso = newMutualIso,
                lastMessageDayByUid = updatedByUid,
                updatedAtEpochMs = maxOf(state.updatedAtEpochMs, nowEpochMs),
            )
        }

        val lastDate = runCatching { LocalDate.parse(state.lastActiveDayIso) }.getOrNull()
        val gap = if (lastDate != null) ChronoUnit.DAYS.between(lastDate, today) else Long.MAX_VALUE

        var nextDays: Int
        var nextShields = state.shieldsAvailable.coerceIn(0, 2)
        var brokenFrom = state.brokenFromDays
        var brokenAt = state.brokenAtEpochMs

        when {
            lastDate == null || state.currentDays <= 0 -> {
                nextDays = 1
            }
            gap <= 0L -> {
                nextDays = state.currentDays.coerceAtLeast(1)
            }
            gap == 1L -> {
                nextDays = state.currentDays + 1
                // Keep 48h Rekindle option intact until the 48h window actually expires
                if (brokenAt > 0L && (nowEpochMs - brokenAt) > REKINDLE_WINDOW_MS) {
                    brokenFrom = 0
                    brokenAt = 0L
                }
            }
            gap == 2L && nextShields > 0 -> {
                // Auto-protect streak with a Flame Shield!
                nextShields -= 1
                nextDays = state.currentDays + 1
                if (brokenAt > 0L && (nowEpochMs - brokenAt) > REKINDLE_WINDOW_MS) {
                    brokenFrom = 0
                    brokenAt = 0L
                }
            }
            else -> {
                // Streak broke — save brokenFromDays so couple gets 48h Cooperative Rekindle!
                if (state.currentDays >= 2) {
                    brokenFrom = state.currentDays
                    brokenAt = nowEpochMs
                }
                nextDays = 1
            }
        }

        var nextLastShieldDay = state.lastShieldEarnedAtDay
        if (nextDays >= 14 && (nextDays - nextLastShieldDay) >= 14 && nextShields < 2) {
            nextShields = (nextShields + 1).coerceAtMost(2)
            nextLastShieldDay = nextDays
        }

        return state.copy(
            currentDays = nextDays,
            longestDays = maxOf(state.longestDays, nextDays),
            lastActiveDayIso = todayIso,
            lastMutualDayIso = newMutualIso,
            lastMessageDayByUid = updatedByUid,
            shieldsAvailable = nextShields,
            lastShieldEarnedAtDay = nextLastShieldDay,
            brokenFromDays = brokenFrom,
            brokenAtEpochMs = brokenAt,
            rekindleRequestedByUids = if (brokenFrom == 0) emptySet() else state.rekindleRequestedByUids,
            updatedAtEpochMs = maxOf(state.updatedAtEpochMs, nowEpochMs),
        )
    }

    /**
     * Cooperative Rekindle: restores a recently broken streak within 48h (1 free restore per 30 days).
     */
    fun requestRekindle(
        state: ChatStreakState,
        requesterUid: String,
        today: LocalDate,
        nowEpochMs: Long,
    ): ChatStreakState {
        if (!canRekindle(state, nowEpochMs)) return state
        val restoredDays = (state.brokenFromDays + 1).coerceAtLeast(state.currentDays)
        return state.copy(
            currentDays = restoredDays,
            longestDays = maxOf(state.longestDays, restoredDays),
            lastActiveDayIso = today.toString(),
            brokenFromDays = 0,
            brokenAtEpochMs = 0L,
            rekindleRequestedByUids = state.rekindleRequestedByUids + requesterUid,
            lastFreeRestoreEpochMs = nowEpochMs,
            updatedAtEpochMs = maxOf(state.updatedAtEpochMs, nowEpochMs),
        )
    }

    /**
     * Computes consecutive active messaging days from existing Room chat history so returning couples
     * immediately see an accurate flame streak without starting artificially from zero.
     */
    fun bootstrapFromHistory(
        current: ChatStreakState,
        messageEpochsAndFromMe: List<Pair<Long, Boolean>>,
        myUid: String,
        partnerUid: String,
        today: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ChatStreakState {
        if (messageEpochsAndFromMe.isEmpty()) return current
        val byDay = messageEpochsAndFromMe.groupBy { (ts, _) ->
            Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
        }
        val sortedDays = byDay.keys.sorted()
        if (sortedDays.isEmpty()) return current

        // Longest run in history
        var longest = 1
        var run = 1
        for (i in 1 until sortedDays.size) {
            if (ChronoUnit.DAYS.between(sortedDays[i - 1], sortedDays[i]) == 1L) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }

        // Current trailing run ending today or yesterday
        val latestDay = sortedDays.last()
        val trailingDays = if (ChronoUnit.DAYS.between(latestDay, today) <= 1L) {
            var count = 1
            var cursor = latestDay
            val daySet = byDay.keys
            while (cursor.minusDays(1) in daySet) {
                count++
                cursor = cursor.minusDays(1)
            }
            count
        } else 0

        val todayMsgs = byDay[today].orEmpty()
        val updatedByUid = current.lastMessageDayByUid.toMutableMap()
        if (todayMsgs.any { it.second }) updatedByUid[myUid] = today.toString()
        if (todayMsgs.any { !it.second }) updatedByUid[partnerUid.ifBlank { "partner" }] = today.toString()
        val isMutualToday = updatedByUid.values.count { it == today.toString() } >= 2

        return if (trailingDays > current.currentDays || longest > current.longestDays || current.lastActiveDayIso.isBlank()) {
            current.copy(
                currentDays = maxOf(current.currentDays, trailingDays),
                longestDays = maxOf(current.longestDays, longest, trailingDays),
                lastActiveDayIso = if (current.lastActiveDayIso.isBlank()) latestDay.toString() else maxOf(current.lastActiveDayIso, latestDay.toString()),
                lastMutualDayIso = if (isMutualToday) today.toString() else current.lastMutualDayIso,
                lastMessageDayByUid = updatedByUid,
            )
        } else {
            current.copy(
                lastMutualDayIso = if (isMutualToday) today.toString() else current.lastMutualDayIso,
                lastMessageDayByUid = updatedByUid,
            )
        }
    }

    fun merge(local: ChatStreakState, remote: ChatStreakState): ChatStreakState {
        val mergedByUid = (local.lastMessageDayByUid.keys + remote.lastMessageDayByUid.keys).associateWith { uid ->
            val a = local.lastMessageDayByUid[uid].orEmpty()
            val b = remote.lastMessageDayByUid[uid].orEmpty()
            if (a >= b) a else b
        }
        val latest = when {
            remote.lastActiveDayIso > local.lastActiveDayIso -> remote
            local.lastActiveDayIso > remote.lastActiveDayIso -> local
            remote.currentDays > local.currentDays -> remote
            local.currentDays > remote.currentDays -> local
            remote.updatedAtEpochMs >= local.updatedAtEpochMs -> remote
            else -> local
        }
        return latest.copy(
            currentDays = if (local.lastActiveDayIso == remote.lastActiveDayIso) {
                maxOf(local.currentDays, remote.currentDays)
            } else {
                latest.currentDays
            },
            longestDays = maxOf(local.longestDays, remote.longestDays),
            lastActiveDayIso = latest.lastActiveDayIso,
            lastMutualDayIso = maxOf(local.lastMutualDayIso, remote.lastMutualDayIso),
            lastMessageDayByUid = mergedByUid,
            rekindleRequestedByUids = local.rekindleRequestedByUids + remote.rekindleRequestedByUids,
            updatedAtEpochMs = maxOf(local.updatedAtEpochMs, remote.updatedAtEpochMs),
        )
    }
}

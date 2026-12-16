package com.loveconnect.core.common.location

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class LocationFixSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val timestampMs: Long,
)

data class FilterDecision(
    val accept: Boolean,
    val effectiveLatitude: Double,
    val effectiveLongitude: Double,
    val reason: String,
)

/**
 * Pure-Kotlin anti-sleep-drift and outlier rejection filter for live partner GPS updates.
 *
 * Prevents indoor cell-tower / Wi-Fi fallback bounces (e.g. 150m-1500m phantom jumps while sleeping)
 * from ever being pushed to the partner's map, while keeping real walking/driving responsive.
 */
class LocationSanityFilter {
    private var lastAccepted: LocationFixSample? = null
    private var pendingJumpCandidate: LocationFixSample? = null

    fun evaluate(candidate: LocationFixSample): FilterDecision {
        if (!isValidCoordinate(candidate)) {
            return reject("invalid_coords")
        }

        val anchor = lastAccepted
        if (anchor == null) {
            if (candidate.accuracyMeters > MAX_INITIAL_ACCURACY_METERS) {
                return reject("coarse_initial")
            }
            lastAccepted = candidate
            pendingJumpCandidate = null
            return accept(candidate.latitude, candidate.longitude, "initial_fix")
        }

        // Reject coarse indoor cell/Wi-Fi fallback fixes once an accurate anchor exists
        if (candidate.accuracyMeters > MAX_COARSE_FALLBACK_METERS &&
            anchor.accuracyMeters <= GOOD_ANCHOR_ACCURACY_METERS
        ) {
            pendingJumpCandidate = null
            return reject("coarse_fallback")
        }

        val distanceMeters = haversineMeters(
            anchor.latitude,
            anchor.longitude,
            candidate.latitude,
            candidate.longitude,
        )
        val dtSec = ((candidate.timestampMs - anchor.timestampMs) / 1000.0).coerceAtLeast(1.0)
        val impliedSpeedMps = distanceMeters / dtSec

        // Reject physically impossible teleports
        if (impliedSpeedMps > MAX_PLAUSIBLE_SPEED_MPS && distanceMeters > 150.0) {
            pendingJumpCandidate = null
            return reject("impossible_teleport")
        }

        // If a pending jump candidate exists, check if this fix corroborates the new location
        val prevPending = pendingJumpCandidate
        if (prevPending != null) {
            val pendingDtMs = candidate.timestampMs - prevPending.timestampMs
            val pendingDtSec = ((candidate.timestampMs - prevPending.timestampMs) / 1000.0).coerceAtLeast(1.0)
            val pendingDist = haversineMeters(
                prevPending.latitude,
                prevPending.longitude,
                candidate.latitude,
                candidate.longitude,
            )
            val progressiveDrive = distanceMeters > HYSTERESIS_JUMP_METERS &&
                (pendingDist / pendingDtSec) <= MAX_PLAUSIBLE_SPEED_MPS &&
                candidate.accuracyMeters <= 35f
            if (pendingDtMs >= MIN_CONFIRM_DELAY_MS &&
                (pendingDist <= CONFIRM_RADIUS_METERS || progressiveDrive) &&
                candidate.accuracyMeters <= MAX_CONFIRM_ACCURACY_METERS
            ) {
                lastAccepted = candidate
                pendingJumpCandidate = null
                return accept(candidate.latitude, candidate.longitude, "confirmed_move")
            }
        }

        // Anti-sleep-drift hysteresis:
        // When stationary/sleeping, a single sudden >90m jump with mediocre accuracy or high implied speed
        // must be corroborated by a second consecutive fix near the new spot before updating.
        val isStationaryAnchor = anchor.speedMps < STATIONARY_SPEED_MPS
        val isSuspiciousJump = isStationaryAnchor &&
            distanceMeters > HYSTERESIS_JUMP_METERS &&
            (candidate.accuracyMeters > 28f || impliedSpeedMps > 25.0)

        if (isSuspiciousJump) {
            pendingJumpCandidate = candidate
            return reject("hysteresis_pending")
        }

        // Real movement or close update -> clear any stale jump candidate
        pendingJumpCandidate = null

        // Small stationary jitter (< 18m while standing still & mediocre accuracy):
        // keep coordinates pinned to anchor so the pin doesn't wander around the block overnight.
        if (distanceMeters < STATIONARY_JITTER_METERS &&
            candidate.speedMps < STATIONARY_JITTER_SPEED_MPS &&
            candidate.accuracyMeters > 18f
        ) {
            lastAccepted = candidate.copy(
                latitude = anchor.latitude,
                longitude = anchor.longitude,
                accuracyMeters = minOf(anchor.accuracyMeters, candidate.accuracyMeters),
            )
            return accept(anchor.latitude, anchor.longitude, "stationary_pin")
        }

        lastAccepted = candidate
        return accept(candidate.latitude, candidate.longitude, "accepted")
    }

    fun reset() {
        lastAccepted = null
        pendingJumpCandidate = null
    }

    private fun isValidCoordinate(s: LocationFixSample): Boolean {
        if (s.latitude.isNaN() || s.longitude.isNaN()) return false
        if (s.latitude !in -90.0..90.0 || s.longitude !in -180.0..180.0) return false
        if (s.latitude == 0.0 && s.longitude == 0.0) return false
        if (s.accuracyMeters <= 0f || s.accuracyMeters > MAX_ABSOLUTE_ACCURACY_METERS) return false
        return true
    }

    private fun reject(reason: String): FilterDecision {
        val anchor = lastAccepted
        return FilterDecision(
            accept = false,
            effectiveLatitude = anchor?.latitude ?: 0.0,
            effectiveLongitude = anchor?.longitude ?: 0.0,
            reason = reason,
        )
    }

    private fun accept(lat: Double, lng: Double, reason: String): FilterDecision = FilterDecision(
        accept = true,
        effectiveLatitude = lat,
        effectiveLongitude = lng,
        reason = reason,
    )

    companion object {
        private const val MAX_INITIAL_ACCURACY_METERS = 95f
        private const val MAX_ABSOLUTE_ACCURACY_METERS = 120f
        private const val MAX_COARSE_FALLBACK_METERS = 65f
        private const val GOOD_ANCHOR_ACCURACY_METERS = 35f
        private const val MAX_PLAUSIBLE_SPEED_MPS = 65.0
        private const val STATIONARY_SPEED_MPS = 0.8f
        private const val HYSTERESIS_JUMP_METERS = 90.0
        private const val MIN_CONFIRM_DELAY_MS = 1_500L
        private const val CONFIRM_RADIUS_METERS = 65.0
        private const val MAX_CONFIRM_ACCURACY_METERS = 50f
        private const val STATIONARY_JITTER_METERS = 18.0
        private const val STATIONARY_JITTER_SPEED_MPS = 0.6f

        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return r * c
        }
    }
}

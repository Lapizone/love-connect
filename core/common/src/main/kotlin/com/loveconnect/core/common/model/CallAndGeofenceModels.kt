package com.loveconnect.core.common.model

import kotlinx.serialization.Serializable
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
enum class CallType { VOICE, VIDEO }

@Serializable
enum class CallStatus { IDLE, RINGING_OUTGOING, RINGING_INCOMING, CONNECTING, CONNECTED, ENDED }

data class EndedCallSummary(
    val callId: String = "",
    val callType: CallType,
    val isOutgoing: Boolean = false,
    val durationSec: Long,
    val reason: String,
)

data class ActiveCallState(
    val callId: String = "",
    val callType: CallType = CallType.VOICE,
    val status: CallStatus = CallStatus.IDLE,
    val isOutgoing: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isVideoEnabled: Boolean = true,
    val isFrontCamera: Boolean = true,
    val isSleepMode: Boolean = false,
    val isMinimizedPip: Boolean = false,
    val startedAtEpochMs: Long = 0L,
    val statusNote: String = "",
    val endedSummary: EndedCallSummary? = null,
)

@Serializable
data class SavedGeofence(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float = 150f,
    val notifyPartnerOnArrival: Boolean = true,
)

object GeofenceEvaluator {
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusMeters = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2.0 * earthRadiusMeters * atan2(sqrt(a), sqrt(1.0 - a))
    }

    fun findArrivedGeofence(
        lat: Double,
        lng: Double,
        geofences: List<SavedGeofence>,
    ): SavedGeofence? = geofences.firstOrNull { fence ->
        fence.notifyPartnerOnArrival &&
            distanceMeters(lat, lng, fence.latitude, fence.longitude) <= fence.radiusMeters
    }
}

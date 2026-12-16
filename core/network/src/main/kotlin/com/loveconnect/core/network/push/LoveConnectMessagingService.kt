package com.loveconnect.core.network.push

import android.content.Intent
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.loveconnect.core.common.model.LocationMode
import com.loveconnect.core.common.model.PokePattern
import com.loveconnect.core.common.time.GpsPausePolicy
import com.loveconnect.core.crypto.CoupleCryptoEngine
import com.loveconnect.core.crypto.CoupleKeyStore
import com.loveconnect.core.crypto.CryptoDomain
import com.loveconnect.core.database.prefs.LovePreferencesRepository
import com.loveconnect.core.network.call.CallSignalBus
import com.loveconnect.core.network.haptics.HapticsEngine
import com.loveconnect.core.network.location.LocationTrackingService
import com.loveconnect.core.network.sync.FirebaseCoupleSyncEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives zero-plaintext FCM data messages relayed via our hardened $0 Cloudflare Worker.
 * Guards background Location FGS elevation behind `ACCESS_BACKGROUND_LOCATION` verification
 * and active Surprise Pause state, and dispatches clickable notifications + CallSignalBus hangup.
 */
class LoveConnectMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val keyStore = CoupleKeyStore(applicationContext)
        val coupleId = keyStore.loadPairedMaterial()?.coupleId ?: return
        val syncEngine = FirebaseCoupleSyncEngine(applicationContext, keyStore)
        CoroutineScope(Dispatchers.IO).launch {
            syncEngine.registerUserPrivateDevice(coupleId = coupleId, fcmToken = token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val eventType = data["eventType"] ?: return
        val incomingCoupleId = data["coupleId"] ?: return
        val cipherPayload = data["cipherPayload"] ?: return
        val keyStore = CoupleKeyStore(applicationContext)
        val material = keyStore.loadPairedMaterial() ?: return
        if (incomingCoupleId != material.coupleId) return

        val decryptedTag = runCatching {
            CoupleCryptoEngine.decryptString(
                encodedEnvelope = cipherPayload,
                keyBytes = material.keyFor(CryptoDomain.CHAT),
                aadContext = "${material.coupleId}|PUSH|$eventType",
            )
        }.getOrNull() ?: return

        val profile = runCatching {
            runBlocking { withTimeoutOrNull(1_500L) { LovePreferencesRepository(applicationContext).profileFlow.first() } }
        }.getOrNull()
        val partnerName = profile?.partnerName?.ifBlank { "Your partner" } ?: "Your partner"
        val partnerAvatarPath = profile?.partnerAvatarPath.orEmpty()
        val discreet = profile?.discreetLockscreenNotifs ?: false
        val notifMgr = LoveNotificationManager(applicationContext)

        when (eventType) {
            RelayEventType.LIVE_WATCH_PING.name -> {
                val isSurprisePaused = profile != null &&
                    profile.locationMode == LocationMode.PAUSED_SURPRISE &&
                    (profile.pauseResumeAtEpochMs == 0L || GpsPausePolicy.isPauseActive(profile.pauseResumeAtEpochMs, System.currentTimeMillis()))
                if (!isSurprisePaused && LocationTrackingService.hasBackgroundLocationPermission(this)) {
                    val boostIntent = Intent(this, LocationTrackingService::class.java).apply {
                        action = LocationTrackingService.ACTION_BOOST_LIVE_WATCH
                    }
                    runCatching { ContextCompat.startForegroundService(this, boostIntent) }
                }
            }
            RelayEventType.POKE.name -> {
                val pattern = PokePattern.entries.firstOrNull { it.id == decryptedTag } ?: PokePattern.HEARTBEAT
                HapticsEngine(this).playPoke(pattern)
                notifMgr.notifyPoke(
                    partnerName = partnerName,
                    pattern = pattern,
                    whisper = "",
                    discreet = discreet,
                    customSoundUri = profile?.notificationSoundUri.orEmpty(),
                    partnerAvatarPath = partnerAvatarPath,
                )
            }
            RelayEventType.CHAT_MESSAGE.name -> {
                val preview = decryptedTag.takeIf { it.isNotBlank() && it != "chat" && !it.startsWith("msg_") }
                    ?: "Sent you a message"
                notifMgr.notifyChatMessage(
                    partnerName = partnerName,
                    preview = preview,
                    discreet = discreet,
                    customSoundUri = profile?.notificationSoundUri.orEmpty(),
                    partnerAvatarPath = partnerAvatarPath,
                )
            }
            RelayEventType.PILL_BACKUP_NUDGE.name -> {
                notifMgr.notifyReminder(
                    title = "Gentle pill check-in",
                    body = "$partnerName's daily pill has not been logged yet",
                    route = "health",
                    discreet = discreet,
                    partnerAvatarPath = partnerAvatarPath,
                )
            }
            RelayEventType.ARRIVED_SAFELY.name -> {
                notifMgr.notifyPartnerActivity(
                    title = "Arrived safely",
                    body = "$partnerName arrived safely at $decryptedTag",
                    route = "atlas",
                    discreet = discreet,
                    customSoundUri = profile?.notificationSoundUri.orEmpty(),
                    partnerAvatarPath = partnerAvatarPath,
                )
            }
            RelayEventType.GAME_INVITE.name -> {
                notifMgr.notifyPartnerActivity(
                    title = "Co-op invite",
                    body = "$partnerName opened a couple mini-game",
                    route = "games",
                    discreet = discreet,
                    customSoundUri = profile?.notificationSoundUri.orEmpty(),
                    partnerAvatarPath = partnerAvatarPath,
                )
            }
            RelayEventType.INCOMING_CALL.name -> {
                HapticsEngine(this).playPoke(PokePattern.HEARTBEAT)
                val isVideo = decryptedTag.contains("VIDEO", ignoreCase = true)
                notifMgr.notifyIncomingCall(
                    partnerName = partnerName,
                    isVideo = isVideo,
                    discreet = discreet,
                    partnerAvatarPath = partnerAvatarPath,
                )
            }
            RelayEventType.CALL_ENDED.name -> {
                CallSignalBus.emitCallEnded(decryptedTag)
                notifMgr.cancelIncomingCallNotification()
            }
        }
    }
}

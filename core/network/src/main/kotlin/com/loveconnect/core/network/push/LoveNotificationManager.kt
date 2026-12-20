package com.loveconnect.core.network.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.loveconnect.core.common.model.PokePattern
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Unified local & push notification dispatcher across dedicated Android notification channels.
 * Honors discreet lockscreen privacy, custom notification sounds, and urgent pill alarms.
 */
class LoveNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_CALLS = "love_connect_calls_v2"
        const val CHANNEL_MESSAGES = "love_connect_messages_v2"
        const val CHANNEL_POKES = "love_connect_pokes_v2"
        const val CHANNEL_REMINDERS = "love_connect_reminders_v2"
        const val CHANNEL_PARTNER_ACTIVITY = "love_connect_activity_v2"
        const val CHANNEL_PILL_URGENT = "love_connect_pill_urgent_v1"
        const val ACTION_INLINE_REPLY = "com.loveconnect.app.ACTION_INLINE_REPLY"
        const val ACTION_CALL_ACCEPT = "com.loveconnect.app.ACTION_CALL_ACCEPT"
        const val ACTION_CALL_DECLINE = "com.loveconnect.app.ACTION_CALL_DECLINE"
        const val EXTRA_REPLY_TEXT_KEY = "key_inline_reply"
        const val PARTNER_SHORTCUT_ID = "lc_partner_priority_chat"
        const val NOTIF_ID_MESSAGE = 7103
        private const val NOTIF_ID_CALL = 7101
        private const val NOTIF_ID_POKE = 7102
        private const val NOTIF_ID_REMINDER = 7104
        private val activityIdCounter = AtomicInteger(7200)
    }

    private fun launchPendingIntent(route: String): PendingIntent? {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("lc_route", route)
        } ?: return null
        return PendingIntent.getActivity(
            context,
            route.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun soundKey(customSoundUri: String): String {
        val trimmed = customSoundUri.trim()
        if (trimmed.isEmpty()) return "default"
        return (trimmed.hashCode().toUInt().toString(16)).take(8)
    }

    private fun resolveDynamicChannel(
        manager: NotificationManager,
        baseId: String,
        displayName: String,
        desc: String,
        customSoundUri: String,
    ): String {
        val key = soundKey(customSoundUri)
        val channelId = if (key == "default") baseId else "${baseId}_$key"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val uri = customSoundUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val notifAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (manager.getNotificationChannel(channelId) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(channelId, displayName, NotificationManager.IMPORTANCE_HIGH).apply {
                        description = desc
                        enableVibration(true)
                        setSound(uri, notifAttrs)
                    },
                )
            }
            // Clean up obsolete custom sound channels that no longer have active unread notifications
            runCatching {
                val activeChannelIds = manager.activeNotifications.mapNotNull { it.notification?.channelId }.toSet()
                manager.notificationChannels
                    .filter { it.id.startsWith("${baseId}_") && it.id != channelId && it.id !in activeChannelIds }
                    .forEach { manager.deleteNotificationChannel(it.id) }
            }
        }
        return channelId
    }

    private fun ensureChannels(manager: NotificationManager, customNotifUri: Uri? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val ringAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val notifAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_CALLS, "Partner Calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Incoming voice and video calls from your partner"
                enableVibration(true)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE), ringAttrs)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, "Chat Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Messages, photos, GIFs, and reactions from your partner"
                enableVibration(true)
                if (customNotifUri != null) setSound(customNotifUri, notifAttrs)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_POKES, "Heartbeats & Pokes", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Heartbeat pulses, warm squeezes, and pokes"
                enableVibration(true)
                if (customNotifUri != null) setSound(customNotifUri, notifAttrs)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PARTNER_ACTIVITY, "Partner Updates", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Notes, tasks, calendar plans, places, widgets, moods, and shared themes"
                enableVibration(true)
                if (customNotifUri != null) setSound(customNotifUri, notifAttrs)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Reminders & Milestones", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Daily pills, monthsaries, and shared reminders"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PILL_URGENT, "Urgent Pill Alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Priority persistent alarm reminder for daily birth-control pill intake"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 450, 220, 450, 220, 600)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), alarmAttrs)
                setBypassDnd(true)
            },
        )
    }

    fun playCustomNotificationChimeIfNeeded(customUriStr: String) {
        if (customUriStr.isBlank()) return
        runCatching {
            val uri = Uri.parse(customUriStr)
            RingtoneManager.getRingtone(context, uri)?.play()
        }
    }

    private fun loadCircularAvatarBitmap(avatarPath: String): Bitmap? {
        if (avatarPath.isBlank()) return null
        return runCatching {
            val f = File(avatarPath)
            if (!f.exists() || f.length() == 0L) return null
            val raw = BitmapFactory.decodeFile(f.absolutePath) ?: return null
            val size = 128
            val scaled = Bitmap.createScaledBitmap(raw, size, size, true)
            val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = Rect(0, 0, size, size)
            canvas.drawARGB(0, 0, 0, 0)
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(scaled, rect, rect, paint)
            if (scaled !== raw) scaled.recycle()
            raw.recycle()
            output
        }.getOrNull()
    }

    fun ensurePartnerConversationShortcut(partnerName: String, partnerAvatarPath: String = "") {
        runCatching {
            val safeName = partnerName.ifBlank { "Partner" }
            val avatarBmp = loadCircularAvatarBitmap(partnerAvatarPath)
            val person = Person.Builder()
                .setName(safeName)
                .setKey("partner")
                .setImportant(true)
                .apply { if (avatarBmp != null) setIcon(IconCompat.createWithBitmap(avatarBmp)) }
                .build()
            val openChatIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                action = Intent.ACTION_VIEW
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("lc_route", "chat")
            } ?: return
            val shortcut = ShortcutInfoCompat.Builder(context, PARTNER_SHORTCUT_ID)
                .setShortLabel(safeName)
                .setLongLabel("Chat with $safeName")
                .setPerson(person)
                .setLongLived(true)
                .setIntent(openChatIntent)
                .apply {
                    if (avatarBmp != null) setIcon(IconCompat.createWithBitmap(avatarBmp))
                }
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }
    }

    fun notifyIncomingCall(
        partnerName: String,
        isVideo: Boolean,
        discreet: Boolean = false,
        silent: Boolean = false,
        partnerAvatarPath: String = "",
    ) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            ensureChannels(manager)
            val fullScreenPi = launchPendingIntent("home")
            val avatarBmp = if (!discreet) loadCircularAvatarBitmap(partnerAvatarPath) else null
            val displayCaller = if (discreet) "Love Connect" else partnerName.ifBlank { "Partner" }
            val title = if (discreet) "Love Connect" else if (isVideo) "Incoming video call" else "Incoming voice call"
            val body = if (discreet) "Incoming call · Tap to open" else "$displayCaller is calling you"

            val callerPerson = Person.Builder()
                .setName(displayCaller)
                .setImportant(true)
                .apply { if (avatarBmp != null) setIcon(IconCompat.createWithBitmap(avatarBmp)) }
                .build()

            val declineIntent = Intent(ACTION_CALL_DECLINE).setPackage(context.packageName)
            val declinePi = PendingIntent.getBroadcast(
                context,
                7181,
                declineIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val acceptIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("lc_route", "home")
                putExtra("lc_call_action", "accept")
            }
            val acceptPi = if (acceptIntent != null) {
                PendingIntent.getActivity(
                    context,
                    7182,
                    acceptIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            } else {
                PendingIntent.getBroadcast(
                    context,
                    7182,
                    Intent(ACTION_CALL_ACCEPT).setPackage(context.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

            val notif = NotificationCompat.Builder(context, CHANNEL_CALLS)
                .setSmallIcon(android.R.drawable.sym_action_call)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setVisibility(if (discreet) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
                .setSilent(silent)
                .setOngoing(true)
                .setAutoCancel(false)
                .setStyle(
                    NotificationCompat.CallStyle.forIncomingCall(callerPerson, declinePi, acceptPi)
                        .setIsVideo(isVideo),
                )
                .apply {
                    if (avatarBmp != null) setLargeIcon(avatarBmp)
                    if (fullScreenPi != null) {
                        setContentIntent(fullScreenPi)
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || manager.canUseFullScreenIntent()) {
                            setFullScreenIntent(fullScreenPi, true)
                        }
                    }
                }
                .build()
            manager.notify(NOTIF_ID_CALL, notif)
        }
    }

    fun cancelIncomingCallNotification() {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID_CALL)
        }
    }

    fun notifyPoke(
        partnerName: String,
        pattern: PokePattern,
        whisper: String,
        discreet: Boolean,
        customSoundUri: String = "",
        partnerAvatarPath: String = "",
    ) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channelId = resolveDynamicChannel(
                manager = manager,
                baseId = CHANNEL_POKES,
                displayName = "Heartbeats & Pokes",
                desc = "Heartbeat pulses, warm squeezes, and pokes",
                customSoundUri = customSoundUri,
            )
            val pi = launchPendingIntent("home")
            val avatarBmp = if (!discreet) loadCircularAvatarBitmap(partnerAvatarPath) else null
            val title = if (discreet) "Love Connect" else "${pattern.label} from $partnerName"
            val body = when {
                discreet -> "New pulse from your partner"
                whisper.isNotBlank() -> "$partnerName: \"$whisper\""
                else -> "${pattern.subtitle} · Tap to respond"
            }
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(if (discreet) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .apply {
                    if (avatarBmp != null) setLargeIcon(avatarBmp)
                    if (pi != null) setContentIntent(pi)
                }
                .build()
            manager.notify(NOTIF_ID_POKE, notif)
        }
    }

    fun notifyChatMessage(
        partnerName: String,
        preview: String,
        discreet: Boolean,
        customSoundUri: String = "",
        partnerAvatarPath: String = "",
    ) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channelId = resolveDynamicChannel(
                manager = manager,
                baseId = CHANNEL_MESSAGES,
                displayName = "Chat Messages",
                desc = "Messages, photos, GIFs, and reactions from your partner",
                customSoundUri = customSoundUri,
            )
            val pi = launchPendingIntent("chat")
            val avatarBmp = if (!discreet) loadCircularAvatarBitmap(partnerAvatarPath) else null
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle(if (discreet) "Love Connect" else partnerName)
                .setContentText(if (discreet) "New message from your partner" else preview.take(200))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setShortcutId(PARTNER_SHORTCUT_ID)
                .setVisibility(if (discreet) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .apply {
                    if (!discreet) ensurePartnerConversationShortcut(partnerName, partnerAvatarPath)
                    if (pi != null) setContentIntent(pi)
                    if (avatarBmp != null) setLargeIcon(avatarBmp)
                    if (!discreet) {
                        val mePerson = Person.Builder().setName("You").build()
                        val partnerPerson = Person.Builder()
                            .setName(partnerName)
                            .apply { if (avatarBmp != null) setIcon(IconCompat.createWithBitmap(avatarBmp)) }
                            .build()
                        setStyle(
                            NotificationCompat.MessagingStyle(mePerson)
                                .addMessage(preview.take(240), System.currentTimeMillis(), partnerPerson),
                        )
                        val remoteInput = RemoteInput.Builder(EXTRA_REPLY_TEXT_KEY)
                            .setLabel("Reply to $partnerName...")
                            .build()
                        val replyIntent = Intent(ACTION_INLINE_REPLY).setPackage(context.packageName)
                        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                        } else {
                            PendingIntent.FLAG_UPDATE_CURRENT
                        }
                        val replyPi = PendingIntent.getBroadcast(context, 7199, replyIntent, replyFlags)
                        addAction(
                            NotificationCompat.Action.Builder(
                                android.R.drawable.ic_menu_send,
                                "Reply",
                                replyPi,
                            )
                                .addRemoteInput(remoteInput)
                                .setAllowGeneratedReplies(true)
                                .build(),
                        )
                    }
                }
            manager.notify(NOTIF_ID_MESSAGE, builder.build())
        }
    }

    /**
     * Dispatches live notifications for ALL partner actions (notes, tasks, calendar plans, places,
     * pill intakes, widget photos, shared wallpapers, moods, coupons, daily Qs).
     */
    fun notifyPartnerActivity(
        title: String,
        body: String,
        route: String = "home",
        discreet: Boolean = false,
        customSoundUri: String = "",
        partnerAvatarPath: String = "",
    ) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channelId = resolveDynamicChannel(
                manager = manager,
                baseId = CHANNEL_PARTNER_ACTIVITY,
                displayName = "Partner Updates",
                desc = "Notes, tasks, calendar plans, places, widgets, moods, and shared themes",
                customSoundUri = customSoundUri,
            )
            val pi = launchPendingIntent(route)
            val avatarBmp = if (!discreet) loadCircularAvatarBitmap(partnerAvatarPath) else null
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(if (discreet) "Love Connect" else title)
                .setContentText(if (discreet) "New update in your shared space" else body.take(160))
                .setStyle(
                    if (discreet) null else NotificationCompat.BigTextStyle().bigText(body.take(260)),
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(if (discreet) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .apply {
                    if (avatarBmp != null) setLargeIcon(avatarBmp)
                    if (pi != null) setContentIntent(pi)
                }
                .build()
            val nid = 7200 + (activityIdCounter.incrementAndGet() % 30)
            manager.notify(nid, notif)
        }
    }

    fun notifyReminder(
        title: String,
        body: String,
        route: String = "home",
        discreet: Boolean = false,
        partnerAvatarPath: String = "",
    ) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            ensureChannels(manager)
            val pi = launchPendingIntent(route)
            val avatarBmp = if (!discreet) loadCircularAvatarBitmap(partnerAvatarPath) else null
            val notif = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(if (discreet) "Love Connect" else title)
                .setContentText(if (discreet) "Private reminder · Tap to open" else body)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(if (discreet) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .apply {
                    if (avatarBmp != null) setLargeIcon(avatarBmp)
                    if (pi != null) setContentIntent(pi)
                }
                .build()
            manager.notify(NOTIF_ID_REMINDER, notif)
        }
    }
}

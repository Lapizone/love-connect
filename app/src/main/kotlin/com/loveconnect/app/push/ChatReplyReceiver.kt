package com.loveconnect.app.push

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.network.push.LoveNotificationManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Handles inline "Reply" directly from Android's chat notification shade.
 */
@AndroidEntryPoint
class ChatReplyReceiver : BroadcastReceiver() {

    @Inject
    lateinit var repository: LoveRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != LoveNotificationManager.ACTION_INLINE_REPLY) return
        val replyText = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(LoveNotificationManager.EXTRA_REPLY_TEXT_KEY)
            ?.toString()
            ?.trim()
            .orEmpty()
        if (replyText.isBlank()) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                repository.sendTextMessage(replyText)
                context.getSystemService(NotificationManager::class.java)
                    ?.cancel(LoveNotificationManager.NOTIF_ID_MESSAGE)
            }
            pending.finish()
        }
    }
}

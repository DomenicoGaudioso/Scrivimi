package io.github.domenicogaudioso.mychat.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import io.github.domenicogaudioso.mychat.chat.NodeRuntime

/** Gestisce "Rispondi" e "Segna come letto" direttamente dalla notifica, senza aprire l'app. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val deviceId = intent.getStringExtra(MessageNotifier.EXTRA_DEVICE_ID) ?: return
        when (intent.action) {
            MessageNotifier.ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(MessageNotifier.KEY_REPLY)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (text.isEmpty()) return
                MyChatNetworkService.ensureRunning(context)
                NodeRuntime.start(context.applicationContext)
                NodeRuntime.sendTo(deviceId, text)
                MessageNotifier.appendReply(context, deviceId, text)
            }
            MessageNotifier.ACTION_MARK_READ -> MessageNotifier.clear(context, deviceId)
        }
    }
}

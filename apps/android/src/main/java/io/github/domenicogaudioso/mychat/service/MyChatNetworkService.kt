package io.github.domenicogaudioso.mychat.service

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.domenicogaudioso.mychat.R
import io.github.domenicogaudioso.mychat.chat.NodeRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Servizio in primo piano che ospita il nodo P2P (Tor + servizio onion).
 * È lui, e non l'Activity, a tenere vivo il nodo: così i messaggi arrivano
 * e vengono notificati anche quando l'app è chiusa o il processo viene ricreato.
 */
class MyChatNetworkService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        MessageNotifier.createChannels(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, statusNotification("Connessione sicura in preparazione…"), type)
        NodeRuntime.start(applicationContext)
        scope.launch {
            NodeRuntime.state
                .map { state ->
                    when {
                        !state.ready -> state.status
                        state.pending > 0 -> "Attivo · ${state.pending} in uscita"
                        else -> "Attivo · pronto a ricevere messaggi"
                    }
                }
                .distinctUntilChanged()
                .collect { text ->
                    runCatching {
                        getSystemService(android.app.NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, statusNotification(text))
                    }
                }
        }
    }

    private fun statusNotification(text: String): Notification =
        NotificationCompat.Builder(this, MessageNotifier.CHANNEL_NETWORK)
            .setSmallIcon(R.drawable.ic_stat_scrivimi)
            .setColor(0xFF14B8A6.toInt())
            .setContentTitle("chatBox")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(MessageNotifier.openChatIntent(this, null, NOTIFICATION_ID))
            .build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NodeRuntime.start(applicationContext)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 42

        fun ensureRunning(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, MyChatNetworkService::class.java))
            }
        }
    }
}

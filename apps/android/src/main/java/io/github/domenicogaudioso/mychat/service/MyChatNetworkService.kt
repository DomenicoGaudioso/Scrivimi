package io.github.domenicogaudioso.mychat.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import io.github.domenicogaudioso.mychat.R
import io.github.domenicogaudioso.mychat.p2p.tor.TorController
import io.github.domenicogaudioso.mychat.p2p.tor.TorStatus
import java.util.concurrent.Executors

class MyChatNetworkService : Service() {
    private val executor = Executors.newSingleThreadExecutor()
    private var torStatus: TorStatus? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("network", "Connessione Scrivimi", NotificationManager.IMPORTANCE_LOW),
        )
        val notification = Notification.Builder(this, "network")
            .setContentTitle("Scrivimi")
            .setContentText("Connessione sicura in preparazione")
            .setSmallIcon(R.drawable.ic_mychat_mark)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
        executor.execute {
            torStatus = TorController(this).start()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        torStatus?.close()
        executor.shutdownNow()
        super.onDestroy()
    }

    private companion object {
        const val NOTIFICATION_ID = 42
    }
}

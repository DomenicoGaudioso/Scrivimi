package io.github.domenicogaudioso.mychat.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import io.github.domenicogaudioso.mychat.MainActivity
import io.github.domenicogaudioso.mychat.R

/**
 * Notifiche dei messaggi in arrivo: una notifica per conversazione in stile "chat"
 * (MessagingStyle) con risposta rapida e "segna come letto", raggruppate sotto un riepilogo.
 */
object MessageNotifier {
    const val CHANNEL_MESSAGES = "messages"
    const val CHANNEL_NETWORK = "network_status"
    const val EXTRA_OPEN_CHAT = "open_chat"
    const val EXTRA_DEVICE_ID = "device_id"
    const val KEY_REPLY = "reply_text"
    const val ACTION_REPLY = "io.github.domenicogaudioso.mychat.REPLY"
    const val ACTION_MARK_READ = "io.github.domenicogaudioso.mychat.MARK_READ"

    private const val GROUP = "scrivimi_messages"
    private const val SUMMARY_ID = 1
    private const val MAX_LINES = 8

    private data class Line(val text: String, val time: Long, val mine: Boolean)
    private data class Thread(val name: String, val lines: MutableList<Line> = mutableListOf())

    private val threads = linkedMapOf<String, Thread>()

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Il vecchio canale "network" aveva importanza fissata: lo sostituiamo con uno silenzioso.
        runCatching { manager.deleteNotificationChannel("network") }
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, "Messaggi", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Nuovi messaggi dai tuoi contatti"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 180, 90, 180)
                enableLights(true)
                lightColor = 0xFF2DD4BF.toInt()
                setShowBadge(true)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_NETWORK, "Connessione in background", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Mantiene chatBox raggiungibile per ricevere i messaggi ad app chiusa"
                setShowBadge(false)
            },
        )
    }

    fun canNotify(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    @Synchronized
    fun showIncoming(context: Context, deviceId: String, senderName: String, text: String, time: Long, avatar: ByteArray?) {
        val thread = threads.getOrPut(deviceId) { Thread(senderName) }
        thread.lines += Line(text, time, mine = false)
        while (thread.lines.size > MAX_LINES) thread.lines.removeAt(0)
        post(context, deviceId, thread, avatar, alert = true)
    }

    /** Aggiunge la risposta inviata dalla notifica, così l'utente vede che è partita. */
    @Synchronized
    fun appendReply(context: Context, deviceId: String, text: String) {
        val thread = threads[deviceId] ?: return
        thread.lines += Line(text, System.currentTimeMillis(), mine = true)
        while (thread.lines.size > MAX_LINES) thread.lines.removeAt(0)
        post(context, deviceId, thread, null, alert = false)
    }

    @Synchronized
    fun clear(context: Context, deviceId: String) {
        if (threads.remove(deviceId) == null) return
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(notificationId(deviceId))
        if (threads.isEmpty()) manager.cancel(SUMMARY_ID) else postSummary(context)
    }

    private fun notificationId(deviceId: String) = 1_000 + (deviceId.hashCode() and 0x7FFFFFFF) % 1_000_000

    private fun post(context: Context, deviceId: String, thread: Thread, avatar: ByteArray?, alert: Boolean) {
        if (!canNotify(context)) return
        val me = Person.Builder().setName("Tu").setKey("me").build()
        val sender = Person.Builder()
            .setName(thread.name)
            .setKey(deviceId)
            .apply {
                avatar?.let { bytes ->
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { setIcon(IconCompat.createWithBitmap(it)) }
                }
            }
            .build()
        val style = NotificationCompat.MessagingStyle(me)
        thread.lines.forEach { line ->
            style.addMessage(line.text, line.time, if (line.mine) me else sender)
        }
        val id = notificationId(deviceId)
        val incoming = thread.lines.count { !it.mine }
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_scrivimi)
            .setColor(0xFF14B8A6.toInt())
            .setStyle(style)
            .setContentTitle(thread.name)
            .setContentText(thread.lines.last().text)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_MESSAGES)
                    .setSmallIcon(R.drawable.ic_stat_scrivimi)
                    .setContentTitle("chatBox")
                    .setContentText("Nuovo messaggio")
                    .build(),
            )
            .setNumber(incoming)
            .setAutoCancel(true)
            .setOnlyAlertOnce(!alert)
            .setShowWhen(true)
            .setWhen(thread.lines.last().time)
            .setGroup(GROUP)
            .setShortcutId(deviceId)
            .setContentIntent(openChatIntent(context, deviceId, id))
            .setDeleteIntent(actionIntent(context, ACTION_MARK_READ, deviceId, id + 2))
            .addAction(replyAction(context, deviceId, id))
            .addAction(
                NotificationCompat.Action.Builder(0, "Segna come letto", actionIntent(context, ACTION_MARK_READ, deviceId, id + 1))
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
                    .setShowsUserInterface(false)
                    .build(),
            )
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
            postSummary(context)
        }
    }

    private fun postSummary(context: Context) {
        if (!canNotify(context) || threads.isEmpty()) return
        val total = threads.values.sumOf { t -> t.lines.count { !it.mine } }
        val inbox = NotificationCompat.InboxStyle()
            .setSummaryText(if (threads.size == 1) "1 chat" else "${threads.size} chat")
        threads.values.forEach { inbox.addLine("${it.name}: ${it.lines.last().text}") }
        val summary = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_scrivimi)
            .setColor(0xFF14B8A6.toInt())
            .setContentTitle("chatBox")
            .setContentText(if (total == 1) "1 nuovo messaggio" else "$total nuovi messaggi")
            .setStyle(inbox)
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(openChatIntent(context, null, SUMMARY_ID))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(SUMMARY_ID, summary) }
    }

    private fun replyAction(context: Context, deviceId: String, id: Int): NotificationCompat.Action {
        val input = RemoteInput.Builder(KEY_REPLY).setLabel("Rispondi…").build()
        val intent = Intent(context, NotificationActionReceiver::class.java)
            .setAction(ACTION_REPLY)
            .putExtra(EXTRA_DEVICE_ID, deviceId)
        val pending = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_stat_scrivimi, "Rispondi", pending)
            .addRemoteInput(input)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }

    private fun actionIntent(context: Context, action: String, deviceId: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, NotificationActionReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_DEVICE_ID, deviceId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun openChatIntent(context: Context, deviceId: String?, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .apply { deviceId?.let { putExtra(EXTRA_OPEN_CHAT, it) } },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

package io.github.domenicogaudioso.chatbox.desktop

import io.github.domenicogaudioso.mychat.link.DescriptorJson
import io.github.domenicogaudioso.mychat.link.LinkChannel
import io.github.domenicogaudioso.mychat.link.LinkClientSession
import io.github.domenicogaudioso.mychat.link.LinkCodes
import io.github.domenicogaudioso.mychat.link.LinkOffer
import io.github.domenicogaudioso.mychat.link.LinkPairing
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.Base64

enum class Phase { STARTING, PAIRING, CONNECTING, ONLINE, OFFLINE, ERROR }

data class ChatThread(
    val id: String,
    val name: String,
    val lastText: String,
    val lastTime: Long,
    val pending: Int,
    /** Impronta della foto profilo del contatto ("" = nessuna foto). */
    val avatarHash: String = "",
)

data class ChatMessage(
    val id: String,
    val mine: Boolean,
    val sender: String,
    val text: String,
    val type: String,
    val time: Long,
    val pending: Boolean,
    /** Messaggio citato, se questo è una risposta. */
    val replyTo: Quote? = null,
    val reactions: List<ReactionChip> = emptyList(),
) {
    val isMedia: Boolean get() = type == "IMAGE" || type == "VIDEO" || type == "DOCUMENT"
}

data class ReactionChip(val emoji: String, val count: Int, val mine: Boolean)

/** Emoji proposte per reagire, le stesse del telefono. */
val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

/** Chiave con cui la foto di un contatto è conservata in [DesktopState.images]. */
fun avatarKey(contactId: String) = "avatar:$contactId"

data class Quote(val id: String, val sender: String, val text: String, val mine: Boolean)

data class IncomingNotice(val contactId: String, val name: String, val text: String)

data class DesktopState(
    val phase: Phase = Phase.STARTING,
    val status: String = "Avvio di Tor…",
    val torProgress: Int = 0,
    val linkCode: String? = null,
    val verificationCode: String = "",
    val computerName: String = "",
    val phoneProfile: String = "",
    val avatar: ByteArray? = null,
    val phoneReady: Boolean = false,
    val threads: List<ChatThread> = emptyList(),
    val openContact: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val images: Map<String, ByteArray> = emptyMap(),
    val error: String? = null,
)

/**
 * Stato e logica del computer collegato: avvia Tor, mostra il QR di abbinamento,
 * mantiene la connessione con il telefono e la ripristina quando cade.
 */
class LinkController(
    private val store: DesktopStore = DesktopStore(),
    private val network: DesktopNetwork = TorNetwork(AppPaths.dataDir),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val retryBaseMillis: Long = 5_000,
) {
    private val mutable = MutableStateFlow(DesktopState(computerName = store.computerName()))
    val state: StateFlow<DesktopState> = mutable

    /** Notifiche per i messaggi in arrivo (le mostra l'interfaccia). */
    var onIncoming: (IncomingNotice) -> Unit = {}

    /** Media richiesti per essere salvati su file. */
    private val pendingSaves = mutableMapOf<String, File>()

    /** Foto profilo dei contatti già richieste al telefono, per impronta. */
    private val requestedAvatars = mutableMapOf<String, String>()

    private lateinit var identity: TransportIdentity
    private var onionHostname: String? = null
    private var pairingSocket: ServerSocket? = null
    private var session: LinkClientSession? = null
    private var connectJob: Job? = null
    private var pairingJob: Job? = null

    fun start() {
        scope.launch {
            try {
                identity = store.identity()
                val listener = ServerSocket()
                listener.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
                pairingSocket = listener
                onionHostname = network.start(listener.localPort) { progress, summary ->
                    mutable.update { it.copy(torProgress = progress, status = "Connessione a Tor $progress% · $summary") }
                }
                if (store.phone() == null) startPairing() else startConnecting()
            } catch (error: Exception) {
                mutable.update { it.copy(phase = Phase.ERROR, status = "Avvio non riuscito", error = error.message) }
            }
        }
    }

    // ---- Abbinamento ----

    private fun startPairing() {
        val onion = onionHostname ?: return
        val secret = LinkCodes.newSecret()
        val offer = LinkOffer(DescriptorJson.sign(identity, onion), secret, store.computerName())
        mutable.update {
            it.copy(
                phase = Phase.PAIRING,
                status = "Inquadra il QR con chatBox sul telefono",
                linkCode = LinkCodes.encode(offer),
                verificationCode = offer.verificationCode,
                threads = emptyList(),
                messages = emptyList(),
                openContact = null,
                error = null,
            )
        }
        pairingJob?.cancel()
        pairingJob = scope.launch {
            val listener = pairingSocket ?: return@launch
            while (isActive && store.phone() == null) {
                val socket = runCatching { listener.accept() }.getOrNull() ?: continue
                socket.use {
                    it.soTimeout = 120_000
                    runCatching {
                        LinkPairing.accept(it.getInputStream(), it.getOutputStream(), identity, secret, store.computerName())
                    }.onSuccess { result ->
                        store.savePhone(PairedPhone(result.phone, result.profile))
                        mutable.update { state ->
                            state.copy(phoneProfile = result.profile, linkCode = null, status = "Abbinato con ${result.profile}")
                        }
                    }.onFailure { error ->
                        mutable.update { state -> state.copy(error = error.message) }
                    }
                }
            }
            if (store.phone() != null) startConnecting()
        }
    }

    // ---- Connessione al telefono ----

    private fun startConnecting() {
        connectJob?.cancel()
        connectJob = scope.launch {
            var failures = 0
            var refusals = 0
            while (isActive) {
                val phone = store.phone() ?: break
                mutable.update {
                    it.copy(
                        phase = if (it.phase == Phase.OFFLINE) Phase.OFFLINE else Phase.CONNECTING,
                        status = "Connessione a ${phone.profile}…",
                        phoneProfile = phone.profile,
                        linkCode = null,
                    )
                }
                var receivedState = false
                var reachedPhone = false
                try {
                    network.connect(phone.descriptor, identity).use { connection ->
                        reachedPhone = true
                        val client = LinkClientSession(LinkChannel(connection.input, connection.output), connection)
                        session = client
                        synchronized(requestedAvatars) { requestedAvatars.clear() }
                        client.hello(store.computerName())
                        mutable.value.openContact?.let(client::open)
                        val keepAlive = launch {
                            while (isActive) {
                                delay(45_000)
                                runCatching { client.ping() }
                            }
                        }
                        try {
                            client.readLoop { frame ->
                                if (frame.optString("t") == "state") {
                                    receivedState = true
                                    failures = 0
                                    refusals = 0
                                }
                                handle(frame)
                            }
                        } finally {
                            keepAlive.cancel()
                            session = null
                        }
                    }
                } catch (error: Exception) {
                    if (!isActive) break
                    // Telefono raggiunto e autenticato, ma chiude prima di mandare lo stato: non ci riconosce più.
                    if (reachedPhone && !receivedState && error !is java.net.SocketTimeoutException) refusals++
                }
                if (refusals >= 3) {
                    // Il telefono accetta la connessione Tor ma chiude subito: questo computer è stato scollegato.
                    mutable.update { it.copy(phase = Phase.OFFLINE, status = "Il telefono ha scollegato questo computer") }
                    store.forgetPhone()
                    startPairing()
                    break
                }
                failures++
                val wait = (retryBaseMillis * failures).coerceAtMost(12 * retryBaseMillis)
                mutable.update {
                    it.copy(
                        phase = Phase.OFFLINE,
                        phoneReady = false,
                        status = "${phone.profile} non raggiungibile: riprovo tra ${wait / 1000} s. " +
                            "Il telefono deve essere acceso e connesso a Internet.",
                    )
                }
                delay(wait)
            }
        }
    }

    private fun handle(frame: JSONObject) {
        when (frame.optString("t")) {
            "state" -> {
                val threads = frame.optJSONArray("threads")?.let { array ->
                    (0 until array.length()).map { index ->
                        val item = array.getJSONObject(index)
                        ChatThread(
                            item.getString("id"),
                            item.optString("name"),
                            item.optString("lastText"),
                            item.optLong("lastTime"),
                            item.optInt("pending"),
                            item.optString("avatar"),
                        )
                    }
                }.orEmpty()
                val avatar = frame.optString("avatar").takeIf { it.isNotBlank() }?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
                mutable.update {
                    it.copy(
                        phase = Phase.ONLINE,
                        status = "Collegato a ${frame.optString("profile")}",
                        phoneProfile = frame.optString("profile", it.phoneProfile),
                        phoneReady = frame.optBoolean("ready", true),
                        avatar = avatar,
                        threads = threads,
                        error = null,
                    )
                }
                syncAvatars(threads)
            }
            "messages" -> {
                val contactId = frame.optString("contactId")
                if (contactId != mutable.value.openContact) return
                val messages = frame.optJSONArray("messages")?.let { array ->
                    (0 until array.length()).map { index ->
                        val item = array.getJSONObject(index)
                        ChatMessage(
                            item.getString("id"),
                            item.optBoolean("mine"),
                            item.optString("sender"),
                            item.optString("text"),
                            item.optString("type", "TEXT"),
                            item.optLong("time"),
                            item.optBoolean("pending"),
                            item.optJSONObject("replyTo")?.let { quote ->
                                Quote(
                                    quote.optString("id"),
                                    quote.optString("sender"),
                                    quote.optString("text"),
                                    quote.optBoolean("mine"),
                                )
                            },
                            item.optJSONArray("reactions")?.let { list ->
                                (0 until list.length()).map { r ->
                                    val reaction = list.getJSONObject(r)
                                    ReactionChip(reaction.optString("emoji"), reaction.optInt("count", 1), reaction.optBoolean("mine"))
                                }
                            }.orEmpty(),
                        )
                    }
                }.orEmpty()
                mutable.update { it.copy(messages = messages) }
                // Le anteprime delle immagini arrivano su richiesta, una sola volta.
                messages.filter { it.type == "IMAGE" && it.id !in mutable.value.images }.takeLast(12).forEach { message ->
                    runCatching { session?.requestMedia(message.id) }
                }
            }
            "media" -> {
                val id = frame.getString("messageId")
                if (frame.optBoolean("missing")) return
                val bytes = Base64.getDecoder().decode(frame.getString("data"))
                val target = synchronized(pendingSaves) { pendingSaves.remove(id) }
                if (target != null) {
                    runCatching { target.writeBytes(bytes) }
                        .onSuccess { openFile(target) }
                        .onFailure { error -> mutable.update { it.copy(error = "Salvataggio non riuscito: ${error.message}") } }
                } else {
                    mutable.update { it.copy(images = it.images + (id to bytes)) }
                }
            }
            "incoming" -> onIncoming(IncomingNotice(frame.optString("contactId"), frame.optString("name"), frame.optString("text")))
            "error" -> mutable.update { it.copy(error = frame.optString("message")) }
        }
    }

    /** Chiede al telefono le foto profilo nuove o cambiate; toglie quelle rimosse. */
    private fun syncAvatars(threads: List<ChatThread>) {
        val wanted = mutableListOf<String>()
        synchronized(requestedAvatars) {
            threads.forEach { thread ->
                val previous = requestedAvatars[thread.id]
                if (previous == thread.avatarHash) return@forEach
                requestedAvatars[thread.id] = thread.avatarHash
                if (thread.avatarHash.isBlank()) {
                    mutable.update { it.copy(images = it.images - avatarKey(thread.id)) }
                } else {
                    wanted += thread.id
                }
            }
        }
        wanted.forEach { id -> runCatching { session?.requestMedia(avatarKey(id)) } }
    }

    // ---- Azioni dall'interfaccia ----

    /** Mette (o toglie, se è la stessa) una reazione a un messaggio della chat aperta. */
    fun react(messageId: String, emoji: String) {
        val contact = mutable.value.openContact ?: return
        scope.launch {
            runCatching { session?.react(contact, messageId, emoji) ?: error("Telefono non connesso") }
                .onFailure { error -> mutable.update { it.copy(error = "Reazione non inviata: ${error.message}") } }
        }
    }

    fun openChat(contactId: String?) {
        mutable.update { it.copy(openContact = contactId, messages = emptyList()) }
        scope.launch { runCatching { session?.open(contactId) } }
    }

    fun send(text: String, replyToId: String? = null) {
        val contact = mutable.value.openContact ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        scope.launch {
            runCatching { session?.send(contact, clean, replyToId) ?: error("Telefono non connesso") }
                .onFailure { error -> mutable.update { it.copy(error = "Messaggio non inviato: ${error.message}") } }
        }
    }

    fun sendFile(file: File) {
        val contact = mutable.value.openContact ?: return
        scope.launch {
            runCatching {
                val mime = java.nio.file.Files.probeContentType(file.toPath()) ?: "application/octet-stream"
                session?.sendFile(contact, file.name, mime, file.readBytes()) ?: error("Telefono non connesso")
            }.onFailure { error -> mutable.update { it.copy(error = "File non inviato: ${error.message}") } }
        }
    }

    fun saveMedia(messageId: String, target: File) {
        synchronized(pendingSaves) { pendingSaves[messageId] = target }
        scope.launch { runCatching { session?.requestMedia(messageId) ?: error("Telefono non connesso") } }
    }

    fun dismissError() = mutable.update { it.copy(error = null) }

    /** Dimentica il telefono e mostra un nuovo QR. */
    fun unlink() {
        connectJob?.cancel()
        runCatching { session?.close() }
        store.forgetPhone()
        mutable.update { DesktopState(computerName = store.computerName(), torProgress = 100) }
        startPairing()
    }

    fun close() {
        runCatching { session?.close() }
        runCatching { pairingSocket?.close() }
        runCatching { network.close() }
    }

    private fun openFile(file: File) {
        runCatching {
            if (java.awt.Desktop.isDesktopSupported()) java.awt.Desktop.getDesktop().open(file)
        }
    }
}

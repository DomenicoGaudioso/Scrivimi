package io.github.domenicogaudioso.mychat.chat

import android.content.Context
import android.util.Log
import com.google.protobuf.ByteString
import io.github.domenicogaudioso.mychat.crypto.DeviceRegistration
import io.github.domenicogaudioso.mychat.crypto.IdentityService
import io.github.domenicogaudioso.mychat.crypto.SessionService
import io.github.domenicogaudioso.mychat.p2p.FrameCodec
import io.github.domenicogaudioso.mychat.p2p.HandshakeService
import io.github.domenicogaudioso.mychat.p2p.tor.OnionServiceController
import io.github.domenicogaudioso.mychat.p2p.P2PConnection
import io.github.domenicogaudioso.mychat.p2p.SignedDescriptor
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import io.github.domenicogaudioso.mychat.p2p.TransportIdentityStore
import io.github.domenicogaudioso.mychat.p2p.tor.TorController
import io.github.domenicogaudioso.mychat.p2p.tor.TorStatus
import io.github.domenicogaudioso.mychat.protocol.EnvelopeValidator
import io.github.domenicogaudioso.mychat.protocol.proto.ContentType
import io.github.domenicogaudioso.mychat.protocol.proto.Envelope
import io.github.domenicogaudioso.mychat.protocol.proto.TextContent
import io.github.domenicogaudioso.mychat.storage.DatabaseKeyProvider
import io.github.domenicogaudioso.mychat.storage.MyChatDatabase
import io.github.domenicogaudioso.mychat.storage.entity.ConversationEntity
import io.github.domenicogaudioso.mychat.storage.entity.MessageEntity
import io.github.domenicogaudioso.mychat.storage.entity.OutboxEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.signal.libsignal.protocol.SignalProtocolAddress
import java.io.File
import java.net.Socket
import java.util.UUID

private const val CONVERSATION_ID = "6ba7b810-9dad-11d1-80b4-00c04fd430c8"

data class NodeMessage(val id: String, val sender: String, val text: String, val mine: Boolean)
data class NodeContact(val deviceId: String, val profile: String)

data class NodeUiState(
    val profile: String = "",
    val status: String = "Preparazione del nodo…",
    val ready: Boolean = false,
    val contacts: Int = 0,
    val contactList: List<NodeContact> = emptyList(),
    val pending: Int = 0,
    val messages: List<NodeMessage> = emptyList(),
)

object NodeRuntime {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(NodeUiState())
    val state: StateFlow<NodeUiState> = mutableState

    private var started = false
    private lateinit var appContext: Context
    private lateinit var database: MyChatDatabase
    private lateinit var registration: DeviceRegistration
    private lateinit var identityService: IdentityService
    private lateinit var ownDescriptor: SignedDescriptor
    private lateinit var sessions: SessionService
    private lateinit var identity: TransportIdentity
    private lateinit var tor: TorStatus
    private lateinit var onion: OnionServiceController
    private lateinit var localAddress: SignalProtocolAddress
    private val contacts = mutableMapOf<String, ContactNode>()
    private var nextSequence = 1L

    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        val appContext = context.applicationContext
        scope.launch {
            try {
                initialize(appContext)
            } catch (error: Exception) {
                started = false
                mutableState.value = mutableState.value.copy(
                    status = "Connessione non riuscita: ${error.message ?: "riprova"}",
                    ready = false,
                )
            }
        }
    }

    fun send(text: String) {
        if (text.isBlank() || !mutableState.value.ready) return
        scope.launch { sendNow(text.trim()) }
    }

    private suspend fun initialize(context: Context) {
        appContext = context
        val profile = File(context.filesDir, "profile.txt").takeIf { it.exists() }
            ?.readText()?.trim()?.takeIf { it.isNotEmpty() } ?: "Nodo"
        mutableState.value = NodeUiState(profile = profile, status = "Generazione delle chiavi…")
        database = MyChatDatabase.create(context, DatabaseKeyProvider(context))
        identityService = IdentityService(context, "node-signal")
        registration = identityService.createDeviceIdentity()
        identity = TransportIdentityStore(context).getOrCreate()
        localAddress = SignalProtocolAddress(profile, 1)
        sessions = SessionService(registration.store, localAddress)
        mutableState.value = mutableState.value.copy(status = "Avvio della connessione Tor…")
        tor = TorController(context).start()
        onion = OnionServiceController(tor, identity)
        onion.serverSocket.soTimeout = 0
        ownDescriptor = onion.publish()
        runCatching { tor.bootstrapPhase() }
            .onSuccess { File(context.filesDir, "test_tor.json").writeText(org.json.JSONObject().put("bootstrap", it).toString()) }
            .onFailure { reportError("tor-status", it) }
        NodeDescriptor.write(
            File(context.filesDir, "node_descriptor.json"),
            ownDescriptor,
            registration.preKeyBundle,
            profile,
        )
        runCatching {
            database.conversationDao().insert(ConversationEntity(CONVERSATION_ID, "GROUP", "Chat di prova", System.currentTimeMillis()))
        }
        loadContacts(context)
        nextSequence = database.messageDao().forConversation(CONVERSATION_ID)
            .filter { it.senderDeviceId == identity.deviceId }.maxOfOrNull { it.senderSequence }?.plus(1) ?: 1
        scope.launch { acceptLoop() }
        scope.launch { outboxLoop(context) }
        mutableState.value = mutableState.value.copy(status = "Nodo attivo", ready = true)
        refreshMessages()
    }

    private fun loadContacts(context: Context) {
        val directory = File(context.filesDir, "contacts")
        val loaded = directory.listFiles { file -> file.extension == "json" }.orEmpty()
            .mapNotNull { file -> runCatching { NodeDescriptor.read(file) }.getOrNull() }
            .filter { it.descriptor.deviceId != identity.deviceId }
            .associateBy { it.descriptor.deviceId }
        synchronized(contacts) {
            contacts.clear()
            contacts.putAll(loaded)
        }
        mutableState.value = mutableState.value.copy(
            contacts = loaded.size,
            contactList = loaded.values.map { NodeContact(it.descriptor.deviceId, it.profile) }
                .sortedBy { it.profile.lowercase() },
        )
        exportContactDescriptors(context)
    }

    private fun exportContactDescriptors(context: Context) {
        val recipients = synchronized(contacts) { contacts.values.toList() }
        recipients.forEach { contact ->
            val file = File(context.filesDir, "outgoing/${contact.descriptor.deviceId}.json")
            val existing = runCatching { NodeDescriptor.read(file) }.getOrNull()
            if (existing?.descriptor?.onionAddress == ownDescriptor.onionAddress) return@forEach
            runCatching {
                NodeDescriptor.write(file, ownDescriptor, identityService.issuePreKeyBundle(), mutableState.value.profile)
            }.onFailure { reportError("descriptor:${contact.profile}", it) }
        }
    }

    private suspend fun sendNow(text: String) {
        val recipients = synchronized(contacts) { contacts.values.toList() }
        if (recipients.isEmpty()) {
            mutableState.value = mutableState.value.copy(status = "In attesa dei contatti")
            return
        }
        val messageId = UUID.randomUUID().toString()
        val sequence = nextSequence++
        val timestamp = System.currentTimeMillis()
        database.messageDao().insert(
            MessageEntity(
                conversationId = CONVERSATION_ID,
                messageId = messageId,
                senderDeviceId = identity.deviceId,
                senderSequence = sequence,
                lamport = sequence,
                declaredTimestamp = timestamp,
                contentType = "TEXT",
                body = text,
                ciphertext = byteArrayOf(),
            ),
        )
        val plaintext = TextContent.newBuilder().setText(text).build().toByteArray()
        recipients.forEach { contact ->
            val remote = SignalProtocolAddress(contact.descriptor.deviceId, 1)
            if (!registration.store.containsSession(remote)) {
                sessions.processPreKeyBundle(remote, contact.preKeyBundle)
            }
            val encrypted = sessions.encrypt(remote, plaintext)
            val envelope = envelope(messageId, sequence, timestamp, encrypted.serialize())
            database.outboxDao().insert(
                OutboxEntity(
                    conversationId = CONVERSATION_ID,
                    messageId = messageId,
                    recipientDeviceId = contact.descriptor.deviceId,
                    envelope = envelope,
                    state = "PENDING",
                    attempts = 0,
                    nextAttemptAt = 0,
                    createdAt = timestamp,
                ),
            )
        }
        mutableState.value = mutableState.value.copy(status = "Nodo attivo")
        refreshMessages()
    }

    private fun envelope(messageId: String, sequence: Long, timestamp: Long, ciphertext: ByteArray): ByteArray =
        Envelope.newBuilder()
            .setVersion(1)
            .setId(messageId)
            .setConversationId(CONVERSATION_ID)
            .setSenderDeviceId(identity.deviceId)
            .setSenderSequence(sequence)
            .setLamport(sequence)
            .setDeclaredTimestamp(timestamp)
            .setContentType(ContentType.TEXT)
            .setCiphertext(ByteString.copyFrom(ciphertext))
            .build()
            .toByteArray()

    private suspend fun acceptLoop() {
        while (scope.isActive) {
            val socket = runCatching { onion.serverSocket.accept() }
                .onFailure { reportError("accept", it) }
                .getOrNull() ?: continue
            scope.launch {
                runCatching { handleIncoming(socket) }.onFailure { reportError("receive", it) }
            }
        }
    }

    private suspend fun handleIncoming(socket: Socket) {
        socket.use { connection ->
            connection.soTimeout = 60_000
            val session = HandshakeService().accept(
                connection.getInputStream(),
                connection.getOutputStream(),
                identity,
                emptySet(),
            )
            val bytes = FrameCodec().read(connection.getInputStream())
            val validated = EnvelopeValidator().validate(bytes)
            if (validated.senderDeviceId != session.peerDeviceId) return@use
            val remote = SignalProtocolAddress(session.peerDeviceId, 1)
            val plaintext = sessions.decrypt(remote, validated.envelope.ciphertext.toByteArray())
            val text = TextContent.parseFrom(plaintext).text
            runCatching {
                database.messageDao().insert(
                    MessageEntity(
                        conversationId = validated.conversationId,
                        messageId = validated.id,
                        senderDeviceId = validated.senderDeviceId,
                        senderSequence = validated.senderSequence,
                        lamport = validated.lamport,
                        declaredTimestamp = validated.envelope.declaredTimestamp,
                        contentType = "TEXT",
                        body = text,
                        ciphertext = validated.envelope.ciphertext.toByteArray(),
                    ),
                )
            }
            FrameCodec().write(connection.getOutputStream(), "OK".toByteArray())
            refreshMessages()
        }
    }

    private suspend fun outboxLoop(context: Context) {
        while (scope.isActive) {
            loadContacts(context)
            val pending = database.outboxDao().allPending()
            pending.forEach { item ->
                val contact = synchronized(contacts) { contacts[item.recipientDeviceId] } ?: return@forEach
                runCatching {
                    P2PConnection(tor).connect(contact.descriptor, identity).use { connection ->
                        connection.send(item.envelope)
                        val acknowledgement = String(connection.receive())
                        if (acknowledgement == "OK") database.outboxDao().updateState(item.id, "DELIVERED")
                    }
                }.onFailure { reportError("send:${item.recipientDeviceId}", it) }
            }
            refreshMessages()
            delay(2_000)
        }
    }

    private fun reportError(stage: String, error: Throwable) {
        Log.e("MyChatNode", stage, error)
        if (!::appContext.isInitialized) return
        File(appContext.filesDir, "test_error.json").writeText(
            org.json.JSONObject()
                .put("stage", stage)
                .put("type", error.javaClass.simpleName)
                .put("message", error.message ?: "nessun dettaglio")
                .toString(),
        )
    }

    private suspend fun refreshMessages() {
        if (!::database.isInitialized) return
        val messages = database.messageDao().forConversation(CONVERSATION_ID).map {
            val sender = synchronized(contacts) { contacts[it.senderDeviceId]?.profile } ?: it.senderDeviceId
            NodeMessage(it.messageId, sender, it.body.orEmpty(), it.senderDeviceId == identity.deviceId)
        }
        val pending = database.outboxDao().allPending().size
        mutableState.value = mutableState.value.copy(messages = messages, pending = pending)
        val json = org.json.JSONObject()
            .put("profile", mutableState.value.profile)
            .put("ready", mutableState.value.ready)
            .put("contacts", mutableState.value.contacts)
            .put("pending", pending)
            .put("messages", org.json.JSONArray().apply {
                messages.forEach { message ->
                    put(org.json.JSONObject().put("sender", message.sender).put("text", message.text))
                }
            })
        File(appContext.filesDir, "test_state.json").writeText(json.toString())
    }
}

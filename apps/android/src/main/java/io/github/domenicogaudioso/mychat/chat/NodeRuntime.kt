package io.github.domenicogaudioso.mychat.chat

import android.content.Context
import android.util.Log
import com.google.protobuf.ByteString
import io.github.domenicogaudioso.mychat.crypto.DeviceRegistration
import io.github.domenicogaudioso.mychat.crypto.IdentityService
import io.github.domenicogaudioso.mychat.crypto.SessionService
import io.github.domenicogaudioso.mychat.link.LinkChannel
import io.github.domenicogaudioso.mychat.link.LinkCodes
import io.github.domenicogaudioso.mychat.link.LinkHost
import io.github.domenicogaudioso.mychat.link.LinkHub
import io.github.domenicogaudioso.mychat.link.LinkMedia
import io.github.domenicogaudioso.mychat.link.LinkPairing
import io.github.domenicogaudioso.mychat.link.LinkServerSession
import io.github.domenicogaudioso.mychat.link.LinkedDevice
import io.github.domenicogaudioso.mychat.p2p.FrameCodec
import io.github.domenicogaudioso.mychat.p2p.HandshakeService
import io.github.domenicogaudioso.mychat.p2p.tor.OnionKeyStore
import io.github.domenicogaudioso.mychat.p2p.tor.OnionServiceController
import io.github.domenicogaudioso.mychat.p2p.P2PConnection
import io.github.domenicogaudioso.mychat.p2p.SignedDescriptor
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import io.github.domenicogaudioso.mychat.p2p.TransportIdentityStore
import io.github.domenicogaudioso.mychat.p2p.tor.TorController
import io.github.domenicogaudioso.mychat.p2p.tor.TorStatus
import io.github.domenicogaudioso.mychat.protocol.EnvelopeValidator
import io.github.domenicogaudioso.mychat.protocol.proto.ContentType
import io.github.domenicogaudioso.mychat.protocol.proto.ContactRequestContent
import io.github.domenicogaudioso.mychat.protocol.proto.Envelope
import io.github.domenicogaudioso.mychat.protocol.proto.MediaContent
import io.github.domenicogaudioso.mychat.protocol.proto.ProfileUpdateContent
import io.github.domenicogaudioso.mychat.protocol.proto.ReactionContent
import io.github.domenicogaudioso.mychat.protocol.proto.ReplyReference
import io.github.domenicogaudioso.mychat.protocol.proto.TextContent
import io.github.domenicogaudioso.mychat.storage.DatabaseKeyProvider
import io.github.domenicogaudioso.mychat.storage.MyChatDatabase
import io.github.domenicogaudioso.mychat.storage.entity.AttachmentEntity
import io.github.domenicogaudioso.mychat.storage.entity.ConversationEntity
import io.github.domenicogaudioso.mychat.storage.entity.MessageEntity
import io.github.domenicogaudioso.mychat.storage.entity.OutboxEntity
import io.github.domenicogaudioso.mychat.service.MessageNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.signal.libsignal.protocol.SignalProtocolAddress
import java.io.File
import java.net.Socket
import java.util.UUID

private const val CONVERSATION_ID = "6ba7b810-9dad-11d1-80b4-00c04fd430c8"

data class NodeMessage(
    val id: String,
    val sender: String,
    val text: String,
    val mine: Boolean,
    val contentType: String = "TEXT",
    val mediaPath: String? = null,
    /** Ora del messaggio (millisecondi); 0 se sconosciuta. */
    val time: Long = 0L,
    /** true finché un mio messaggio non è stato consegnato. */
    val pending: Boolean = false,
    /** Messaggio citato, se questo è una risposta. */
    val replyTo: QuotedMessage? = null,
    /** Reazioni ricevute, raggruppate per emoji. */
    val reactions: List<Reaction> = emptyList(),
)

/** Una reazione sotto un messaggio: [count] persone hanno scelto [emoji]; [mine] se c'è anche la mia. */
data class Reaction(val emoji: String, val count: Int, val mine: Boolean)

/** Emoji proposte per reagire, come su WhatsApp. */
val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

/** Tipi di messaggio che compaiono nella chat; reazioni e aggiornamenti del profilo restano dietro le quinte. */
internal val CHAT_TYPES = setOf("TEXT", "IMAGE", "VIDEO", "DOCUMENT", "CONTACT_REQUEST")

/** Messaggi di servizio: se il contatto ha una versione che non li conosce, dopo questi tentativi si rinuncia. */
private const val MAX_CONTROL_ATTEMPTS = 30

/** Per ogni messaggio, le reazioni attuali: conta l'ultima reazione di ogni persona (emoji vuota = tolta). */
internal fun aggregateReactions(rows: List<MessageEntity>, me: String): Map<String, List<Reaction>> =
    rows.asSequence()
        .filter { it.contentType == "REACTION" && it.replyToId != null }
        .groupBy { it.replyToId!! to it.senderDeviceId }
        .values
        .map { list -> list.maxWith(compareBy<MessageEntity>({ it.declaredTimestamp }, { it.localId })) }
        .filter { !it.body.isNullOrBlank() }
        .groupBy { it.replyToId!! }
        .mapValues { (_, latest) ->
            latest.groupBy { it.body!! }
                .map { (emoji, people) -> Reaction(emoji, people.size, people.any { it.senderDeviceId == me }) }
                .sortedWith(compareByDescending<Reaction> { it.count }.thenBy { it.emoji })
        }

/** Il messaggio a cui si risponde, mostrato sopra la risposta. */
data class QuotedMessage(val id: String, val sender: String, val text: String, val mine: Boolean)

/** Testo breve per citare un messaggio: le foto e i file diventano un'etichetta. */
internal fun quotePreview(contentType: String, body: String?): String = when (contentType) {
    "IMAGE" -> "📷 Foto"
    "VIDEO" -> "🎬 Video"
    "DOCUMENT" -> "📄 ${body.orEmpty()}"
    else -> body.orEmpty().replace('\n', ' ').take(160)
}
data class NodeContact(val deviceId: String, val profile: String)
data class LinkedComputer(val deviceId: String, val name: String, val linkedAt: Long, val connected: Boolean)
data class NodeThread(
    val deviceId: String,
    val profile: String,
    val conversationId: String,
    val phone: String = "",
    val lastText: String = "",
    val lastTime: Long = 0L,
    val pending: Int = 0,
    /** Foto profilo del contatto, se l'ha condivisa. */
    val avatar: ByteArray? = null,
)

data class NodeUiState(
    val profile: String = "",
    val phone: String = "",
    val status: String = "Preparazione del nodo…",
    val ready: Boolean = false,
    val contacts: Int = 0,
    val contactList: List<NodeContact> = emptyList(),
    val threads: List<NodeThread> = emptyList(),
    val selectedContactId: String? = null,
    val avatar: ByteArray? = null,
    val addressBook: List<AddressBookContact> = emptyList(),
    val apiToken: String = "",
    val pending: Int = 0,
    val messages: List<NodeMessage> = emptyList(),
    val linkedComputers: List<LinkedComputer> = emptyList(),
    val linkMessage: String = "",
)

internal fun privateConversationId(firstDeviceId: String, secondDeviceId: String): String {
    val participants = listOf(firstDeviceId, secondDeviceId).sorted()
    return UUID.nameUUIDFromBytes("mychat/private/${participants[0]}/${participants[1]}".toByteArray()).toString()
}

object NodeRuntime {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(NodeUiState())
    val state: StateFlow<NodeUiState> = mutableState

    private var started = false

    /** true mentre l'interfaccia è visibile: serve a non notificare la chat che si sta leggendo. */
    @Volatile
    var appInForeground = false
        set(value) {
            field = value
            if (value) selectedContactId?.let { id -> if (::appContext.isInitialized) MessageNotifier.clear(appContext, id) }
        }
    private lateinit var appContext: Context
    private lateinit var photoStore: ProfilePhotoStore
    private lateinit var mediaVault: MediaVault
    private lateinit var automationStore: AutomationStore
    private var apiToken = ""
    private var apiServer: LocalApiServer? = null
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
    private var selectedContactId: String? = null
    private var nextSequence = 1L
    private val linkHub = LinkHub()
    private val avatarCache = mutableMapOf<String, ByteArray?>()
    private val profileQueued = mutableSetOf<String>()
    @Volatile private var ownAvatarHash = "none"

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

    fun setProfile(name: String, phone: String) {
        val clean = name.trim().take(40)
        if (clean.isEmpty()) return
        val cleanPhone = phone.filter { it.isDigit() || it == '+' }
        File(appContext.filesDir, "profile.txt").writeText(clean)
        File(appContext.filesDir, "phone.txt").writeText(cleanPhone)
        mutableState.value = mutableState.value.copy(profile = clean, phone = cleanPhone)
    }

    fun createContactInvite(): String? {
        if (!mutableState.value.ready || !::ownDescriptor.isInitialized) return null
        return runCatching {
            val file = File(appContext.cacheDir, "contact-invite.json")
            NodeDescriptor.writeRouting(file, ownDescriptor, mutableState.value.profile, mutableState.value.phone)
            val compact = NodeDescriptor.compactJson(file).toByteArray()
            val compressed = java.io.ByteArrayOutputStream().use { output ->
                java.util.zip.GZIPOutputStream(output).use { it.write(compact) }
                output.toByteArray()
            }
            java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        }.getOrNull()
    }

    fun importContact(code: String): Boolean {
        if (LinkCodes.isLinkCode(code)) return linkComputer(code)
        val saved = saveContactCard(code) ?: return false
        synchronized(contacts) { contacts[saved.descriptor.deviceId] = saved }
        selectContact(saved.descriptor.deviceId)
        scope.launch {
            if (bootstrapContact(saved.descriptor.deviceId)) {
                sendContactRequest(saved.descriptor.deviceId)
            }
        }
        return true
    }

    fun clearSelection() {
        selectedContactId = null
        scope.launch { refreshMessages() }
    }

    private fun saveContactCard(code: String): ContactNode? {
        val payload = InviteLink.extractPayload(code)
        return runCatching {
            val text = if (payload.startsWith("{")) {
                payload
            } else {
                val decoded = runCatching { java.util.Base64.getUrlDecoder().decode(payload) }
                    .recoverCatching { java.util.Base64.getDecoder().decode(payload) }
                    .getOrThrow()
                val jsonBytes = if (decoded.size >= 2 && decoded[0] == 0x1f.toByte() && decoded[1] == 0x8b.toByte()) {
                    java.util.zip.GZIPInputStream(decoded.inputStream()).use { it.readBytes() }
                } else {
                    decoded
                }
                String(jsonBytes, Charsets.UTF_8)
            }
            val standard = if (text.contains("\"p\":") && text.contains("\"o\":")) {
                NodeDescriptor.expandCompactJson(text) ?: return null
            } else {
                text
            }
            val file = File(appContext.filesDir, "contacts/incoming-${UUID.randomUUID()}.json")
            file.parentFile?.mkdirs()
            file.writeText(standard)
            val contact = NodeDescriptor.read(file)
            if (contact.descriptor.deviceId == identity.deviceId || !NodeDescriptor.verifyDescriptor(contact.descriptor)) {
                file.delete()
                return null
            }
            val target = File(file.parentFile, "${contact.descriptor.deviceId}.json")
            val existing = runCatching { NodeDescriptor.read(target) }.getOrNull()
            val result = if (contact.preKeyBundle == null && existing?.preKeyBundle != null) {
                file.delete()
                existing
            } else {
                file.copyTo(target, overwrite = true)
                file.delete()
                contact
            }
            synchronized(contacts) { contacts[result.descriptor.deviceId] = result }
            result
        }.getOrNull()
    }

    private fun createFullCard(): String? = runCatching {
        val file = File(appContext.cacheDir, "contact-full.json")
        NodeDescriptor.write(
            file,
            ownDescriptor,
            identityService.issuePreKeyBundle(),
            mutableState.value.profile,
            mutableState.value.phone,
        )
        file.readText()
    }.getOrNull()

    private suspend fun bootstrapContact(deviceId: String): Boolean {
        val contact = synchronized(contacts) { contacts[deviceId] } ?: return false
        if (contact.preKeyBundle != null) return true
        val ownCard = createFullCard() ?: return false
        return runCatching {
            P2PConnection(tor.socksPort).connect(contact.descriptor, identity).use { connection ->
                connection.send(ownCard.toByteArray(Charsets.UTF_8))
                val reply = String(connection.receive(), Charsets.UTF_8)
                val saved = saveContactCard(reply)
                saved != null && saved.descriptor.deviceId == deviceId && saved.preKeyBundle != null
            }
        }.getOrElse {
            reportError("bootstrap:$deviceId", it)
            false
        }
    }

    private suspend fun sendContactRequest(contactId: String) {
        val file = File(appContext.filesDir, "contacts/$contactId.json")
        val contact = runCatching { NodeDescriptor.read(file) }.getOrNull() ?: return
        val remote = SignalProtocolAddress(contactId, 1)
        if (!registration.store.containsSession(remote)) {
            val bundle = contact.preKeyBundle ?: return
            sessions.processPreKeyBundle(remote, bundle)
        }
        val card = createContactInvite() ?: return
        val conversationId = privateConversationId(identity.deviceId, contactId)
        val messageId = UUID.randomUUID().toString()
        val sequence = nextSequence++
        val timestamp = System.currentTimeMillis()
        val payload = ContactRequestContent.newBuilder()
            .setDisplayName(mutableState.value.profile)
            .setText(card)
            .build()
            .toByteArray()
        val envelope = envelope(
            conversationId,
            messageId,
            sequence,
            timestamp,
            sessions.encrypt(remote, payload).serialize(),
            ContentType.CONTACT_REQUEST,
        )
        database.messageDao().insert(
            MessageEntity(
                conversationId = conversationId,
                messageId = messageId,
                senderDeviceId = identity.deviceId,
                senderSequence = sequence,
                lamport = sequence,
                declaredTimestamp = timestamp,
                contentType = "CONTACT_REQUEST",
                body = "Invito inviato",
                ciphertext = byteArrayOf(),
            ),
        )
        database.outboxDao().insert(
            OutboxEntity(
                conversationId = conversationId,
                messageId = messageId,
                recipientDeviceId = contactId,
                envelope = envelope,
                state = "PENDING",
                attempts = 0,
                nextAttemptAt = 0,
                createdAt = timestamp,
            ),
        )
    }

    fun deleteMessage(messageId: String) {
        scope.launch {
            val selected = selectedContactId ?: return@launch
            val conversationId = privateConversationId(identity.deviceId, selected)
            val attachments = database.attachmentDao().forMessage(messageId)
            attachments.forEach {
                File(it.encryptedPath).delete()
                File(appContext.cacheDir, "preview-$messageId.jpg").delete()
                File(appContext.cacheDir, "preview-$messageId.mp4").delete()
            }
            database.attachmentDao().deleteForMessage(messageId)
            database.outboxDao().deleteForMessage(messageId)
            database.messageDao().delete(conversationId, messageId)
            refreshMessages()
        }
    }

    fun scheduleMessage(text: String, delayMillis: Long) {
        val contactId = selectedContactId ?: return
        if (text.isBlank()) return
        val items = automationStore.schedules()
        items.add(ScheduledMessage(newAutomationId(), contactId, text.trim(), System.currentTimeMillis() + delayMillis))
        automationStore.saveSchedules(items)
        mutableState.value = mutableState.value.copy(status = "Messaggio programmato")
    }

    fun addBotRule(keyword: String, reply: String) {
        val contactId = selectedContactId ?: return
        if (keyword.isBlank() || reply.isBlank()) return
        val rules = automationStore.rules()
        rules.add(BotRule(newAutomationId(), contactId, keyword.trim(), reply.trim()))
        automationStore.saveRules(rules)
        mutableState.value = mutableState.value.copy(status = "Risposta automatica attiva")
    }

    fun syncAddressBook() {
        scope.launch {
            runCatching { readAddressBook(appContext) }
                .onSuccess { book ->
                    val known = synchronized(contacts) { contacts.values.map { it.profile }.toSet() }
                    val knownPhones = synchronized(contacts) { contacts.values.map { it.phone }.filter { p -> p.isNotBlank() }.toSet() }
                    mutableState.value = mutableState.value.copy(
                        addressBook = matchAddressBook(book, known, knownPhones),
                    )
                }
                .onFailure { reportError("address-book", it) }
        }
    }

    fun updateAvatar(uri: android.net.Uri) {
        scope.launch {
            runCatching { loadProfilePhoto(appContext, uri) }
                .onSuccess { bytes ->
                    photoStore.write(bytes)
                    ownAvatarHash = avatarHash(bytes)
                    mutableState.value = mutableState.value.copy(avatar = bytes)
                    syncProfilePhoto()
                }
                .onFailure { reportError("avatar", it) }
        }
    }

    /** Mette o toglie (se è già quella) la mia reazione [emoji] al messaggio [messageId] della chat aperta. */
    fun react(messageId: String, emoji: String) {
        val contactId = selectedContactId ?: return
        reactTo(contactId, messageId, emoji)
    }

    fun reactTo(contactId: String, messageId: String, emoji: String) {
        if (!mutableState.value.ready || emoji.isBlank()) return
        scope.launch {
            runCatching {
                val conversationId = privateConversationId(identity.deviceId, contactId)
                val current = database.messageDao().forConversation(conversationId)
                    .filter { it.contentType == "REACTION" && it.replyToId == messageId && it.senderDeviceId == identity.deviceId }
                    .maxWithOrNull(compareBy<MessageEntity>({ it.declaredTimestamp }, { it.localId }))
                    ?.body.orEmpty()
                enqueueControl(contactId, "REACTION", body = if (current == emoji) "" else emoji, replyToId = messageId)
                refreshMessages()
            }.onFailure { reportError("react", it) }
        }
    }

    /** Messaggio di servizio (reazione, foto profilo): salvato e messo in coda, cifrato al momento dell'invio. */
    private suspend fun enqueueControl(contactId: String, type: String, body: String?, replyToId: String?) {
        val conversationId = privateConversationId(identity.deviceId, contactId)
        val messageId = UUID.randomUUID().toString()
        val sequence = nextSequence++
        val timestamp = System.currentTimeMillis()
        database.messageDao().insert(
            MessageEntity(
                conversationId = conversationId,
                messageId = messageId,
                senderDeviceId = identity.deviceId,
                senderSequence = sequence,
                lamport = sequence,
                declaredTimestamp = timestamp,
                contentType = type,
                body = body,
                ciphertext = byteArrayOf(),
                replyToId = replyToId,
            ),
        )
        database.outboxDao().insert(
            OutboxEntity(
                conversationId = conversationId,
                messageId = messageId,
                recipientDeviceId = contactId,
                envelope = ByteArray(0),
                state = "PENDING",
                attempts = 0,
                nextAttemptAt = 0,
                createdAt = timestamp,
            ),
        )
    }

    // ---- Foto profilo dei contatti ----

    private fun avatarHash(bytes: ByteArray?): String =
        bytes?.let { java.security.MessageDigest.getInstance("SHA-256").digest(it).joinToString("") { b -> "%02x".format(b) }.take(16) }
            ?: "none"

    private fun contactAvatarStore(deviceId: String) =
        ProfilePhotoStore(appContext, "avatars/${deviceId.filter { it.isLetterOrDigit() || it == '-' }}.enc")

    /** La foto profilo che il contatto ci ha inviato, se c'è. */
    fun contactAvatar(deviceId: String): ByteArray? = synchronized(avatarCache) {
        if (!avatarCache.containsKey(deviceId)) avatarCache[deviceId] = contactAvatarStore(deviceId).read()
        avatarCache[deviceId]
    }

    private fun profilePrefs() = appContext.getSharedPreferences("scrivimi_prefs", Context.MODE_PRIVATE)

    /** Invia la mia foto profilo ai contatti che non hanno ancora l'ultima versione. */
    private fun syncProfilePhoto() {
        if (!::database.isInitialized || !mutableState.value.ready) return
        val hash = ownAvatarHash
        val recipients = synchronized(contacts) { contacts.keys.toList() }
        val missing = recipients.filter { id ->
            profilePrefs().getString("profile_sent_$id", "none") != hash && synchronized(profileQueued) { "$id:$hash" !in profileQueued }
        }
        if (missing.isEmpty()) return
        scope.launch {
            runCatching {
                val alreadyQueued = database.outboxDao().allPending()
                    .filter { database.messageDao().find(it.conversationId, it.messageId)?.contentType == "PROFILE_UPDATE" }
                    .map { it.recipientDeviceId }
                    .toSet()
                missing.forEach { id ->
                    if (!synchronized(profileQueued) { profileQueued.add("$id:$hash") }) return@forEach
                    if (id !in alreadyQueued) enqueueControl(id, "PROFILE_UPDATE", body = null, replyToId = null)
                }
            }.onFailure { reportError("profile-sync", it) }
        }
    }

    private fun profilePayload(): ByteArray {
        val avatar = photoStore.read()
        return ProfileUpdateContent.newBuilder()
            .setDisplayName(mutableState.value.profile)
            .apply {
                if (avatar == null) setRemoveAvatar(true) else setAvatarJpeg(ByteString.copyFrom(shrinkAvatar(avatar)))
            }
            .build()
            .toByteArray()
    }

    fun send(text: String, replyToId: String? = null) {
        val contactId = selectedContactId
        if (text.isBlank() || !mutableState.value.ready || contactId == null) return
        scope.launch { sendNow(text.trim(), contactId, replyToId) }
    }

    /** Invia un testo a un contatto preciso (es. risposta rapida dalla notifica), attendendo il nodo pronto. */
    fun sendTo(deviceId: String, text: String, replyToId: String? = null) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        scope.launch {
            state.first { it.ready }
            if (synchronized(contacts) { !contacts.containsKey(deviceId) }) return@launch
            runCatching { sendNow(clean, deviceId, replyToId) }.onFailure { reportError("quick-reply", it) }
        }
    }

    fun sendMedia(uri: android.net.Uri) {
        val contactId = selectedContactId ?: return
        scope.launch {
            runCatching { readPickedMedia(appContext, uri) }
                .onSuccess { media -> sendMediaNow(media, contactId) }
                .onFailure {
                    mutableState.value = mutableState.value.copy(status = it.message ?: "Media non inviato")
                    reportError("media-pick", it)
                }
        }
    }

    private suspend fun sendMediaNow(media: PickedMedia, contactId: String) {
        val contact = synchronized(contacts) { contacts[contactId] } ?: return
        val conversationId = privateConversationId(identity.deviceId, contactId)
        val messageId = UUID.randomUUID().toString()
        val sequence = nextSequence++
        val timestamp = System.currentTimeMillis()
        val contentType = when (media.kind) {
            "VIDEO" -> ContentType.VIDEO
            "IMAGE" -> ContentType.IMAGE
            else -> ContentType.DOCUMENT
        }
        database.messageDao().insert(
            MessageEntity(
                conversationId = conversationId,
                messageId = messageId,
                senderDeviceId = identity.deviceId,
                senderSequence = sequence,
                lamport = sequence,
                declaredTimestamp = timestamp,
                contentType = contentType.name,
                body = media.fileName,
                ciphertext = byteArrayOf(),
            ),
        )
        val attachment = mediaVault.store(messageId, media.bytes).copy(conversationId = conversationId)
        database.attachmentDao().insert(attachment)
        val payload = MediaContent.newBuilder()
            .setKind(contentType.name)
            .setMimeType(media.mimeType)
            .setFileName(media.fileName)
            .setData(com.google.protobuf.ByteString.copyFrom(media.bytes))
            .build()
            .toByteArray()
        val remote = SignalProtocolAddress(contact.descriptor.deviceId, 1)
        if (!registration.store.containsSession(remote)) {
            contact.preKeyBundle?.let { sessions.processPreKeyBundle(remote, it) }
        }
        val encrypted = if (registration.store.containsSession(remote)) {
            sessions.encrypt(remote, payload).serialize()
        } else {
            ByteArray(0)
        }
        val envelope = envelope(
            conversationId,
            messageId,
            sequence,
            timestamp,
            encrypted,
            contentType,
        )
        database.outboxDao().insert(
            OutboxEntity(
                conversationId = conversationId,
                messageId = messageId,
                recipientDeviceId = contact.descriptor.deviceId,
                envelope = envelope,
                state = "PENDING",
                attempts = 0,
                nextAttemptAt = 0,
                createdAt = timestamp,
            ),
        )
        refreshMessages()
    }

    suspend fun mediaFile(messageId: String, kind: String, fileName: String): File? {
        val attachment = database.attachmentDao().forMessage(messageId).firstOrNull() ?: return null
        val extension = when (kind) {
            "VIDEO" -> "mp4"
            "IMAGE" -> "jpg"
            else -> fileName.substringAfterLast('.', "bin")
        }
        return mediaVault.temporaryFile(messageId, attachment.encryptedPath, extension)
    }

    fun sendTest(profile: String?, text: String) {
        val contact = synchronized(contacts) {
            contacts.values.firstOrNull {
                profile == null || it.profile.equals(profile, ignoreCase = true) || it.descriptor.deviceId == profile
            }
        } ?: return
        selectContact(contact.descriptor.deviceId)
        scope.launch { sendNow(text.trim(), contact.descriptor.deviceId) }
    }

    fun selectTest(profile: String): Boolean {
        val contact = synchronized(contacts) {
            contacts.values.firstOrNull { it.profile.equals(profile, ignoreCase = true) }
        } ?: return false
        selectContact(contact.descriptor.deviceId)
        return true
    }

    fun apiStatus(): org.json.JSONObject = org.json.JSONObject()
        .put("profile", mutableState.value.profile)
        .put("ready", mutableState.value.ready)
        .put("selected", mutableState.value.threads.firstOrNull {
            it.deviceId == mutableState.value.selectedContactId
        }?.profile ?: "")
        .put("contacts", mutableState.value.contacts)
        .put("chats", apiContacts())

    fun apiContacts(): org.json.JSONArray = org.json.JSONArray().apply {
        mutableState.value.threads.forEach {
            put(org.json.JSONObject().put("name", it.profile).put("id", it.deviceId).put("conversationId", it.conversationId))
        }
    }

    fun apiMessages(): org.json.JSONObject = org.json.JSONObject()
        .put("chat", mutableState.value.threads.firstOrNull {
            it.deviceId == mutableState.value.selectedContactId
        }?.profile ?: "")
        .put("messages", org.json.JSONArray().apply {
            mutableState.value.messages.forEach {
                put(org.json.JSONObject().put("id", it.id).put("sender", it.sender).put("text", it.text).put("type", it.contentType))
            }
        })

    fun reportApiError(error: Throwable) = reportError("api", error)

    fun selectContact(deviceId: String) {
        if (synchronized(contacts) { !contacts.containsKey(deviceId) }) return
        selectedContactId = deviceId
        if (::appContext.isInitialized) MessageNotifier.clear(appContext, deviceId)
        scope.launch { refreshMessages() }
    }

    private suspend fun initialize(context: Context) {
        appContext = context
        listOf("test_state.json", "test_error.json", "test_tor.json").forEach {
            File(context.filesDir, it).delete()
        }
        photoStore = ProfilePhotoStore(context)
        mediaVault = MediaVault(context)
        automationStore = AutomationStore(context)
        apiToken = ApiTokenStore(context).getOrCreate()
        val profile = File(context.filesDir, "profile.txt").takeIf { it.exists() }
            ?.readText()?.trim()?.takeIf { it.isNotEmpty() } ?: "Nodo"
        val phone = File(context.filesDir, "phone.txt").takeIf { it.exists() }
            ?.readText()?.trim().orEmpty()
        mutableState.value = NodeUiState(
            profile = profile,
            phone = phone,
            status = "Generazione delle chiavi…",
            avatar = photoStore.read(),
            apiToken = apiToken,
        )
        ownAvatarHash = avatarHash(mutableState.value.avatar)
        database = MyChatDatabase.create(context, DatabaseKeyProvider(context))
        identityService = IdentityService(context, "node-signal")
        registration = identityService.createDeviceIdentity()
        identity = TransportIdentityStore(context).getOrCreate()
        localAddress = SignalProtocolAddress(profile, 1)
        sessions = SessionService(registration.store, localAddress)
        mutableState.value = mutableState.value.copy(status = "Avvio della connessione Tor…")
        tor = TorController(context).start()
        onion = OnionServiceController(tor, identity, OnionKeyStore(context))
        onion.serverSocket.soTimeout = 0
        ownDescriptor = onion.publish()
        NodeDescriptor.write(
            File(context.filesDir, "node_descriptor.json"),
            ownDescriptor,
            registration.preKeyBundle,
            profile,
            phone,
        )
        runCatching {
            database.conversationDao().insert(ConversationEntity(CONVERSATION_ID, "GROUP", "Chat di prova", System.currentTimeMillis()))
        }
        loadContacts(context)
        publishLinkedComputers()
        nextSequence = (database.messageDao().maxSequenceForDevice(identity.deviceId) ?: 0L) + 1
        scope.launch { acceptLoop() }
        scope.launch { outboxLoop(context) }
        scope.launch { automationLoop() }
        mutableState.value = mutableState.value.copy(status = "Nodo attivo", ready = true)
        apiServer = LocalApiServer(apiToken).also { it.start() }
        refreshMessages()
    }

    private suspend fun loadContacts(context: Context) {
        val directory = File(context.filesDir, "contacts")
        val loaded = directory.listFiles { file -> file.extension == "json" }.orEmpty()
            .mapNotNull { file -> runCatching { NodeDescriptor.read(file) }.getOrNull() }
            .filter { it.descriptor.deviceId != identity.deviceId }
            .associateBy { it.descriptor.deviceId }
        synchronized(contacts) {
            contacts.clear()
            contacts.putAll(loaded)
        }
        if (selectedContactId !in loaded.keys) selectedContactId = null
        loaded.values.forEach { contact ->
            runCatching {
                database.conversationDao().insert(
                    ConversationEntity(
                        privateConversationId(identity.deviceId, contact.descriptor.deviceId),
                        "DIRECT",
                        contact.profile,
                        System.currentTimeMillis(),
                    ),
                )
            }
        }
        mutableState.value = mutableState.value.copy(
            contacts = loaded.size,
            contactList = loaded.values.map { NodeContact(it.descriptor.deviceId, it.profile) }
                .sortedBy { it.profile.lowercase() },
            selectedContactId = selectedContactId,
        )
        publishThreads()
        exportContactDescriptors(context)
    }

    private suspend fun publishThreads() {
        if (!::database.isInitialized) return
        val loaded = synchronized(contacts) { contacts.values.toList() }
        val pendingByConversation = database.outboxDao().allPending().groupBy { it.conversationId }
        val threads = loaded.map { contact ->
            val conversationId = privateConversationId(identity.deviceId, contact.descriptor.deviceId)
            val visible = database.messageDao().forConversation(conversationId).filter { it.contentType in CHAT_TYPES }
            val visibleIds = visible.map { it.messageId }.toSet()
            val last = visible.maxByOrNull { it.declaredTimestamp }
            NodeThread(
                deviceId = contact.descriptor.deviceId,
                profile = contact.profile,
                conversationId = conversationId,
                phone = contact.phone,
                lastText = previewOf(last),
                lastTime = last?.declaredTimestamp ?: 0L,
                pending = pendingByConversation[conversationId]?.count { it.messageId in visibleIds } ?: 0,
                avatar = contactAvatar(contact.descriptor.deviceId),
            )
        }.sortedWith(compareByDescending<NodeThread> { it.lastTime }.thenBy { it.profile.lowercase() })
        mutableState.value = mutableState.value.copy(threads = threads)
    }

    private fun previewOf(message: MessageEntity?): String = when {
        message == null -> "Nessun messaggio"
        message.contentType == "IMAGE" -> "📷 Foto"
        message.contentType == "VIDEO" -> "🎬 Video"
        message.contentType == "DOCUMENT" -> "📄 ${message.body.orEmpty()}"
        message.contentType == "CONTACT_REQUEST" ->
            if (message.senderDeviceId == identity.deviceId) "Invito inviato" else "Invito accettato"
        else -> message.body.orEmpty()
    }

    private fun exportContactDescriptors(context: Context) {
        val recipients = synchronized(contacts) { contacts.values.toList() }
        recipients.forEach { contact ->
            val file = File(context.filesDir, "outgoing/${contact.descriptor.deviceId}.json")
            val existing = runCatching { NodeDescriptor.read(file) }.getOrNull()
            if (existing?.descriptor?.onionAddress == ownDescriptor.onionAddress) return@forEach
            runCatching {
                NodeDescriptor.write(file, ownDescriptor, identityService.issuePreKeyBundle(), mutableState.value.profile, mutableState.value.phone)
            }.onFailure { reportError("descriptor:${contact.profile}", it) }
        }
    }

    private suspend fun sendNow(text: String, contactId: String, replyToId: String? = null) {
        val contact = synchronized(contacts) { contacts[contactId] }
        if (contact == null) {
            mutableState.value = mutableState.value.copy(status = "Contatto non disponibile")
            return
        }
        val conversationId = privateConversationId(identity.deviceId, contactId)
        val messageId = UUID.randomUUID().toString()
        val sequence = nextSequence++
        val timestamp = System.currentTimeMillis()
        val quoted = replyToId?.let { database.messageDao().find(conversationId, it) }
        val entity = MessageEntity(
            conversationId = conversationId,
            messageId = messageId,
            senderDeviceId = identity.deviceId,
            senderSequence = sequence,
            lamport = sequence,
            declaredTimestamp = timestamp,
            contentType = "TEXT",
            body = text,
            ciphertext = byteArrayOf(),
            replyToId = quoted?.messageId,
            replyToSender = quoted?.senderDeviceId,
            replyPreview = quoted?.let { quotePreview(it.contentType, it.body) },
        )
        database.messageDao().insert(entity)
        val plaintext = textContent(entity)
        val remote = SignalProtocolAddress(contact.descriptor.deviceId, 1)
        if (!registration.store.containsSession(remote)) {
            contact.preKeyBundle?.let { sessions.processPreKeyBundle(remote, it) }
        }
        val encrypted = if (registration.store.containsSession(remote)) {
            sessions.encrypt(remote, plaintext).serialize()
        } else {
            ByteArray(0)
        }
        val envelope = envelope(conversationId, messageId, sequence, timestamp, encrypted)
        database.outboxDao().insert(
            OutboxEntity(
                conversationId = conversationId,
                messageId = messageId,
                recipientDeviceId = contact.descriptor.deviceId,
                envelope = envelope,
                state = "PENDING",
                attempts = 0,
                nextAttemptAt = 0,
                createdAt = timestamp,
            ),
        )
        mutableState.value = mutableState.value.copy(status = "Nodo attivo")
        refreshMessages()
    }

    private fun textContent(message: MessageEntity): ByteArray =
        TextContent.newBuilder()
            .setText(message.body.orEmpty())
            .apply {
                val replyId = message.replyToId
                if (replyId != null) {
                    setReplyTo(
                        ReplyReference.newBuilder()
                            .setMessageId(replyId)
                            .setSenderDeviceId(message.replyToSender.orEmpty())
                            .setPreview(message.replyPreview.orEmpty()),
                    )
                }
            }
            .build()
            .toByteArray()

    private fun envelope(
        conversationId: String,
        messageId: String,
        sequence: Long,
        timestamp: Long,
        ciphertext: ByteArray,
        contentType: ContentType = ContentType.TEXT,
    ): ByteArray =
        Envelope.newBuilder()
            .setVersion(1)
            .setId(messageId)
            .setConversationId(conversationId)
            .setSenderDeviceId(identity.deviceId)
            .setSenderSequence(sequence)
            .setLamport(sequence)
            .setDeclaredTimestamp(timestamp)
            .setContentType(contentType)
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
            connection.soTimeout = 180_000
            val session = HandshakeService().accept(
                connection.getInputStream(),
                connection.getOutputStream(),
                identity,
                emptySet(),
            )
            val computer = linkedDevices().firstOrNull {
                it.matches(session.peerDeviceId, session.peerPublicKey.encoded)
            }
            if (computer != null) {
                serveComputer(computer, connection)
                return@use
            }
            val bytes = FrameCodec().read(connection.getInputStream())
            if (bytes.isNotEmpty() && bytes[0] == '{'.code.toByte()) {
                val card = saveContactCard(String(bytes, Charsets.UTF_8))
                if (card == null) {
                    Log.w("MyChatNode", "Scarta scheda contatto non valida da ${session.peerDeviceId}")
                    return@use
                }
                if (card.descriptor.deviceId != session.peerDeviceId) {
                    Log.w("MyChatNode", "Scheda con deviceId diverso dal peer autenticato")
                    return@use
                }
                if (!card.descriptor.publicKey.encoded.contentEquals(session.peerPublicKey.encoded)) {
                    Log.w("MyChatNode", "Scheda con chiave di trasporto diversa dal peer autenticato")
                    return@use
                }
                createFullCard()?.let {
                    FrameCodec().write(connection.getOutputStream(), it.toByteArray(Charsets.UTF_8))
                }
                refreshMessages()
                return@use
            }
            val validated = EnvelopeValidator().validate(bytes)
            if (validated.senderDeviceId != session.peerDeviceId) {
                Log.w("MyChatNode", "Envelope con mittente diverso dal peer autenticato")
                return@use
            }
            val conversationId = privateConversationId(identity.deviceId, session.peerDeviceId)
            if (validated.conversationId != conversationId) {
                Log.w("MyChatNode", "Envelope per conversazione diversa: ${validated.conversationId}")
                return@use
            }
            val remote = SignalProtocolAddress(session.peerDeviceId, 1)
            val plaintext = sessions.decrypt(remote, validated.envelope.ciphertext.toByteArray())
            val contentType = validated.contentType
            val text: String
            var reply: ReplyReference? = null
            val ack = { FrameCodec().write(connection.getOutputStream(), "OK".toByteArray()) }
            when (contentType) {
                ContentType.REACTION -> {
                    val reaction = ReactionContent.parseFrom(plaintext)
                    val emoji = reaction.emoji.take(16)
                    if (reaction.messageId.isNotBlank() && database.messageDao().find(conversationId, validated.id) == null) {
                        database.messageDao().insert(
                            MessageEntity(
                                conversationId = conversationId,
                                messageId = validated.id,
                                senderDeviceId = validated.senderDeviceId,
                                senderSequence = validated.senderSequence,
                                lamport = validated.lamport,
                                declaredTimestamp = validated.envelope.declaredTimestamp,
                                contentType = "REACTION",
                                body = emoji,
                                ciphertext = ByteArray(0),
                                replyToId = reaction.messageId,
                            ),
                        )
                        val target = database.messageDao().find(conversationId, reaction.messageId)
                        if (emoji.isNotBlank() && target?.senderDeviceId == identity.deviceId) {
                            notifyIncoming(
                                session.peerDeviceId,
                                ContentType.TEXT,
                                "Ha reagito $emoji a: ${quotePreview(target.contentType, target.body)}",
                                validated.envelope.declaredTimestamp,
                            )
                        }
                    }
                    ack()
                    refreshMessages()
                    return@use
                }
                ContentType.PROFILE_UPDATE -> {
                    val update = ProfileUpdateContent.parseFrom(plaintext)
                    val photo = update.avatarJpeg.toByteArray()
                    when {
                        update.removeAvatar -> contactAvatarStore(session.peerDeviceId).delete()
                        isAcceptableAvatar(photo) -> contactAvatarStore(session.peerDeviceId).write(photo)
                    }
                    synchronized(avatarCache) { avatarCache.remove(session.peerDeviceId) }
                    ack()
                    publishThreads()
                    if (linkHub.connectedDeviceIds.isNotEmpty()) scope.launch { linkHub.refreshAll() }
                    return@use
                }
                ContentType.TEXT -> {
                    val content = TextContent.parseFrom(plaintext)
                    text = content.text
                    if (content.hasReplyTo() && content.replyTo.messageId.isNotBlank()) reply = content.replyTo
                }
                ContentType.IMAGE, ContentType.VIDEO, ContentType.DOCUMENT -> {
                    val media = MediaContent.parseFrom(plaintext)
                    val attachment = mediaVault.store(validated.id, media.data.toByteArray())
                        .copy(conversationId = conversationId)
                    database.attachmentDao().insert(attachment)
                    text = media.fileName
                }
                ContentType.CONTACT_REQUEST -> {
                    val request = ContactRequestContent.parseFrom(plaintext)
                    val contact = saveContactCard(request.text)
                    if (contact == null || contact.descriptor.deviceId != session.peerDeviceId) {
                        Log.w("MyChatNode", "Richiesta contatto scartata da ${session.peerDeviceId}")
                        return@use
                    }
                    text = "${request.displayName.ifBlank { contact.profile }} ha accettato l'invito"
                }
                else -> {
                    // Tipo che questa versione non usa: lo confermiamo, così il mittente non riprova all'infinito.
                    ack()
                    return@use
                }
            }
            val duplicate = database.messageDao().find(conversationId, validated.id) != null
            if (!duplicate) {
                notifyIncoming(session.peerDeviceId, contentType, text, validated.envelope.declaredTimestamp)
                runCatching {
                    database.messageDao().insert(
                        MessageEntity(
                            conversationId = conversationId,
                            messageId = validated.id,
                            senderDeviceId = validated.senderDeviceId,
                            senderSequence = validated.senderSequence,
                            lamport = validated.lamport,
                            declaredTimestamp = validated.envelope.declaredTimestamp,
                            contentType = contentType.name,
                            body = text,
                            ciphertext = validated.envelope.ciphertext.toByteArray(),
                            replyToId = reply?.messageId,
                            replyToSender = reply?.senderDeviceId?.takeIf { it.isNotBlank() },
                            replyPreview = reply?.preview?.take(160),
                        ),
                    )
                }.onFailure { reportError("insert", it) }
            }
            Log.i("MyChatNode", "Ricevuto ${contentType.name} da ${validated.senderDeviceId}")
            FrameCodec().write(connection.getOutputStream(), "OK".toByteArray())
            if (contentType == ContentType.TEXT) triggerBots(session.peerDeviceId, text)
            refreshMessages()
        }
    }

    private suspend fun outboxLoop(context: Context) {
        while (scope.isActive) {
            loadContacts(context)
            val pending = database.outboxDao().allPending()
            pending.forEach { item ->
                val contact = synchronized(contacts) { contacts[item.recipientDeviceId] } ?: return@forEach
                val remote = SignalProtocolAddress(contact.descriptor.deviceId, 1)
                if (!registration.store.containsSession(remote)) {
                    val bundle = contact.preKeyBundle
                    if (bundle != null) {
                        runCatching { sessions.processPreKeyBundle(remote, bundle) }
                            .onFailure { reportError("session:${item.recipientDeviceId}", it) }
                    } else {
                        bootstrapContact(contact.descriptor.deviceId)
                    }
                }
                if (!registration.store.containsSession(remote)) return@forEach
                val bytes = if (item.envelope.isEmpty()) {
                    encryptStored(item) ?: return@forEach
                } else {
                    item.envelope
                }
                var reached = false
                val delivered = runCatching {
                    P2PConnection(tor.socksPort).connect(contact.descriptor, identity).use { connection ->
                        reached = true
                        connection.send(bytes)
                        String(connection.receive()) == "OK"
                    }
                }.onFailure { reportError("send:${item.recipientDeviceId}", it) }.getOrDefault(false)
                val type = database.messageDao().find(item.conversationId, item.messageId)?.contentType
                if (delivered) {
                    database.outboxDao().updateState(item.id, "DELIVERED")
                    if (type == "PROFILE_UPDATE") {
                        profilePrefs().edit().putString("profile_sent_${item.recipientDeviceId}", ownAvatarHash).apply()
                    }
                } else if (reached && type != null && type !in CHAT_TYPES) {
                    // Il contatto è raggiungibile ma non accetta questo messaggio: ha una versione precedente.
                    database.outboxDao().incrementAttempts(item.id)
                    if (item.attempts + 1 >= MAX_CONTROL_ATTEMPTS) database.outboxDao().updateState(item.id, "FAILED")
                }
            }
            syncProfilePhoto()
            refreshMessages()
            delay(2_000)
        }
    }

    private suspend fun encryptStored(item: OutboxEntity): ByteArray? {
        val message = database.messageDao().find(item.conversationId, item.messageId) ?: return null
        val remote = SignalProtocolAddress(item.recipientDeviceId, 1)
        val payload = when (message.contentType) {
            "TEXT" -> textContent(message)
            "REACTION" -> ReactionContent.newBuilder()
                .setMessageId(message.replyToId.orEmpty())
                .setEmoji(message.body.orEmpty())
                .build()
                .toByteArray()
            "PROFILE_UPDATE" -> profilePayload()
            "IMAGE", "VIDEO", "DOCUMENT" -> {
                val attachment = database.attachmentDao().forMessage(item.messageId).firstOrNull() ?: return null
                val bytes = mediaVault.read(attachment.encryptedPath) ?: return null
                MediaContent.newBuilder()
                    .setKind(message.contentType)
                    .setMimeType(mimeForFileName(message.body.orEmpty()))
                    .setFileName(message.body.orEmpty())
                    .setData(ByteString.copyFrom(bytes))
                    .build()
                    .toByteArray()
            }
            else -> return null
        }
        return runCatching {
            envelope(
                item.conversationId,
                item.messageId,
                message.senderSequence,
                message.declaredTimestamp,
                sessions.encrypt(remote, payload).serialize(),
                ContentType.valueOf(message.contentType),
            )
        }.getOrNull()
    }

    private fun mimeForFileName(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "mp4" -> "video/mp4"
        "pdf" -> "application/pdf"
        "txt" -> "text/plain"
        else -> "application/octet-stream"
    }

    private suspend fun automationLoop() {
        while (scope.isActive) {
            runCatching {
                val now = System.currentTimeMillis()
                val items = automationStore.schedules()
                val due = items.filter { it.atMillis <= now }
                if (due.isNotEmpty()) {
                    automationStore.saveSchedules(items.filterNot { it in due })
                    due.sortedBy { it.atMillis }.forEach { scheduled ->
                        if (synchronized(contacts) { contacts.containsKey(scheduled.contactId) }) {
                            sendNow(scheduled.text, scheduled.contactId)
                        }
                    }
                }
            }.onFailure { reportError("automation", it) }
            delay(5_000)
        }
    }

    private fun triggerBots(senderDeviceId: String, receivedText: String) {
        val rule = automationStore.rules().firstOrNull {
            it.contactId == senderDeviceId && receivedText.contains(it.keyword, ignoreCase = true)
        } ?: return
        scope.launch {
            delay(400)
            runCatching { sendNow(rule.reply, senderDeviceId) }
                .onFailure { reportError("bot-reply", it) }
        }
    }

    private fun notifyIncoming(peerDeviceId: String, contentType: ContentType, text: String, declaredTimestamp: Long) {
        if (appInForeground && selectedContactId == peerDeviceId) {
            scope.launch { linkHub.incoming(peerDeviceId, synchronized(contacts) { contacts[peerDeviceId]?.profile } ?: "", text) }
            return
        }
        val sender = synchronized(contacts) { contacts[peerDeviceId]?.profile } ?: "Nuovo contatto"
        val preview = when (contentType) {
            ContentType.IMAGE -> "📷 Foto"
            ContentType.VIDEO -> "🎬 Video"
            ContentType.DOCUMENT -> "📄 $text"
            else -> text
        }
        val now = System.currentTimeMillis()
        val time = declaredTimestamp.takeIf { it in (now - 7 * 86_400_000L)..(now + 60_000L) } ?: now
        runCatching { MessageNotifier.showIncoming(appContext, peerDeviceId, sender, preview, time, contactAvatar(peerDeviceId)) }
            .onFailure { reportError("notify", it) }
        scope.launch { linkHub.incoming(peerDeviceId, sender, preview) }
    }

    // ---- Computer collegati (chatBox desktop) ----

    private fun linkedFile() = File(appContext.filesDir, "linked_devices.json")

    @Synchronized
    private fun linkedDevices(): List<LinkedDevice> =
        linkedFile().takeIf { it.exists() }?.let { LinkedDevice.listFromJson(it.readText()) }.orEmpty()

    @Synchronized
    private fun saveLinkedDevices(devices: List<LinkedDevice>) {
        linkedFile().writeText(LinkedDevice.listToJson(devices))
    }

    private fun publishLinkedComputers(message: String? = null) {
        val connected = linkHub.connectedDeviceIds
        val computers = linkedDevices().map {
            LinkedComputer(it.deviceId, it.name, it.linkedAt, it.deviceId in connected)
        }
        mutableState.value = mutableState.value.copy(
            linkedComputers = computers,
            linkMessage = message ?: mutableState.value.linkMessage,
        )
    }

    /** Abbina un computer leggendo il QR che mostra chatBox desktop. */
    fun linkComputer(code: String): Boolean {
        val offer = LinkCodes.decode(code)
        if (offer == null) {
            publishLinkedComputers("Codice del computer non valido")
            return false
        }
        if (!mutableState.value.ready) {
            publishLinkedComputers("Attendi che il nodo sia attivo, poi riprova")
            return false
        }
        publishLinkedComputers("Collegamento a ${offer.computerName}… (codice ${offer.verificationCode})")
        scope.launch {
            val device = LinkedDevice(
                offer.descriptor.deviceId,
                offer.descriptor.publicKey.encoded,
                offer.computerName,
                System.currentTimeMillis(),
            )
            saveLinkedDevices(linkedDevices().filterNot { it.deviceId == device.deviceId } + device)
            runCatching {
                P2PConnection(tor.socksPort).connect(offer.descriptor, identity).use { connection ->
                    LinkPairing.pair(
                        LinkChannel(connection.inputStream, connection.outputStream),
                        offer,
                        ownDescriptor,
                        mutableState.value.profile,
                    )
                }
            }.onSuccess { name ->
                saveLinkedDevices(linkedDevices().map { if (it.deviceId == device.deviceId) it.copy(name = name) else it })
                publishLinkedComputers("$name collegato")
            }.onFailure { error ->
                saveLinkedDevices(linkedDevices().filterNot { it.deviceId == device.deviceId })
                reportError("link", error)
                publishLinkedComputers("Collegamento non riuscito: ${error.message ?: "computer non raggiungibile"}")
            }
        }
        return true
    }

    fun unlinkComputer(deviceId: String) {
        saveLinkedDevices(linkedDevices().filterNot { it.deviceId == deviceId })
        linkHub.disconnect(deviceId)
        publishLinkedComputers("Computer scollegato")
    }

    fun clearLinkMessage() {
        mutableState.value = mutableState.value.copy(linkMessage = "")
    }

    private fun serveComputer(device: LinkedDevice, socket: Socket) {
        socket.soTimeout = 180_000
        val session = LinkServerSession(
            device,
            LinkChannel(socket.getInputStream(), socket.getOutputStream()),
            linkHost,
            socket,
        )
        Log.i("MyChatNode", "Computer collegato connesso: ${device.name}")
        try {
            scope.launch {
                delay(300)
                publishLinkedComputers()
            }
            linkHub.serve(session)
        } catch (error: Exception) {
            Log.i("MyChatNode", "Computer disconnesso: ${error.message}")
        } finally {
            publishLinkedComputers()
        }
    }

    private val linkHost = object : LinkHost {
        override fun linkState(): org.json.JSONObject {
            val current = mutableState.value
            return org.json.JSONObject()
                .put("profile", current.profile)
                .put("phone", current.phone)
                .put("ready", current.ready)
                .put("avatar", current.avatar?.let { java.util.Base64.getEncoder().encodeToString(it) } ?: "")
                .put("threads", org.json.JSONArray().apply {
                    current.threads.forEach {
                        put(
                            org.json.JSONObject().put("id", it.deviceId).put("name", it.profile)
                                .put("lastText", it.lastText).put("lastTime", it.lastTime).put("pending", it.pending)
                                .put("avatar", it.avatar?.let(::avatarHash).orEmpty()),
                        )
                    }
                })
        }

        override fun linkMessages(contactId: String): org.json.JSONObject = kotlinx.coroutines.runBlocking {
            val conversationId = privateConversationId(identity.deviceId, contactId)
            val pendingIds = database.outboxDao().allPending().map { it.messageId }.toSet()
            val contactName = synchronized(contacts) { contacts[contactId]?.profile } ?: contactId
            val stored = database.messageDao().forConversation(conversationId)
            val byId = stored.associateBy { it.messageId }
            val reactions = aggregateReactions(stored, identity.deviceId)
            val messages = stored
                .filter { it.contentType in CHAT_TYPES }
                .sortedBy { it.declaredTimestamp }
                .takeLast(400)
            org.json.JSONObject().put("contactId", contactId).put("messages", org.json.JSONArray().apply {
                messages.forEach {
                    val mine = it.senderDeviceId == identity.deviceId
                    put(
                        org.json.JSONObject().put("id", it.messageId).put("mine", mine)
                            .put("sender", if (mine) mutableState.value.profile else contactName)
                            .put("text", it.body.orEmpty()).put("type", it.contentType)
                            .put("time", it.declaredTimestamp)
                            .put("pending", mine && it.messageId in pendingIds)
                            .put("reactions", org.json.JSONArray().apply {
                                reactions[it.messageId].orEmpty().forEach { reaction ->
                                    put(
                                        org.json.JSONObject().put("emoji", reaction.emoji).put("count", reaction.count)
                                            .put("mine", reaction.mine),
                                    )
                                }
                            })
                            .apply {
                                quoteOf(it, byId)?.let { quote ->
                                    put(
                                        "replyTo",
                                        org.json.JSONObject().put("id", quote.id).put("sender", quote.sender)
                                            .put("text", quote.text).put("mine", quote.mine),
                                    )
                                }
                            },
                    )
                }
            })
        }

        override fun linkSend(contactId: String, text: String, replyToId: String?) = sendTo(contactId, text, replyToId)

        override fun linkReact(contactId: String, messageId: String, emoji: String) {
            if (synchronized(contacts) { contacts.containsKey(contactId) }) reactTo(contactId, messageId, emoji)
        }

        override fun linkSendFile(contactId: String, fileName: String, mimeType: String, bytes: ByteArray) {
            if (synchronized(contacts) { !contacts.containsKey(contactId) }) return
            scope.launch {
                runCatching { sendMediaNow(PickedMedia(bytes, mimeType, fileName), contactId) }
                    .onFailure { reportError("link-file", it) }
            }
        }

        override fun linkMedia(messageId: String): LinkMedia? = kotlinx.coroutines.runBlocking {
            if (messageId.startsWith("avatar:")) {
                val bytes = contactAvatar(messageId.removePrefix("avatar:")) ?: return@runBlocking null
                return@runBlocking LinkMedia("avatar.jpg", "image/jpeg", bytes)
            }
            val attachment = database.attachmentDao().forMessage(messageId).firstOrNull() ?: return@runBlocking null
            val bytes = mediaVault.read(attachment.encryptedPath) ?: return@runBlocking null
            val name = database.messageDao().find(attachment.conversationId, messageId)?.body
                ?.takeIf { it.isNotBlank() } ?: "allegato-$messageId"
            LinkMedia(name, mimeForFileName(name), bytes)
        }

        override fun linkRead(contactId: String) {
            if (::appContext.isInitialized) MessageNotifier.clear(appContext, contactId)
        }
    }

    private fun reportError(stage: String, error: Throwable) {
        Log.e("MyChatNode", stage, error)
    }

    /** La citazione di [message]: dal messaggio originale se è ancora qui, altrimenti dall'anteprima ricevuta. */
    private fun quoteOf(message: MessageEntity, byId: Map<String, MessageEntity>): QuotedMessage? {
        val id = message.replyToId ?: return null
        val original = byId[id]
        val senderId = original?.senderDeviceId ?: message.replyToSender
        val mine = senderId == identity.deviceId
        val sender = if (mine) "Tu" else synchronized(contacts) { senderId?.let { contacts[it]?.profile } } ?: "Messaggio"
        val text = original?.let { quotePreview(it.contentType, it.body) } ?: message.replyPreview.orEmpty()
        return QuotedMessage(id, sender, text.ifBlank { "Messaggio eliminato" }, mine)
    }

    private suspend fun refreshMessages() {
        if (!::database.isInitialized) return
        val selected = selectedContactId
        val thread = synchronized(contacts) { contacts[selected] }
        val conversationId = thread?.let { privateConversationId(identity.deviceId, it.descriptor.deviceId) }
        val attachments = conversationId?.let { database.attachmentDao().forConversation(it) }
            .orEmpty().associateBy { it.messageId }
        val pendingIds = conversationId?.let { id ->
            database.outboxDao().allPending().filter { it.conversationId == id }.map { it.messageId }.toSet()
        }.orEmpty()
        val stored = conversationId?.let { database.messageDao().forConversation(it) }.orEmpty()
        val byId = stored.associateBy { it.messageId }
        val reactions = aggregateReactions(stored, identity.deviceId)
        val messages = stored
            .filter { it.contentType in CHAT_TYPES }
            .sortedBy { it.declaredTimestamp }
            .map {
            val sender = if (it.senderDeviceId == identity.deviceId) {
                mutableState.value.profile
            } else {
                synchronized(contacts) { contacts[it.senderDeviceId]?.profile } ?: it.senderDeviceId
            }
            NodeMessage(
                it.messageId,
                sender,
                it.body.orEmpty(),
                it.senderDeviceId == identity.deviceId,
                it.contentType,
                attachments[it.messageId]?.encryptedPath,
                time = it.declaredTimestamp,
                pending = it.messageId in pendingIds,
                replyTo = quoteOf(it, byId),
                reactions = reactions[it.messageId].orEmpty(),
            )
        }
        val pending = messages.count { it.pending }
        mutableState.value = mutableState.value.copy(
            messages = messages,
            pending = pending,
            selectedContactId = selected,
        )
        publishThreads()
        if (linkHub.connectedDeviceIds.isNotEmpty()) scope.launch { linkHub.refreshAll() }
    }
}

package io.github.domenicogaudioso.mychat.link

import io.github.domenicogaudioso.mychat.p2p.FrameCodec
import io.github.domenicogaudioso.mychat.p2p.HandshakeService
import io.github.domenicogaudioso.mychat.p2p.PeerAuthenticationException
import io.github.domenicogaudioso.mychat.p2p.SignedDescriptor
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArraySet

/*
 * Protocollo "computer collegato" (versione 1).
 *
 * Il computer non ha un account proprio: si appoggia al telefono, che resta l'unico nodo
 * con identità Signal e rubrica. Tutti i frame viaggiano dentro una connessione onion Tor
 * (cifrata end-to-end) dopo l'handshake reciproco Ed25519 già usato tra contatti; il telefono
 * accetta solo i computer abbinati, riconosciuti da deviceId *e* chiave pubblica.
 *
 * Frame JSON, campo "t" = tipo:
 *   computer → telefono: hello, open, send, sendFile, media, read, ping
 *   telefono → computer: state, messages, incoming, media, error, pong
 * Abbinamento (telefono → onion del computer): pair → paired.
 */
object LinkProtocol {
    const val VERSION = 1
    const val MAX_FILE_BYTES = 20 * 1024 * 1024
}

data class LinkMedia(val fileName: String, val mimeType: String, val bytes: ByteArray)

/** Ciò che il telefono espone ai computer collegati. */
interface LinkHost {
    /** {"profile","phone","avatar"?, "threads":[{"id","name","lastText","lastTime","pending"}]} */
    fun linkState(): JSONObject

    /**
     * {"contactId","messages":[{"id","mine","sender","text","type","time","pending",
     *   "replyTo":{"id","sender","text","mine"}?, "reactions":[{"emoji","count","mine"}]}]}
     */
    fun linkMessages(contactId: String): JSONObject

    /** [replyToId]: messaggio a cui si risponde, se presente. */
    fun linkSend(contactId: String, text: String, replyToId: String? = null)
    fun linkSendFile(contactId: String, fileName: String, mimeType: String, bytes: ByteArray)

    /** Mette o toglie la reazione [emoji] al messaggio [messageId]. */
    fun linkReact(contactId: String, messageId: String, emoji: String) = Unit
    fun linkMedia(messageId: String): LinkMedia?
    fun linkRead(contactId: String)
}

/** Dispositivo abbinato, salvato sul telefono. */
data class LinkedDevice(
    val deviceId: String,
    val publicKey: ByteArray,
    val name: String,
    val linkedAt: Long,
) {
    fun matches(peerDeviceId: String, peerKey: ByteArray): Boolean =
        peerDeviceId == deviceId && MessageDigest.isEqual(peerKey, publicKey)

    fun toJson(): JSONObject = JSONObject()
        .put("deviceId", deviceId)
        .put("publicKey", Base64.getEncoder().encodeToString(publicKey))
        .put("name", name)
        .put("linkedAt", linkedAt)

    companion object {
        fun fromJson(json: JSONObject) = LinkedDevice(
            json.getString("deviceId"),
            Base64.getDecoder().decode(json.getString("publicKey")),
            json.optString("name", "Computer"),
            json.optLong("linkedAt"),
        )

        fun listFromJson(text: String): List<LinkedDevice> = runCatching {
            val array = JSONArray(text)
            (0 until array.length()).map { fromJson(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        fun listToJson(devices: List<LinkedDevice>): String =
            JSONArray().apply { devices.forEach { put(it.toJson()) } }.toString()
    }
}

/** Frame JSON su una connessione già autenticata, con scritture serializzate. */
class LinkChannel(private val input: InputStream, private val output: OutputStream) {
    private val codec = FrameCodec()
    private val writeLock = Any()

    fun send(json: JSONObject) = synchronized(writeLock) {
        codec.write(output, json.toString().toByteArray(Charsets.UTF_8))
    }

    fun receive(): JSONObject = JSONObject(String(codec.read(input), Charsets.UTF_8))
}

/** Lato telefono: una sessione per ogni computer connesso. */
class LinkServerSession(
    val device: LinkedDevice,
    private val channel: LinkChannel,
    private val host: LinkHost,
    private val connection: Closeable? = null,
) {
    @Volatile
    var openContact: String? = null
        private set

    @Volatile
    var computerName: String = device.name
        private set

    private var lastState: String? = null
    private var lastMessages: String? = null
    private val refreshLock = Any()

    /** Ciclo di lettura bloccante: termina quando il computer si disconnette. */
    fun run() {
        while (true) {
            val frame = channel.receive()
            runCatching { handle(frame) }.onFailure { error ->
                channel.send(JSONObject().put("t", "error").put("message", error.message ?: "errore"))
            }
        }
    }

    private fun handle(frame: JSONObject) {
        when (frame.optString("t")) {
            "hello" -> {
                computerName = frame.optString("name", device.name).take(60)
                refresh(force = true)
            }
            "open" -> {
                openContact = frame.optString("contactId").takeIf { it.isNotBlank() }
                openContact?.let(host::linkRead)
                refresh(force = true)
            }
            "send" -> {
                val text = frame.optString("text").trim()
                val replyTo = frame.optString("replyTo").takeIf { it.isNotBlank() }
                if (text.isNotEmpty()) host.linkSend(frame.getString("contactId"), text.take(8_000), replyTo)
            }
            "react" -> {
                val messageId = frame.optString("messageId")
                val emoji = frame.optString("emoji").take(16)
                if (messageId.isNotBlank() && emoji.isNotBlank()) host.linkReact(frame.getString("contactId"), messageId, emoji)
            }
            "sendFile" -> {
                val bytes = Base64.getDecoder().decode(frame.getString("data"))
                require(bytes.size <= LinkProtocol.MAX_FILE_BYTES) { "File troppo grande" }
                host.linkSendFile(
                    frame.getString("contactId"),
                    frame.optString("name", "file").take(120),
                    frame.optString("mime", "application/octet-stream"),
                    bytes,
                )
            }
            "media" -> {
                val id = frame.getString("messageId")
                val media = host.linkMedia(id)
                val reply = JSONObject().put("t", "media").put("messageId", id)
                if (media == null) {
                    reply.put("missing", true)
                } else {
                    reply.put("name", media.fileName).put("mime", media.mimeType)
                        .put("data", Base64.getEncoder().encodeToString(media.bytes))
                }
                channel.send(reply)
            }
            "read" -> frame.optString("contactId").takeIf { it.isNotBlank() }?.let(host::linkRead)
            "ping" -> channel.send(JSONObject().put("t", "pong"))
        }
    }

    /** Invia stato e conversazione aperta solo se sono cambiati. */
    fun refresh(force: Boolean = false) = synchronized(refreshLock) {
        val state = host.linkState().put("t", "state")
        val stateText = state.toString()
        if (force || stateText != lastState) {
            channel.send(state)
            lastState = stateText
        }
        val contact = openContact ?: return@synchronized
        val messages = host.linkMessages(contact).put("t", "messages")
        val messagesText = messages.toString()
        if (force || messagesText != lastMessages) {
            channel.send(messages)
            lastMessages = messagesText
        }
    }

    fun close() {
        runCatching { connection?.close() }
    }

    fun notifyIncoming(contactId: String, name: String, text: String) {
        channel.send(JSONObject().put("t", "incoming").put("contactId", contactId).put("name", name).put("text", text))
    }
}

/** Registro delle sessioni attive sul telefono. */
class LinkHub {
    private val sessions = CopyOnWriteArraySet<LinkServerSession>()

    val connectedDeviceIds: Set<String> get() = sessions.map { it.device.deviceId }.toSet()

    fun serve(session: LinkServerSession) {
        sessions += session
        try {
            session.run()
        } finally {
            sessions -= session
        }
    }

    /** Chiude la sessione di un computer appena scollegato dal telefono. */
    fun disconnect(deviceId: String) = sessions.filter { it.device.deviceId == deviceId }.forEach { it.close() }

    fun refreshAll() = sessions.forEach { session -> runCatching { session.refresh() } }

    fun incoming(contactId: String, name: String, text: String) =
        sessions.forEach { session -> runCatching { session.notifyIncoming(contactId, name, text) } }

    /** true se un computer collegato sta guardando proprio questa chat. */
    fun isWatching(contactId: String): Boolean = sessions.any { it.openContact == contactId }
}

/** Lato computer: comandi verso il telefono. */
class LinkClientSession(private val channel: LinkChannel, private val closeable: Closeable) : Closeable {
    fun hello(name: String) = channel.send(JSONObject().put("t", "hello").put("name", name).put("v", LinkProtocol.VERSION))
    fun open(contactId: String?) = channel.send(JSONObject().put("t", "open").put("contactId", contactId ?: ""))
    fun send(contactId: String, text: String, replyToId: String? = null) =
        channel.send(
            JSONObject().put("t", "send").put("contactId", contactId).put("text", text)
                .apply { if (replyToId != null) put("replyTo", replyToId) },
        )

    fun react(contactId: String, messageId: String, emoji: String) =
        channel.send(JSONObject().put("t", "react").put("contactId", contactId).put("messageId", messageId).put("emoji", emoji))

    fun sendFile(contactId: String, fileName: String, mimeType: String, bytes: ByteArray) {
        require(bytes.size <= LinkProtocol.MAX_FILE_BYTES) { "Il file supera i 20 MB" }
        channel.send(
            JSONObject().put("t", "sendFile").put("contactId", contactId).put("name", fileName)
                .put("mime", mimeType).put("data", Base64.getEncoder().encodeToString(bytes)),
        )
    }

    fun requestMedia(messageId: String) = channel.send(JSONObject().put("t", "media").put("messageId", messageId))
    fun read(contactId: String) = channel.send(JSONObject().put("t", "read").put("contactId", contactId))
    fun ping() = channel.send(JSONObject().put("t", "ping"))

    /** Bloccante: consegna ogni frame ricevuto finché la connessione resta aperta. */
    fun readLoop(onFrame: (JSONObject) -> Unit) {
        while (true) onFrame(channel.receive())
    }

    override fun close() = closeable.close()
}

data class PairingResult(val phone: SignedDescriptor, val profile: String)

object LinkPairing {
    /** Telefono: dopo essersi connesso all'onion del computer, completa l'abbinamento. */
    fun pair(channel: LinkChannel, offer: LinkOffer, phone: SignedDescriptor, profile: String): String {
        channel.send(
            JSONObject().put("t", "pair").put("secret", offer.secret)
                .put("phone", DescriptorJson.toJson(phone)).put("profile", profile),
        )
        val reply = channel.receive()
        if (reply.optString("t") != "paired") throw PeerAuthenticationException(reply.optString("message", "Abbinamento rifiutato"))
        return reply.optString("name", offer.computerName)
    }

    /** Computer: accetta una connessione in ingresso e verifica che sia il telefono che ha letto il QR. */
    fun accept(
        input: InputStream,
        output: OutputStream,
        identity: TransportIdentity,
        expectedSecret: String,
        computerName: String,
    ): PairingResult {
        val session = HandshakeService().accept(input, output, identity, emptySet())
        val channel = LinkChannel(input, output)
        val frame = channel.receive()
        fun refuse(reason: String): Nothing {
            runCatching { channel.send(JSONObject().put("t", "refused").put("message", reason)) }
            throw PeerAuthenticationException(reason)
        }
        if (frame.optString("t") != "pair") refuse("Richiesta non valida")
        if (!MessageDigest.isEqual(frame.optString("secret").toByteArray(), expectedSecret.toByteArray())) {
            refuse("Codice di abbinamento scaduto: rigenera il QR")
        }
        val phone = DescriptorJson.fromJson(frame.getJSONObject("phone"))
        if (!DescriptorJson.verify(phone)) refuse("Descrittore del telefono non valido")
        if (phone.deviceId != session.peerDeviceId || !phone.publicKey.encoded.contentEquals(session.peerPublicKey.encoded)) {
            refuse("Il descrittore non corrisponde al telefono connesso")
        }
        channel.send(JSONObject().put("t", "paired").put("name", computerName))
        return PairingResult(phone, frame.optString("profile", "Telefono").take(40))
    }
}

package io.github.domenicogaudioso.chatbox.desktop

import io.github.domenicogaudioso.mychat.link.DescriptorJson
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
import io.github.domenicogaudioso.mychat.p2p.SignedDescriptor
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Rete finta: gli indirizzi .onion diventano porte locali, l'handshake è quello vero. */
private class LocalNetwork(private val onionPorts: MutableMap<String, Int>) : DesktopNetwork {
    var pairingPort = 0

    override fun start(pairingPort: Int, onProgress: (Int, String) -> Unit): String {
        this.pairingPort = pairingPort
        onProgress(100, "Done")
        onionPorts["computer.onion"] = pairingPort
        return "computer.onion"
    }

    override fun connect(descriptor: SignedDescriptor, identity: TransportIdentity): PeerLink {
        val socket = Socket("127.0.0.1", onionPorts.getValue(descriptor.onionAddress))
        socket.soTimeout = 10_000
        HandshakeService().connect(socket.getInputStream(), socket.getOutputStream(), identity, descriptor.publicKey)
        return PeerLink(socket.getInputStream(), socket.getOutputStream(), socket)
    }

    override fun close() = Unit
}

/** Telefono simulato: stesso protocollo e stesse classi del telefono vero. */
private class FakePhone : LinkHost, AutoCloseable {
    val identity = TransportIdentity.generate("phone-device")
    val server = ServerSocket(0)
    val descriptor = DescriptorJson.sign(identity, "phone.onion")
    val hub = LinkHub()
    val linked = CopyOnWriteArrayList<LinkedDevice>()
    val sent = CopyOnWriteArrayList<String>()
    val reactions = CopyOnWriteArrayList<String>()
    val avatar = byteArrayOf(1, 2, 3)
    @Volatile var lastText = "Ci vediamo domani"

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    socket.use {
                        val session = HandshakeService().accept(it.getInputStream(), it.getOutputStream(), identity, emptySet())
                        val device = linked.firstOrNull { d -> d.matches(session.peerDeviceId, session.peerPublicKey.encoded) }
                        if (device == null) {
                            // Come il telefono vero: un dispositivo sconosciuto viene trattato da contatto e scartato.
                            runCatching { FrameCodec().read(it.getInputStream()) }
                            return@thread
                        }
                        runCatching { hub.serve(LinkServerSession(device, LinkChannel(it.getInputStream(), it.getOutputStream()), this, it)) }
                    }
                }
            }
        }
    }

    fun pairWith(code: String, port: Int) {
        val offer = LinkCodes.decode(code)!!
        linked += LinkedDevice(offer.descriptor.deviceId, offer.descriptor.publicKey.encoded, offer.computerName, 1)
        Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 10_000
            HandshakeService().connect(socket.getInputStream(), socket.getOutputStream(), identity, offer.descriptor.publicKey)
            LinkPairing.pair(LinkChannel(socket.getInputStream(), socket.getOutputStream()), offer, descriptor, "Domenico")
        }
    }

    override fun linkState(): JSONObject = JSONObject().put("profile", "Domenico").put("ready", true).put(
        "threads",
        JSONArray().put(JSONObject().put("id", "anna").put("name", "Anna Rossi").put("lastText", lastText).put("lastTime", 1L).put("avatar", "h1")),
    )

    override fun linkMessages(contactId: String): JSONObject = JSONObject().put("contactId", contactId).put(
        "messages",
        JSONArray()
            .put(JSONObject().put("id", "m1").put("mine", false).put("sender", "Anna").put("text", "Ciao!").put("type", "TEXT").put("time", 1L)
                .put("reactions", JSONArray().put(JSONObject().put("emoji", "❤️").put("count", 2).put("mine", true))))
            .put(
                JSONObject().put("id", "m2").put("mine", true).put("sender", "Domenico").put("text", lastText).put("type", "TEXT").put("time", 2L)
                    .put("replyTo", JSONObject().put("id", "m1").put("sender", "Anna").put("text", "Ciao!").put("mine", false)),
            ),
    )

    override fun linkSend(contactId: String, text: String, replyToId: String?) {
        sent += "$contactId:$text"
        lastText = text
        hub.refreshAll()
    }

    override fun linkSendFile(contactId: String, fileName: String, mimeType: String, bytes: ByteArray) = Unit
    override fun linkMedia(messageId: String): LinkMedia? =
        if (messageId == "avatar:anna") LinkMedia("avatar.jpg", "image/jpeg", avatar) else null

    override fun linkReact(contactId: String, messageId: String, emoji: String) {
        reactions += "$contactId:$messageId:$emoji"
    }
    override fun linkRead(contactId: String) = Unit

    override fun close() = server.close()
}

class LinkControllerTest {
    private val dir = Files.createTempDirectory("chatbox-test").toFile()
    private val phone = FakePhone()
    private val network = LocalNetwork(mutableMapOf("phone.onion" to phone.server.localPort))
    private val controller = LinkController(DesktopStore(dir), network, retryBaseMillis = 50)

    @After
    fun tearDown() {
        controller.close()
        phone.close()
        dir.deleteRecursively()
    }

    private fun waitFor(what: String, condition: (DesktopState) -> Boolean): DesktopState {
        val deadline = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < deadline) {
            val state = controller.state.value
            if (condition(state)) return state
            Thread.sleep(25)
        }
        throw AssertionError("Timeout in attesa di: $what — stato: ${controller.state.value}")
    }

    @Test
    fun pairsSyncsSendsNotifiesAndDetectsUnlink() {
        val notices = CopyOnWriteArrayList<IncomingNotice>()
        controller.onIncoming = { notices += it }
        controller.start()

        val pairing = waitFor("QR di abbinamento") { it.phase == Phase.PAIRING && it.linkCode != null }
        assertEquals(6, pairing.verificationCode.length)
        phone.pairWith(pairing.linkCode!!, network.pairingPort)

        val online = waitFor("telefono connesso") { it.phase == Phase.ONLINE && it.threads.isNotEmpty() }
        assertEquals("Domenico", online.phoneProfile)
        assertEquals("Anna Rossi", online.threads.single().name)
        assertNotNull(DesktopStore(dir).phone())

        controller.openChat("anna")
        waitFor("messaggi della chat") { it.messages.size == 2 }
        assertEquals(Quote("m1", "Anna", "Ciao!", false), controller.state.value.messages.last().replyTo)
        assertEquals(listOf(ReactionChip("❤️", 2, true)), controller.state.value.messages.first().reactions)
        val withPhoto = waitFor("foto del contatto") { it.images[avatarKey("anna")] != null }
        assertTrue(withPhoto.images.getValue(avatarKey("anna")).contentEquals(phone.avatar))

        controller.react("m1", "👍")
        val until = System.currentTimeMillis() + 5_000
        while (phone.reactions.isEmpty() && System.currentTimeMillis() < until) Thread.sleep(25)
        assertEquals(listOf("anna:m1:👍"), phone.reactions.toList())

        controller.send("Arrivo alle 9")
        waitFor("messaggio inviato e risincronizzato") { state ->
            state.threads.single().lastText == "Arrivo alle 9" && state.messages.last().text == "Arrivo alle 9"
        }
        assertEquals(listOf("anna:Arrivo alle 9"), phone.sent.toList())

        phone.hub.incoming("anna", "Anna Rossi", "Perfetto")
        val deadline = System.currentTimeMillis() + 5_000
        while (notices.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(25)
        assertEquals("Perfetto", notices.single().text)

        // Il telefono scollega il computer: la sessione cade e i nuovi tentativi vengono rifiutati.
        val device = phone.linked.single()
        phone.linked.clear()
        phone.hub.disconnect(device.deviceId)
        val back = waitFor("ritorno al QR dopo lo scollegamento") { it.phase == Phase.PAIRING && it.linkCode != null }
        assertTrue(back.threads.isEmpty())
        assertEquals(null, DesktopStore(dir).phone())
    }

    @Test
    fun reconnectsAfterPhoneDropsTheConnection() {
        controller.start()
        val pairing = waitFor("QR") { it.phase == Phase.PAIRING && it.linkCode != null }
        phone.pairWith(pairing.linkCode!!, network.pairingPort)
        waitFor("online") { it.phase == Phase.ONLINE }

        // Caduta di rete: il telefono chiude la sessione ma il computer resta abbinato.
        phone.hub.disconnect(phone.linked.single().deviceId)
        waitFor("riconnessione") { it.phase == Phase.ONLINE && phone.hub.connectedDeviceIds.isNotEmpty() }
        assertNotNull(DesktopStore(dir).phone())
    }
}

package io.github.domenicogaudioso.mychat.link

import io.github.domenicogaudioso.mychat.p2p.HandshakeService
import io.github.domenicogaudioso.mychat.p2p.PeerAuthenticationException
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.FutureTask
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class LinkProtocolTest {
    private val phone = TransportIdentity.generate("phone-device")
    private val computer = TransportIdentity.generate("computer-device")

    @Test
    fun linkCodeRoundTripsAndRejectsTampering() {
        val offer = LinkOffer(DescriptorJson.sign(computer, "abcdefghijklmnop.onion"), LinkCodes.newSecret(), "PC ufficio")
        val code = LinkCodes.encode(offer)
        assertTrue(LinkCodes.isLinkCode(code))
        val decoded = LinkCodes.decode(code)!!
        assertEquals(offer.secret, decoded.secret)
        assertEquals("PC ufficio", decoded.computerName)
        assertEquals(offer.verificationCode, decoded.verificationCode)
        assertEquals(6, decoded.verificationCode.length)

        val forged = LinkOffer(
            offer.descriptor.copy(onionAddress = "attacker.onion"),
            offer.secret,
            "PC",
        )
        assertNull(LinkCodes.decode(LinkCodes.encode(forged)))
        assertNull(LinkCodes.decode("chatbox-link:nonvalido"))
    }

    @Test
    fun pairingSucceedsWithTheRightSecretOnly() {
        val offer = LinkOffer(DescriptorJson.sign(computer, "computer.onion"), LinkCodes.newSecret(), "PC")
        val phoneDescriptor = DescriptorJson.sign(phone, "phone.onion")

        val (name, result) = pairOverSockets(offer, offer.secret, phoneDescriptor)
        assertEquals("PC casa", name)
        assertEquals("phone-device", result.phone.deviceId)
        assertEquals("Domenico", result.profile)

        assertThrows(Exception::class.java) { pairOverSockets(offer, "segreto-diverso", phoneDescriptor) }
    }

    @Test
    fun pairingRejectsDescriptorOfAnotherDevice() {
        val offer = LinkOffer(DescriptorJson.sign(computer, "computer.onion"), LinkCodes.newSecret(), "PC")
        val stranger = DescriptorJson.sign(TransportIdentity.generate("other"), "other.onion")
        assertThrows(Exception::class.java) { pairOverSockets(offer, offer.secret, stranger) }
    }

    private fun pairOverSockets(
        offer: LinkOffer,
        expectedSecret: String,
        phoneDescriptor: io.github.domenicogaudioso.mychat.p2p.SignedDescriptor,
    ): Pair<String, PairingResult> = ServerSocket(0).use { listener ->
        val computerSide = FutureTask {
            listener.accept().use { socket ->
                socket.soTimeout = 5_000
                LinkPairing.accept(socket.getInputStream(), socket.getOutputStream(), computer, expectedSecret, "PC casa")
            }
        }
        Thread(computerSide).start()
        val name = try {
            Socket(listener.inetAddress, listener.localPort).use { socket ->
                socket.soTimeout = 5_000
                HandshakeService().connect(socket.getInputStream(), socket.getOutputStream(), phone, computer.publicKey)
                LinkPairing.pair(LinkChannel(socket.getInputStream(), socket.getOutputStream()), offer, phoneDescriptor, "Domenico")
            }
        } catch (error: PeerAuthenticationException) {
            runCatching { computerSide.get(5, TimeUnit.SECONDS) }
            throw error
        }
        name to computerSide.get(5, TimeUnit.SECONDS)
    }

    private class FakeHost : LinkHost {
        val sent = CopyOnWriteArrayList<Pair<String, String>>()
        val files = CopyOnWriteArrayList<String>()
        val read = CopyOnWriteArrayList<String>()
        @Volatile var lastText = "Ciao"
        @Volatile var lastReplyTo: String? = null

        override fun linkState(): JSONObject = JSONObject().put("profile", "Domenico").put(
            "threads",
            JSONArray().put(JSONObject().put("id", "anna").put("name", "Anna").put("lastText", lastText)),
        )

        override fun linkMessages(contactId: String): JSONObject = JSONObject().put("contactId", contactId)
            .put("messages", JSONArray().put(JSONObject().put("id", "m1").put("text", lastText).put("mine", false)))

        override fun linkSend(contactId: String, text: String, replyToId: String?) { sent += contactId to text; lastText = text; lastReplyTo = replyToId }
        override fun linkSendFile(contactId: String, fileName: String, mimeType: String, bytes: ByteArray) { files += "$fileName:${bytes.size}" }
        override fun linkMedia(messageId: String): LinkMedia? =
            if (messageId == "m1") LinkMedia("foto.jpg", "image/jpeg", byteArrayOf(1, 2, 3)) else null
        override fun linkRead(contactId: String) { read += contactId }
    }

    @Test
    fun syncSessionCarriesStateMessagesCommandsAndPushes() {
        val host = FakeHost()
        val hub = LinkHub()
        val device = LinkedDevice(computer.deviceId, computer.publicKey.encoded, "PC", 0)
        ServerSocket(0).use { listener ->
            Thread {
                listener.accept().use { socket ->
                    HandshakeService().accept(socket.getInputStream(), socket.getOutputStream(), phone, emptySet())
                    runCatching { hub.serve(LinkServerSession(device, LinkChannel(socket.getInputStream(), socket.getOutputStream()), host)) }
                }
            }.start()
            Socket(listener.inetAddress, listener.localPort).use { socket ->
                socket.soTimeout = 5_000
                HandshakeService().connect(socket.getInputStream(), socket.getOutputStream(), computer, phone.publicKey)
                val client = LinkClientSession(LinkChannel(socket.getInputStream(), socket.getOutputStream()), socket)
                val frames = LinkedBlockingQueue<JSONObject>()
                Thread { runCatching { client.readLoop { frames.put(it) } } }.start()
                fun next(type: String): JSONObject {
                    while (true) {
                        val frame = frames.poll(5, TimeUnit.SECONDS) ?: error("Nessun frame '$type'")
                        if (frame.optString("t") == type) return frame
                    }
                }

                client.hello("PC casa")
                assertEquals("Anna", next("state").getJSONArray("threads").getJSONObject(0).getString("name"))

                client.open("anna")
                assertEquals("anna", next("messages").getString("contactId"))
                assertEquals(listOf("anna"), host.read.toList())
                assertTrue(hub.isWatching("anna"))

                client.send("anna", "Dal computer", replyToId = "m1")
                client.sendFile("anna", "relazione.pdf", "application/pdf", ByteArray(1024))
                client.requestMedia("m1")
                val media = next("media")
                assertEquals("foto.jpg", media.getString("name"))
                assertEquals(listOf("anna" to "Dal computer"), host.sent.toList())
                assertEquals("m1", host.lastReplyTo)
                assertEquals(listOf("relazione.pdf:1024"), host.files.toList())

                hub.refreshAll()
                assertEquals("Dal computer", next("state").getJSONArray("threads").getJSONObject(0).getString("lastText"))
                hub.incoming("anna", "Anna", "Nuovo messaggio")
                assertEquals("Nuovo messaggio", next("incoming").getString("text"))

                client.ping()
                next("pong")
            }
        }
    }

    @Test
    fun linkedDeviceMatchesOnlyIdAndKeyTogether() {
        val device = LinkedDevice(computer.deviceId, computer.publicKey.encoded, "PC", 1)
        assertTrue(device.matches(computer.deviceId, computer.publicKey.encoded))
        assertTrue(!device.matches(computer.deviceId, phone.publicKey.encoded))
        assertTrue(!device.matches("altro", computer.publicKey.encoded))
        val restored = LinkedDevice.listFromJson(LinkedDevice.listToJson(listOf(device))).single()
        assertTrue(restored.matches(computer.deviceId, computer.publicKey.encoded))
    }
}

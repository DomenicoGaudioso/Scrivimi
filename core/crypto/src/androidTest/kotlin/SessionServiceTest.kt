package io.github.domenicogaudioso.mychat.crypto

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.signal.libsignal.protocol.SignalProtocolAddress

@RunWith(AndroidJUnit4::class)
class SessionServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val aliceAddress = SignalProtocolAddress("alice", 1)
    private val bobAddress = SignalProtocolAddress("bob", 1)
    private val charlieAddress = SignalProtocolAddress("charlie", 1)

    @Before
    fun clearStores() {
        listOf("alice-session", "bob-session", "charlie-session").forEach { context.deleteFile("$it.signal") }
    }

    private data class Peers(
        val alice: DeviceRegistration,
        val bob: DeviceRegistration,
        val charlie: DeviceRegistration,
    )

    private fun peers(): Peers = Peers(
        IdentityService(context, "alice-session").createDeviceIdentity(),
        IdentityService(context, "bob-session").createDeviceIdentity(),
        IdentityService(context, "charlie-session").createDeviceIdentity(),
    )

    @Test
    fun prekeyMessageAndDoubleRatchetRepliesDecryptOnBothDevices() {
        val peers = peers()
        val alice = SessionService(peers.alice.store, aliceAddress)
        alice.processPreKeyBundle(bobAddress, peers.bob.preKeyBundle)
        val first = alice.encrypt(bobAddress, "ciao Bob".toByteArray())

        val bob = SessionService(peers.bob.store, bobAddress)
        assertArrayEquals("ciao Bob".toByteArray(), bob.decrypt(aliceAddress, first.serialize()))
        val reply = bob.encrypt(aliceAddress, "ciao Alice".toByteArray())
        assertArrayEquals("ciao Alice".toByteArray(), alice.decrypt(bobAddress, reply.serialize()))
    }

    @Test
    fun twoSendersReceiveDistinctBundlesFromTheSameRecipient() {
        val aliceRegistration = IdentityService(context, "alice-session").createDeviceIdentity()
        val charlieRegistration = IdentityService(context, "charlie-session").createDeviceIdentity()
        val bobIdentity = IdentityService(context, "bob-session")
        val bobRegistration = bobIdentity.createDeviceIdentity()
        val alice = SessionService(aliceRegistration.store, aliceAddress)
        val charlie = SessionService(charlieRegistration.store, charlieAddress)
        alice.processPreKeyBundle(bobAddress, bobRegistration.preKeyBundle)
        charlie.processPreKeyBundle(bobAddress, bobIdentity.issuePreKeyBundle())
        val fromAlice = alice.encrypt(bobAddress, "da Alice".toByteArray())
        val fromCharlie = charlie.encrypt(bobAddress, "da Charlie".toByteArray())
        val bob = SessionService(bobRegistration.store, bobAddress)

        assertArrayEquals("da Alice".toByteArray(), bob.decrypt(aliceAddress, fromAlice.serialize()))
        assertArrayEquals("da Charlie".toByteArray(), bob.decrypt(charlieAddress, fromCharlie.serialize()))
    }

    @Test
    fun wrongRecipientCannotDecryptPrekeyMessage() {
        val peers = peers()
        val alice = SessionService(peers.alice.store, aliceAddress)
        alice.processPreKeyBundle(bobAddress, peers.bob.preKeyBundle)
        val encrypted = alice.encrypt(bobAddress, byteArrayOf(1, 2, 3))
        val charlie = SessionService(peers.charlie.store, charlieAddress)

        assertThrows(Exception::class.java) { charlie.decrypt(aliceAddress, encrypted.serialize()) }
    }

    @Test
    fun modifiedCiphertextIsRejected() {
        val peers = peers()
        val alice = SessionService(peers.alice.store, aliceAddress)
        alice.processPreKeyBundle(bobAddress, peers.bob.preKeyBundle)
        val bytes = alice.encrypt(bobAddress, byteArrayOf(4, 5, 6)).serialize()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        val bob = SessionService(peers.bob.store, bobAddress)

        assertThrows(Exception::class.java) { bob.decrypt(aliceAddress, bytes) }
    }

    @Test
    fun establishedSessionSurvivesStoreRecreation() {
        val peers = peers()
        SessionService(peers.alice.store, aliceAddress).apply {
            processPreKeyBundle(bobAddress, peers.bob.preKeyBundle)
            encrypt(bobAddress, byteArrayOf(7, 8))
        }

        val reopened = MyChatSignalStore.open(context, "alice-session")
        val cipher = SessionService(reopened, aliceAddress).encrypt(bobAddress, byteArrayOf(9))

        assertTrue(cipher.serialize().isNotEmpty())
    }
}

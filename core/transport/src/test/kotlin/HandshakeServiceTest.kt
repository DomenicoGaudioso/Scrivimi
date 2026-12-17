package io.github.domenicogaudioso.mychat.p2p

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

class HandshakeServiceTest {
    private data class Result(val client: PeerSession, val server: PeerSession)

    private fun handshake(
        clientIdentity: TransportIdentity,
        serverIdentity: TransportIdentity,
        blocked: Set<String> = emptySet(),
        clientVersion: Int = 1,
        expectedServerKey: java.security.PublicKey? = null,
    ): Result = ServerSocket(0).use { listener ->
        val serverService = HandshakeService()
        val serverFuture = FutureTask {
            listener.accept().use { socket ->
                serverService.accept(socket.getInputStream(), socket.getOutputStream(), serverIdentity, blocked)
            }
        }
        Thread(serverFuture).start()
        val client = try {
            Socket(listener.inetAddress, listener.localPort).use { socket ->
                HandshakeService(clientVersion).connect(
                    socket.getInputStream(),
                    socket.getOutputStream(),
                    clientIdentity,
                    expectedServerKey,
                )
            }
        } catch (error: Exception) {
            if (serverFuture.isDone) {
                try {
                    serverFuture.get()
                } catch (serverError: java.util.concurrent.ExecutionException) {
                    throw serverError.cause ?: serverError
                }
            }
            throw error
        }
        Result(client, serverFuture.get(3, TimeUnit.SECONDS))
    }

    @Test
    fun mutualChallengeAuthenticatesBothIdentities() {
        val alice = TransportIdentity.generate("alice")
        val bob = TransportIdentity.generate("bob")

        val result = handshake(alice, bob)

        assertEquals("bob", result.client.peerDeviceId)
        assertEquals("alice", result.server.peerDeviceId)
        assertNotEquals(result.client.challengeId, result.server.challengeId)
    }

    @Test
    fun blockedIdentityIsRejectedBeforeAuthentication() {
        val alice = TransportIdentity.generate("alice")
        val bob = TransportIdentity.generate("bob")

        assertThrows(Exception::class.java) { handshake(alice, bob, blocked = setOf("alice")) }
    }

    @Test
    fun unexpectedServerKeyIsRejected() {
        val alice = TransportIdentity.generate("alice")
        val bob = TransportIdentity.generate("bob")
        val mallory = TransportIdentity.generate("mallory")

        assertThrows(Exception::class.java) { handshake(alice, bob, expectedServerKey = mallory.publicKey) }
    }

    @Test
    fun unknownProtocolVersionIsRejected() {
        val alice = TransportIdentity.generate("alice")
        val bob = TransportIdentity.generate("bob")

        assertThrows(Exception::class.java) { handshake(alice, bob, clientVersion = 2) }
    }

    @Test
    fun independentHandshakesUseDifferentChallenges() {
        val alice = TransportIdentity.generate("alice")
        val bob = TransportIdentity.generate("bob")

        val first = handshake(alice, bob)
        val second = handshake(alice, bob)

        assertNotEquals(first.client.challengeId, second.client.challengeId)
        assertNotEquals(first.server.challengeId, second.server.challengeId)
    }
}

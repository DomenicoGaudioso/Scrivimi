package io.github.domenicogaudioso.mychat.p2p

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.domenicogaudioso.mychat.p2p.tor.OnionKeyStore
import io.github.domenicogaudioso.mychat.p2p.tor.OnionServiceController
import io.github.domenicogaudioso.mychat.p2p.tor.TorController
import io.github.domenicogaudioso.mychat.p2p.tor.TorState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class OnionServiceControllerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun onionRoundTripUsesOnlyLoopbackListenerAndTorSocks() {
        val tor = TorController(context)
        tor.start().use { status ->
            assertEquals(TorState.READY, status.state)
            assertTrue(status.socksPort > 0)
            val serverIdentity = TransportIdentity.generate("onion-server")
            val clientIdentity = TransportIdentity.generate("onion-client")
            OnionServiceController(status, serverIdentity, OnionKeyStore(context)).use { onion ->
                val descriptor = onion.publish()
                assertTrue(Regex("^[a-z2-7]{56}\\.onion$").matches(descriptor.onionAddress))
                val payload = byteArrayOf(0, 1, 2, 3, -1)
                val server = FutureTask {
                    onion.serverSocket.accept().use { socket ->
                        socket.soTimeout = 60_000
                        val session = HandshakeService().accept(
                            socket.getInputStream(),
                            socket.getOutputStream(),
                            serverIdentity,
                            emptySet(),
                        )
                        assertEquals("onion-client", session.peerDeviceId)
                        FrameCodec().read(socket.getInputStream())
                    }
                }
                Thread(server).start()

                P2PConnection(status.socksPort).connect(descriptor, clientIdentity).use { connection ->
                    connection.send(payload)
                }

                assertArrayEquals(payload, server.get(120, TimeUnit.SECONDS))
            }
        }
    }
}

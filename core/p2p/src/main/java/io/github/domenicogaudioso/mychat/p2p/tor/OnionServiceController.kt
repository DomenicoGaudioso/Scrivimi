package io.github.domenicogaudioso.mychat.p2p.tor

import io.github.domenicogaudioso.mychat.p2p.SignedDescriptor
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import java.io.Closeable
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import net.freehaven.tor.control.TorControlCommands
import java.time.Instant

class OnionServiceController(
    private val tor: TorStatus,
    private val identity: TransportIdentity,
    private val keyStore: OnionKeyStore,
    private val virtualPort: Int = 80,
) : Closeable {
    val serverSocket = ServerSocket()
    private var serviceId: String? = null

    init {
        serverSocket.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
        serverSocket.soTimeout = 120_000
    }

    fun publish(): SignedDescriptor {
        val storedKey = keyStore.read()
        val response = tor.service.torControlConnection.addOnion(
            storedKey ?: "NEW:ED25519-V3",
            mapOf(virtualPort to "127.0.0.1:${serverSocket.localPort}"),
        )
        if (storedKey == null) keyStore.write(response.getValue(TorControlCommands.HS_PRIVKEY))
        val id = response.getValue(TorControlCommands.HS_ADDRESS)
        serviceId = id
        val onionAddress = "$id.onion"
        val publishedAt = Instant.now()
        return SignedDescriptor(
            onionAddress,
            virtualPort,
            identity.deviceId,
            identity.publicKey,
            publishedAt,
            identity.sign("$onionAddress\n${identity.deviceId}\n$publishedAt".toByteArray()),
        )
    }

    override fun close() {
        serviceId?.let { runCatching { tor.service.torControlConnection.delOnion(it) } }
        serverSocket.close()
    }
}

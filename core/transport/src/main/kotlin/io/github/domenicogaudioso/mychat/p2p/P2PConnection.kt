package io.github.domenicogaudioso.mychat.p2p

import java.io.Closeable
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.security.PublicKey
import java.time.Instant

data class SignedDescriptor(
    val onionAddress: String,
    val virtualPort: Int,
    val deviceId: String,
    val publicKey: PublicKey,
    val publishedAt: Instant,
    val signature: ByteArray,
)

class SecurePeerConnection internal constructor(
    private val socket: Socket,
    val session: PeerSession,
) : Closeable {
    private val codec = FrameCodec()

    fun send(frame: ByteArray) = codec.write(socket.getOutputStream(), frame)

    fun receive(): ByteArray = codec.read(socket.getInputStream())

    val inputStream get() = socket.getInputStream()!!
    val outputStream get() = socket.getOutputStream()!!

    override fun close() = socket.close()
}

/** Connessione in uscita verso un servizio onion, attraverso il proxy SOCKS di Tor. */
class P2PConnection(private val socksPort: Int) {
    fun connect(descriptor: SignedDescriptor, identity: TransportIdentity): SecurePeerConnection {
        val signature = TransportCrypto.signature()
        signature.initVerify(descriptor.publicKey)
        signature.update("${descriptor.onionAddress}\n${descriptor.deviceId}\n${descriptor.publishedAt}".toByteArray())
        if (!signature.verify(descriptor.signature)) throw PeerAuthenticationException("Invalid onion descriptor")
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", socksPort))
        val socket = Socket(proxy)
        socket.soTimeout = 180_000
        socket.connect(InetSocketAddress.createUnresolved(descriptor.onionAddress, descriptor.virtualPort), 60_000)
        val session = HandshakeService().connect(
            socket.getInputStream(),
            socket.getOutputStream(),
            identity,
            descriptor.publicKey,
        )
        if (session.peerDeviceId != descriptor.deviceId) {
            socket.close()
            throw PeerAuthenticationException("Onion peer device mismatch")
        }
        return SecurePeerConnection(socket, session)
    }
}

package io.github.domenicogaudioso.chatbox.desktop

import io.github.domenicogaudioso.mychat.p2p.P2PConnection
import io.github.domenicogaudioso.mychat.p2p.SignedDescriptor
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Connessione autenticata verso il telefono. */
class PeerLink(val input: InputStream, val output: OutputStream, private val closeable: Closeable) : Closeable {
    override fun close() = closeable.close()
}

/** Rete usata dal desktop: Tor in produzione, socket locali nei test. */
interface DesktopNetwork : AutoCloseable {
    /** Avvia la rete e restituisce l'indirizzo onion su cui il telefono si abbina. */
    fun start(pairingPort: Int, onProgress: (Int, String) -> Unit): String
    fun connect(descriptor: SignedDescriptor, identity: TransportIdentity): PeerLink
}

class TorNetwork(private val dataDir: File) : DesktopNetwork {
    private var runtime: TorRuntime? = null

    override fun start(pairingPort: Int, onProgress: (Int, String) -> Unit): String {
        val started = TorProcess(dataDir).start(pairingPort, onProgress)
        runtime = started
        return started.onionHostname
    }

    override fun connect(descriptor: SignedDescriptor, identity: TransportIdentity): PeerLink {
        val runtime = runtime ?: error("Tor non avviato")
        val connection = P2PConnection(runtime.socksPort).connect(descriptor, identity)
        return PeerLink(connection.inputStream, connection.outputStream, connection)
    }

    override fun close() {
        runtime?.close()
    }
}

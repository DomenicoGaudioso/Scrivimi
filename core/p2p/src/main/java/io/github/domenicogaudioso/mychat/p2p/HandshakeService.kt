package io.github.domenicogaudioso.mychat.p2p

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import net.i2p.crypto.eddsa.EdDSASecurityProvider
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Security
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

class PeerAuthenticationException(message: String) : Exception(message)

internal object TransportCrypto {
    init {
        if (Security.getProvider("EdDSA") == null) Security.addProvider(EdDSASecurityProvider())
    }

    fun signature(): Signature = Signature.getInstance("NONEwithEdDSA", "EdDSA")
    fun keyFactory(): KeyFactory = KeyFactory.getInstance("EdDSA", "EdDSA")
    fun keyPairGenerator(): KeyPairGenerator = KeyPairGenerator.getInstance("EdDSA", "EdDSA")
}

class TransportIdentity(val deviceId: String, val keyPair: KeyPair) {
    val publicKey: PublicKey get() = keyPair.public

    fun sign(payload: ByteArray): ByteArray = TransportCrypto.signature().run {
        initSign(keyPair.private)
        update(payload)
        sign()
    }

    companion object {
        fun generate(deviceId: String): TransportIdentity =
            TransportIdentity(deviceId, TransportCrypto.keyPairGenerator().generateKeyPair())
    }
}

data class PeerSession(
    val peerDeviceId: String,
    val peerPublicKey: PublicKey,
    val challengeId: String,
)

class HandshakeService(private val protocolVersion: Int = 1) {
    private val random = SecureRandom()

    fun connect(
        input: InputStream,
        output: OutputStream,
        identity: TransportIdentity,
        expectedServerKey: PublicKey? = null,
    ): PeerSession {
        val reader = DataInputStream(input)
        val writer = DataOutputStream(output)
        val clientChallenge = challenge()
        writer.writeInt(protocolVersion)
        writer.writeUTF(identity.deviceId)
        writer.writeKey(identity.publicKey)
        writer.writeBytes(clientChallenge)
        writer.flush()

        val version = reader.readInt()
        if (version != 1) throw PeerAuthenticationException("Unsupported protocol version")
        val serverId = reader.readUTF()
        val serverKey = reader.readKey()
        if (expectedServerKey != null && expectedServerKey.encoded.contentEquals(serverKey.encoded).not()) {
            throw PeerAuthenticationException("Unexpected server identity")
        }
        val serverChallenge = reader.readChallenge()
        val serverSignature = reader.readSignature()
        val serverPayload = clientChallenge + serverChallenge + serverId.toByteArray() + serverKey.raw()
        if (!verify(serverKey, serverPayload, serverSignature)) {
            throw PeerAuthenticationException("Invalid server signature")
        }

        writer.writeBytes(identity.sign(serverChallenge + clientChallenge + identity.deviceId.toByteArray() + identity.publicKey.raw()))
        writer.flush()
        return PeerSession(serverId, serverKey, Base64.getEncoder().encodeToString(serverChallenge))
    }

    fun accept(
        input: InputStream,
        output: OutputStream,
        identity: TransportIdentity,
        blockedIds: Set<String>,
    ): PeerSession {
        val reader = DataInputStream(input)
        val writer = DataOutputStream(output)
        val version = reader.readInt()
        if (version != 1) throw PeerAuthenticationException("Unsupported protocol version")
        val clientId = reader.readUTF()
        if (clientId in blockedIds) throw PeerAuthenticationException("Blocked peer")
        val clientKey = reader.readKey()
        val clientChallenge = reader.readChallenge()
        val serverChallenge = challenge()
        writer.writeInt(1)
        writer.writeUTF(identity.deviceId)
        writer.writeKey(identity.publicKey)
        writer.writeBytes(serverChallenge)
        writer.writeBytes(identity.sign(clientChallenge + serverChallenge + identity.deviceId.toByteArray() + identity.publicKey.raw()))
        writer.flush()

        val clientSignature = reader.readSignature()
        val clientPayload = serverChallenge + clientChallenge + clientId.toByteArray() + clientKey.raw()
        if (!verify(clientKey, clientPayload, clientSignature)) {
            throw PeerAuthenticationException("Invalid client signature")
        }
        return PeerSession(clientId, clientKey, Base64.getEncoder().encodeToString(clientChallenge))
    }

    private fun challenge() = ByteArray(32).also(random::nextBytes)

    private fun DataOutputStream.writeKey(key: PublicKey) = writeBytes(key.raw())

    private fun DataOutputStream.writeBytes(bytes: ByteArray) {
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readKey(): PublicKey {
        val raw = ByteArray(readInt()).also(::readFully)
        if (raw.size != 32) throw PeerAuthenticationException("Invalid identity key")
        val prefix = "302a300506032b6570032100".chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return TransportCrypto.keyFactory().generatePublic(X509EncodedKeySpec(prefix + raw))
    }

    private fun DataInputStream.readChallenge(): ByteArray = ByteArray(readInt()).also(::readFully).also {
        if (it.size != 32) throw PeerAuthenticationException("Invalid challenge")
    }

    private fun DataInputStream.readSignature(): ByteArray = ByteArray(readInt()).also(::readFully).also {
        if (it.size != 64) throw PeerAuthenticationException("Invalid signature")
    }

    private fun PublicKey.raw(): ByteArray = encoded.copyOfRange(encoded.size - 32, encoded.size)

    private fun verify(key: PublicKey, payload: ByteArray, signature: ByteArray): Boolean =
        TransportCrypto.signature().run {
            initVerify(key)
            update(payload)
            verify(signature)
        }
}

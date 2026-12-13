package io.github.domenicogaudioso.mychat.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.signal.libsignal.protocol.IdentityKey
import org.signal.libsignal.protocol.IdentityKeyPair
import org.signal.libsignal.protocol.InvalidKeyIdException
import org.signal.libsignal.protocol.NoSessionException
import org.signal.libsignal.protocol.ReusedBaseKeyException
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.ecc.ECPublicKey
import org.signal.libsignal.protocol.groups.state.SenderKeyRecord
import org.signal.libsignal.protocol.groups.state.SenderKeyStore
import org.signal.libsignal.protocol.state.IdentityKeyStore
import org.signal.libsignal.protocol.state.KyberPreKeyRecord
import org.signal.libsignal.protocol.state.PreKeyRecord
import org.signal.libsignal.protocol.state.SessionRecord
import org.signal.libsignal.protocol.state.SignalProtocolStore
import org.signal.libsignal.protocol.state.SignedPreKeyRecord
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class MyChatSignalStore private constructor(
    private var identityPair: IdentityKeyPair,
    private var registrationId: Int,
    private var properties: Properties,
    private val file: File?,
) : SignalProtocolStore {
    private val encoder = Base64.getEncoder()
    private val decoder = Base64.getDecoder()

    companion object {
        fun open(context: Context, name: String): MyChatSignalStore {
            val file = context.getFileStreamPath("$name.signal")
            if (file.exists()) {
                val properties = Properties()
                ByteArrayInputStream(SignalStoreCipher.decrypt(file)).use { properties.load(it) }
                return MyChatSignalStore(
                    IdentityKeyPair(Base64.getDecoder().decode(properties.getProperty("identity"))),
                    properties.getProperty("registration").toInt(),
                    properties,
                    file,
                )
            }
            return MyChatSignalStore(
                IdentityKeyPair.generate(),
                1 + SecureRandom().nextInt(16_383),
                Properties(),
                file,
            ).also { it.persist() }
        }
    }

    override fun getIdentityKeyPair(): IdentityKeyPair = identityPair

    override fun getLocalRegistrationId(): Int = registrationId

    @Synchronized
    override fun saveIdentity(address: SignalProtocolAddress, identityKey: IdentityKey): IdentityKeyStore.IdentityChange {
        val key = "identity.${address.key()}"
        val previous = properties.getProperty(key)
        properties.setProperty(key, identityKey.serialize().encoded())
        persist()
        return if (previous == null || previous == identityKey.serialize().encoded()) {
            IdentityKeyStore.IdentityChange.NEW_OR_UNCHANGED
        } else {
            IdentityKeyStore.IdentityChange.REPLACED_EXISTING
        }
    }

    @Synchronized
    override fun isTrustedIdentity(
        address: SignalProtocolAddress,
        identityKey: IdentityKey,
        direction: IdentityKeyStore.Direction,
    ): Boolean {
        val previous = properties.getProperty("identity.${address.key()}") ?: return true
        return previous == identityKey.serialize().encoded()
    }

    override fun getIdentity(address: SignalProtocolAddress): IdentityKey? =
        properties.getProperty("identity.${address.key()}")?.let { IdentityKey(it.decoded()) }

    override fun loadPreKey(preKeyId: Int): PreKeyRecord =
        properties.getProperty("pre.$preKeyId")?.let { PreKeyRecord(it.decoded()) }
            ?: throw InvalidKeyIdException("Missing prekey $preKeyId")

    @Synchronized
    override fun storePreKey(preKeyId: Int, record: PreKeyRecord) {
        properties.setProperty("pre.$preKeyId", record.serialize().encoded())
        persist()
    }

    override fun containsPreKey(preKeyId: Int): Boolean = properties.containsKey("pre.$preKeyId")

    @Synchronized
    fun nextPreKeyId(): Int {
        val usedMaximum = properties.stringPropertyNames()
            .filter { it.startsWith("pre.") || it.startsWith("kyber.") }
            .mapNotNull { it.substringAfterLast('.').toIntOrNull() }
            .maxOrNull() ?: 0
        val next = maxOf(usedMaximum + 1, properties.getProperty("prekey.next")?.toIntOrNull() ?: 1)
        properties.setProperty("prekey.next", (next + 1).toString())
        persist()
        return next
    }

    @Synchronized
    override fun removePreKey(preKeyId: Int) {
        properties.remove("pre.$preKeyId")
        persist()
    }

    override fun loadSignedPreKey(signedPreKeyId: Int): SignedPreKeyRecord =
        properties.getProperty("signed.$signedPreKeyId")?.let { SignedPreKeyRecord(it.decoded()) }
            ?: throw InvalidKeyIdException("Missing signed prekey $signedPreKeyId")

    override fun loadSignedPreKeys(): List<SignedPreKeyRecord> = properties.stringPropertyNames()
        .filter { it.startsWith("signed.") }.map { SignedPreKeyRecord(properties.getProperty(it).decoded()) }

    @Synchronized
    override fun storeSignedPreKey(signedPreKeyId: Int, record: SignedPreKeyRecord) {
        properties.setProperty("signed.$signedPreKeyId", record.serialize().encoded())
        persist()
    }

    override fun containsSignedPreKey(signedPreKeyId: Int): Boolean = properties.containsKey("signed.$signedPreKeyId")

    @Synchronized
    override fun removeSignedPreKey(signedPreKeyId: Int) {
        properties.remove("signed.$signedPreKeyId")
        persist()
    }

    override fun loadKyberPreKey(kyberPreKeyId: Int): KyberPreKeyRecord =
        properties.getProperty("kyber.$kyberPreKeyId")?.let { KyberPreKeyRecord(it.decoded()) }
            ?: throw InvalidKeyIdException("Missing Kyber prekey $kyberPreKeyId")

    override fun loadKyberPreKeys(): List<KyberPreKeyRecord> = properties.stringPropertyNames()
        .filter { it.startsWith("kyber.") }.map { KyberPreKeyRecord(properties.getProperty(it).decoded()) }

    @Synchronized
    override fun storeKyberPreKey(kyberPreKeyId: Int, record: KyberPreKeyRecord) {
        properties.setProperty("kyber.$kyberPreKeyId", record.serialize().encoded())
        persist()
    }

    override fun containsKyberPreKey(kyberPreKeyId: Int): Boolean = properties.containsKey("kyber.$kyberPreKeyId")

    @Synchronized
    override fun markKyberPreKeyUsed(kyberPreKeyId: Int, baseKey: Int, publicKey: ECPublicKey) {
        val key = "kyber.used.$kyberPreKeyId"
        val encoded = publicKey.serialize().encoded()
        val previous = properties.getProperty(key)
        if (previous != null && previous != encoded) throw ReusedBaseKeyException("Kyber prekey reused with a different base key")
        properties.setProperty(key, encoded)
        persist()
    }

    override fun loadSession(address: SignalProtocolAddress): SessionRecord =
        properties.getProperty("session.${address.key()}")?.let { SessionRecord(it.decoded()) } ?: SessionRecord()

    override fun loadExistingSessions(addresses: List<SignalProtocolAddress>): List<SessionRecord> =
        addresses.map {
            if (!containsSession(it)) throw NoSessionException("Missing session for $it")
            loadSession(it)
        }

    override fun getSubDeviceSessions(name: String): List<Int> = properties.stringPropertyNames()
        .filter { it.startsWith("session.") }
        .map { decoder.decode(it.removePrefix("session.")).toString(Charsets.UTF_8) }
        .filter { it.substringBeforeLast(':') == name }
        .map { it.substringAfterLast(':').toInt() }
        .filter { it != 1 }

    @Synchronized
    override fun storeSession(address: SignalProtocolAddress, record: SessionRecord) {
        properties.setProperty("session.${address.key()}", record.serialize().encoded())
        persist()
    }

    override fun containsSession(address: SignalProtocolAddress): Boolean = properties.containsKey("session.${address.key()}")

    @Synchronized
    override fun deleteSession(address: SignalProtocolAddress) {
        properties.remove("session.${address.key()}")
        persist()
    }

    @Synchronized
    override fun deleteAllSessions(name: String) {
        properties.stringPropertyNames().filter { key ->
            key.startsWith("session.") && decoder.decode(key.removePrefix("session."))
                .toString(Charsets.UTF_8).substringBeforeLast(':') == name
        }.forEach(properties::remove)
        persist()
    }

    @Synchronized
    override fun storeSenderKey(address: SignalProtocolAddress, distributionId: UUID, record: SenderKeyRecord) {
        properties.setProperty("sender.${address.key()}.$distributionId", record.serialize().encoded())
        persist()
    }

    override fun loadSenderKey(address: SignalProtocolAddress, distributionId: UUID): SenderKeyRecord? =
        properties.getProperty("sender.${address.key()}.$distributionId")?.let { SenderKeyRecord(it.decoded()) }

    @Synchronized
    private fun persist() {
        if (file == null) return
        val output = ByteArrayOutputStream()
        properties.setProperty("identity", identityPair.serialize().encoded())
        properties.setProperty("registration", registrationId.toString())
        properties.store(output, "MyChat Signal store")
        file.parentFile?.mkdirs()
        SignalStoreCipher.encrypt(file, output.toByteArray())
    }

    private fun SignalProtocolAddress.key(): String = encoder.encodeToString("$name:$deviceId".toByteArray())
    private fun ByteArray.encoded(): String = encoder.encodeToString(this)
    private fun String.decoded(): ByteArray = decoder.decode(this)
}

private object SignalStoreCipher {
    private const val alias = "mychat_signal_store"

    fun encrypt(file: File, plaintext: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        file.writeBytes(cipher.iv + cipher.doFinal(plaintext))
    }

    fun decrypt(file: File): ByteArray {
        val bytes = file.readBytes()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return cipher.doFinal(bytes.copyOfRange(12, bytes.size))
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }
}

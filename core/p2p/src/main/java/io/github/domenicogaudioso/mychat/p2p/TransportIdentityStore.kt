package io.github.domenicogaudioso.mychat.p2p

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyStore
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class TransportIdentityStore(private val context: Context) {
    fun getOrCreate(deviceId: String = UUID.randomUUID().toString()): TransportIdentity {
        val file = context.getFileStreamPath("transport_identity.json.enc")
        if (file.exists()) {
            val json = JSONObject(String(decrypt(file.readBytes()), Charsets.UTF_8))
            val factory = TransportCrypto.keyFactory()
            return TransportIdentity(
                json.getString("deviceId"),
                KeyPair(
                    factory.generatePublic(X509EncodedKeySpec(json.getString("public").decoded())),
                    factory.generatePrivate(PKCS8EncodedKeySpec(json.getString("private").decoded())),
                ),
            )
        }
        val identity = TransportIdentity.generate(deviceId)
        val json = JSONObject()
            .put("deviceId", deviceId)
            .put("public", identity.publicKey.encoded.encoded())
            .put("private", identity.keyPair.private.encoded.encoded())
        file.writeBytes(encrypt(json.toString().toByteArray()))
        return identity
    }

    private fun encrypt(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return cipher.iv + cipher.doFinal(plaintext)
    }

    private fun decrypt(bytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return cipher.doFinal(bytes.copyOfRange(12, bytes.size))
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    private fun ByteArray.encoded() = Base64.getEncoder().encodeToString(this)!!
    private fun String.decoded() = Base64.getDecoder().decode(this)!!

    private companion object {
        const val ALIAS = "mychat_transport_identity"
    }
}

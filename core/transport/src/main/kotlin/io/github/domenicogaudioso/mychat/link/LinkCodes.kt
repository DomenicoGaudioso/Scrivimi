package io.github.domenicogaudioso.mychat.link

import io.github.domenicogaudioso.mychat.p2p.SignedDescriptor
import io.github.domenicogaudioso.mychat.p2p.TransportCrypto
import io.github.domenicogaudioso.mychat.p2p.TransportIdentity
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Descrittore onion firmato in JSON, nello stesso formato delle schede contatto. */
object DescriptorJson {
    fun toJson(descriptor: SignedDescriptor): JSONObject = JSONObject()
        .put("onion", descriptor.onionAddress)
        .put("port", descriptor.virtualPort)
        .put("deviceId", descriptor.deviceId)
        .put("transportKey", b64(descriptor.publicKey.encoded))
        .put("publishedAt", descriptor.publishedAt.toString())
        .put("descriptorSignature", b64(descriptor.signature))

    fun fromJson(json: JSONObject): SignedDescriptor = SignedDescriptor(
        json.getString("onion"),
        json.optInt("port", 80),
        json.getString("deviceId"),
        TransportCrypto.keyFactory().generatePublic(X509EncodedKeySpec(unb64(json.getString("transportKey")))),
        Instant.parse(json.getString("publishedAt")),
        unb64(json.getString("descriptorSignature")),
    )

    fun sign(identity: TransportIdentity, onionAddress: String, virtualPort: Int = 80): SignedDescriptor {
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

    fun verify(descriptor: SignedDescriptor): Boolean = runCatching {
        TransportCrypto.signature().run {
            initVerify(descriptor.publicKey)
            update("${descriptor.onionAddress}\n${descriptor.deviceId}\n${descriptor.publishedAt}".toByteArray())
            verify(descriptor.signature)
        }
    }.getOrDefault(false)

    internal fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    internal fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)
}

/**
 * Offerta di collegamento mostrata dal computer come QR: contiene il suo descrittore
 * onion firmato e un segreto monouso che il telefono deve restituire per completare l'abbinamento.
 */
data class LinkOffer(
    val descriptor: SignedDescriptor,
    val secret: String,
    val computerName: String,
) {
    /** Codice breve da confrontare a vista tra telefono e computer. */
    val verificationCode: String
        get() = MessageDigest.getInstance("SHA-256")
            .digest(descriptor.publicKey.encoded + secret.toByteArray())
            .take(3)
            .joinToString("") { "%02d".format((it.toInt() and 0xFF) % 100) }
}

object LinkCodes {
    const val PREFIX = "chatbox-link:"

    fun newSecret(): String = ByteArray(24).also { SecureRandom().nextBytes(it) }
        .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

    fun isLinkCode(text: String): Boolean = text.trim().startsWith(PREFIX)

    fun encode(offer: LinkOffer): String {
        val json = DescriptorJson.toJson(offer.descriptor)
            .put("secret", offer.secret)
            .put("name", offer.computerName)
            .toString()
            .toByteArray()
        val compressed = ByteArrayOutputStream().use { output ->
            GZIPOutputStream(output).use { it.write(json) }
            output.toByteArray()
        }
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
    }

    fun decode(code: String): LinkOffer? = runCatching {
        val payload = code.trim().removePrefix(PREFIX)
        val bytes = GZIPInputStream(ByteArrayInputStream(Base64.getUrlDecoder().decode(payload))).use { it.readBytes() }
        val json = JSONObject(String(bytes, Charsets.UTF_8))
        val descriptor = DescriptorJson.fromJson(json)
        if (!DescriptorJson.verify(descriptor)) return null
        LinkOffer(descriptor, json.getString("secret"), json.optString("name", "Computer").take(60))
    }.getOrNull()
}

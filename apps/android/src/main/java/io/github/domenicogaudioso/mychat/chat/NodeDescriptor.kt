package io.github.domenicogaudioso.mychat.chat

import io.github.domenicogaudioso.mychat.p2p.SignedDescriptor
import io.github.domenicogaudioso.mychat.p2p.TransportCrypto
import org.json.JSONObject
import org.signal.libsignal.protocol.IdentityKey
import org.signal.libsignal.protocol.ecc.ECPublicKey
import org.signal.libsignal.protocol.kem.KEMPublicKey
import org.signal.libsignal.protocol.state.PreKeyBundle
import java.io.File
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Base64

data class ContactNode(
    val descriptor: SignedDescriptor,
    val preKeyBundle: PreKeyBundle?,
    val profile: String,
    val phone: String = "",
)

object NodeDescriptor {
    fun write(
        file: File,
        descriptor: SignedDescriptor,
        bundle: PreKeyBundle,
        profile: String,
        phone: String = "",
        includeKyber: Boolean = true,
    ) {
        val json = JSONObject()
            .put("profile", profile)
            .put("phone", phone)
            .put("onion", descriptor.onionAddress)
            .put("port", descriptor.virtualPort)
            .put("deviceId", descriptor.deviceId)
            .put("transportKey", descriptor.publicKey.encoded.encoded())
            .put("publishedAt", descriptor.publishedAt.toString())
            .put("descriptorSignature", descriptor.signature.encoded())
            .put("registrationId", bundle.registrationId)
            .put("signalDeviceId", bundle.deviceId)
            .put("preKeyId", bundle.preKeyId)
            .put("preKey", bundle.preKey!!.serialize().encoded())
            .put("signedPreKeyId", bundle.signedPreKeyId)
            .put("signedPreKey", bundle.signedPreKey.serialize().encoded())
            .put("signedPreKeySignature", bundle.signedPreKeySignature.encoded())
            .put("identityKey", bundle.identityKey.serialize().encoded())
        if (includeKyber && bundle.kyberPreKey != null) {
            json.put("kyberPreKeyId", bundle.kyberPreKeyId)
            json.put("kyberPreKey", bundle.kyberPreKey.serialize().encoded())
            json.put("kyberPreKeySignature", bundle.kyberPreKeySignature.encoded())
        }
        file.parentFile?.mkdirs()
        file.writeText(json.toString())
    }

    fun writeRouting(file: File, descriptor: SignedDescriptor, profile: String, phone: String = "") {
        val json = JSONObject()
            .put("profile", profile)
            .put("phone", phone)
            .put("onion", descriptor.onionAddress)
            .put("port", descriptor.virtualPort)
            .put("deviceId", descriptor.deviceId)
            .put("transportKey", descriptor.publicKey.encoded.encoded())
            .put("publishedAt", descriptor.publishedAt.toString())
            .put("descriptorSignature", descriptor.signature.encoded())
        file.parentFile?.mkdirs()
        file.writeText(json.toString())
    }

    fun verifyDescriptor(descriptor: SignedDescriptor): Boolean = runCatching {
        val signature = TransportCrypto.signature()
        signature.initVerify(descriptor.publicKey)
        signature.update(
            "${descriptor.onionAddress}\n${descriptor.deviceId}\n${descriptor.publishedAt}".toByteArray(),
        )
        signature.verify(descriptor.signature)
    }.getOrDefault(false)

    fun read(file: File): ContactNode {
        val json = JSONObject(file.readText())
        val publicKey = TransportCrypto.keyFactory().generatePublic(
            X509EncodedKeySpec(json.getString("transportKey").decoded()),
        )
        val descriptor = SignedDescriptor(
            json.getString("onion"),
            json.getInt("port"),
            json.getString("deviceId"),
            publicKey,
            Instant.parse(json.getString("publishedAt")),
            json.getString("descriptorSignature").decoded(),
        )
        val bundle = if (json.has("preKey") && json.has("kyberPreKey")) {
            PreKeyBundle(
                json.getInt("registrationId"),
                json.getInt("signalDeviceId"),
                json.getInt("preKeyId"),
                ECPublicKey(json.getString("preKey").decoded()),
                json.getInt("signedPreKeyId"),
                ECPublicKey(json.getString("signedPreKey").decoded()),
                json.getString("signedPreKeySignature").decoded(),
                IdentityKey(json.getString("identityKey").decoded()),
                json.getInt("kyberPreKeyId"),
                KEMPublicKey(json.getString("kyberPreKey").decoded()),
                json.getString("kyberPreKeySignature").decoded(),
            )
        } else {
            null
        }
        return ContactNode(descriptor, bundle, json.getString("profile"), json.optString("phone"))
    }

    fun compactJson(file: File): String {
        val source = JSONObject(file.readText())
        return JSONObject().apply {
            compactKeys.forEach { (longName, shortName) ->
                if (longName == "port" || longName == "signalDeviceId") return@forEach
                if (longName == "phone" && source.optString("phone").isBlank()) return@forEach
                if (source.has(longName)) put(shortName, source.get(longName))
            }
        }.toString()
    }

    fun expandCompactJson(text: String): String? = runCatching {
        val source = JSONObject(text)
        if (!source.has("p") || !source.has("o")) return null
        JSONObject().apply {
            compactKeys.forEach { (longName, shortName) ->
                if (source.has(shortName)) put(longName, source.get(shortName))
            }
            if (!has("port")) put("port", 80)
            if (!has("signalDeviceId")) put("signalDeviceId", 1)
            if (!has("phone")) put("phone", "")
        }.toString()
    }.getOrNull()

    private val compactKeys = linkedMapOf(
        "profile" to "p",
        "phone" to "h",
        "onion" to "o",
        "port" to "r",
        "deviceId" to "i",
        "transportKey" to "k",
        "publishedAt" to "t",
        "descriptorSignature" to "s",
        "registrationId" to "g",
        "signalDeviceId" to "d",
        "preKeyId" to "q",
        "preKey" to "e",
        "signedPreKeyId" to "q2",
        "signedPreKey" to "e2",
        "signedPreKeySignature" to "s2",
        "identityKey" to "ik",
        "kyberPreKeyId" to "q3",
        "kyberPreKey" to "e3",
        "kyberPreKeySignature" to "s3",
    )

    private fun ByteArray.encoded(): String = Base64.getEncoder().encodeToString(this)
    private fun String.decoded(): ByteArray = Base64.getDecoder().decode(this)
}

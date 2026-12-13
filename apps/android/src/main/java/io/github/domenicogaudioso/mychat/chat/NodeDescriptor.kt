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
    val preKeyBundle: PreKeyBundle,
    val profile: String,
    val phone: String = "",
)

object NodeDescriptor {
    fun write(file: File, descriptor: SignedDescriptor, bundle: PreKeyBundle, profile: String, phone: String = "") {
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
            .put("kyberPreKeyId", bundle.kyberPreKeyId)
            .put("kyberPreKey", bundle.kyberPreKey.serialize().encoded())
            .put("kyberPreKeySignature", bundle.kyberPreKeySignature.encoded())
        file.parentFile?.mkdirs()
        file.writeText(json.toString())
    }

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
        val bundle = PreKeyBundle(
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
        return ContactNode(descriptor, bundle, json.getString("profile"), json.optString("phone"))
    }

    private fun ByteArray.encoded(): String = Base64.getEncoder().encodeToString(this)
    private fun String.decoded(): ByteArray = Base64.getDecoder().decode(this)
}

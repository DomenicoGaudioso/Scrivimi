package io.github.domenicogaudioso.mychat.crypto

import android.content.Context
import org.signal.libsignal.protocol.ecc.ECKeyPair
import org.signal.libsignal.protocol.kem.KEMKeyPair
import org.signal.libsignal.protocol.kem.KEMKeyType
import org.signal.libsignal.protocol.state.KyberPreKeyRecord
import org.signal.libsignal.protocol.state.PreKeyBundle
import org.signal.libsignal.protocol.state.PreKeyRecord
import org.signal.libsignal.protocol.state.SignedPreKeyRecord

class IdentityService(
    private val context: Context,
    private val storeName: String,
) {
    fun createDeviceIdentity(): DeviceRegistration {
        val store = MyChatSignalStore.open(context, storeName)
        val identity = store.getIdentityKeyPair()
        val preKey = ECKeyPair.generate()
        val signedPreKey = ECKeyPair.generate()
        val kyberPreKey = KEMKeyPair.generate(KEMKeyType.KYBER_1024)
        val timestamp = System.currentTimeMillis()
        val signedSignature = identity.privateKey.calculateSignature(signedPreKey.publicKey.serialize())
        val kyberSignature = identity.privateKey.calculateSignature(kyberPreKey.publicKey.serialize())
        store.storePreKey(1, PreKeyRecord(1, preKey))
        store.storeSignedPreKey(1, SignedPreKeyRecord(1, timestamp, signedPreKey, signedSignature))
        store.storeKyberPreKey(1, KyberPreKeyRecord(1, timestamp, kyberPreKey, kyberSignature))
        return DeviceRegistration(
            store,
            PreKeyBundle(
                store.getLocalRegistrationId(),
                1,
                1,
                preKey.publicKey,
                1,
                signedPreKey.publicKey,
                signedSignature,
                identity.publicKey,
                1,
                kyberPreKey.publicKey,
                kyberSignature,
            ),
        )
    }

    fun openStore(): MyChatSignalStore = MyChatSignalStore.open(context, storeName)
}

data class DeviceRegistration(
    val store: MyChatSignalStore,
    val preKeyBundle: PreKeyBundle,
)

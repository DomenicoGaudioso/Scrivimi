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
    private val store: MyChatSignalStore by lazy { MyChatSignalStore.open(context, storeName) }

    fun createDeviceIdentity(): DeviceRegistration = DeviceRegistration(store, issuePreKeyBundle())

    fun issuePreKeyBundle(): PreKeyBundle {
        ensureSignedPreKey()
        val id = store.nextPreKeyId()
        val preKey = ECKeyPair.generate()
        val kyberPreKey = KEMKeyPair.generate(KEMKeyType.KYBER_1024)
        val timestamp = System.currentTimeMillis()
        val kyberSignature = store.getIdentityKeyPair().privateKey.calculateSignature(kyberPreKey.publicKey.serialize())
        store.storePreKey(id, PreKeyRecord(id, preKey))
        store.storeKyberPreKey(id, KyberPreKeyRecord(id, timestamp, kyberPreKey, kyberSignature))
        val signedPreKey = store.loadSignedPreKey(SIGNED_PRE_KEY_ID)
        return PreKeyBundle(
            store.getLocalRegistrationId(),
            1,
            id,
            preKey.publicKey,
            SIGNED_PRE_KEY_ID,
            signedPreKey.keyPair.publicKey,
            signedPreKey.signature,
            store.getIdentityKeyPair().publicKey,
            id,
            kyberPreKey.publicKey,
            kyberSignature,
        )
    }

    fun openStore(): MyChatSignalStore = store

    private fun ensureSignedPreKey() {
        if (store.containsSignedPreKey(SIGNED_PRE_KEY_ID)) return
        val signedPreKey = ECKeyPair.generate()
        val signature = store.getIdentityKeyPair().privateKey.calculateSignature(signedPreKey.publicKey.serialize())
        store.storeSignedPreKey(
            SIGNED_PRE_KEY_ID,
            SignedPreKeyRecord(SIGNED_PRE_KEY_ID, System.currentTimeMillis(), signedPreKey, signature),
        )
    }

    private companion object {
        const val SIGNED_PRE_KEY_ID = 1
    }
}

data class DeviceRegistration(
    val store: MyChatSignalStore,
    val preKeyBundle: PreKeyBundle,
)

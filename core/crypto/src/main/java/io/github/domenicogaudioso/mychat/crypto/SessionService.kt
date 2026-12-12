package io.github.domenicogaudioso.mychat.crypto

import org.signal.libsignal.protocol.SessionBuilder
import org.signal.libsignal.protocol.SessionCipher
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.message.CiphertextMessage
import org.signal.libsignal.protocol.message.PreKeySignalMessage
import org.signal.libsignal.protocol.message.SignalMessage
import org.signal.libsignal.protocol.state.PreKeyBundle

class SessionService(
    private val store: MyChatSignalStore,
    private val localAddress: SignalProtocolAddress,
) {
    fun processPreKeyBundle(remote: SignalProtocolAddress, bundle: PreKeyBundle) {
        SessionBuilder(store, remote, localAddress).process(bundle)
    }

    fun encrypt(recipient: SignalProtocolAddress, plaintext: ByteArray): CiphertextMessage =
        SessionCipher(store, localAddress, recipient).encrypt(plaintext)

    fun decrypt(sender: SignalProtocolAddress, ciphertext: ByteArray): ByteArray {
        val cipher = SessionCipher(store, localAddress, sender)
        val preKeyMessage = runCatching { PreKeySignalMessage(ciphertext) }.getOrNull()
        return if (preKeyMessage != null) cipher.decrypt(preKeyMessage)
        else cipher.decrypt(SignalMessage(ciphertext))
    }
}

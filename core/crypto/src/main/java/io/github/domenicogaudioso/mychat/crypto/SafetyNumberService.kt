package io.github.domenicogaudioso.mychat.crypto

import org.signal.libsignal.protocol.IdentityKey
import java.math.BigInteger
import java.security.MessageDigest

object SafetyNumberService {
    fun forDevices(a: IdentityKey, b: IdentityKey): String {
        val inputs = listOf(a.serialize(), b.serialize()).sortedBy { it.toHex() }
        val digest = MessageDigest.getInstance("SHA-512")
            .digest(inputs[0] + inputs[1])
        return (0 until 12).joinToString(" ") { index ->
            BigInteger(1, digest.copyOfRange(index * 5, index * 5 + 5))
                .mod(BigInteger.valueOf(100_000))
                .toString()
                .padStart(5, '0')
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}

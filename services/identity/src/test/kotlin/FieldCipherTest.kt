package io.github.domenicogaudioso.mychat.identity

import io.github.domenicogaudioso.mychat.identity.crypto.FieldCipher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class FieldCipherTest {
    @Test
    fun encryptionIsAuthenticatedAndNonDeterministic() {
        val cipher = FieldCipher(ByteArray(32) { 5 })

        val first = cipher.encrypt("+393331234567")
        val second = cipher.encrypt("+393331234567")

        assertNotEquals(first, second)
        assertEquals("+393331234567", cipher.decrypt(first))
        assertFailsWith<SecurityException> { cipher.decrypt(first.dropLast(4) + "AAAA") }
    }
}

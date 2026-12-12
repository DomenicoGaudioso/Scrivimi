package io.github.domenicogaudioso.mychat.crypto

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.signal.libsignal.protocol.IdentityKeyPair

@RunWith(AndroidJUnit4::class)
class SafetyNumberServiceTest {
    @Test
    fun safetyNumberIsStableOrderIndependentAndChangesWithIdentity() {
        val alice = IdentityKeyPair.generate().publicKey
        val bob = IdentityKeyPair.generate().publicKey
        val changedBob = IdentityKeyPair.generate().publicKey

        val first = SafetyNumberService.forDevices(alice, bob)
        assertEquals(first, SafetyNumberService.forDevices(bob, alice))
        assertNotEquals(first, SafetyNumberService.forDevices(alice, changedBob))
        assertTrue(first.matches(Regex("(?:[0-9]{5} ){11}[0-9]{5}")))
    }
}

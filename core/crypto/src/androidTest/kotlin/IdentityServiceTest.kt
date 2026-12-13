package io.github.domenicogaudioso.mychat.crypto

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.signal.libsignal.protocol.ReusedBaseKeyException
import org.signal.libsignal.protocol.ecc.ECKeyPair

@RunWith(AndroidJUnit4::class)
class IdentityServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun clearStore() {
        context.deleteFile("alice-identity.signal")
    }

    @Test
    fun identityAndPrivatePrekeysSurviveEncryptedStoreReopen() {
        val created = IdentityService(context, "alice-identity").createDeviceIdentity()
        val reopened = IdentityService(context, "alice-identity").openStore()

        assertEquals(created.store.getIdentityKeyPair().publicKey, reopened.getIdentityKeyPair().publicKey)
        assertTrue(reopened.containsSignedPreKey(1))
        assertTrue(reopened.containsKyberPreKey(1))
        val fileBytes = context.getFileStreamPath("alice-identity.signal").readBytes()
        assertFalse(fileBytes.containsBytes(created.store.getIdentityKeyPair().serialize()))
    }

    @Test
    fun registrationsIssueDistinctOneTimePrekeysAndKeepStableIdentity() {
        val first = IdentityService(context, "alice-identity").createDeviceIdentity()
        val second = IdentityService(context, "alice-identity").createDeviceIdentity()

        assertNotEquals(first.preKeyBundle.preKeyId, second.preKeyBundle.preKeyId)
        assertNotEquals(first.preKeyBundle.kyberPreKeyId, second.preKeyBundle.kyberPreKeyId)
        assertArrayEquals(first.preKeyBundle.signedPreKey.serialize(), second.preKeyBundle.signedPreKey.serialize())
        assertEquals(first.preKeyBundle.identityKey, second.preKeyBundle.identityKey)
    }

    @Test
    fun kyberPrekeyCannotBeReusedWithDifferentBaseKey() {
        val registration = IdentityService(context, "alice-identity").createDeviceIdentity()
        registration.store.markKyberPreKeyUsed(1, 1, ECKeyPair.generate().publicKey)

        assertThrows(ReusedBaseKeyException::class.java) {
            registration.store.markKyberPreKeyUsed(1, 1, ECKeyPair.generate().publicKey)
        }
    }

    private fun ByteArray.containsBytes(needle: ByteArray): Boolean {
        if (needle.size > size) return false
        return (0..size - needle.size).any { start -> needle.indices.all { this[start + it] == needle[it] } }
    }
}

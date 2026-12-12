package io.github.domenicogaudioso.mychat.storage

import android.content.Context
import android.security.keystore.KeyProperties
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.Base64

@RunWith(AndroidJUnit4::class)
class DatabaseKeyProviderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun clearKeyMaterial() {
        context.getSharedPreferences("mychat_database_key", Context.MODE_PRIVATE).edit().clear().commit()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keyStore.deleteEntry("mychat_database_wrapping_key")
    }

    @Test
    fun generatesRandomKeyAndReusesWrappedKeyAcrossProviderInstances() {
        val first = DatabaseKeyProvider(context).getOrCreate()
        val second = DatabaseKeyProvider(context).getOrCreate()

        assertEquals(32, first.size)
        assertTrue(first.contentEquals(second))
        val wrapped = context.getSharedPreferences("mychat_database_key", Context.MODE_PRIVATE)
            .getString("wrapped_key", null).orEmpty()
        assertTrue(wrapped.isNotBlank())
        assertFalse(wrapped.contains(Base64.getEncoder().encodeToString(first)))
    }
}

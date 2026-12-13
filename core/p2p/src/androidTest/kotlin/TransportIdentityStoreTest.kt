package io.github.domenicogaudioso.mychat.p2p

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TransportIdentityStoreTest {
    @Test
    fun generatedDeviceIdentityUsesPersistentUuid() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = TransportIdentityStore(context)

        val first = store.getOrCreate()
        val second = store.getOrCreate()

        UUID.fromString(first.deviceId)
        assertEquals(first.deviceId, second.deviceId)
    }
}

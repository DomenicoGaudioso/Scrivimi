package io.github.domenicogaudioso.mychat

import android.content.Intent
import io.github.domenicogaudioso.mychat.service.MyChatNetworkService
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NetworkStartupTest {
    @Test
    fun mainActivityStartsEmbeddedNetworkService() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val application = activity.application
        val started = shadowOf(application).nextStartedService

        assertEquals(
            Intent(activity, MyChatNetworkService::class.java).component,
            started.component,
        )
    }
}

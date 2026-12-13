package io.github.domenicogaudioso.mychat.p2p.tor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TorBootstrapTest {
    @Test
    fun connectedRelayIsNotReadyForOnionTraffic() {
        assertFalse(TorBootstrap.isReady("NOTICE BOOTSTRAP PROGRESS=10 TAG=conn_done SUMMARY=\"Connected to a relay\""))
    }

    @Test
    fun completedBootstrapIsReadyForOnionTraffic() {
        assertTrue(TorBootstrap.isReady("NOTICE BOOTSTRAP PROGRESS=100 TAG=done SUMMARY=\"Done\""))
    }
}

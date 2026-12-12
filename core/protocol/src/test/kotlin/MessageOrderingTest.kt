package io.github.domenicogaudioso.mychat.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageOrderingTest {
    @Test
    fun ordersByLamportThenSenderIdThenSequence() {
        val first = MessageMeta(lamport = 2, senderDeviceId = "a", senderSequence = 4)
        val laterLamport = first.copy(lamport = 3)
        val laterSender = first.copy(senderDeviceId = "b")
        val laterSequence = first.copy(senderSequence = 5)

        assertTrue(MessageOrdering.compare(first, laterLamport) < 0)
        assertTrue(MessageOrdering.compare(first, laterSender) < 0)
        assertTrue(MessageOrdering.compare(first, laterSequence) < 0)
        assertEquals(0, MessageOrdering.compare(first, first.copy()))
        assertEquals(0, MessageOrdering.compare(first, laterLamport) + MessageOrdering.compare(laterLamport, first))
    }
}

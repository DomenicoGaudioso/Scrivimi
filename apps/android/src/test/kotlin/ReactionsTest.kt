package io.github.domenicogaudioso.mychat.chat

import io.github.domenicogaudioso.mychat.storage.entity.MessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionsTest {
    private var seq = 0L

    private fun reaction(target: String, sender: String, emoji: String, time: Long) = MessageEntity(
        localId = ++seq,
        conversationId = "c",
        messageId = "r$seq",
        senderDeviceId = sender,
        senderSequence = seq,
        lamport = seq,
        declaredTimestamp = time,
        contentType = "REACTION",
        body = emoji,
        ciphertext = ByteArray(0),
        replyToId = target,
    )

    @Test
    fun countsOnlyTheLatestReactionOfEachPerson() {
        val rows = listOf(
            reaction("m1", "me", "👍", 1),
            reaction("m1", "me", "❤️", 2), // ho cambiato idea
            reaction("m1", "anna", "❤️", 3),
            reaction("m1", "luca", "😂", 4),
        )
        val result = aggregateReactions(rows, "me").getValue("m1")
        assertEquals(listOf(Reaction("❤️", 2, true), Reaction("😂", 1, false)), result)
    }

    @Test
    fun emptyEmojiRemovesTheReaction() {
        val rows = listOf(reaction("m1", "anna", "👍", 1), reaction("m1", "anna", "", 2))
        assertTrue(aggregateReactions(rows, "me").isEmpty())
    }

    @Test
    fun ignoresOtherMessageTypes() {
        val text = reaction("m1", "anna", "ciao", 1).copy(contentType = "TEXT")
        assertTrue(aggregateReactions(listOf(text), "me").isEmpty())
    }
}

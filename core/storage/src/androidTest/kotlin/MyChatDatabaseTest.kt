package io.github.domenicogaudioso.mychat.storage

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.domenicogaudioso.mychat.storage.entity.AccountEntity
import io.github.domenicogaudioso.mychat.storage.entity.AttachmentEntity
import io.github.domenicogaudioso.mychat.storage.entity.ConversationEntity
import io.github.domenicogaudioso.mychat.storage.entity.GroupOperationEntity
import io.github.domenicogaudioso.mychat.storage.entity.MessageEntity
import io.github.domenicogaudioso.mychat.storage.entity.OutboxEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MyChatDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "mychat-instrumentation-test"
    private val keyProvider = object : DatabaseKeyProvider(context) {
        override fun getOrCreate(): ByteArray = ByteArray(32) { 6 }
    }
    private var database: MyChatDatabase? = null

    @Before
    fun deleteOldDatabase() {
        context.deleteDatabase(databaseName)
    }

    @After
    fun closeDatabase() {
        database?.close()
        context.deleteDatabase(databaseName)
    }

    private fun open(): MyChatDatabase = MyChatDatabase.create(context, keyProvider, databaseName).also { database = it }

    private fun conversation(id: String) = ConversationEntity(id, "DIRECT", "Alice", 1_800_000_000)

    private fun message(conversationId: String, messageId: String, sequence: Long = 1) = MessageEntity(
        conversationId = conversationId,
        messageId = messageId,
        senderDeviceId = "sender-device",
        senderSequence = sequence,
        lamport = sequence,
        declaredTimestamp = 1_800_000_000,
        contentType = "TEXT",
        body = "messaggio segreto",
        ciphertext = byteArrayOf(1, 2, 3),
    )

    @Test
    fun messageAndOutboxSurviveDatabaseReopen(): Unit = runBlocking {
        val conversationId = UUID.randomUUID().toString()
        val messageId = UUID.randomUUID().toString()
        val first = open()
        first.conversationDao().insert(conversation(conversationId))
        first.messageDao().insert(message(conversationId, messageId))
        first.outboxDao().insert(
            OutboxEntity(
                conversationId = conversationId,
                messageId = messageId,
                recipientDeviceId = "recipient-device",
                envelope = byteArrayOf(4, 5, 6),
                state = "PENDING",
                attempts = 2,
                nextAttemptAt = 123,
                createdAt = 1_800_000_000,
            ),
        )
        first.close()

        val reopened = open()
        assertEquals("messaggio segreto", reopened.messageDao().find(conversationId, messageId)?.body)
        val outbox = reopened.outboxDao().pendingForRecipient("recipient-device").single()
        assertEquals(2, outbox.attempts)
        assertEquals("PENDING", outbox.state)
    }

    @Test
    fun duplicateConversationAndMessageIdIsRejected(): Unit = runBlocking {
        val db = open()
        val conversationId = UUID.randomUUID().toString()
        val messageId = UUID.randomUUID().toString()
        db.conversationDao().insert(conversation(conversationId))

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking {
                db.messageDao().insert(message(conversationId, messageId))
                db.messageDao().insert(message(conversationId, messageId, sequence = 2))
            }
        }
    }

    @Test
    fun duplicateSenderSequenceIsToleratedForLegacyPeers(): Unit = runBlocking {
        val db = open()
        val conversationId = UUID.randomUUID().toString()
        db.conversationDao().insert(conversation(conversationId))

        val first = UUID.randomUUID().toString()
        val second = UUID.randomUUID().toString()
        db.messageDao().insert(message(conversationId, first))
        db.messageDao().insert(message(conversationId, second))

        assertNotNull(db.messageDao().find(conversationId, first))
        assertNotNull(db.messageDao().find(conversationId, second))
    }

    @Test
    fun attachmentAndGroupOperationArePersisted(): Unit = runBlocking {
        val db = open()
        val conversationId = UUID.randomUUID().toString()
        val messageId = UUID.randomUUID().toString()
        db.conversationDao().insert(conversation(conversationId))
        db.messageDao().insert(message(conversationId, messageId))
        db.attachmentDao().insert(
            AttachmentEntity(
                UUID.randomUUID().toString(),
                conversationId,
                messageId,
                "encrypted/path",
                ByteArray(32) { 1 },
                1024,
                false,
            ),
        )
        db.groupOperationDao().insert(
            GroupOperationEntity(
                UUID.randomUUID().toString(),
                conversationId,
                "INVITE",
                byteArrayOf(7),
                byteArrayOf(8),
                1,
            ),
        )

        assertNotNull(db.attachmentDao().forMessage(messageId).single())
        assertEquals("INVITE", db.groupOperationDao().forGroup(conversationId).single().operationType)
    }

    @Test
    fun databaseFileDoesNotContainKnownPlaintextMessage(): Unit = runBlocking {
        val db = open()
        val conversationId = UUID.randomUUID().toString()
        val secret = "RICORDO_SEGRETO_MOLTO_UNIVOCO"
        db.conversationDao().insert(conversation(conversationId))
        db.messageDao().insert(message(conversationId, UUID.randomUUID().toString()).copy(body = secret))
        db.close()

        val bytes = context.getDatabasePath(databaseName).readBytes()
        assertFalse(bytes.containsText(secret))
    }

    private fun ByteArray.containsText(value: String): Boolean {
        val needle = value.toByteArray()
        if (needle.size > size) return false
        return (0..size - needle.size).any { start -> needle.indices.all { this[start + it] == needle[it] } }
    }
}

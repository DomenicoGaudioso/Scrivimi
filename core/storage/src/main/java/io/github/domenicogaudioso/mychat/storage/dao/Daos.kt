package io.github.domenicogaudioso.mychat.storage.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.domenicogaudioso.mychat.storage.entity.AccountEntity
import io.github.domenicogaudioso.mychat.storage.entity.AttachmentEntity
import io.github.domenicogaudioso.mychat.storage.entity.ContactEntity
import io.github.domenicogaudioso.mychat.storage.entity.ConversationEntity
import io.github.domenicogaudioso.mychat.storage.entity.GroupOperationEntity
import io.github.domenicogaudioso.mychat.storage.entity.MessageEntity
import io.github.domenicogaudioso.mychat.storage.entity.OutboxEntity

@Dao
interface AccountDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: AccountEntity)

    @Query("SELECT * FROM accounts WHERE accountId = :accountId")
    suspend fun find(accountId: String): AccountEntity?
}

@Dao
interface ContactDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(contact: ContactEntity)

    @Query("SELECT * FROM contacts WHERE contactId = :contactId")
    suspend fun find(contactId: String): ContactEntity?
}

@Dao
interface ConversationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(conversation: ConversationEntity)

    @Query("SELECT * FROM conversations WHERE conversationId = :conversationId")
    suspend fun find(conversationId: String): ConversationEntity?
}

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(message: MessageEntity): Long

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId AND messageId = :messageId")
    suspend fun find(conversationId: String, messageId: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY lamport, senderDeviceId, senderSequence")
    suspend fun forConversation(conversationId: String): List<MessageEntity>

    @Query("SELECT MAX(senderSequence) FROM messages WHERE senderDeviceId = :deviceId")
    suspend fun maxSequenceForDevice(deviceId: String): Long?

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND messageId = :messageId")
    suspend fun delete(conversationId: String, messageId: String)
}

@Dao
interface AttachmentDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(attachment: AttachmentEntity)

    @Query("SELECT * FROM attachments WHERE messageId = :messageId")
    suspend fun forMessage(messageId: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE conversationId = :conversationId AND complete = 1")
    suspend fun forConversation(conversationId: String): List<AttachmentEntity>

    @Query("DELETE FROM attachments WHERE messageId = :messageId")
    suspend fun deleteForMessage(messageId: String)
}

@Dao
interface OutboxDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(outbox: OutboxEntity): Long

    @Query("SELECT * FROM outbox WHERE recipientDeviceId = :recipientDeviceId AND state = 'PENDING' ORDER BY createdAt")
    suspend fun pendingForRecipient(recipientDeviceId: String): List<OutboxEntity>

    @Query("SELECT * FROM outbox WHERE state = 'PENDING' ORDER BY createdAt")
    suspend fun allPending(): List<OutboxEntity>

    @Query("UPDATE outbox SET state = :state WHERE id = :id")
    suspend fun updateState(id: Long, state: String)

    @Query("UPDATE outbox SET attempts = attempts + 1 WHERE id = :id")
    suspend fun incrementAttempts(id: Long)

    @Query("DELETE FROM outbox WHERE messageId = :messageId")
    suspend fun deleteForMessage(messageId: String)
}

@Dao
interface GroupOperationDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(operation: GroupOperationEntity)

    @Query("SELECT * FROM group_operations WHERE groupId = :groupId ORDER BY lamport")
    suspend fun forGroup(groupId: String): List<GroupOperationEntity>
}

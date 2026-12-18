package io.github.domenicogaudioso.mychat.storage.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val accountId: String,
    val username: String,
    val displayName: String,
    val createdAt: Long,
)

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey val contactId: String,
    val accountId: String,
    val username: String,
    val displayName: String,
    val blocked: Boolean = false,
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val conversationId: String,
    val kind: String,
    val title: String,
    val createdAt: Long,
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["conversationId", "messageId"], unique = true),
        Index(value = ["conversationId", "senderDeviceId", "senderSequence"], unique = false),
    ],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val conversationId: String,
    val messageId: String,
    val senderDeviceId: String,
    val senderSequence: Long,
    val lamport: Long,
    val declaredTimestamp: Long,
    val contentType: String,
    val body: String?,
    val ciphertext: ByteArray,
    /** Risposta a un altro messaggio: suo id, mittente e anteprima del testo. */
    val replyToId: String? = null,
    val replyToSender: String? = null,
    val replyPreview: String? = null,
)

@Entity(tableName = "attachments")
data class AttachmentEntity(
    @PrimaryKey val fileId: String,
    val conversationId: String,
    val messageId: String,
    val encryptedPath: String,
    val sha256: ByteArray,
    val encryptedSize: Long,
    val complete: Boolean,
)

@Entity(
    tableName = "outbox",
    indices = [Index(value = ["conversationId", "messageId", "recipientDeviceId"], unique = true)],
)
data class OutboxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val messageId: String,
    val recipientDeviceId: String,
    val envelope: ByteArray,
    val state: String,
    val attempts: Int,
    val nextAttemptAt: Long,
    val createdAt: Long,
)

@Entity(tableName = "group_operations")
data class GroupOperationEntity(
    @PrimaryKey val operationId: String,
    val groupId: String,
    val operationType: String,
    val payload: ByteArray,
    val ownerSignature: ByteArray,
    val lamport: Long,
)

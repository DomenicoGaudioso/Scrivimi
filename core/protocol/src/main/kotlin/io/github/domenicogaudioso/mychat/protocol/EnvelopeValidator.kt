package io.github.domenicogaudioso.mychat.protocol

import com.google.protobuf.InvalidProtocolBufferException
import io.github.domenicogaudioso.mychat.protocol.proto.ContentType
import io.github.domenicogaudioso.mychat.protocol.proto.Envelope
import java.util.UUID

class ProtocolException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class ValidatedEnvelope(val envelope: Envelope) {
    val id: String get() = envelope.id
    val conversationId: String get() = envelope.conversationId
    val senderDeviceId: String get() = envelope.senderDeviceId
    val senderSequence: Long get() = envelope.senderSequence
    val lamport: Long get() = envelope.lamport
    val contentType: ContentType get() = envelope.contentType
}

class EnvelopeValidator(
    private val maxEnvelopeBytes: Int = 32 * 1024 * 1024,
    private val duplicateHistorySize: Int = 10_000,
) {
    private val seenIds = object : LinkedHashMap<String, Boolean>(duplicateHistorySize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>): Boolean =
            size > duplicateHistorySize
    }

    @Synchronized
    fun validate(bytes: ByteArray): ValidatedEnvelope {
        if (bytes.size > maxEnvelopeBytes) throw ProtocolException("Envelope exceeds size limit")
        val envelope = try {
            Envelope.parseFrom(bytes)
        } catch (error: InvalidProtocolBufferException) {
            throw ProtocolException("Malformed envelope", error)
        }
        if (envelope.version != 1) throw ProtocolException("Unsupported protocol version")
        val messageId = uuid(envelope.id, "message")
        if (messageId.version() != 4 || messageId.variant() != 2) throw ProtocolException("Message ID must be UUIDv4")
        uuid(envelope.conversationId, "conversation")
        uuid(envelope.senderDeviceId, "sender device")
        if (envelope.senderSequence <= 0) throw ProtocolException("Sender sequence must be positive")
        if (envelope.lamport < 0) throw ProtocolException("Lamport counter cannot be negative")
        if (envelope.declaredTimestamp < 0) throw ProtocolException("Declared timestamp cannot be negative")
        if (envelope.contentType == ContentType.UNKNOWN || envelope.contentType == ContentType.UNRECOGNIZED) {
            throw ProtocolException("Unknown required content type")
        }
        if (envelope.ciphertext.isEmpty) throw ProtocolException("Ciphertext is empty")
        if (envelope.hasAttachment()) {
            val attachment = envelope.attachment
            uuid(attachment.fileId, "attachment")
            if (attachment.sha256.size() != 32 || attachment.chunkCount <= 0) {
                throw ProtocolException("Invalid attachment reference")
            }
        }
        if (seenIds.put(envelope.id, true) != null) throw ProtocolException("Duplicate message ID")
        return ValidatedEnvelope(envelope)
    }

    private fun uuid(value: String, field: String): UUID = try {
        UUID.fromString(value)
    } catch (error: IllegalArgumentException) {
        throw ProtocolException("Invalid $field UUID", error)
    }
}

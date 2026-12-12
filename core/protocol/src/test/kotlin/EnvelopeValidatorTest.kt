package io.github.domenicogaudioso.mychat.protocol

import com.google.protobuf.ByteString
import io.github.domenicogaudioso.mychat.protocol.proto.ContentType
import io.github.domenicogaudioso.mychat.protocol.proto.Envelope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.UUID

class EnvelopeValidatorTest {
    private val id = UUID.randomUUID()
    private val conversationId = UUID.randomUUID().toString()
    private val senderId = UUID.randomUUID().toString()

    private fun envelope(): Envelope = Envelope.newBuilder()
        .setVersion(1)
        .setId(id.toString())
        .setConversationId(conversationId)
        .setSenderDeviceId(senderId)
        .setSenderSequence(1)
        .setLamport(1)
        .setDeclaredTimestamp(1_800_000_000)
        .setContentType(ContentType.TEXT)
        .setCiphertext(ByteString.copyFrom(byteArrayOf(1, 2, 3)))
        .build()

    @Test
    fun acceptsValidV1Envelope() {
        val result = EnvelopeValidator().validate(envelope().toByteArray())
        assertEquals(id.toString(), result.id)
        assertEquals(conversationId, result.conversationId)
        assertEquals(1L, result.senderSequence)
    }

    @Test
    fun rejectsUnknownVersion() {
        val bytes = envelope().toBuilder().setVersion(2).build().toByteArray()
        assertThrows(ProtocolException::class.java) { EnvelopeValidator().validate(bytes) }
    }

    @Test
    fun rejectsInvalidUuid() {
        val bytes = envelope().toBuilder().setId("not-a-uuid").build().toByteArray()
        assertThrows(ProtocolException::class.java) { EnvelopeValidator().validate(bytes) }
    }

    @Test
    fun rejectsNonV4MessageUuid() {
        val bytes = envelope().toBuilder().setId("00000000-0000-1000-8000-000000000000").build().toByteArray()
        assertThrows(ProtocolException::class.java) { EnvelopeValidator().validate(bytes) }
    }

    @Test
    fun rejectsOversizedEnvelopeBeforeParsing() {
        assertThrows(ProtocolException::class.java) { EnvelopeValidator().validate(ByteArray(1_048_577)) }
    }

    @Test
    fun rejectsZeroAndNegativeSenderSequence() {
        listOf(0L, -1L).forEach { sequence ->
            val bytes = envelope().toBuilder().setSenderSequence(sequence).build().toByteArray()
            assertThrows(ProtocolException::class.java) { EnvelopeValidator().validate(bytes) }
        }
    }

    @Test
    fun rejectsDuplicateMessageId() {
        val validator = EnvelopeValidator()
        val bytes = envelope().toByteArray()
        validator.validate(bytes)
        assertThrows(ProtocolException::class.java) { validator.validate(bytes) }
    }

    @Test
    fun rejectsUnknownRequiredContentType() {
        val bytes = envelope().toBuilder().setContentTypeValue(99).build().toByteArray()
        assertThrows(ProtocolException::class.java) { EnvelopeValidator().validate(bytes) }
    }

    @Test
    fun rejectsEmptyCiphertext() {
        val bytes = envelope().toBuilder().setCiphertext(ByteString.EMPTY).build().toByteArray()
        assertThrows(ProtocolException::class.java) { EnvelopeValidator().validate(bytes) }
    }
}

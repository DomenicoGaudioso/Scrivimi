package io.github.domenicogaudioso.mychat.protocol

import com.google.protobuf.ByteString
import com.google.protobuf.CodedOutputStream
import io.github.domenicogaudioso.mychat.protocol.proto.ContentType
import io.github.domenicogaudioso.mychat.protocol.proto.Envelope
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.UUID

class ProtoCompatibilityTest {
    @Test
    fun unknownOptionalFieldsSurviveParseAndSerialize() {
        val known = Envelope.newBuilder()
            .setVersion(1)
            .setId(UUID.randomUUID().toString())
            .setConversationId(UUID.randomUUID().toString())
            .setSenderDeviceId(UUID.randomUUID().toString())
            .setSenderSequence(1)
            .setLamport(1)
            .setDeclaredTimestamp(1_800_000_000)
            .setContentType(ContentType.TEXT)
            .setCiphertext(ByteString.copyFromUtf8("encrypted"))
            .build()
            .toByteArray()
        val unknown = ByteArrayOutputStream().also { output ->
            val coded = CodedOutputStream.newInstance(output)
            coded.writeInt32(100, 123)
            coded.flush()
        }.toByteArray()

        val validated = EnvelopeValidator().validate(known + unknown)

        assertTrue(validated.envelope.toByteArray().endsWith(unknown))
    }

    private fun ByteArray.endsWith(suffix: ByteArray): Boolean =
        size >= suffix.size && suffix.indices.all { this[size - suffix.size + it] == suffix[it] }
}

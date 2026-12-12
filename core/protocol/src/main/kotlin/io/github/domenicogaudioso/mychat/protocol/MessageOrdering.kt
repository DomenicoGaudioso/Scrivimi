package io.github.domenicogaudioso.mychat.protocol

data class MessageMeta(
    val lamport: Long,
    val senderDeviceId: String,
    val senderSequence: Long,
)

object MessageOrdering {
    fun compare(a: MessageMeta, b: MessageMeta): Int =
        compareValuesBy(a, b, MessageMeta::lamport, MessageMeta::senderDeviceId, MessageMeta::senderSequence)
}

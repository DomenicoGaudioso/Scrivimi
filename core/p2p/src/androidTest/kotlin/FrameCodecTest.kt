package io.github.domenicogaudioso.mychat.p2p

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class FrameCodecTest {
    @Test
    fun writesLengthPrefixedBinaryFrame() {
        val output = ByteArrayOutputStream()
        val payload = byteArrayOf(0, 1, 2, -1)
        FrameCodec(maxFrameBytes = 16).write(output, payload)

        val encoded = output.toByteArray()
        assertArrayEquals(byteArrayOf(0, 0, 0, 4, 0, 1, 2, -1), encoded)
        assertArrayEquals(payload, FrameCodec(16).read(encoded.inputStream()))
    }

    @Test
    fun rejectsOversizedOutgoingAndIncomingFrames() {
        val codec = FrameCodec(maxFrameBytes = 4)
        assertThrows(FrameException::class.java) { codec.write(ByteArrayOutputStream(), ByteArray(5)) }
        val oversized = ByteArrayInputStream(byteArrayOf(0, 0, 0, 5, 1, 2, 3, 4, 5))
        assertThrows(FrameException::class.java) { codec.read(oversized) }
    }

    @Test
    fun rejectsTruncatedPayload() {
        val truncated = ByteArrayInputStream(byteArrayOf(0, 0, 0, 4, 1, 2))
        assertThrows(FrameException::class.java) { FrameCodec(16).read(truncated) }
    }

    @Test
    fun socketReadTimeoutIsPropagatedCleanly() {
        ServerSocket(0).use { server ->
            val client = Socket(server.inetAddress, server.localPort)
            val accepted = thread {
                server.accept().use { socket -> Thread.sleep(300) }
            }
            client.soTimeout = 30
            try {
                assertThrows(SocketTimeoutException::class.java) { FrameCodec(16).read(client.getInputStream()) }
            } finally {
                client.close()
                accepted.join()
            }
        }
    }
}

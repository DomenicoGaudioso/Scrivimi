package io.github.domenicogaudioso.mychat.p2p

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream

class FrameException(message: String, cause: Throwable? = null) : Exception(message, cause)

class FrameCodec(private val maxFrameBytes: Int = 34 * 1024 * 1024) {
    @Synchronized
    fun write(output: OutputStream, frame: ByteArray) {
        if (frame.size > maxFrameBytes) throw FrameException("Frame exceeds size limit")
        val data = if (output is DataOutputStream) output else DataOutputStream(output)
        data.writeInt(frame.size)
        data.write(frame)
        data.flush()
    }

    fun read(input: InputStream): ByteArray {
        val data = if (input is DataInputStream) input else DataInputStream(input)
        val size = try {
            data.readInt()
        } catch (error: EOFException) {
            throw FrameException("Truncated frame header", error)
        }
        if (size < 0 || size > maxFrameBytes) throw FrameException("Invalid frame size")
        val frame = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val count = data.read(frame, offset, size - offset)
            if (count < 0) throw FrameException("Truncated frame payload")
            offset += count
        }
        return frame
    }
}

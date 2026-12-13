package io.github.domenicogaudioso.mychat.chat

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.domenicogaudioso.mychat.storage.entity.AttachmentEntity
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

const val MAX_MEDIA_BYTES = 24 * 1024 * 1024

data class PickedMedia(val bytes: ByteArray, val mimeType: String, val fileName: String) {
    val kind: String
        get() = when {
            mimeType.startsWith("video/") -> "VIDEO"
            mimeType.startsWith("image/") -> "IMAGE"
            else -> "DOCUMENT"
        }
}

fun readPickedMedia(context: Context, uri: Uri): PickedMedia {
    val resolver = context.contentResolver
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: "media"
    val bytes = resolver.openInputStream(uri)?.use { input ->
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            check(total <= MAX_MEDIA_BYTES) { "Il file supera il limite di 24 MB" }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: error("Impossibile leggere il file scelto")
    return PickedMedia(bytes, resolver.getType(uri) ?: "application/octet-stream", name)
}

class MediaVault(private val context: Context) {
    private val directory = File(context.filesDir, "media").apply { mkdirs() }

    fun store(messageId: String, bytes: ByteArray): AttachmentEntity {
        val file = File(directory, "$messageId.enc")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.iv + cipher.doFinal(bytes)
        file.writeBytes(encrypted)
        return AttachmentEntity(
            fileId = messageId,
            conversationId = "",
            messageId = messageId,
            encryptedPath = file.absolutePath,
            sha256 = MessageDigest.getInstance("SHA-256").digest(bytes),
            encryptedSize = encrypted.size.toLong(),
            complete = true,
        )
    }

    fun read(encryptedPath: String): ByteArray? = runCatching {
        val bytes = File(encryptedPath).readBytes()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        cipher.doFinal(bytes.copyOfRange(12, bytes.size))
    }.getOrNull()

    fun temporaryFile(messageId: String, encryptedPath: String, extension: String): File? {
        val bytes = read(encryptedPath) ?: return null
        val safeExtension = extension.filter { it.isLetterOrDigit() }.take(8).ifEmpty { "media" }
        return File(context.cacheDir, "preview-$messageId.$safeExtension").apply { writeBytes(bytes) }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val ALIAS = "mychat_media_vault"
    }
}
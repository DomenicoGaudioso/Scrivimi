package io.github.domenicogaudioso.mychat.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.min

/** Una foto profilo cifrata sul telefono: la propria, o quella di un contatto ([fileName] diverso). */
class ProfilePhotoStore(private val context: Context, fileName: String = "profile_avatar.enc") {
    private val file = File(context.filesDir, fileName)

    fun read(): ByteArray? = runCatching {
        if (!file.exists()) return null
        val bytes = file.readBytes()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        cipher.doFinal(bytes.copyOfRange(12, bytes.size))
    }.getOrNull()

    fun delete() {
        file.delete()
    }

    fun write(bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        file.writeBytes(cipher.iv + cipher.doFinal(bytes))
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
        const val ALIAS = "mychat_profile_photo"
    }
}

fun loadProfilePhoto(context: Context, uri: Uri): ByteArray {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val largest = maxOf(info.size.width, info.size.height)
        if (largest > 640) {
            val scale = 640f / largest
            decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
        }
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val side = min(decoded.width, decoded.height)
    val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
    if (square !== decoded) decoded.recycle()
    var quality = 84
    var bytes: ByteArray
    do {
        bytes = ByteArrayOutputStream().use { output ->
            square.compress(Bitmap.CompressFormat.JPEG, quality, output)
            output.toByteArray()
        }
        quality -= 12
    } while (bytes.size > 360_000 && quality >= 48)
    square.recycle()
    check(bytes.size <= 400_000) { "La foto scelta è troppo grande" }
    return bytes
}
/** Versione piccola (256 px) della foto da inviare ai contatti: pochi KB, arriva anche via Tor. */
fun shrinkAvatar(bytes: ByteArray, side: Int = 256): ByteArray {
    val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?: error("Foto profilo non leggibile")
    val scaled = if (decoded.width > side || decoded.height > side) {
        Bitmap.createScaledBitmap(decoded, side, side * decoded.height / decoded.width.coerceAtLeast(1), true)
    } else {
        decoded
    }
    return ByteArrayOutputStream().use { output ->
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, output)
        output.toByteArray()
    }.also {
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
    }
}

/** true se [bytes] è un'immagine valida e di dimensione ragionevole per una foto profilo ricevuta. */
fun isAcceptableAvatar(bytes: ByteArray): Boolean {
    if (bytes.isEmpty() || bytes.size > 300_000) return false
    val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    return options.outWidth in 1..2048 && options.outHeight in 1..2048
}

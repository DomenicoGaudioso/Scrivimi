package io.github.domenicogaudioso.mychat.chat

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ScheduledMessage(val id: String, val contactId: String, val text: String, val atMillis: Long)
data class BotRule(val id: String, val contactId: String, val keyword: String, val reply: String)

class AutomationStore(private val context: Context) {
    private val scheduleFile = File(context.filesDir, "scheduled.enc")
    private val botsFile = File(context.filesDir, "bots.enc")

    fun schedules(): MutableList<ScheduledMessage> = read(scheduleFile).let { JSONArray(it) }
        .let { array ->
            MutableList(array.length()) { index ->
                array.getJSONObject(index).let {
                    ScheduledMessage(it.getString("id"), it.getString("contactId"), it.getString("text"), it.getLong("at"))
                }
            }
        }

    fun saveSchedules(items: List<ScheduledMessage>) {
        write(scheduleFile, JSONArray().apply {
            items.forEach {
                put(JSONObject().put("id", it.id).put("contactId", it.contactId).put("text", it.text).put("at", it.atMillis))
            }
        }.toString())
    }

    fun rules(): MutableList<BotRule> = read(botsFile).let { JSONArray(it) }
        .let { array ->
            MutableList(array.length()) { index ->
                array.getJSONObject(index).let {
                    BotRule(it.getString("id"), it.getString("contactId"), it.getString("keyword"), it.getString("reply"))
                }
            }
        }

    fun saveRules(items: List<BotRule>) {
        write(botsFile, JSONArray().apply {
            items.forEach {
                put(JSONObject().put("id", it.id).put("contactId", it.contactId).put("keyword", it.keyword).put("reply", it.reply))
            }
        }.toString())
    }

    private fun read(file: File): String {
        if (!file.exists()) return "[]"
        return runCatching {
            val bytes = file.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
        }.getOrDefault("[]")
    }

    private fun write(file: File, plaintext: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        file.writeBytes(cipher.iv + cipher.doFinal(plaintext.toByteArray()))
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
        const val ALIAS = "mychat_automation"
    }
}

fun newAutomationId(): String = UUID.randomUUID().toString()
package io.github.domenicogaudioso.mychat.chat

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ApiTokenStore(private val context: Context) {
    private val file = File(context.filesDir, "api_token.enc")

    fun getOrCreate(): String {
        if (file.exists()) {
            runCatching {
                val bytes = file.readBytes()
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
                return String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
            }
        }
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val token = bytes.joinToString("") { "%02x".format(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        file.writeBytes(cipher.iv + cipher.doFinal(token.toByteArray()))
        return token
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
        const val ALIAS = "mychat_api_token"
    }
}

class LocalApiServer(private val token: String) {
    private val pool = Executors.newCachedThreadPool()
    private var socket: ServerSocket? = null

    fun start() {
        runCatching {
            val server = ServerSocket(PORT, 20, InetAddress.getByName("127.0.0.1"))
            socket = server
            Thread({
                while (!server.isClosed) {
                    val client = runCatching { server.accept() }.getOrNull() ?: break
                    pool.execute { runCatching { serve(client) } }
                }
            }, "scrivimi-api").apply { isDaemon = true }.start()
        }.onFailure { NodeRuntime.reportApiError(it) }
    }

    private fun serve(client: java.net.Socket) {
        client.use { connection ->
            connection.soTimeout = 10_000
            val input = connection.getInputStream().bufferedReader()
            val output = connection.getOutputStream()
            val requestLine = input.readLine() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return http(output, 400, JSONObject().put("error", "bad_request"))
            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = input.readLine() ?: break
                if (line.isEmpty()) break
                line.split(':', limit = 2).takeIf { it.size == 2 }?.let {
                    headers[it[0].trim().lowercase()] = it[1].trim()
                }
            }
            if (!MessageDigest.isEqual(
                    token.toByteArray(),
                    headers["x-scrivimi-token"].orEmpty().toByteArray(),
                )
            ) {
                http(output, 401, JSONObject().put("error", "unauthorized"))
                return
            }
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val body = if (length > 0) CharArray(length).also {
                var offset = 0
                while (offset < length) {
                    val count = input.read(it, offset, length - offset)
                    if (count < 0) break
                    offset += count
                }
            }.concatToString() else "{}"
            val path = parts[1].substringBefore('?')
            val json = runCatching { JSONObject(body) }.getOrDefault(JSONObject())
            when {
                parts[0] == "GET" && path == "/v1/status" -> http(output, 200, NodeRuntime.apiStatus())
                parts[0] == "GET" && path == "/v1/contacts" -> http(output, 200, JSONObject().put("chats", NodeRuntime.apiContacts()))
                parts[0] == "GET" && path == "/v1/messages" -> http(output, 200, NodeRuntime.apiMessages())
                parts[0] == "POST" && path == "/v1/select" -> {
                    val ok = NodeRuntime.selectTest(json.optString("contact"))
                    http(output, if (ok) 200 else 404, JSONObject().put("ok", ok))
                }
                parts[0] == "POST" && path == "/v1/send" -> {
                    NodeRuntime.send(json.optString("text"))
                    http(output, 202, JSONObject().put("accepted", true))
                }
                parts[0] == "POST" && path == "/v1/schedule" -> {
                    NodeRuntime.scheduleMessage(json.optString("text"), json.optLong("delayMinutes", 1) * 60_000)
                    http(output, 202, JSONObject().put("accepted", true))
                }
                parts[0] == "POST" && path == "/v1/bot" -> {
                    NodeRuntime.addBotRule(json.optString("keyword"), json.optString("reply"))
                    http(output, 202, JSONObject().put("accepted", true))
                }
                parts[0] == "POST" && path == "/v1/sync-contacts" -> {
                    NodeRuntime.syncAddressBook()
                    http(output, 202, JSONObject().put("accepted", true))
                }
                else -> http(output, 404, JSONObject().put("error", "not_found"))
            }
        }
    }

    private fun http(output: java.io.OutputStream, status: Int, json: JSONObject) {
        val body = json.toString().toByteArray()
        val reason = when (status) {
            200 -> "OK"
            202 -> "Accepted"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            else -> "Error"
        }
        output.write(
            ("HTTP/1.1 $status $reason\r\nContent-Type: application/json\r\n" +
                "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray(),
        )
        output.write(body)
        output.flush()
    }

    private companion object {
        const val PORT = 8769
    }
}
package io.github.domenicogaudioso.mychat.identity.config

import io.github.domenicogaudioso.mychat.identity.otp.FakeSmsSender
import io.github.domenicogaudioso.mychat.identity.otp.InMemoryOtpRepository
import io.github.domenicogaudioso.mychat.identity.otp.OtpRepository
import io.github.domenicogaudioso.mychat.identity.otp.OtpService
import io.github.domenicogaudioso.mychat.identity.otp.SmsSender
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Clock
import java.util.Base64

@Serializable
private data class ProviderSmsRequest(val phone: String, val code: String)

class HttpSmsSender(
    private val endpoint: String,
    private val token: String,
    private val client: HttpClient = HttpClient(CIO),
) : SmsSender {
    override suspend fun sendCode(phoneE164: String, code: String) {
        val response = client.post(endpoint) {
            header(HttpHeaders.Authorization, "Bearer $token")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(
                TextContent(
                    Json.encodeToString(ProviderSmsRequest(phoneE164, code)),
                    ContentType.Application.Json,
                ),
            )
        }
        if (!response.status.isSuccess()) error("SMS provider rejected the request")
    }
}

fun createOtpService(
    environment: Map<String, String> = System.getenv(),
    repository: OtpRepository = InMemoryOtpRepository(),
    configuredHmacKey: ByteArray? = null,
): OtpService {
    val local = environment["APP_ENV"]?.equals("local", ignoreCase = true) != false
    val senderName = environment["SMS_SENDER"]?.lowercase()
    val sender = when {
        local && (senderName == null || senderName == "fake") -> FakeSmsSender()
        senderName == "http" -> HttpSmsSender(
            environment.getValue("SMS_PROVIDER_URL"),
            environment.getValue("SMS_PROVIDER_TOKEN"),
        )
        else -> error("A real SMS_SENDER must be configured outside the local profile")
    }
    val key = configuredHmacKey ?: if (local && !environment.containsKey("OTP_HMAC_KEY_BASE64")) {
        ByteArray(32) { 1 }
    } else {
        Base64.getDecoder().decode(environment.getValue("OTP_HMAC_KEY_BASE64")).also {
            require(it.size >= 32) { "OTP_HMAC_KEY_BASE64 must contain at least 32 bytes" }
        }
    }
    return OtpService(Clock.systemUTC(), sender, repository, key)
}

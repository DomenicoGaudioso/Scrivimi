package io.github.domenicogaudioso.mychat.identity

import io.github.domenicogaudioso.mychat.identity.config.HttpSmsSender
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class SmsModuleTest {
    @Test
    fun httpSenderPostsUtf8JsonAndBearerAuthorization() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond("", HttpStatusCode.NoContent)
        }
        val sender = HttpSmsSender("https://sms.invalid/send", "secret", HttpClient(engine))

        sender.sendCode("+393331234567", "123456")

        val request = captured
        assertEquals("Bearer secret", request?.headers?.get("Authorization"))
        val body = assertIs<TextContent>(request?.body)
        assertEquals("{\"phone\":\"+393331234567\",\"code\":\"123456\"}", body.text)
    }

    @Test
    fun httpSenderRejectsProviderFailure() = runTest {
        val sender = HttpSmsSender(
            "https://sms.invalid/send",
            "secret",
            HttpClient(MockEngine { respond("unavailable", HttpStatusCode.ServiceUnavailable) }),
        )

        assertFailsWith<IllegalStateException> { sender.sendCode("+393331234567", "123456") }
    }
}

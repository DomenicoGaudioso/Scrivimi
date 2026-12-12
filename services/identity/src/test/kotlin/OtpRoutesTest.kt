package io.github.domenicogaudioso.mychat.identity

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.github.domenicogaudioso.mychat.identity.otp.InMemoryOtpRepository
import io.github.domenicogaudioso.mychat.identity.otp.OtpService
import io.github.domenicogaudioso.mychat.identity.otp.SmsSender
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.slf4j.LoggerFactory
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class RouteSmsSender : SmsSender {
    val codes = mutableListOf<String>()
    override suspend fun sendCode(phoneE164: String, code: String) { codes += code }
}

class OtpRoutesTest {
    private val phone = "+393331234567"
    private lateinit var sender: RouteSmsSender

    private fun ApplicationTestBuilder.configure(service: OtpService) {
        application {
            install(ContentNegotiation) { json() }
            routing { identityRoutes(service) }
        }
    }

    private fun fixture(): OtpService {
        sender = RouteSmsSender()
        return OtpService(
            Clock.fixed(Instant.parse("2026-12-12T12:00:00Z"), ZoneOffset.UTC),
            sender,
            InMemoryOtpRepository(),
            ByteArray(32) { 9 },
        )
    }

    private suspend fun requestOtp(client: io.ktor.client.HttpClient) = client.post("/v1/otp/request") {
        header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        setBody("{\"phone\":\"$phone\"}")
    }

    @Test
    fun requestAcceptedAndVerificationReturnsTokenWithoutSensitiveData() = testApplication {
        configure(fixture())
        val logger = LoggerFactory.getLogger("mychat.otp") as Logger
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(appender)

        val requested = requestOtp(client)
        assertEquals(HttpStatusCode.Accepted, requested.status)
        assertFalse(requested.bodyAsText().contains(phone))
        assertFalse(requested.bodyAsText().contains(sender.codes.single()))

        val verified = client.post("/v1/otp/verify") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("{\"phone\":\"$phone\",\"code\":\"${sender.codes.single()}\"}")
        }
        assertEquals(HttpStatusCode.OK, verified.status)
        assertTrue(verified.bodyAsText().contains("registrationToken"))
        assertFalse(verified.bodyAsText().contains(phone))
        assertFalse(verified.bodyAsText().contains(sender.codes.single()))
        assertTrue(appender.list.none { phone in it.formattedMessage || sender.codes.single() in it.formattedMessage })
        logger.detachAppender(appender)
    }

    @Test
    fun throttledRequestReturnsRetryAfter() = testApplication {
        configure(fixture())
        repeat(3) { assertEquals(HttpStatusCode.Accepted, requestOtp(client).status) }

        val response = requestOtp(client)

        assertEquals(HttpStatusCode.TooManyRequests, response.status)
        assertNotNull(response.headers[HttpHeaders.RetryAfter])
    }

    @Test
    fun wrongCodeUsesGenericUnauthorizedResponse() = testApplication {
        configure(fixture())
        requestOtp(client)

        val response = client.post("/v1/otp/verify") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("{\"phone\":\"$phone\",\"code\":\"999999\"}")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals("{\"error\":\"invalid_or_expired\"}", response.bodyAsText())
    }

    @Test
    fun malformedPhoneReturnsBadRequestWithoutSending() = testApplication {
        configure(fixture())

        val response = client.post("/v1/otp/request") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("{\"phone\":\"not-a-phone\"}")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue(sender.codes.isEmpty())
    }
}

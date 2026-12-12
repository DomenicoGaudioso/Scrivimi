package io.github.domenicogaudioso.mychat.identity

import io.github.domenicogaudioso.mychat.identity.account.AccountService
import io.github.domenicogaudioso.mychat.identity.account.DeviceBundle
import io.github.domenicogaudioso.mychat.identity.account.InMemoryAccountRepository
import io.github.domenicogaudioso.mychat.identity.crypto.FieldCipher
import io.github.domenicogaudioso.mychat.identity.otp.InMemoryOtpRepository
import io.github.domenicogaudioso.mychat.identity.otp.RegistrationToken
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.security.KeyPairGenerator
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class AccountRoutesTest {
    private val phone = "+393331234567"
    private val hmacKey = ByteArray(32) { 3 }
    private val clock = Clock.fixed(Instant.parse("2026-12-12T12:00:00Z"), ZoneOffset.UTC)
    private val accounts = InMemoryAccountRepository()
    private val otp = InMemoryOtpRepository()
    private val service = AccountService(accounts, otp, FieldCipher(ByteArray(32) { 4 }), hmacKey, clock)

    private fun hmac(value: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hmacKey, "HmacSHA256"))
        return mac.doFinal(value.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun registrationBody(): String {
        val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val bundle = DeviceBundle(
            UUID.randomUUID().toString(),
            Base64.getEncoder().encodeToString(pair.public.encoded.copyOfRange(12, 44)),
            Base64.getEncoder().encodeToString(ByteArray(32) { 8 }),
            Base64.getEncoder().encodeToString(ByteArray(64) { 9 }),
            listOf(Base64.getEncoder().encodeToString(ByteArray(32) { 10 })),
        )
        return buildJsonObject {
            put("token", "route-token")
            put("phone", phone)
            put("username", "Alice")
            put("displayName", "Alice")
            putJsonObject("deviceBundle") {
                put("deviceId", bundle.deviceId)
                put("identityKey", bundle.identityKey)
                put("signedPreKey", bundle.signedPreKey)
                put("signedPreKeySignature", bundle.signedPreKeySignature)
                putJsonArray("oneTimePreKeys") { bundle.oneTimePreKeys.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
            }
        }.toString()
    }

    @Test
    fun registrationLookupAndDeletionDoNotExposePrivateFields() = testApplication {
        runTest {
            otp.saveRegistrationToken(
                RegistrationToken(hmac("registration-token\nroute-token"), hmac("phone\n$phone"), clock.instant().plusSeconds(600)),
            )
        }
        application {
            install(ContentNegotiation) { json() }
            routing { accountRoutes(service) }
        }

        val registered = client.post("/v1/accounts") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(TextContent(registrationBody(), ContentType.Application.Json))
        }
        assertEquals(HttpStatusCode.Created, registered.status)
        val body = registered.bodyAsText()
        assertFalse(body.contains(phone))
        assertFalse(body.contains("phoneCiphertext"))
        assertFalse(body.contains("phoneKey"))
        assertFalse(body.contains("sessionTokenHash"))
        val json = Json.parseToJsonElement(body).jsonObject
        val token = json.getValue("accessToken").jsonPrimitive.content
        val accountId = json.getValue("account").jsonObject.getValue("id").jsonPrimitive.content

        val lookup = client.get("/v1/users/by-username/alice")
        assertEquals(HttpStatusCode.OK, lookup.status)
        assertFalse(lookup.bodyAsText().contains("accessToken"))

        val denied = client.delete("/v1/account") {
            header(HttpHeaders.Authorization, "Bearer wrong")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(TextContent("{\"accountId\":\"$accountId\"}", ContentType.Application.Json))
        }
        assertEquals(HttpStatusCode.Unauthorized, denied.status)

        val deleted = client.delete("/v1/account") {
            header(HttpHeaders.Authorization, "Bearer $token")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(TextContent("{\"accountId\":\"$accountId\"}", ContentType.Application.Json))
        }
        assertEquals(HttpStatusCode.OK, deleted.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/users/by-username/alice").status)
    }
}

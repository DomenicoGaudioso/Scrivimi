package io.github.domenicogaudioso.mychat.identity

import io.github.domenicogaudioso.mychat.identity.account.AccountService
import io.github.domenicogaudioso.mychat.identity.account.DeviceBundle
import io.github.domenicogaudioso.mychat.identity.account.InMemoryAccountRepository
import io.github.domenicogaudioso.mychat.identity.account.SignedDescriptor
import io.github.domenicogaudioso.mychat.identity.crypto.FieldCipher
import io.github.domenicogaudioso.mychat.identity.otp.InMemoryOtpRepository
import io.github.domenicogaudioso.mychat.identity.otp.RegistrationToken
import kotlinx.coroutines.test.runTest
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountServiceTest {
    private val phone = "+393331234567"
    private val hmacKey = ByteArray(32) { 3 }
    private val clock = Clock.fixed(Instant.parse("2026-12-12T12:00:00Z"), ZoneOffset.UTC)
    private val identity = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()

    private data class Fixture(
        val repository: InMemoryAccountRepository,
        val otpRepository: InMemoryOtpRepository,
        val service: AccountService,
    )

    private fun fixture(): Fixture {
        val accounts = InMemoryAccountRepository()
        val otp = InMemoryOtpRepository()
        return Fixture(accounts, otp, AccountService(accounts, otp, FieldCipher(ByteArray(32) { 4 }), hmacKey, clock))
    }

    private fun hmac(value: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hmacKey, "HmacSHA256"))
        return mac.doFinal(value.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private suspend fun Fixture.token(value: String = "registration-token"): String {
        otpRepository.saveRegistrationToken(
            RegistrationToken(hmac("registration-token\n$value"), hmac("phone\n$phone"), clock.instant().plusSeconds(600)),
        )
        return value
    }

    private fun bundle(keyPair: KeyPair = identity): DeviceBundle = DeviceBundle(
        deviceId = UUID.randomUUID().toString(),
        identityKey = Base64.getEncoder().encodeToString(keyPair.public.encoded.copyOfRange(12, 44)),
        signedPreKey = Base64.getEncoder().encodeToString(ByteArray(32) { 8 }),
        signedPreKeySignature = Base64.getEncoder().encodeToString(ByteArray(64) { 9 }),
        oneTimePreKeys = listOf(Base64.getEncoder().encodeToString(ByteArray(32) { 10 })),
    )

    private suspend fun Fixture.register(username: String = "alice") = service.registerAccount(
        token(),
        phone,
        username,
        "Alice",
        bundle(),
    )

    @Test
    fun registrationNormalizesUsernameAndEncryptsPhone() = runTest {
        val fixture = fixture()

        val account = fixture.register("Alice_01")

        assertEquals("alice_01", account.username)
        assertFalse(account.phoneDiscoverable)
        assertFalse(account.phoneCiphertext.contains(phone))
        assertEquals(64, account.phoneKey.length)
        assertTrue(account.accessToken.isNotBlank())
        assertEquals(phone, FieldCipher(ByteArray(32) { 4 }).decrypt(account.phoneCiphertext))
    }

    @Test
    fun usernameIsUniqueCaseInsensitively() = runTest {
        val fixture = fixture()
        fixture.register("Alice")

        assertFailsWith<IllegalArgumentException> { fixture.register("ALICE") }
    }

    @Test
    fun anonymousOrWrongPhoneRegistrationTokenIsRejected() = runTest {
        val fixture = fixture()

        assertFailsWith<SecurityException> {
            fixture.service.registerAccount("missing", phone, "alice", "Alice", bundle())
        }
        val token = fixture.token()
        assertFailsWith<SecurityException> {
            fixture.service.registerAccount(token, "+393339876543", "alice", "Alice", bundle())
        }
    }

    @Test
    fun phoneLookupIsHiddenUntilExplicitlyEnabled() = runTest {
        val fixture = fixture()
        val account = fixture.register()

        assertNull(fixture.service.lookupPhone(phone))
        fixture.service.setPhoneDiscoverable(account.id, account.accessToken, true)

        assertEquals(account.id, fixture.service.lookupPhone(phone)?.id)
    }

    @Test
    fun descriptorRequiresValidDeviceSignature() = runTest {
        val fixture = fixture()
        val account = fixture.register()
        val device = account.devices.single()
        val onion = "a".repeat(56) + ".onion"
        val publishedAt = clock.instant()
        val payload = "$onion\n${device.bundle.deviceId}\n$publishedAt"
        val signature = Signature.getInstance("Ed25519").apply {
            initSign(identity.private)
            update(payload.toByteArray())
        }.sign()
        val valid = SignedDescriptor(onion, Base64.getEncoder().encodeToString(signature), publishedAt)

        assertFailsWith<SecurityException> {
            fixture.service.publishDescriptor(account.id, device.bundle.deviceId, valid.copy(signature = Base64.getEncoder().encodeToString(ByteArray(64))))
        }
        fixture.service.publishDescriptor(account.id, device.bundle.deviceId, valid)

        assertEquals(onion, fixture.service.lookupUsername("alice")?.devices?.single()?.descriptor?.onionAddress)
    }

    @Test
    fun deletionRequiresSessionAndImmediatelyHidesAccount() = runTest {
        val fixture = fixture()
        val account = fixture.register()

        assertFailsWith<SecurityException> { fixture.service.deleteAccount(account.id, "wrong") }
        fixture.service.deleteAccount(account.id, account.accessToken)

        assertNull(fixture.service.lookupUsername("alice"))
        assertNotNull(fixture.repository.findById(account.id)?.deletedAt)
    }
}

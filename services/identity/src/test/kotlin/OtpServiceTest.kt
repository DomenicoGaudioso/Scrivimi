package io.github.domenicogaudioso.mychat.identity

import io.github.domenicogaudioso.mychat.identity.otp.InMemoryOtpRepository
import io.github.domenicogaudioso.mychat.identity.otp.OtpRequestResult
import io.github.domenicogaudioso.mychat.identity.otp.OtpService
import io.github.domenicogaudioso.mychat.identity.otp.OtpVerificationResult
import io.github.domenicogaudioso.mychat.identity.otp.SmsSender
import kotlinx.coroutines.test.runTest
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class MutableClock(private var value: Instant = Instant.parse("2026-12-12T12:00:00Z")) : Clock() {
    override fun instant(): Instant = value
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = this
    fun advanceSeconds(seconds: Long) { value = value.plusSeconds(seconds) }
}

private class RecordingSmsSender : SmsSender {
    val sent = mutableListOf<Pair<String, String>>()
    var failure: Throwable? = null
    override suspend fun sendCode(phoneE164: String, code: String) {
        failure?.let { throw it }
        sent += phoneE164 to code
    }
}

class OtpServiceTest {
    private val phone = "+393331234567"
    private val key = ByteArray(32) { 7 }

    private data class Fixture(
        val clock: MutableClock,
        val sender: RecordingSmsSender,
        val service: OtpService,
        val repository: InMemoryOtpRepository,
    )

    private fun fixture(): Fixture {
        val clock = MutableClock()
        val sender = RecordingSmsSender()
        val repository = InMemoryOtpRepository()
        val service = OtpService(clock, sender, repository, key)
        return Fixture(clock, sender, service, repository)
    }

    private fun phoneKey(phone: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal("phone\n$phone".toByteArray()).joinToString("") { "%02x".format(it) }
    }

    @Test
    fun validCodeVerifiesAndReturnsRegistrationToken() = runTest {
        val (_, sender, service) = fixture()
        assertIs<OtpRequestResult.Accepted>(service.requestOtp(phone))
        val code = sender.sent.single().second
        assertTrue(code.matches(Regex("[0-9]{6}")))

        val result = service.verifyOtp(phone, code)

        val verified = assertIs<OtpVerificationResult.Verified>(result)
        assertTrue(verified.token.isNotBlank())
        assertTrue(verified.expiresAt.isAfter(Instant.parse("2026-12-12T12:00:00Z")))
    }

    @Test
    fun wrongCodeIsRejectedWithoutToken() = runTest {
        val (_, sender, service) = fixture()
        service.requestOtp(phone)
        val code = sender.sent.single().second
        val wrong = if (code == "000000") "000001" else "000000"

        assertIs<OtpVerificationResult.Invalid>(service.verifyOtp(phone, wrong))
    }

    @Test
    fun sixthAttemptAndCorrectCodeAfterLockoutAreRejected() = runTest {
        val (_, sender, service) = fixture()
        service.requestOtp(phone)
        val code = sender.sent.single().second
        val wrong = if (code == "000000") "000001" else "000000"

        repeat(5) { assertIs<OtpVerificationResult.Invalid>(service.verifyOtp(phone, wrong)) }

        assertIs<OtpVerificationResult.Invalid>(service.verifyOtp(phone, wrong))
        assertIs<OtpVerificationResult.Invalid>(service.verifyOtp(phone, code))
    }

    @Test
    fun expiredCodeIsRejected() = runTest {
        val (clock, sender, service) = fixture()
        service.requestOtp(phone)
        clock.advanceSeconds(601)

        assertIs<OtpVerificationResult.Invalid>(service.verifyOtp(phone, sender.sent.single().second))
    }

    @Test
    fun codeIsExpiredAtExactExpiryInstant() = runTest {
        val (clock, sender, service) = fixture()
        service.requestOtp(phone)
        clock.advanceSeconds(600)

        assertIs<OtpVerificationResult.Invalid>(service.verifyOtp(phone, sender.sent.single().second))
    }

    @Test
    fun consumedCodeCannotBeReplayed() = runTest {
        val (_, sender, service) = fixture()
        service.requestOtp(phone)
        val code = sender.sent.single().second
        assertIs<OtpVerificationResult.Verified>(service.verifyOtp(phone, code))

        assertIs<OtpVerificationResult.Invalid>(service.verifyOtp(phone, code))
    }

    @Test
    fun malformedPhoneIsRejectedBeforeSending() = runTest {
        val (_, sender, service) = fixture()

        assertFailsWith<IllegalArgumentException> { service.requestOtp("3331234567") }
        assertTrue(sender.sent.isEmpty())
    }

    @Test
    fun fourthRequestWithinFifteenMinutesIsThrottled() = runTest {
        val (_, _, service) = fixture()
        repeat(3) { assertIs<OtpRequestResult.Accepted>(service.requestOtp(phone)) }

        val result = service.requestOtp(phone)

        val throttled = assertIs<OtpRequestResult.Throttled>(result)
        assertTrue(throttled.retryAfterSeconds in 1..900)
    }

    @Test
    fun senderFailureLeavesNoUsableChallenge() = runTest {
        val (_, sender, service, repository) = fixture()
        sender.failure = IllegalStateException("provider unavailable")

        assertFailsWith<IllegalStateException> { service.requestOtp(phone) }
        assertNull(repository.findLatest(phoneKey(phone)))
    }

    @Test
    fun repositoryDoesNotContainPlainPhoneOrOtp() = runTest {
        val (_, sender, service, repository) = fixture()
        service.requestOtp(phone)
        val code = sender.sent.single().second

        val challenge = assertNotNull(repository.findLatest(phoneKey(phone)))
        assertFalse(challenge.phoneKey.contains(phone))
        assertFalse(challenge.codeHash.contains(code))
        assertEquals(64, challenge.codeHash.length)
    }
}

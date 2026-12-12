package io.github.domenicogaudioso.mychat.identity.otp

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

sealed interface OtpRequestResult {
    data object Accepted : OtpRequestResult
    data class Throttled(val retryAfterSeconds: Long) : OtpRequestResult
}

sealed interface OtpVerificationResult {
    data class Verified(val token: String, val expiresAt: Instant) : OtpVerificationResult
    data object Invalid : OtpVerificationResult
}

class OtpService(
    private val clock: Clock,
    private val sender: SmsSender,
    private val repository: OtpRepository,
    private val hmacKey: ByteArray,
) {
    private val random = SecureRandom()
    private val mutex = Mutex()

    suspend fun requestOtp(phoneE164: String): OtpRequestResult {
        require(PHONE_REGEX.matches(phoneE164)) { "Invalid E.164 phone number" }
        mutex.withLock {
            val now = clock.instant()
            val phoneKey = phoneKey(phoneE164)
            val windowStart = now.minus(REQUEST_WINDOW)
            val recent = repository.countRecent(phoneKey, windowStart)
            if (recent >= MAX_REQUESTS_PER_WINDOW) {
                return OtpRequestResult.Throttled(REQUEST_WINDOW.seconds)
            }

            val code = "%06d".format(random.nextInt(1_000_000))
            sender.sendCode(phoneE164, code)
            repository.save(
                OtpChallenge(
                    id = UUID.randomUUID().toString(),
                    phoneKey = phoneKey,
                    codeHash = hmac("otp\n$phoneE164\n$code"),
                    createdAt = now,
                    expiresAt = now.plus(OTP_LIFETIME),
                ),
            )
            return OtpRequestResult.Accepted
        }
    }

    suspend fun verifyOtp(phoneE164: String, code: String): OtpVerificationResult {
        if (!PHONE_REGEX.matches(phoneE164) || !CODE_REGEX.matches(code)) return OtpVerificationResult.Invalid
        mutex.withLock {
            val now = clock.instant()
            val challenge = repository.findLatest(phoneKey(phoneE164)) ?: return OtpVerificationResult.Invalid
            if (challenge.consumedAt != null || challenge.attempts >= MAX_ATTEMPTS || !now.isBefore(challenge.expiresAt)) {
                return OtpVerificationResult.Invalid
            }

            val actual = hmac("otp\n$phoneE164\n$code")
            val matches = MessageDigest.isEqual(actual.toByteArray(), challenge.codeHash.toByteArray())
            if (!matches) {
                repository.incrementAttempts(challenge.id)
                return OtpVerificationResult.Invalid
            }

            repository.markConsumed(challenge.id, now)
            val token = generateToken()
            val expiresAt = now.plus(REGISTRATION_TOKEN_LIFETIME)
            repository.saveRegistrationToken(RegistrationToken(tokenHash(token), challenge.phoneKey, expiresAt))
            return OtpVerificationResult.Verified(token, expiresAt)
        }
    }

    internal fun phoneKey(phoneE164: String): String = hmac("phone\n$phoneE164")

    internal fun tokenHash(token: String): String = hmac("registration-token\n$token")

    private fun hmac(value: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hmacKey, "HmacSHA256"))
        return mac.doFinal(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun generateToken(): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))

    private companion object {
        val PHONE_REGEX = Regex("^\\+[1-9][0-9]{7,14}$")
        val CODE_REGEX = Regex("^[0-9]{6}$")
        val OTP_LIFETIME: Duration = Duration.ofMinutes(10)
        val REGISTRATION_TOKEN_LIFETIME: Duration = Duration.ofMinutes(15)
        val REQUEST_WINDOW: Duration = Duration.ofMinutes(15)
        const val MAX_REQUESTS_PER_WINDOW = 3
        const val MAX_ATTEMPTS = 5
    }
}

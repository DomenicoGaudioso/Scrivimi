package io.github.domenicogaudioso.mychat.identity.otp

import java.time.Instant

data class OtpChallenge(
    val id: String,
    val phoneKey: String,
    val codeHash: String,
    val createdAt: Instant,
    val expiresAt: Instant,
    val attempts: Int = 0,
    val consumedAt: Instant? = null,
)

data class RegistrationToken(
    val tokenHash: String,
    val phoneKey: String,
    val expiresAt: Instant,
    val consumedAt: Instant? = null,
)

interface OtpRepository {
    suspend fun countRecent(phoneKey: String, since: Instant): Int
    suspend fun save(challenge: OtpChallenge)
    suspend fun findLatest(phoneKey: String): OtpChallenge?
    suspend fun incrementAttempts(id: String)
    suspend fun markConsumed(id: String, consumedAt: Instant)
    suspend fun saveRegistrationToken(token: RegistrationToken)
    suspend fun findRegistrationToken(tokenHash: String): RegistrationToken?
    suspend fun markRegistrationTokenConsumed(tokenHash: String, consumedAt: Instant)
}

class InMemoryOtpRepository : OtpRepository {
    private val challenges = mutableListOf<OtpChallenge>()
    private val registrationTokens = mutableListOf<RegistrationToken>()

    override suspend fun countRecent(phoneKey: String, since: Instant): Int =
        challenges.count { it.phoneKey == phoneKey && !it.createdAt.isBefore(since) }

    override suspend fun save(challenge: OtpChallenge) {
        challenges += challenge
    }

    override suspend fun findLatest(phoneKey: String): OtpChallenge? =
        challenges.filter { it.phoneKey == phoneKey }.maxByOrNull { it.createdAt }

    override suspend fun incrementAttempts(id: String) {
        val index = challenges.indexOfFirst { it.id == id }
        if (index >= 0) challenges[index] = challenges[index].copy(attempts = challenges[index].attempts + 1)
    }

    override suspend fun markConsumed(id: String, consumedAt: Instant) {
        val index = challenges.indexOfFirst { it.id == id }
        if (index >= 0) challenges[index] = challenges[index].copy(consumedAt = consumedAt)
    }

    override suspend fun saveRegistrationToken(token: RegistrationToken) {
        registrationTokens += token
    }

    override suspend fun findRegistrationToken(tokenHash: String): RegistrationToken? =
        registrationTokens.firstOrNull { it.tokenHash == tokenHash }

    override suspend fun markRegistrationTokenConsumed(tokenHash: String, consumedAt: Instant) {
        val index = registrationTokens.indexOfFirst { it.tokenHash == tokenHash }
        if (index >= 0) registrationTokens[index] = registrationTokens[index].copy(consumedAt = consumedAt)
    }
}

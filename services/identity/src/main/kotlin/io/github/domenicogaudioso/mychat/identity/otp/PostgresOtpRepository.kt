package io.github.domenicogaudioso.mychat.identity.otp

import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource

class PostgresOtpRepository(private val dataSource: DataSource) : OtpRepository {
    override suspend fun countRecent(phoneKey: String, since: Instant): Int = dataSource.connection.use { connection ->
        connection.prepareStatement("SELECT COUNT(*) FROM otp_challenges WHERE phone_key = ? AND created_at >= ?").use { statement ->
            statement.setString(1, phoneKey)
            statement.setTimestamp(2, Timestamp.from(since))
            statement.executeQuery().use { result ->
                result.next()
                result.getInt(1)
            }
        }
    }

    override suspend fun save(challenge: OtpChallenge) = dataSource.connection.use { connection ->
        connection.prepareStatement(
            "INSERT INTO otp_challenges (id, phone_key, code_hash, created_at, expires_at, attempts, consumed_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
        ).use { statement ->
            statement.setObject(1, UUID.fromString(challenge.id))
            statement.setString(2, challenge.phoneKey)
            statement.setString(3, challenge.codeHash)
            statement.setTimestamp(4, Timestamp.from(challenge.createdAt))
            statement.setTimestamp(5, Timestamp.from(challenge.expiresAt))
            statement.setInt(6, challenge.attempts)
            statement.setTimestamp(7, challenge.consumedAt?.let(Timestamp::from))
            statement.executeUpdate()
            Unit
        }
    }

    override suspend fun findLatest(phoneKey: String): OtpChallenge? = dataSource.connection.use { connection ->
        connection.prepareStatement(
            "SELECT * FROM otp_challenges WHERE phone_key = ? ORDER BY created_at DESC LIMIT 1",
        ).use { statement ->
            statement.setString(1, phoneKey)
            statement.executeQuery().use { result -> if (result.next()) result.challenge() else null }
        }
    }

    override suspend fun incrementAttempts(id: String) {
        execute("UPDATE otp_challenges SET attempts = attempts + 1 WHERE id = ?", id)
    }

    override suspend fun markConsumed(id: String, consumedAt: Instant) = dataSource.connection.use { connection ->
        connection.prepareStatement("UPDATE otp_challenges SET consumed_at = ? WHERE id = ?").use { statement ->
            statement.setTimestamp(1, Timestamp.from(consumedAt))
            statement.setObject(2, UUID.fromString(id))
            statement.executeUpdate()
            Unit
        }
    }

    override suspend fun saveRegistrationToken(token: RegistrationToken) = dataSource.connection.use { connection ->
        connection.prepareStatement(
            "INSERT INTO registration_tokens (token_hash, phone_key, expires_at, consumed_at) VALUES (?, ?, ?, ?)",
        ).use { statement ->
            statement.setString(1, token.tokenHash)
            statement.setString(2, token.phoneKey)
            statement.setTimestamp(3, Timestamp.from(token.expiresAt))
            statement.setTimestamp(4, token.consumedAt?.let(Timestamp::from))
            statement.executeUpdate()
            Unit
        }
    }

    override suspend fun findRegistrationToken(tokenHash: String): RegistrationToken? = dataSource.connection.use { connection ->
        connection.prepareStatement("SELECT * FROM registration_tokens WHERE token_hash = ?").use { statement ->
            statement.setString(1, tokenHash)
            statement.executeQuery().use { result ->
                if (result.next()) RegistrationToken(
                    result.getString("token_hash"),
                    result.getString("phone_key"),
                    result.getTimestamp("expires_at").toInstant(),
                    result.getTimestamp("consumed_at")?.toInstant(),
                ) else null
            }
        }
    }

    override suspend fun markRegistrationTokenConsumed(tokenHash: String, consumedAt: Instant) = dataSource.connection.use { connection ->
        connection.prepareStatement("UPDATE registration_tokens SET consumed_at = ? WHERE token_hash = ?").use { statement ->
            statement.setTimestamp(1, Timestamp.from(consumedAt))
            statement.setString(2, tokenHash)
            statement.executeUpdate()
            Unit
        }
    }

    private fun execute(sql: String, id: String) = dataSource.connection.use { connection ->
        connection.prepareStatement(sql).use { statement ->
            statement.setObject(1, UUID.fromString(id))
            statement.executeUpdate()
            Unit
        }
    }

    private fun ResultSet.challenge() = OtpChallenge(
        getObject("id", UUID::class.java).toString(),
        getString("phone_key"),
        getString("code_hash"),
        getTimestamp("created_at").toInstant(),
        getTimestamp("expires_at").toInstant(),
        getInt("attempts"),
        getTimestamp("consumed_at")?.toInstant(),
    )
}

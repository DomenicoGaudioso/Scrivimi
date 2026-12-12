package io.github.domenicogaudioso.mychat.identity.config

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.github.domenicogaudioso.mychat.identity.account.AccountRepository
import io.github.domenicogaudioso.mychat.identity.account.AccountService
import io.github.domenicogaudioso.mychat.identity.account.InMemoryAccountRepository
import io.github.domenicogaudioso.mychat.identity.account.PostgresAccountRepository
import io.github.domenicogaudioso.mychat.identity.crypto.FieldCipher
import io.github.domenicogaudioso.mychat.identity.otp.InMemoryOtpRepository
import io.github.domenicogaudioso.mychat.identity.otp.OtpRepository
import io.github.domenicogaudioso.mychat.identity.otp.OtpService
import io.github.domenicogaudioso.mychat.identity.otp.PostgresOtpRepository
import org.flywaydb.core.Flyway
import java.time.Clock
import java.util.Base64
import javax.sql.DataSource

data class IdentityServices(val otpService: OtpService, val accountService: AccountService)

fun createIdentityServices(environment: Map<String, String> = System.getenv()): IdentityServices {
    val local = environment["APP_ENV"]?.equals("local", ignoreCase = true) != false
    val hmacKey = environment.key("OTP_HMAC_KEY_BASE64", local, 1)
    val fieldKey = environment.key("FIELD_ENCRYPTION_KEY_BASE64", local, 2)
    val clock = Clock.systemUTC()
    val otpRepository: OtpRepository
    val accountRepository: AccountRepository
    if (local) {
        otpRepository = InMemoryOtpRepository()
        accountRepository = InMemoryAccountRepository()
    } else {
        val dataSource = postgresDataSource(environment)
        Flyway.configure().dataSource(dataSource).load().migrate()
        otpRepository = PostgresOtpRepository(dataSource)
        accountRepository = PostgresAccountRepository(dataSource)
    }
    return IdentityServices(
        createOtpService(environment, otpRepository, hmacKey),
        AccountService(accountRepository, otpRepository, FieldCipher(fieldKey), hmacKey, clock),
    )
}

private fun postgresDataSource(environment: Map<String, String>): DataSource = HikariDataSource(
    HikariConfig().apply {
        jdbcUrl = environment.getValue("DATABASE_URL")
        username = environment.getValue("DATABASE_USERNAME")
        password = environment.getValue("DATABASE_PASSWORD")
        maximumPoolSize = 5
    },
)

private fun Map<String, String>.key(name: String, local: Boolean, localByte: Int): ByteArray {
    if (local && !containsKey(name)) return ByteArray(32) { localByte.toByte() }
    return Base64.getDecoder().decode(getValue(name)).also {
        require(it.size == 32) { "$name must contain exactly 32 bytes" }
    }
}

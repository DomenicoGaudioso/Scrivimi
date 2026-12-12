package io.github.domenicogaudioso.mychat.identity.account

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.sql.Connection
import java.sql.ResultSet
import java.sql.Timestamp
import java.sql.Types
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource

class PostgresAccountRepository(private val dataSource: DataSource) : AccountRepository {
    override suspend fun create(account: Account) {
        dataSource.connection.use { connection ->
            connection.autoCommit = false
            try {
                connection.prepareStatement(
                    "INSERT INTO accounts (id, username, display_name, phone_ciphertext, phone_key, phone_discoverable, session_token_hash, created_at, deleted_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ).use { statement ->
                    statement.setObject(1, UUID.fromString(account.id))
                    statement.setString(2, account.username)
                    statement.setString(3, account.displayName)
                    statement.setString(4, account.phoneCiphertext)
                    statement.setString(5, account.phoneKey)
                    statement.setBoolean(6, account.phoneDiscoverable)
                    statement.setString(7, account.sessionTokenHash)
                    statement.setTimestamp(8, Timestamp.from(account.createdAt))
                    statement.setTimestamp(9, account.deletedAt?.let(Timestamp::from))
                    statement.executeUpdate()
            Unit
                }
                account.devices.forEach { device -> insertDevice(connection, account.id, device) }
                connection.commit()
            } catch (error: Throwable) {
                connection.rollback()
                throw error
            } finally {
                connection.autoCommit = true
            }
        }
    }

    override suspend fun findById(id: String): Account? = find("id = ?", UUID.fromString(id))

    override suspend fun findByUsername(username: String): Account? = find("LOWER(username) = LOWER(?)", username)

    override suspend fun findByPhoneKey(phoneKey: String): Account? = find("phone_key = ?", phoneKey)

    override suspend fun setPhoneDiscoverable(id: String, discoverable: Boolean) = dataSource.connection.use { connection ->
        connection.prepareStatement("UPDATE accounts SET phone_discoverable = ? WHERE id = ?").use { statement ->
            statement.setBoolean(1, discoverable)
            statement.setObject(2, UUID.fromString(id))
            statement.executeUpdate()
            Unit
        }
    }

    override suspend fun updateDescriptor(accountId: String, deviceId: String, descriptor: SignedDescriptor) =
        dataSource.connection.use { connection ->
            connection.prepareStatement(
                "UPDATE devices SET onion_address = ?, descriptor_signature = ?, descriptor_published_at = ? WHERE account_id = ? AND device_id = ?",
            ).use { statement ->
                statement.setString(1, descriptor.onionAddress)
                statement.setString(2, descriptor.signature)
                statement.setTimestamp(3, Timestamp.from(descriptor.publishedAt))
                statement.setObject(4, UUID.fromString(accountId))
                statement.setObject(5, UUID.fromString(deviceId))
                statement.executeUpdate()
            Unit
            }
        }

    override suspend fun markDeleted(id: String, deletedAt: Instant) = dataSource.connection.use { connection ->
        connection.prepareStatement("UPDATE accounts SET deleted_at = ? WHERE id = ?").use { statement ->
            statement.setTimestamp(1, Timestamp.from(deletedAt))
            statement.setObject(2, UUID.fromString(id))
            statement.executeUpdate()
            Unit
        }
    }

    private fun find(condition: String, value: Any): Account? = dataSource.connection.use { connection ->
        connection.prepareStatement("SELECT * FROM accounts WHERE $condition LIMIT 1").use { statement ->
            statement.setObject(1, value)
            statement.executeQuery().use { result ->
                if (!result.next()) return@use null
                val account = result.account()
                account.copy(devices = loadDevices(connection, account.id))
            }
        }
    }

    private fun loadDevices(connection: Connection, accountId: String): List<Device> =
        connection.prepareStatement("SELECT * FROM devices WHERE account_id = ?").use { statement ->
            statement.setObject(1, UUID.fromString(accountId))
            statement.executeQuery().use { result ->
                buildList {
                    while (result.next()) {
                        val descriptor = result.getString("onion_address")?.let { onion ->
                            SignedDescriptor(
                                onion,
                                result.getString("descriptor_signature"),
                                result.getTimestamp("descriptor_published_at").toInstant(),
                            )
                        }
                        add(
                            Device(
                                DeviceBundle(
                                    result.getObject("device_id", UUID::class.java).toString(),
                                    result.getString("identity_key"),
                                    result.getString("signed_pre_key"),
                                    result.getString("signed_pre_key_signature"),
                                    Json.decodeFromString(result.getString("one_time_pre_keys")),
                                ),
                                descriptor,
                            ),
                        )
                    }
                }
            }
        }

    private fun insertDevice(connection: Connection, accountId: String, device: Device) {
        connection.prepareStatement(
            "INSERT INTO devices (account_id, device_id, identity_key, signed_pre_key, signed_pre_key_signature, one_time_pre_keys, onion_address, descriptor_signature, descriptor_published_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        ).use { statement ->
            statement.setObject(1, UUID.fromString(accountId))
            statement.setObject(2, UUID.fromString(device.bundle.deviceId))
            statement.setString(3, device.bundle.identityKey)
            statement.setString(4, device.bundle.signedPreKey)
            statement.setString(5, device.bundle.signedPreKeySignature)
            statement.setObject(6, Json.encodeToString(device.bundle.oneTimePreKeys), Types.OTHER)
            statement.setString(7, device.descriptor?.onionAddress)
            statement.setString(8, device.descriptor?.signature)
            statement.setTimestamp(9, device.descriptor?.publishedAt?.let(Timestamp::from))
            statement.executeUpdate()
            Unit
        }
    }

    private fun ResultSet.account() = Account(
        id = getObject("id", UUID::class.java).toString(),
        username = getString("username"),
        displayName = getString("display_name"),
        phoneCiphertext = getString("phone_ciphertext"),
        phoneKey = getString("phone_key"),
        phoneDiscoverable = getBoolean("phone_discoverable"),
        devices = emptyList(),
        sessionTokenHash = getString("session_token_hash"),
        createdAt = getTimestamp("created_at").toInstant(),
        deletedAt = getTimestamp("deleted_at")?.toInstant(),
    )
}

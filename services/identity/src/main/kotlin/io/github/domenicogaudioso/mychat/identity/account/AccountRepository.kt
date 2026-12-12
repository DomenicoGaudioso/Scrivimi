package io.github.domenicogaudioso.mychat.identity.account

import java.time.Instant

interface AccountRepository {
    suspend fun create(account: Account)
    suspend fun findById(id: String): Account?
    suspend fun findByUsername(username: String): Account?
    suspend fun findByPhoneKey(phoneKey: String): Account?
    suspend fun setPhoneDiscoverable(id: String, discoverable: Boolean)
    suspend fun updateDescriptor(accountId: String, deviceId: String, descriptor: SignedDescriptor)
    suspend fun markDeleted(id: String, deletedAt: Instant)
}

class InMemoryAccountRepository : AccountRepository {
    private val accounts = mutableListOf<Account>()

    override suspend fun create(account: Account) {
        require(accounts.none { it.username.equals(account.username, ignoreCase = true) }) { "Username already exists" }
        accounts += account.copy(accessToken = "")
    }

    override suspend fun findById(id: String): Account? = accounts.firstOrNull { it.id == id }

    override suspend fun findByUsername(username: String): Account? =
        accounts.firstOrNull { it.username.equals(username, ignoreCase = true) }

    override suspend fun findByPhoneKey(phoneKey: String): Account? = accounts.firstOrNull { it.phoneKey == phoneKey }

    override suspend fun setPhoneDiscoverable(id: String, discoverable: Boolean) {
        replace(id) { it.copy(phoneDiscoverable = discoverable) }
    }

    override suspend fun updateDescriptor(accountId: String, deviceId: String, descriptor: SignedDescriptor) {
        replace(accountId) { account ->
            account.copy(devices = account.devices.map { device ->
                if (device.bundle.deviceId == deviceId) device.copy(descriptor = descriptor) else device
            })
        }
    }

    override suspend fun markDeleted(id: String, deletedAt: Instant) {
        replace(id) { it.copy(deletedAt = deletedAt, accessToken = "") }
    }

    private fun replace(id: String, transform: (Account) -> Account) {
        val index = accounts.indexOfFirst { it.id == id }
        if (index >= 0) accounts[index] = transform(accounts[index])
    }
}

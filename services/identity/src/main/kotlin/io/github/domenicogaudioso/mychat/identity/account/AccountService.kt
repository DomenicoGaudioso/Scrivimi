package io.github.domenicogaudioso.mychat.identity.account

import io.github.domenicogaudioso.mychat.identity.crypto.FieldCipher
import io.github.domenicogaudioso.mychat.identity.otp.OtpRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.Clock
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class AccountService(
    private val repository: AccountRepository,
    private val otpRepository: OtpRepository,
    private val fieldCipher: FieldCipher,
    private val hmacKey: ByteArray,
    private val clock: Clock,
) {
    private val mutex = Mutex()
    private val random = SecureRandom()

    suspend fun registerAccount(
        token: String,
        phoneE164: String,
        username: String,
        displayName: String,
        deviceBundle: DeviceBundle,
    ): Account {
        val normalizedUsername = username.trim().lowercase()
        require(USERNAME_REGEX.matches(normalizedUsername)) { "Invalid username" }
        require(displayName.length <= 80) { "Display name is too long" }
        validateBundle(deviceBundle)
        mutex.withLock {
            require(repository.findByUsername(normalizedUsername) == null) { "Username already exists" }
            val tokenHash = hmac("registration-token\n$token")
            val registration = otpRepository.findRegistrationToken(tokenHash) ?: throw SecurityException("Invalid registration token")
            val now = clock.instant()
            if (registration.consumedAt != null || !now.isBefore(registration.expiresAt)) {
                throw SecurityException("Invalid registration token")
            }
            if (!MessageDigest.isEqual(registration.phoneKey.toByteArray(), hmac("phone\n$phoneE164").toByteArray())) {
                throw SecurityException("Registration phone does not match")
            }

            val accessToken = generateToken()
            val account = Account(
                id = UUID.randomUUID().toString(),
                username = normalizedUsername,
                displayName = displayName,
                phoneCiphertext = fieldCipher.encrypt(phoneE164),
                phoneKey = registration.phoneKey,
                devices = listOf(Device(deviceBundle)),
                sessionTokenHash = hmac("session\n$accessToken"),
                createdAt = now,
                accessToken = accessToken,
            )
            repository.create(account)
            otpRepository.markRegistrationTokenConsumed(tokenHash, now)
            return account
        }
    }

    suspend fun lookupUsername(username: String): PublicAccount? =
        repository.findByUsername(username.trim().lowercase())?.active()?.public()

    suspend fun lookupPhone(phoneE164: String): PublicAccount? =
        repository.findByPhoneKey(hmac("phone\n$phoneE164"))?.active()
            ?.takeIf { it.phoneDiscoverable }?.public()

    suspend fun setPhoneDiscoverable(accountId: String, accessToken: String, discoverable: Boolean) {
        val account = authenticatedAccount(accountId, accessToken)
        repository.setPhoneDiscoverable(account.id, discoverable)
    }

    suspend fun publishDescriptor(accountId: String, deviceId: String, descriptor: SignedDescriptor) {
        require(ONION_REGEX.matches(descriptor.onionAddress)) { "Invalid onion address" }
        val account = repository.findById(accountId)?.active() ?: throw SecurityException("Unknown account")
        val device = account.devices.firstOrNull { it.bundle.deviceId == deviceId } ?: throw SecurityException("Unknown device")
        val payload = "${descriptor.onionAddress}\n$deviceId\n${descriptor.publishedAt}"
        val signature = Signature.getInstance("Ed25519")
        signature.initVerify(ed25519PublicKey(device.bundle.identityKey))
        signature.update(payload.toByteArray(Charsets.UTF_8))
        val signatureBytes = decode(descriptor.signature, 64)
        if (!signature.verify(signatureBytes)) throw SecurityException("Invalid descriptor signature")
        repository.updateDescriptor(accountId, deviceId, descriptor)
    }

    suspend fun deleteAccount(accountId: String, accessToken: String) {
        val account = authenticatedAccount(accountId, accessToken)
        repository.markDeleted(account.id, clock.instant())
    }

    private suspend fun authenticatedAccount(accountId: String, accessToken: String): Account {
        val account = repository.findById(accountId)?.active() ?: throw SecurityException("Unknown account")
        val actual = hmac("session\n$accessToken")
        if (accessToken.isBlank() || !MessageDigest.isEqual(actual.toByteArray(), account.sessionTokenHash.toByteArray())) {
            throw SecurityException("Invalid account session")
        }
        return account
    }

    private fun validateBundle(bundle: DeviceBundle) {
        UUID.fromString(bundle.deviceId)
        decode(bundle.identityKey, 32)
        decode(bundle.signedPreKey, 32)
        decode(bundle.signedPreKeySignature, 64)
        require(bundle.oneTimePreKeys.size <= 100) { "Too many one-time prekeys" }
        bundle.oneTimePreKeys.forEach { decode(it, 32) }
        require(bundle.oneTimePreKeys.sumOf { it.length } <= 65_536) { "Device bundle is too large" }
    }

    private fun ed25519PublicKey(encoded: String): java.security.PublicKey {
        val raw = decode(encoded, 32)
        val prefix = "302a300506032b6570032100".chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(prefix + raw))
    }

    private fun decode(value: String, expectedSize: Int): ByteArray =
        Base64.getDecoder().decode(value).also { require(it.size == expectedSize) { "Invalid key size" } }

    private fun Account.active(): Account? = if (deletedAt == null) this else null

    private fun Account.public(): PublicAccount = PublicAccount(
        id = id,
        username = username,
        displayName = displayName,
        devices = devices.map { PublicDevice(it.bundle, it.descriptor) },
    )

    private fun hmac(value: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hmacKey, "HmacSHA256"))
        return mac.doFinal(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun generateToken(): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))

    private companion object {
        val USERNAME_REGEX = Regex("^[a-z0-9_]{3,32}$")
        val ONION_REGEX = Regex("^[a-z2-7]{56}\\.onion$")
    }
}

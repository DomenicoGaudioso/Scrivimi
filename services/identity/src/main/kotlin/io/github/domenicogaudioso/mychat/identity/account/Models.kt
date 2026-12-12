package io.github.domenicogaudioso.mychat.identity.account

import java.time.Instant

data class DeviceBundle(
    val deviceId: String,
    val identityKey: String,
    val signedPreKey: String,
    val signedPreKeySignature: String,
    val oneTimePreKeys: List<String>,
)

data class SignedDescriptor(
    val onionAddress: String,
    val signature: String,
    val publishedAt: Instant,
)

data class Device(
    val bundle: DeviceBundle,
    val descriptor: SignedDescriptor? = null,
)

data class Account(
    val id: String,
    val username: String,
    val displayName: String,
    val phoneCiphertext: String,
    val phoneKey: String,
    val phoneDiscoverable: Boolean = false,
    val devices: List<Device>,
    val sessionTokenHash: String,
    val createdAt: Instant = Instant.now(),
    val deletedAt: Instant? = null,
    val accessToken: String = "",
)

data class PublicDevice(
    val bundle: DeviceBundle,
    val descriptor: SignedDescriptor?,
)

data class PublicAccount(
    val id: String,
    val username: String,
    val displayName: String,
    val devices: List<PublicDevice>,
)

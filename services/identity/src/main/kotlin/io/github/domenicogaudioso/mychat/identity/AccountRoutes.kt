package io.github.domenicogaudioso.mychat.identity

import io.github.domenicogaudioso.mychat.identity.account.Account
import io.github.domenicogaudioso.mychat.identity.account.AccountService
import io.github.domenicogaudioso.mychat.identity.account.DeviceBundle
import io.github.domenicogaudioso.mychat.identity.account.PublicAccount
import io.github.domenicogaudioso.mychat.identity.account.SignedDescriptor
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
private data class DeviceBundleDto(
    val deviceId: String,
    val identityKey: String,
    val signedPreKey: String,
    val signedPreKeySignature: String,
    val oneTimePreKeys: List<String>,
)

@Serializable
private data class DescriptorDto(val onionAddress: String, val signature: String, val publishedAt: String)

@Serializable
private data class PublicDeviceDto(val bundle: DeviceBundleDto, val descriptor: DescriptorDto?)

@Serializable
private data class PublicAccountDto(
    val id: String,
    val username: String,
    val displayName: String,
    val devices: List<PublicDeviceDto>,
)

@Serializable
private data class RegistrationRequest(
    val token: String,
    val phone: String,
    val username: String,
    val displayName: String,
    val deviceBundle: DeviceBundleDto,
)

@Serializable
private data class RegistrationResponse(val account: PublicAccountDto, val accessToken: String)

@Serializable
private data class PhoneLookupRequest(val phone: String)

@Serializable
private data class AccountRequest(val accountId: String)

@Serializable
private data class VisibilityRequest(val discoverable: Boolean)

@Serializable
private data class StatusDto(val status: String)

@Serializable
private data class ErrorDto(val error: String)

fun Route.accountRoutes(accountService: AccountService) {
    post("/v1/accounts") {
        val request = call.receive<RegistrationRequest>()
        try {
            val account = accountService.registerAccount(
                request.token,
                request.phone,
                request.username,
                request.displayName,
                request.deviceBundle.model(),
            )
            call.respond(HttpStatusCode.Created, RegistrationResponse(account.publicDto(), account.accessToken))
        } catch (_: SecurityException) {
            call.respond(HttpStatusCode.Unauthorized, ErrorDto("invalid_registration"))
        } catch (_: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, ErrorDto("invalid_account"))
        }
    }

    get("/v1/users/by-username/{username}") {
        val account = accountService.lookupUsername(call.parameters["username"].orEmpty())
        if (account == null) call.respond(HttpStatusCode.NotFound, ErrorDto("not_found"))
        else call.respond(account.dto())
    }

    post("/v1/lookup/phone") {
        val account = accountService.lookupPhone(call.receive<PhoneLookupRequest>().phone)
        if (account == null) call.respond(HttpStatusCode.NotFound, ErrorDto("not_found"))
        else call.respond(account.dto())
    }

    put("/v1/accounts/{accountId}/devices/{deviceId}/descriptor") {
        val request = call.receive<DescriptorDto>()
        try {
            accountService.publishDescriptor(
                call.parameters["accountId"].orEmpty(),
                call.parameters["deviceId"].orEmpty(),
                SignedDescriptor(request.onionAddress, request.signature, Instant.parse(request.publishedAt)),
            )
            call.respond(StatusDto("published"))
        } catch (_: SecurityException) {
            call.respond(HttpStatusCode.Forbidden, ErrorDto("invalid_descriptor"))
        } catch (_: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, ErrorDto("invalid_descriptor"))
        }
    }

    patch("/v1/accounts/{accountId}/phone-visibility") {
        try {
            accountService.setPhoneDiscoverable(
                call.parameters["accountId"].orEmpty(),
                call.bearerToken(),
                call.receive<VisibilityRequest>().discoverable,
            )
            call.respond(StatusDto("updated"))
        } catch (_: SecurityException) {
            call.respond(HttpStatusCode.Unauthorized, ErrorDto("unauthorized"))
        }
    }

    delete("/v1/account") {
        try {
            accountService.deleteAccount(call.receive<AccountRequest>().accountId, call.bearerToken())
            call.respond(StatusDto("deleted"))
        } catch (_: SecurityException) {
            call.respond(HttpStatusCode.Unauthorized, ErrorDto("unauthorized"))
        }
    }
}

private fun DeviceBundleDto.model() = DeviceBundle(deviceId, identityKey, signedPreKey, signedPreKeySignature, oneTimePreKeys)

private fun DeviceBundle.dto() = DeviceBundleDto(deviceId, identityKey, signedPreKey, signedPreKeySignature, oneTimePreKeys)

private fun SignedDescriptor.dto() = DescriptorDto(onionAddress, signature, publishedAt.toString())

private fun Account.publicDto() = PublicAccountDto(
    id,
    username,
    displayName,
    devices.map { PublicDeviceDto(it.bundle.dto(), it.descriptor?.dto()) },
)

private fun PublicAccount.dto() = PublicAccountDto(
    id,
    username,
    displayName,
    devices.map { PublicDeviceDto(it.bundle.dto(), it.descriptor?.dto()) },
)

private fun io.ktor.server.application.ApplicationCall.bearerToken(): String =
    request.headers["Authorization"]?.removePrefix("Bearer ").orEmpty()

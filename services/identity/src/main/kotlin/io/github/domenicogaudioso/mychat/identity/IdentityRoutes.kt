package io.github.domenicogaudioso.mychat.identity

import io.github.domenicogaudioso.mychat.identity.otp.OtpRequestResult
import io.github.domenicogaudioso.mychat.identity.otp.OtpService
import io.github.domenicogaudioso.mychat.identity.otp.OtpVerificationResult
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.serialization.Serializable

@Serializable
private data class OtpRequest(val phone: String)

@Serializable
private data class OtpVerification(val phone: String, val code: String)

@Serializable
private data class StatusResponse(val status: String)

@Serializable
private data class ErrorResponse(val error: String)

@Serializable
private data class RegistrationTokenResponse(val registrationToken: String, val expiresAt: String)

fun Route.identityRoutes(otpService: OtpService) {
    post("/v1/otp/request") {
        val request = call.receive<OtpRequest>()
        val result = try {
            otpService.requestOtp(request.phone)
        } catch (_: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("invalid_phone"))
            return@post
        }

        when (result) {
            OtpRequestResult.Accepted -> call.respond(HttpStatusCode.Accepted, StatusResponse("accepted"))
            is OtpRequestResult.Throttled -> {
                call.response.header(HttpHeaders.RetryAfter, result.retryAfterSeconds.toString())
                call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("rate_limited"))
            }
        }
    }

    post("/v1/otp/verify") {
        val request = call.receive<OtpVerification>()
        when (val result = otpService.verifyOtp(request.phone, request.code)) {
            is OtpVerificationResult.Verified -> call.respond(
                RegistrationTokenResponse(result.token, result.expiresAt.toString()),
            )
            OtpVerificationResult.Invalid -> call.respond(
                HttpStatusCode.Unauthorized,
                ErrorResponse("invalid_or_expired"),
            )
        }
    }
}

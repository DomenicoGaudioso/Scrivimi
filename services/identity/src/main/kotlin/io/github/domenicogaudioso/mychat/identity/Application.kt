package io.github.domenicogaudioso.mychat.identity

import io.github.domenicogaudioso.mychat.identity.config.createOtpService
import io.github.domenicogaudioso.mychat.identity.otp.OtpService
import io.ktor.http.ContentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

fun main() {
    val otpService = createOtpService()
    embeddedServer(Netty, port = 8080) { module(otpService) }.start(wait = true)
}

fun Application.module(otpService: OtpService? = null) {
    install(ContentNegotiation) { json() }
    routing {
        get("/health") {
            call.respondText("{\"status\":\"ok\"}", ContentType.Application.Json)
        }
        if (otpService != null) identityRoutes(otpService)
    }
}

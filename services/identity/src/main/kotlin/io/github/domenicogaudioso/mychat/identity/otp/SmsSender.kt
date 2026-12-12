package io.github.domenicogaudioso.mychat.identity.otp

interface SmsSender {
    suspend fun sendCode(phoneE164: String, code: String)
}

class FakeSmsSender : SmsSender {
    override suspend fun sendCode(phoneE164: String, code: String) = Unit
}

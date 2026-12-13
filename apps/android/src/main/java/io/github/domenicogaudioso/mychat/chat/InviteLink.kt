package io.github.domenicogaudioso.mychat.chat

object InviteLink {
    const val LANDING = "https://domenicogaudioso.github.io/Scrivimi/invito.html"
    const val APK = "https://github.com/DomenicoGaudioso/Scrivimi/releases/latest/download/Scrivimi.apk"
    const val REPO = "https://github.com/DomenicoGaudioso/Scrivimi"

    fun https(payload: String): String = "$LANDING#data=$payload"
    fun deepLink(payload: String): String = "scrivimi://contact?data=$payload"

    fun extractPayload(code: String): String {
        val trimmed = code.trim()
        val fragment = trimmed.substringAfter('#', "")
        val base = when {
            fragment.isNotEmpty() -> fragment
            trimmed.startsWith("SCRIVIMI:") -> trimmed.removePrefix("SCRIVIMI:")
            else -> trimmed
        }
        return base.substringAfter("data=", base).trim()
    }
}

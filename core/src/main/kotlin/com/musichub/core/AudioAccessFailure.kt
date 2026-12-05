package com.musichub.core

import java.io.IOException
import java.util.Locale

enum class AccessStatus { UNPLAYABLE, ERROR, LOGIN_REQUIRED, LIVE_STREAM_OFFLINE, UNKNOWN }
enum class AccessReason {
    UNAVAILABLE, APP_REJECTED, REGION, AGE, PRIVATE, PREMIUM, PAID, ACCOUNT, BOT, LOGIN, TEMPORARY, UNKNOWN
}

data class AudioAccessFailure(val status: AccessStatus, val reason: AccessReason) {
    fun labels(): Map<String, String> = mapOf("playability" to status.name, "reason" to reason.name)
}

class AudioAccessException(val failure: AudioAccessFailure, cause: Throwable) :
    IOException("YouTube audio unavailable", cause)

/** Only allowlisted categories are retained; arbitrary upstream text is never exported. */
fun classifyAudioAccessFailure(type: String, message: String?): AudioAccessFailure {
    val prefix = message.orEmpty().substringBefore(':').removePrefix("Got error ").trim().uppercase(Locale.ROOT)
    val status = AccessStatus.entries.firstOrNull { it.name == prefix } ?: AccessStatus.UNKNOWN
    val reason = message.orEmpty().lowercase(Locale.ROOT)
    val category = when (type) {
        "AgeRestrictedContentException" -> AccessReason.AGE
        "PrivateContentException" -> AccessReason.PRIVATE
        "YoutubeMusicPremiumContentException" -> AccessReason.PREMIUM
        "PaidContentException" -> AccessReason.PAID
        "GeographicRestrictionException" -> AccessReason.REGION
        "AccountTerminatedException" -> AccessReason.ACCOUNT
        "SignInConfirmNotBotException" -> AccessReason.BOT
        else -> when {
            "a bot" in reason -> AccessReason.BOT
            "latest version of youtube" in reason || "not available on this app" in reason ||
                "not available on this client" in reason -> AccessReason.APP_REJECTED
            "try again later" in reason || "temporarily unavailable" in reason -> AccessReason.TEMPORARY
            "not available" in reason || "unavailable" in reason -> AccessReason.UNAVAILABLE
            status == AccessStatus.LOGIN_REQUIRED -> AccessReason.LOGIN
            else -> AccessReason.UNKNOWN
        }
    }
    return AudioAccessFailure(status, category)
}

fun Throwable.audioAccessFailure(): AudioAccessFailure? {
    var current: Throwable? = this
    repeat(12) {
        val error = current ?: return null
        if (error is AudioAccessException) return error.failure
        current = error.cause?.takeUnless { it === error }
    }
    return null
}

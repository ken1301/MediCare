package com.example.medicare.core.data.network

import java.io.IOException
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Response

fun <T> Response<ApiResponse<T>>.requireData(
    fallback: String,
    missingDataMessage: String = "Thiếu dữ liệu phản hồi"
): T {
    if (!isSuccessful) {
        throw IllegalStateException(errorMessage(fallback))
    }
    return body().requireData(fallback, missingDataMessage)
}

fun <T> Response<ApiResponse<List<T>>>.requireList(fallback: String): List<T> {
    if (!isSuccessful) {
        throw IllegalStateException(errorMessage(fallback))
    }
    return body().requireList(fallback)
}

fun <T> Response<ApiResponse<T>>.requireSuccess(fallback: String) {
    if (!isSuccessful) {
        throw IllegalStateException(errorMessage(fallback))
    }
    body().requireSuccess(fallback)
}

fun <T> ApiResponse<T>?.requireData(
    fallback: String,
    missingDataMessage: String = "Thiếu dữ liệu phản hồi"
): T {
    val envelope = this ?: throw IllegalStateException(fallback)
    val message = envelope.message
    val safeMessage = message?.takeIf { it.isNotBlank() && isSafeUserMessage(it) }
    if (!envelope.success) {
        throw IllegalStateException(safeMessage ?: fallback)
    }
    if (envelope.data != null) {
        return envelope.data
    }
    val exceptionMessage = when {
        safeMessage != null -> safeMessage
        message.isNullOrBlank() -> missingDataMessage
        else -> fallback
    }
    throw IllegalStateException(exceptionMessage)
}

fun <T> ApiResponse<List<T>>?.requireList(fallback: String): List<T> {
    val envelope = this ?: throw IllegalStateException(fallback)
    if (!envelope.success) {
        val safeMessage = envelope.message?.takeIf { it.isNotBlank() && isSafeUserMessage(it) }
        throw IllegalStateException(safeMessage ?: fallback)
    }
    return envelope.data.orEmpty()
}

fun <T> ApiResponse<T>?.requireSuccess(fallback: String) {
    val envelope = this ?: throw IllegalStateException(fallback)
    if (!envelope.success) {
        val safeMessage = envelope.message?.takeIf { it.isNotBlank() && isSafeUserMessage(it) }
        throw IllegalStateException(safeMessage ?: fallback)
    }
}

fun Response<*>.errorMessage(fallback: String): String {
    val envelopeMessage = runCatching {
        (body() as? ApiResponse<*>)?.message
    }.getOrNull()
    if (!envelopeMessage.isNullOrBlank() && isSafeUserMessage(envelopeMessage)) return envelopeMessage

    val rawError = runCatching { errorBody()?.string() }.getOrNull()
    val safeMessage = safeServerMessage(rawError, "")
    if (safeMessage.isNotBlank()) return safeMessage

    val codeSuffix = code().takeIf { it > 0 }?.let { " ($it)" }.orEmpty()
    return fallback + codeSuffix
}

fun safeServerMessage(rawError: String?, fallback: String): String {
    val parsedMessage = parseErrorMessage(rawError)
    return parsedMessage?.takeIf { it.isNotBlank() && isSafeUserMessage(it) } ?: fallback
}

fun safeUserMessage(rawMessage: String?, fallback: String): String {
    val message = rawMessage?.trim()?.takeIf { it.length <= MAX_USER_MESSAGE_LENGTH }
    return message?.takeIf(::isSafeUserMessage) ?: fallback
}

fun Throwable.userMessage(fallback: String): String {
    if (this is IOException) {
        return fallback
    }

    if (this is HttpException) {
        val rawError = runCatching { response()?.errorBody()?.string() }.getOrNull()
        val safeMessage = safeServerMessage(rawError, "")
        if (safeMessage.isNotBlank()) {
            return safeMessage
        }

        val codeSuffix = code().takeIf { it > 0 }?.let { " ($it)" }.orEmpty()
        return fallback + codeSuffix
    }

    val rawMsg = localizedMessage?.takeIf { it.isNotBlank() }
        ?: message?.takeIf { it.isNotBlank() }

    return safeUserMessage(rawMsg, fallback)
}

fun Throwable.userException(fallback: String): Exception {
    return if (this is Exception) {
        Exception(userMessage(fallback), this)
    } else {
        Exception(userMessage(fallback))
    }
}

private fun parseErrorMessage(rawError: String?): String? {
    if (rawError.isNullOrBlank()) return null

    val jsonParsed = runCatching {
        val json = JSONObject(rawError)
        sequenceOf(
            json.optString("message"),
            json.optString("error"),
            json.optString("detail")
        ).firstOrNull { it.isNotBlank() }
    }.getOrNull()

    if (!jsonParsed.isNullOrBlank()) return jsonParsed

    for (key in listOf("message", "error", "detail")) {
        val regex = Regex(""""$key"\s*:\s*"([^"\\]*(?:\\.[^"\\]*)*)"""")
        val match = regex.find(rawError)
        if (match != null) {
            val value = match.groupValues[1]
            if (value.isNotBlank()) return value
        }
    }

    return null
}

private fun isSafeUserMessage(msg: String): Boolean {
    if (msg.isBlank()) return false
    if (msg.contains("://")) return false
    if (msg.contains("SQL", ignoreCase = true)) return false
    if (msg.contains("Exception", ignoreCase = true)) return false
    if (msg.contains("Caused by", ignoreCase = true)) return false
    if (msg.contains(".java:") || msg.contains(".kt:")) return false
    if (msg.contains("\tat ") || STACK_TRACE_REGEX.containsMatchIn(msg)) return false
    return true
}

private const val MAX_USER_MESSAGE_LENGTH = 240

private val STACK_TRACE_REGEX = Regex("""\bat\s+([a-zA-Z_][a-zA-Z0-9_]*\.)+[a-zA-Z_][a-zA-Z0-9_]*\s*\(""")

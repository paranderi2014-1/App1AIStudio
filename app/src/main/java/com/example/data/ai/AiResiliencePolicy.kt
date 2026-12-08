package com.example.data.ai

import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

enum class AiFailureKind {
    QUOTA_EXCEEDED,
    TRANSIENT_OVERLOAD,
    APP_CHECK_OR_AUTH,
    INVALID_REQUEST,
    OTHER
}

object AiResiliencePolicy {

    private val QUOTA_STATUS_REGEX = Regex("\\b429\\b")
    private val OVERLOAD_STATUS_REGEX = Regex("\\b(?:503|504)\\b")
    private val AUTH_STATUS_REGEX = Regex("\\b(?:401|403)\\b")
    private val BAD_REQUEST_STATUS_REGEX = Regex("\\b400\\b")

    private val QUOTA_PHRASES = listOf(
        "resource_exhausted",
        "resource exhausted",
        "quota",
        "rate limit",
        "ratelimit",
        "too many requests"
    )

    private val OVERLOAD_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "deadline exceeded",
        "timed out",
        "timeout"
    )

    fun classifyFailure(throwable: Throwable): AiFailureKind {
        val chain = generateSequence(throwable) { it.cause }.toList()

        if (chain.any { it is QuotaExceededException }) {
            return AiFailureKind.QUOTA_EXCEEDED
        }
        if (chain.any { it is TimeoutCancellationException || it is RequestTimeoutException }) {
            return AiFailureKind.TRANSIENT_OVERLOAD
        }

        val combinedMsg = chain
            .mapNotNull { it.message }
            .joinToString(" | ")
            .lowercase()

        if ("app check" in combinedMsg || AUTH_STATUS_REGEX.containsMatchIn(combinedMsg)) {
            return AiFailureKind.APP_CHECK_OR_AUTH
        }
        if (BAD_REQUEST_STATUS_REGEX.containsMatchIn(combinedMsg)) {
            return AiFailureKind.INVALID_REQUEST
        }
        if (QUOTA_STATUS_REGEX.containsMatchIn(combinedMsg) || QUOTA_PHRASES.any { it in combinedMsg }) {
            return AiFailureKind.QUOTA_EXCEEDED
        }
        if (OVERLOAD_STATUS_REGEX.containsMatchIn(combinedMsg) || OVERLOAD_PHRASES.any { it in combinedMsg }) {
            return AiFailureKind.TRANSIENT_OVERLOAD
        }
        if (chain.any { it is ServerException }) {
            return AiFailureKind.OTHER
        }
        return AiFailureKind.OTHER
    }

    fun isRetryableOrFailover(throwable: Throwable): Boolean {
        if (throwable is CancellationException && throwable !is TimeoutCancellationException) {
            return false
        }
        return when (classifyFailure(throwable)) {
            AiFailureKind.QUOTA_EXCEEDED, AiFailureKind.TRANSIENT_OVERLOAD -> true
            AiFailureKind.APP_CHECK_OR_AUTH, AiFailureKind.INVALID_REQUEST, AiFailureKind.OTHER -> false
        }
    }

    fun formatSpanishError(
        throwable: Throwable,
        attemptedModels: List<String> = emptyList()
    ): String {
        val chainModels = attemptedModels.distinct().joinToString(" → ")
        return when (classifyFailure(throwable)) {
            AiFailureKind.QUOTA_EXCEEDED -> buildString {
                append("Cuota de Gemini temporalmente excedida (HTTP 429 / RESOURCE_EXHAUSTED).")
                if (chainModels.isNotBlank()) {
                    append(" Se intentó automáticamente con: $chainModels.")
                }
                append(" Tu consulta se conservó: aguarda unos segundos y pulsa Reintentar o usa el modo ligero.")
            }

            AiFailureKind.TRANSIENT_OVERLOAD -> buildString {
                append("El servicio de IA tardó en responder o presenta alta demanda temporal.")
                if (chainModels.isNotBlank()) {
                    append(" Modelos intentados: $chainModels.")
                }
                append(" Tu consulta se conservó; pulsa Reintentar.")
            }

            AiFailureKind.APP_CHECK_OR_AUTH ->
                "Verificación de App Check o autorización rechazada (HTTP 401/403). Verifica la configuración de App Check y tu sesión de Google."

            AiFailureKind.INVALID_REQUEST ->
                "La consulta fue rechazada por formato o tamaño (HTTP 400). Reduce el texto adjunto o reformula la pregunta."

            AiFailureKind.OTHER ->
                throwable.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "No se pudo completar la consulta jurídica. Pulsa Reintentar."
        }
    }
}

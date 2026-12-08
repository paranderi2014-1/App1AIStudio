package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class LegalQueryMode(val label: String, val modelLabel: String, val description: String) {
    RESPUESTA_FUNDAMENTADA(
        "Respuesta Fundamentada",
        "gemini-4-hydrogen",
        "Consulta jurídica con trazabilidad a normas del corpus y fuentes oficiales."
    ),
    INVESTIGACION_PROFUNDA(
        "Investigación Profunda",
        "gemini-4-hydrogen (Alto)",
        "Análisis doctrinal, concordancias normativas y criterios jurisprudenciales divergentes."
    ),
    ANALISIS_EXPEDIENTE(
        "Análisis de Expediente",
        "gemini-4-hydrogen",
        "Contraste de hechos, plazos, contradicciones y pruebas en documentos."
    ),
    REDACCION(
        "Redacción Jurídica",
        "gemini-4-hydrogen",
        "Borradores procesales o contractuales distinguiendo texto sugerido y datos faltantes."
    ),
    COMPARACION(
        "Comparación Normativa",
        "gemini-4-hydrogen",
        "Contraste entre redacción original, texto modificado, cláusulas o fallos."
    ),
    EXPLICACION_SENCILLA(
        "Informe al Cliente",
        "gemini-3.5-flash-lite",
        "Traducción a lenguaje claro y síntesis ejecutiva para clientes o directorios."
    ),
    SEARCH_GROUNDING(
        "Fuentes Web CSJ/BACN",
        "gemini-4-hydrogen",
        "Búsqueda web en fuentes paraguayas oficiales."
    ),
    HIGH_THINKING(
        "Pensamiento Profundo",
        "gemini-4-hydrogen (Alto)",
        "Razonamiento jurídico extendido."
    );

    companion object {
        val primaryModes = listOf(
            RESPUESTA_FUNDAMENTADA,
            INVESTIGACION_PROFUNDA,
            ANALISIS_EXPEDIENTE,
            REDACCION,
            COMPARACION,
            EXPLICACION_SENCILLA
        )

        fun safeFrom(raw: String): LegalQueryMode =
            entries.firstOrNull { it.name == raw } ?: RESPUESTA_FUNDAMENTADA
    }
}

@Keep
@IgnoreExtraProperties
data class ConversationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val fuero: String = "General",
    val mode: String = LegalQueryMode.RESPUESTA_FUNDAMENTADA.name,
    val lastPreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "USER",
    val text: String = "",
    val thinkingSummary: String? = null,
    val modelUsed: String = "",
    val citations: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedCitationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val fuero: String = "",
    val sourceName: String = "",
    val sourceUrl: String = "",
    val excerpt: String = "",
    val academicNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomDocumentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val fuero: String = "",
    val sourceType: String = "IMPORTADO",
    val chunkCount: Long = 1L,
    val charCount: Long = 0L,
    val summary: String = "",
    val sha256: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LegalCaseRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val caratula: String = "",
    val expedienteNro: String = "",
    val fuero: String = "Civil y Comercial",
    val juzgado: String = "",
    val circunscripcion: String = "1ª Circunscripción — Capital",
    val estado: String = "ACTIVO",
    val riesgoNivel: String = "MEDIO",
    val involucraNinez: Boolean = false,
    val resumen: String = "",
    val siguientePaso: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProceduralDeadlineRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val caseId: String = "",
    val titulo: String = "",
    val fuero: String = "Civil y Comercial (CPC)",
    val tipoPlazo: String = "",
    val fechaNotificacion: String = "",
    val fechaVencimiento: String = "",
    val fechaGracia: String = "",
    val fundamentoLegal: String = "",
    val estado: String = "PENDIENTE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CorpusValidationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val documentId: String = "",
    val documentTitle: String = "",
    val estadoNormativo: String = "por_verificar",
    val estadoEditorial: String = "en_revision",
    val revisorNombre: String = "",
    val sha256: String = "",
    val fuenteUrl: String = "",
    val observaciones: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditEventRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accion: String = "",
    val modulo: String = "",
    val detalle: String = "",
    val recursoId: String = "",
    val estado: String = "OK",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MessagingDeviceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val fcmToken: String = "",
    val platform: String = "ANDROID",
    val appVersion: String = "1.0",
    val notificationsEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScheduledNotificationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dedupKey: String = "",
    val category: String = "VENCIMIENTO",
    val title: String = "",
    val body: String = "",
    val resourceId: String = "",
    val scheduledAtIso: String = "",
    val scheduledEpochMs: Long = 0L,
    val status: String = "PROGRAMADA",
    val sentCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)


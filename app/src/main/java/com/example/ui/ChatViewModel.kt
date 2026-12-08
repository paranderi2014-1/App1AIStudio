package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiResiliencePolicy
import com.example.data.ai.LegalAiQuotaOrServiceException
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class StructuredLegalAnswer(
    val titulo: String,
    val resumenEjecutivo: String,
    val normativaAplicable: List<String>,
    val analisisJuridico: String,
    val fuentesOficiales: List<String>,
    val nivelConfiabilidad: String = "Requiere cotejo oficial",
    val requiereCotejo: Boolean = true,
    val abstencionMotivo: String = "",
    val advertenciaAcademica: String,
    val modelUsed: String = "gemini-4-hydrogen"
)

data class StructuredChatMessage(
    val id: String,
    val isFromUser: Boolean,
    val rawText: String,
    val structuredAnswer: StructuredLegalAnswer? = null
)

sealed interface ChatUiState {
    data object Idle : ChatUiState
    data class Loading(val pendingMessages: List<StructuredChatMessage>) : ChatUiState
    data class Success(val messages: List<StructuredChatMessage>) : ChatUiState
    data class Error(
        val message: String,
        val previousMessages: List<StructuredChatMessage>,
        val isQuotaExceeded: Boolean = false,
        val failedQuery: String = ""
    ) : ChatUiState
}

class ChatViewModel : ViewModel() {

    private companion object {
        const val TAG = "ChatViewModel"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val TERTIARY_MODEL = "gemini-3.8-flash"
        const val PRIMARY_TIMEOUT_MS = 22_000L
        const val FALLBACK_TIMEOUT_MS = 20_000L
        const val TERTIARY_TIMEOUT_MS = 18_000L
        const val BACKOFF_FIRST_MS = 1_100L
        const val BACKOFF_SECOND_MS = 1_600L
    }

    private val legalResponseSchema = Schema.obj(
        properties = mapOf(
            "titulo" to Schema.string(description = "Título jurídico breve de la consulta en castellano"),
            "resumenEjecutivo" to Schema.string(description = "Síntesis directa de la respuesta jurídica"),
            "normativaAplicable" to Schema.array(
                items = Schema.string(),
                description = "Lista de artículos, leyes y códigos paraguayos aplicables"
            ),
            "analisisJuridico" to Schema.string(description = "Desarrollo doctrinal, procesal y sistemático según prelación CN Art. 137"),
            "fuentesOficiales" to Schema.array(
                items = Schema.string(),
                description = "Referencias oficiales de Gaceta Oficial, BACN, Poder Judicial o Corte Suprema de Justicia"
            ),
            "nivelConfiabilidad" to Schema.string(
                description = "Estado: 'Verificado con fuente', 'Requiere cotejo oficial' o 'Abstención parcial'"
            ),
            "requiereCotejo" to Schema.boolean(description = "Indica si exige cotejo en texto íntegro oficial antes de actuar"),
            "abstencionMotivo" to Schema.string(description = "Si faltan datos o norma no verificable, explicar abstención"),
            "advertenciaAcademica" to Schema.string(description = "Nota de alcance profesional y responsabilidad letrada")
        ),
        optionalProperties = listOf("abstencionMotivo", "advertenciaAcademica")
    )

    private val systemPromptContent = content {
        text(
            """
            Eres Corporate Gold en modo Dictamen Jurídico Estructurado, especializado exclusivamente en la legislación, códigos vigentes y jurisprudencia de la República del Paraguay.
            Responde siempre en castellano jurídico técnico y verificable.
            Aplica el orden de prelación del Art. 137 CN. Cita únicamente normativa paraguaya real (Constitución Nacional, CC Ley 1183/85, CPC Ley 1337/88, CP Ley 1160/97, CPP Ley 1286/98, CT Ley 213/93, CNA Ley 1680/01 mod. Ley 6083/2018, Acordadas CSJ) e incluye como fuentes portales oficiales (gacetaoficial.gov.py, bacn.gov.py, pj.gov.py, csj.gov.py).
            Nunca inventes artículos ni fallos; si algo requiere cotejo o no consta, indícalo en 'requiereCotejo' y 'abstencionMotivo'.
            """.trimIndent()
        )
    }

    private fun buildStructuredModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.2f
                responseMimeType = "application/json"
                responseSchema = legalResponseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPromptContent
        )

    private val primaryModel by lazy { buildStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackModel by lazy { buildStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }
    private val tertiaryModel by lazy { buildStructuredModel(TERTIARY_MODEL, ThinkingLevel.LOW) }

    private val conversationContents = mutableListOf<com.google.firebase.ai.type.Content>()
    private val messageHistory = mutableListOf<StructuredChatMessage>()
    private var lastFailedPrompt: String? = null

    private val _uiState = MutableStateFlow<ChatUiState>(ChatUiState.Idle)
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    fun sendLegalQuery(rawQuery: String, fuero: String = "General") {
        val query = rawQuery.trim()
        if (query.isEmpty() || _uiState.value is ChatUiState.Loading) return

        val userMsg = StructuredChatMessage(
            id = "u_${System.currentTimeMillis()}",
            isFromUser = true,
            rawText = query
        )
        messageHistory.add(userMsg)
        lastFailedPrompt = query

        executeStructuredCall(
            rawUserQuery = query,
            promptForModel = "Fuero / Materia: $fuero\nConsulta jurídica profesional: $query",
            preferLite = false
        )
    }

    fun retryLastQuery(fuero: String = "General", preferLite: Boolean = false) {
        val retryPrompt = lastFailedPrompt ?: return
        if (_uiState.value is ChatUiState.Loading) return
        executeStructuredCall(
            rawUserQuery = retryPrompt,
            promptForModel = "Fuero / Materia: $fuero\nConsulta jurídica profesional: $retryPrompt",
            preferLite = preferLite
        )
    }

    fun clearConversation() {
        messageHistory.clear()
        conversationContents.clear()
        lastFailedPrompt = null
        _uiState.value = ChatUiState.Idle
    }

    private data class Attempt(val name: String, val model: GenerativeModel, val timeoutMs: Long)

    private suspend fun runStreamingWithFallback(
        promptForModel: String,
        preferLite: Boolean
    ): Pair<String, String> {
        val historySnapshot = conversationContents.takeLast(8)
        suspend fun streamOnce(model: GenerativeModel): String {
            val chat = model.startChat(history = historySnapshot)
            val buf = StringBuilder()
            chat.sendMessageStream(promptForModel).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            return buf.toString()
        }

        val attempts = if (preferLite) {
            listOf(
                Attempt(FALLBACK_MODEL, fallbackModel, FALLBACK_TIMEOUT_MS),
                Attempt(TERTIARY_MODEL, tertiaryModel, TERTIARY_TIMEOUT_MS)
            )
        } else {
            listOf(
                Attempt(PRIMARY_MODEL, primaryModel, PRIMARY_TIMEOUT_MS),
                Attempt(FALLBACK_MODEL, fallbackModel, FALLBACK_TIMEOUT_MS),
                Attempt(TERTIARY_MODEL, tertiaryModel, TERTIARY_TIMEOUT_MS)
            )
        }

        val attempted = mutableListOf<String>()
        var lastError: Throwable? = null

        attempts.forEachIndexed { idx, attempt ->
            currentCoroutineContext().ensureActive()
            attempted.add(attempt.name)
            try {
                val json = withTimeout(attempt.timeoutMs) { streamOnce(attempt.model) }
                return json to attempt.name
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "Structured model ${attempt.name} timed out", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (!AiResiliencePolicy.isRetryableOrFailover(e)) {
                    throw LegalAiQuotaOrServiceException(
                        failureKind = AiResiliencePolicy.classifyFailure(e),
                        attemptedModels = attempted.toList(),
                        message = AiResiliencePolicy.formatSpanishError(e, attempted),
                        cause = e
                    )
                }
                Log.w(TAG, "Structured model ${attempt.name} transient error: ${e.message}")
            }
            if (idx < attempts.lastIndex) {
                delay(if (idx == 0) BACKOFF_FIRST_MS else BACKOFF_SECOND_MS)
            }
        }

        val err = lastError ?: IllegalStateException("Sin respuesta del modelo.")
        throw LegalAiQuotaOrServiceException(
            failureKind = AiResiliencePolicy.classifyFailure(err),
            attemptedModels = attempted.toList(),
            message = AiResiliencePolicy.formatSpanishError(err, attempted),
            cause = err
        )
    }

    private fun executeStructuredCall(
        rawUserQuery: String,
        promptForModel: String,
        preferLite: Boolean
    ) {
        viewModelScope.launch {
            _uiState.value = ChatUiState.Loading(messageHistory.toList())
            try {
                val (jsonString, usedModel) = runStreamingWithFallback(promptForModel, preferLite)
                if (jsonString.isBlank()) {
                    throw IllegalStateException("El modelo devolvió una respuesta JSON vacía.")
                }

                val parsed = parseStructuredAnswer(jsonString).copy(modelUsed = usedModel)
                val summary = buildPlainSummary(parsed)
                conversationContents.add(content("user") { text(promptForModel) })
                conversationContents.add(content("model") { text(summary) })

                val assistantMsg = StructuredChatMessage(
                    id = "a_${System.currentTimeMillis()}",
                    isFromUser = false,
                    rawText = summary,
                    structuredAnswer = parsed
                )
                messageHistory.add(assistantMsg)
                lastFailedPrompt = null
                _uiState.value = ChatUiState.Success(messageHistory.toList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Structured legal query failed", e)
                val failureKind = (e as? LegalAiQuotaOrServiceException)?.failureKind
                    ?: AiResiliencePolicy.classifyFailure(e)
                val spanishMsg = (e as? LegalAiQuotaOrServiceException)?.message
                    ?: AiResiliencePolicy.formatSpanishError(e)
                _uiState.value = ChatUiState.Error(
                    message = spanishMsg,
                    previousMessages = messageHistory.toList(),
                    isQuotaExceeded = failureKind == com.example.data.ai.AiFailureKind.QUOTA_EXCEEDED,
                    failedQuery = rawUserQuery
                )
            }
        }
    }

    private fun parseStructuredAnswer(jsonString: String): StructuredLegalAnswer {
        val json = JSONObject(jsonString)
        val normasArray = json.optJSONArray("normativaAplicable")
        val normas = if (normasArray != null) {
            (0 until normasArray.length()).mapNotNull { idx ->
                normasArray.optString(idx).takeIf { it.isNotBlank() }
            }
        } else {
            emptyList()
        }

        val fuentesArray = json.optJSONArray("fuentesOficiales")
        val fuentes = if (fuentesArray != null) {
            (0 until fuentesArray.length()).mapNotNull { idx ->
                fuentesArray.optString(idx).takeIf { it.isNotBlank() }
            }
        } else {
            emptyList()
        }

        return StructuredLegalAnswer(
            titulo = json.optString("titulo", "Dictamen Jurídico"),
            resumenEjecutivo = json.optString("resumenEjecutivo", ""),
            normativaAplicable = normas,
            analisisJuridico = json.optString("analisisJuridico", ""),
            fuentesOficiales = fuentes,
            nivelConfiabilidad = json.optString("nivelConfiabilidad", "Requiere cotejo oficial"),
            requiereCotejo = json.optBoolean("requiereCotejo", true),
            abstencionMotivo = json.optString("abstencionMotivo", ""),
            advertenciaAcademica = json.optString(
                "advertenciaAcademica",
                "Soporte jurídico Corporate Gold; exige cotejo documental y criterio del abogado responsable."
            )
        )
    }

    private fun buildPlainSummary(answer: StructuredLegalAnswer): String = buildString {
        appendLine(answer.titulo)
        appendLine("Estado: ${answer.nivelConfiabilidad}")
        appendLine()
        appendLine(answer.resumenEjecutivo)
        if (answer.normativaAplicable.isNotEmpty()) {
            appendLine()
            appendLine("Normativa aplicable:")
            answer.normativaAplicable.forEach { appendLine("• $it") }
        }
        appendLine()
        appendLine(answer.analisisJuridico)
        if (answer.abstencionMotivo.isNotBlank()) {
            appendLine()
            appendLine("Abstención / Cotejo: ${answer.abstencionMotivo}")
        }
    }.trim()
}

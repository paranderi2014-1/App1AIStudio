package com.example.data.ai

import android.util.Log
import com.example.data.local.VectorSearchMatch
import com.example.data.remote.LegalQueryMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

data class AiStreamChunk(
    val accumulatedText: String,
    val thinkingText: String = "",
    val groundingSources: List<String> = emptyList(),
    val modelUsed: String = LegalAiService.MODEL_PRIMARY,
    val isFinal: Boolean = false
)

data class GeneratedAudioPayload(
    val bytes: ByteArray,
    val mimeType: String
)

data class DocumentAnalysisResult(
    val caratulaODocumento: String,
    val partes: List<String>,
    val organoYExpediente: String,
    val fechasClave: List<String>,
    val montosYObligaciones: List<String>,
    val pretensionesOClausulas: List<String>,
    val plazosDetectados: List<String>,
    val pruebasMencionadas: List<String>,
    val contradiccionesYVacios: List<String>,
    val riesgosProcesales: List<String>,
    val segmentosOcrDudosos: List<String>,
    val resumenEjecutivo: String,
    val resumenJuridico: String,
    val cronologia: List<String>,
    val matrizHechosPruebas: List<String>,
    val modelUsed: String
)

data class LegalDraftResult(
    val titulo: String,
    val tipoDocumento: String,
    val audiencia: String,
    val borradorCompleto: String,
    val datosFaltantes: List<String>,
    val decisionesProfesionales: List<String>,
    val baseNormativaCitada: List<String>,
    val advertenciaRevision: String,
    val modelUsed: String
)

data class ProceduralScenario(
    val nombre: String,
    val descripcion: String,
    val supuestosClave: String
)

data class ProceduralStrategyResult(
    val diagnosticoInicial: String,
    val competenciaYLegitimacion: String,
    val fodaFortalezas: List<String>,
    val fodaDebilidades: List<String>,
    val fodaOportunidades: List<String>,
    val fodaAmenazas: List<String>,
    val pruebaFaltante: List<String>,
    val riesgosProcesales: List<String>,
    val escenarios: List<ProceduralScenario>,
    val hojaDeRuta: List<String>,
    val advertenciaProfesional: String,
    val modelUsed: String
)

data class ResearchDossierResult(
    val portadaTitulo: String,
    val cuestionJuridica: String,
    val metodologiaYAlcance: String,
    val marcoNormativoPrelacion: List<String>,
    val analisisSistematico: String,
    val criteriosJurisprudenciales: String,
    val conclusiones: List<String>,
    val recomendacionesPracticas: List<String>,
    val bibliografiaYFuentes: List<String>,
    val advertenciaVerificacion: String,
    val modelUsed: String
)

class LegalAiQuotaOrServiceException(
    val failureKind: AiFailureKind,
    val attemptedModels: List<String>,
    override val message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

@OptIn(PublicPreviewAPI::class)
class LegalAiService {

    companion object {
        private const val TAG = "LegalAiService"
        private const val PRIMARY_TIMEOUT_MS = 22_000L
        private const val FALLBACK_TIMEOUT_MS = 20_000L
        private const val TERTIARY_TIMEOUT_MS = 18_000L
        private const val TTS_TIMEOUT_MS = 45_000L
        private const val BACKOFF_FIRST_MS = 1_100L
        private const val BACKOFF_SECOND_MS = 1_600L

        const val MODEL_PRIMARY = "gemini-4-hydrogen"
        const val MODEL_FALLBACK = "gemini-3.5-flash-lite"
        const val MODEL_TERTIARY = "gemini-3.8-flash"
        const val MODEL_TTS = "gemini-3.1-flash-tts-preview"

        private val CORPORATE_GOLD_SYSTEM_PROMPT = """
            Eres Corporate Gold, una inteligencia jurídica de élite para abogados, escribanos, estudiantes avanzados y estudios jurídicos de la República del Paraguay.
            Reglas obligatorias de rigor jurídico, trazabilidad y veracidad:
            1. Responde siempre en castellano jurídico paraguayo claro, técnico, sobrio y verificable.
            2. Aplica el orden de prelación normativa del Art. 137 de la Constitución Nacional (Constitución -> Tratados aprobados y ratificados -> Leyes dictadas por el Congreso -> Decretos, Acordadas CSJ y Resoluciones -> Ordenanzas/Estatutos).
            3. Prioriza fuentes oficiales paraguayas: Gaceta Oficial (gacetaoficial.gov.py), BACN (bacn.gov.py/leyes-paraguayas), Poder Judicial (pj.gov.py), Corte Suprema de Justicia (csj.gov.py/portal, csj.gov.py/gestion/, csj.gov.py/jurisprudencia/, csj.gov.py/legislacion/, apps.csj.gov.py) y Congreso/SILpy (silpy.congreso.gov.py).
            4. REGLA DE ABSTENCIÓN OBLIGATORIA: Nunca inventes números de leyes, artículos, acuerdos y sentencias, ni fechas de publicación. Si el dato no está verificado en el contexto adjunto o en la búsqueda web verificable, declara explícitamente "Requiere cotejo oficial" o abstente de afirmarlo como vigente.
            5. Separa estrictamente proyectos de ley en trámite (no vigentes) de leyes promulgadas y publicadas (CN Art. 213 y CC Art. 1).
            6. Cierra cada análisis con la indicación de soporte profesional: no sustituye el criterio ni el patrocinio letrado del abogado responsable.
        """.trimIndent()
    }

    private data class ModelAttempt(
        val label: String,
        val model: GenerativeModel,
        val timeoutMs: Long
    )

    private suspend fun <T> runWithControlledFailover(
        attempts: List<ModelAttempt>,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        val attemptedLabels = mutableListOf<String>()
        var lastError: Throwable? = null

        attempts.forEachIndexed { index, attempt ->
            currentCoroutineContext().ensureActive()
            attemptedLabels.add(attempt.label)
            try {
                return withTimeout(attempt.timeoutMs) {
                    block(attempt.model, attempt.label)
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "Model ${attempt.label} timed out after ${attempt.timeoutMs}ms", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (!AiResiliencePolicy.isRetryableOrFailover(e)) {
                    throw LegalAiQuotaOrServiceException(
                        failureKind = AiResiliencePolicy.classifyFailure(e),
                        attemptedModels = attemptedLabels.toList(),
                        message = AiResiliencePolicy.formatSpanishError(e, attemptedLabels),
                        cause = e
                    )
                }
                Log.w(TAG, "Model ${attempt.label} transient failure (${AiResiliencePolicy.classifyFailure(e)}): ${e.message}")
            }

            if (index < attempts.lastIndex) {
                val backoffMs = if (index == 0) BACKOFF_FIRST_MS else BACKOFF_SECOND_MS
                delay(backoffMs)
            }
        }

        val finalError = lastError ?: IllegalStateException("Sin respuesta de los modelos configurados.")
        throw LegalAiQuotaOrServiceException(
            failureKind = AiResiliencePolicy.classifyFailure(finalError),
            attemptedModels = attemptedLabels.toList(),
            message = AiResiliencePolicy.formatSpanishError(finalError, attemptedLabels),
            cause = finalError
        )
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        tertiary: GenerativeModel? = null,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        val list = buildList {
            add(ModelAttempt(MODEL_PRIMARY, primary, PRIMARY_TIMEOUT_MS))
            add(ModelAttempt(MODEL_FALLBACK, fallback, FALLBACK_TIMEOUT_MS))
            if (tertiary != null) {
                add(ModelAttempt(MODEL_TERTIARY, tertiary, TERTIARY_TIMEOUT_MS))
            }
        }
        return runWithControlledFailover(list, block)
    }

    private fun buildTextModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        useSearchGrounding: Boolean,
        systemPrompt: String = CORPORATE_GOLD_SYSTEM_PROMPT
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        tools = if (useSearchGrounding) listOf(Tool.googleSearch()) else null,
        generationConfig = generationConfig {
            temperature = 0.25f
            thinkingConfig = thinkingConfig {
                this.thinkingLevel = thinkingLevel
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    private fun buildStructuredModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        schema: Schema,
        maxTokens: Int = 4096,
        systemPrompt: String = CORPORATE_GOLD_SYSTEM_PROMPT
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = 0.2f
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                this.thinkingLevel = thinkingLevel
            }
        },
        systemInstruction = content { text(systemPrompt) }
    )

    // Modelos principales (gemini-4-hydrogen LOW por defecto; HIGH para investigación profunda)
    private val primaryGroundedModel by lazy {
        buildTextModel(MODEL_PRIMARY, ThinkingLevel.LOW, useSearchGrounding = true)
    }
    private val fallbackGroundedModel by lazy {
        buildTextModel(MODEL_FALLBACK, ThinkingLevel.MINIMAL, useSearchGrounding = true)
    }
    private val primaryDeepResearchModel by lazy {
        buildTextModel(MODEL_PRIMARY, ThinkingLevel.HIGH, useSearchGrounding = true)
    }
    private val primaryTextModel by lazy {
        buildTextModel(MODEL_PRIMARY, ThinkingLevel.LOW, useSearchGrounding = false)
    }
    private val fallbackTextModel by lazy {
        buildTextModel(MODEL_FALLBACK, ThinkingLevel.MINIMAL, useSearchGrounding = false)
    }
    private val tertiaryTextModel by lazy {
        buildTextModel(MODEL_TERTIARY, ThinkingLevel.LOW, useSearchGrounding = false)
    }
    private val fastQueryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_FALLBACK,
            generationConfig = generationConfig {
                temperature = 0.2f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }
    private val ttsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_TTS,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("KORE"))
            }
        )
    }

    suspend fun expandLegalSearchQuery(rawQuery: String): String {
        if (rawQuery.isBlank()) return ""
        return try {
            withTimeout(12_000L) {
                val prompt = """
                    Devuelve en una sola línea (máximo 15 palabras, sin comillas ni explicación) sinónimos jurídicos y códigos paraguayos relevantes para buscar: "$rawQuery"
                """.trimIndent()
                fastQueryModel.generateContent(prompt).text.orEmpty().trim()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Query expansion skipped: ${e.message}")
            ""
        }
    }

    fun streamLegalAnswer(
        userPrompt: String,
        fuero: String,
        mode: LegalQueryMode,
        vectorContext: List<VectorSearchMatch>,
        conversationHistory: List<Pair<String, String>>,
        attachedDocumentTitle: String? = null,
        attachedDocumentText: String? = null,
        preferLiteModel: Boolean = false
    ): Flow<AiStreamChunk> = flow {
        val useGrounding = !preferLiteModel && (
            mode == LegalQueryMode.RESPUESTA_FUNDAMENTADA ||
                mode == LegalQueryMode.INVESTIGACION_PROFUNDA ||
                mode == LegalQueryMode.SEARCH_GROUNDING
            )
        val attemptChain = when {
            preferLiteModel -> listOf(
                ModelAttempt("$MODEL_FALLBACK (modo ligero)", fallbackTextModel, FALLBACK_TIMEOUT_MS),
                ModelAttempt("$MODEL_TERTIARY (respaldo)", tertiaryTextModel, TERTIARY_TIMEOUT_MS)
            )
            mode == LegalQueryMode.INVESTIGACION_PROFUNDA || mode == LegalQueryMode.HIGH_THINKING -> listOf(
                ModelAttempt("$MODEL_PRIMARY (Alto)", primaryDeepResearchModel, PRIMARY_TIMEOUT_MS),
                ModelAttempt("$MODEL_FALLBACK (Web)", fallbackGroundedModel, FALLBACK_TIMEOUT_MS),
                ModelAttempt("$MODEL_FALLBACK (corpus local)", fallbackTextModel, TERTIARY_TIMEOUT_MS)
            )
            useGrounding -> listOf(
                ModelAttempt(MODEL_PRIMARY, primaryGroundedModel, PRIMARY_TIMEOUT_MS),
                ModelAttempt("$MODEL_FALLBACK (Web)", fallbackGroundedModel, FALLBACK_TIMEOUT_MS),
                ModelAttempt("$MODEL_FALLBACK (corpus local)", fallbackTextModel, TERTIARY_TIMEOUT_MS)
            )
            else -> listOf(
                ModelAttempt(MODEL_PRIMARY, primaryTextModel, PRIMARY_TIMEOUT_MS),
                ModelAttempt(MODEL_FALLBACK, fallbackTextModel, FALLBACK_TIMEOUT_MS),
                ModelAttempt(MODEL_TERTIARY, tertiaryTextModel, TERTIARY_TIMEOUT_MS)
            )
        }

        val modeInstruction = when (mode) {
            LegalQueryMode.RESPUESTA_FUNDAMENTADA, LegalQueryMode.SEARCH_GROUNDING ->
                "MODO: Respuesta Fundamentada. Estructura obligatoria: 1) Síntesis directa 2) Marco normativo aplicable (con estado de verificación) 3) Análisis jurídico 4) Fuentes verificables y advertencia."
            LegalQueryMode.INVESTIGACION_PROFUNDA, LegalQueryMode.HIGH_THINKING ->
                "MODO: Investigación Profunda. Realiza análisis doctrinal, prelación constitucional (CN Art. 137), concordancias normativas y posibles criterios divergentes."
            LegalQueryMode.ANALISIS_EXPEDIENTE ->
                "MODO: Análisis de Expediente. Identifica hechos probados, puntos controvertidos, vacíos probatorios, riesgos procesales y contradicciones en el documento adjunto."
            LegalQueryMode.REDACCION ->
                "MODO: Redacción Jurídica. Etiqueta claramente [TEXTO SUGERIDO], [DATO FALTANTE] y [DECISIÓN PROFESIONAL]."
            LegalQueryMode.COMPARACION ->
                "MODO: Comparación Normativa o Contractual. Contrasta texto original vs. modificado, diferencias de riesgo y efectos temporales."
            LegalQueryMode.EXPLICACION_SENCILLA ->
                "MODO: Informe Sencillo para Cliente. Traduce el problema jurídico a lenguaje claro, ejecutivo y honesto sin perder rigor."
        }

        val contextBlock = buildString {
            if (vectorContext.isNotEmpty()) {
                appendLine("=== FRAGMENTOS RECUPERADOS DEL CORPUS JURÍDICO ===")
                vectorContext.take(4).forEachIndexed { idx, match ->
                    val projectTag = if (match.chunk.isLegislativeProject) " [PROYECTO NO VIGENTE]" else ""
                    appendLine(
                        "[${idx + 1}] ${match.chunk.documentTitle} | ${match.chunk.articleRef} | Estado: ${match.chunk.normativeStatus}$projectTag | Fuente: ${match.chunk.sourceName} (${match.chunk.sourceUrl})"
                    )
                    appendLine(match.chunk.content)
                    appendLine()
                }
            }
            if (!attachedDocumentText.isNullOrBlank()) {
                appendLine("=== DOCUMENTO / EXPEDIENTE ADJUNTO (${attachedDocumentTitle ?: "Adjunto"}) ===")
                appendLine(attachedDocumentText.take(12_000))
                appendLine()
            }
        }

        val historyContents: List<Content> = conversationHistory
            .takeLast(8)
            .map { (role, msgText) ->
                val mappedRole = if (role == "USER") "user" else "model"
                content(mappedRole) { text(msgText) }
            }

        val enrichedPrompt = buildString {
            appendLine(modeInstruction)
            appendLine("Fuero / Materia: $fuero")
            if (contextBlock.isNotBlank()) appendLine(contextBlock)
            appendLine("Consulta del usuario:")
            appendLine(userPrompt)
        }

        val collectedSources = linkedSetOf<String>()
        vectorContext.take(4).forEach { match ->
            val tag = if (match.chunk.isLegislativeProject) " [Proyecto]" else " [${match.chunk.normativeStatus}]"
            collectedSources.add("${match.chunk.documentTitle} · ${match.chunk.articleRef}$tag")
        }
        if (!attachedDocumentTitle.isNullOrBlank()) {
            collectedSources.add("Adjunto: $attachedDocumentTitle")
        }

        val result = runWithControlledFailover(attemptChain) { model, activeModelName ->
            val accumulated = StringBuilder()
            val thinkingAccumulated = StringBuilder()
            val chat = model.startChat(history = historyContents)
            chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                val chunkText = chunk.text.orEmpty()
                if (chunkText.isNotEmpty()) {
                    accumulated.append(chunkText)
                }

                chunk.candidates.firstOrNull()?.content?.parts?.forEach { part ->
                    try {
                        val isThoughtMethod = part::class.java.methods.firstOrNull {
                            it.name == "isThought" || it.name == "getThought"
                        }
                        val isThought = (isThoughtMethod?.invoke(part) as? Boolean) == true
                        if (isThought) {
                            val textMethod = part::class.java.methods.firstOrNull { it.name == "getText" }
                            val t = textMethod?.invoke(part) as? String
                            if (!t.isNullOrBlank()) thinkingAccumulated.append(t)
                        }
                    } catch (_: Exception) {
                        // Safe ignore across SDK minor versions
                    }
                }

                chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks?.forEach { gChunk ->
                    gChunk.web?.let { web ->
                        val label = listOfNotNull(
                            web.title?.takeIf { it.isNotBlank() },
                            web.uri?.takeIf { it.isNotBlank() }
                        ).joinToString(" — ")
                        if (label.isNotBlank()) collectedSources.add(label)
                    }
                }

                if (accumulated.isNotEmpty()) {
                    emit(
                        AiStreamChunk(
                            accumulatedText = accumulated.toString(),
                            thinkingText = thinkingAccumulated.toString(),
                            groundingSources = collectedSources.toList(),
                            modelUsed = activeModelName,
                            isFinal = false
                        )
                    )
                }
            }
            Triple(accumulated.toString(), thinkingAccumulated.toString(), activeModelName)
        }

        if (result.first.isBlank()) {
            throw IllegalStateException("El modelo devolvió una respuesta vacía.")
        }

        emit(
            AiStreamChunk(
                accumulatedText = result.first,
                thinkingText = result.second,
                groundingSources = collectedSources.toList(),
                modelUsed = result.third,
                isFinal = true
            )
        )
    }

    // =========================================================================
    // 1. Analizador OCR Multimodal y de Expedientes (Sección 5.3)
    // =========================================================================

    private val documentAnalysisSchema = Schema.obj(
        properties = mapOf(
            "caratulaODocumento" to Schema.string(description = "Título o carátula detectada"),
            "partes" to Schema.array(Schema.string(), description = "Partes identificadas (respetando anonimización si hay menores)"),
            "organoYExpediente" to Schema.string(description = "Juzgado/Tribunal y número de expediente si consta, o 'No consta'"),
            "fechasClave" to Schema.array(Schema.string(), description = "Fechas relevantes detectadas"),
            "montosYObligaciones" to Schema.array(Schema.string(), description = "Montos, cuantías y obligaciones principales"),
            "pretensionesOClausulas" to Schema.array(Schema.string(), description = "Pretensiones o cláusulas críticas"),
            "plazosDetectados" to Schema.array(Schema.string(), description = "Plazos o vencimientos mencionados en el texto"),
            "pruebasMencionadas" to Schema.array(Schema.string(), description = "Pruebas documentales, testificales o periciales citadas"),
            "contradiccionesYVacios" to Schema.array(Schema.string(), description = "Contradicciones, vacíos documentales o lagunas detectadas"),
            "riesgosProcesales" to Schema.array(Schema.string(), description = "Riesgos procesales o contractuales observados"),
            "segmentosOcrDudosos" to Schema.array(Schema.string(), description = "Partes borrosas, ilegibles o que exigen verificación humana"),
            "resumenEjecutivo" to Schema.string(description = "Resumen ejecutivo claro en 1 párrafo"),
            "resumenJuridico" to Schema.string(description = "Resumen técnico-jurídico estructurado"),
            "cronologia" to Schema.array(Schema.string(), description = "Eventos ordenados cronológicamente"),
            "matrizHechosPruebas" to Schema.array(Schema.string(), description = "Formato 'Hecho -> Prueba asociada -> Estado/Riesgo'")
        ),
        optionalProperties = listOf("segmentosOcrDudosos", "contradiccionesYVacios")
    )

    private val primaryDocAnalyzer by lazy {
        buildStructuredModel(MODEL_PRIMARY, ThinkingLevel.LOW, documentAnalysisSchema, maxTokens = 8192)
    }
    private val fallbackDocAnalyzer by lazy {
        buildStructuredModel(MODEL_FALLBACK, ThinkingLevel.MINIMAL, documentAnalysisSchema, maxTokens = 8192)
    }

    suspend fun analyzeDocumentOrCase(
        title: String,
        rawText: String,
        inlineBytes: ByteArray?,
        mimeType: String?,
        anonymizeApplied: Boolean
    ): DocumentAnalysisResult {
        if (inlineBytes != null && inlineBytes.size > 18 * 1024 * 1024) {
            throw IllegalArgumentException("El archivo supera el límite seguro de 18 MB para análisis multimodal.")
        }
        val promptContent = content {
            if (inlineBytes != null && !mimeType.isNullOrBlank()) {
                inlineData(inlineBytes, mimeType)
            }
            text(
                buildString {
                    appendLine("Analiza exhaustivamente el siguiente documento o expediente jurídico paraguayo.")
                    appendLine("Título/referencia: $title")
                    appendLine("Anonimización aplicada previamente: ${if (anonymizeApplied) "SÍ" else "NO (si detectas nombres de niños/adolescentes según Art. 29 CNA, sustitúyelos por [MENOR RESERVADO])"}")
                    appendLine("Regla estricta de OCR/Extracción: si algún fragmento en imagen o PDF resulta borroso, cortado o ambiguo, no lo completes por suposición; inclúyelo en 'segmentosOcrDudosos'.")
                    if (rawText.isNotBlank()) {
                        appendLine("\n=== TEXTO EXTRAÍDO ===")
                        appendLine(rawText.take(24_000))
                    }
                }
            )
        }

        val (jsonString, usedModel) = runWithFallback(primaryDocAnalyzer, fallbackDocAnalyzer) { model, modelName ->
            val buf = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString() to modelName
        }

        if (jsonString.isBlank()) throw IllegalStateException("El analizador devolvió una respuesta vacía.")
        val json = JSONObject(jsonString)

        return DocumentAnalysisResult(
            caratulaODocumento = json.optString("caratulaODocumento", title),
            partes = json.optStringList("partes"),
            organoYExpediente = json.optString("organoYExpediente", "No consta en el documento"),
            fechasClave = json.optStringList("fechasClave"),
            montosYObligaciones = json.optStringList("montosYObligaciones"),
            pretensionesOClausulas = json.optStringList("pretensionesOClausulas"),
            plazosDetectados = json.optStringList("plazosDetectados"),
            pruebasMencionadas = json.optStringList("pruebasMencionadas"),
            contradiccionesYVacios = json.optStringList("contradiccionesYVacios"),
            riesgosProcesales = json.optStringList("riesgosProcesales"),
            segmentosOcrDudosos = json.optStringList("segmentosOcrDudosos"),
            resumenEjecutivo = json.optString("resumenEjecutivo", ""),
            resumenJuridico = json.optString("resumenJuridico", ""),
            cronologia = json.optStringList("cronologia"),
            matrizHechosPruebas = json.optStringList("matrizHechosPruebas"),
            modelUsed = usedModel
        )
    }

    suspend fun askDocumentOrDossier(
        documentTitle: String,
        documentText: String,
        question: String,
        inlineBytes: ByteArray? = null,
        mimeType: String? = null
    ): Pair<String, String> {
        val promptContent = content {
            if (inlineBytes != null && !mimeType.isNullOrBlank() && inlineBytes.size <= 18 * 1024 * 1024) {
                inlineData(inlineBytes, mimeType)
            }
            text(
                buildString {
                    appendLine("MODO: Preguntar al Expediente / Documento ($documentTitle).")
                    appendLine("Responde ÚNICAMENTE con base en el texto o archivo adjunto, citando exactamente la cláusula, folio, artículo o fragmento.")
                    appendLine("Si el dato preguntado NO consta en el documento, responde explícitamente: 'No consta en el documento adjunto'.")
                    if (documentText.isNotBlank()) {
                        appendLine("\n=== CONTENIDO DEL DOCUMENTO ===")
                        appendLine(documentText.take(20_000))
                    }
                    appendLine("\nPregunta puntual del profesional:")
                    appendLine(question)
                }
            )
        }
        return runWithFallback(primaryTextModel, fallbackTextModel, tertiaryTextModel) { model, modelName ->
            val buf = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            val text = buf.toString().trim()
            if (text.isEmpty()) throw IllegalStateException("Sin respuesta sobre el documento.")
            text to modelName
        }
    }

    // =========================================================================
    // 2. Redacción Jurídica e Informes para Clientes (Sección 5.4 y 5.6)
    // =========================================================================

    private val legalDraftSchema = Schema.obj(
        properties = mapOf(
            "titulo" to Schema.string(),
            "tipoDocumento" to Schema.string(),
            "audiencia" to Schema.string(),
            "borradorCompleto" to Schema.string(description = "Borrador estructurado con etiquetas [TEXTO SUGERIDO] y [DATO FALTANTE]"),
            "datosFaltantes" to Schema.array(Schema.string()),
            "decisionesProfesionales" to Schema.array(Schema.string(), description = "Puntos que exigen criterio del abogado"),
            "baseNormativaCitada" to Schema.array(Schema.string()),
            "advertenciaRevision" to Schema.string()
        )
    )

    private val primaryDrafter by lazy {
        buildStructuredModel(MODEL_PRIMARY, ThinkingLevel.LOW, legalDraftSchema, maxTokens = 8192)
    }
    private val fallbackDrafter by lazy {
        buildStructuredModel(MODEL_FALLBACK, ThinkingLevel.MINIMAL, legalDraftSchema, maxTokens = 8192)
    }

    suspend fun generateLegalDraftOrReport(
        kind: String,
        fuero: String,
        audience: String,
        factsAndInstructions: String,
        corpusSnippets: List<VectorSearchMatch>
    ): LegalDraftResult {
        val snippets = corpusSnippets.take(4).joinToString("\n") {
            "- ${it.chunk.documentTitle} (${it.chunk.articleRef}, estado: ${it.chunk.normativeStatus}): ${it.chunk.content.take(360)}"
        }
        val prompt = """
            Genera un borrador de redacción jurídica profesional adaptado al ordenamiento paraguayo.
            Tipo de documento / informe: $kind
            Fuero: $fuero
            Audiencia objetivo: $audience
            Instrucciones y hechos provistos por el abogado:
            $factsAndInstructions
            
            ${if (snippets.isNotBlank()) "Referencias recuperadas del corpus local:\n$snippets\n" else ""}
            REGLAS OBLIGATORIAS DE TRAZABILIDAD:
            - Usa marcadores explícitos dentro de 'borradorCompleto': [TEXTO SUGERIDO], [DATO FALTANTE: ...], y [DECISIÓN PROFESIONAL: ...].
            - Nunca inventes cédulas, domicilios, matrículas, montos, números de expediente ni artículos inexistentes; si faltan, coloca [DATO FALTANTE].
            - Si es un Informe para Cliente ($audience), ajusta el lenguaje (Ejecutivo = directo sin tecnicismos innecesarios; Corporativo = gobernanza, cumplimiento y riesgos; Litigioso = estrategia procesal y escenarios).
        """.trimIndent()

        val (jsonString, usedModel) = runWithFallback(primaryDrafter, fallbackDrafter) { model, modelName ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString() to modelName
        }

        if (jsonString.isBlank()) throw IllegalStateException("No se pudo generar el borrador.")
        val json = JSONObject(jsonString)

        return LegalDraftResult(
            titulo = json.optString("titulo", kind),
            tipoDocumento = json.optString("tipoDocumento", kind),
            audiencia = json.optString("audiencia", audience),
            borradorCompleto = json.optString("borradorCompleto", ""),
            datosFaltantes = json.optStringList("datosFaltantes"),
            decisionesProfesionales = json.optStringList("decisionesProfesionales"),
            baseNormativaCitada = json.optStringList("baseNormativaCitada"),
            advertenciaRevision = json.optString(
                "advertenciaRevision",
                "Borrador asistido por IA: exige revisión, completitud de datos y firma del profesional habilitado."
            ),
            modelUsed = usedModel
        )
    }

    // =========================================================================
    // 3. Estrategia Procesal FODA y Escenarios (Sección 5.5)
    // =========================================================================

    private val strategySchema = Schema.obj(
        properties = mapOf(
            "diagnosticoInicial" to Schema.string(),
            "competenciaYLegitimacion" to Schema.string(),
            "fodaFortalezas" to Schema.array(Schema.string()),
            "fodaDebilidades" to Schema.array(Schema.string()),
            "fodaOportunidades" to Schema.array(Schema.string()),
            "fodaAmenazas" to Schema.array(Schema.string()),
            "pruebaFaltante" to Schema.array(Schema.string()),
            "riesgosProcesales" to Schema.array(Schema.string()),
            "escenarios" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "nombre" to Schema.string(description = "Favorable, Probable o Adverso"),
                        "descripcion" to Schema.string(),
                        "supuestosClave" to Schema.string()
                    )
                )
            ),
            "hojaDeRuta" to Schema.array(Schema.string()),
            "advertenciaProfesional" to Schema.string()
        )
    )

    private val primaryStrategist by lazy {
        buildStructuredModel(MODEL_PRIMARY, ThinkingLevel.LOW, strategySchema, maxTokens = 8192)
    }
    private val fallbackStrategist by lazy {
        buildStructuredModel(MODEL_FALLBACK, ThinkingLevel.MINIMAL, strategySchema, maxTokens = 8192)
    }

    suspend fun generateProceduralStrategy(
        fuero: String,
        facts: String,
        claims: String,
        availableEvidence: String,
        corpusSnippets: List<VectorSearchMatch>
    ): ProceduralStrategyResult {
        val snippets = corpusSnippets.take(4).joinToString("\n") {
            "- ${it.chunk.documentTitle} · ${it.chunk.articleRef} (${it.chunk.normativeStatus})"
        }
        val prompt = """
            Diseña un análisis de estrategia procesal en el fuero $fuero de la República del Paraguay.
            Hechos principales: $facts
            Pretensión / defensa: $claims
            Prueba disponible actualmente: ${availableEvidence.ifBlank { "No especificada (identificar prueba faltante)" }}
            ${if (snippets.isNotBlank()) "Marco recuperado:\n$snippets\n" else ""}
            REGLAS OBLIGATORIAS:
            - Analiza competencia, legitimación, vía procesal y riesgos de prescripción o caducidad.
            - Construye matriz FODA completa (Fortalezas, Debilidades, Oportunidades, Amenazas).
            - Modela exactamente 3 escenarios ('Favorable', 'Probable', 'Adverso') explicando sus supuestos jurídicos y probatorios. PROHIBIDO inventar porcentajes o probabilidades numéricas ficticias.
        """.trimIndent()

        val (jsonString, usedModel) = runWithFallback(primaryStrategist, fallbackStrategist) { model, modelName ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString() to modelName
        }

        if (jsonString.isBlank()) throw IllegalStateException("No se pudo generar la estrategia procesal.")
        val json = JSONObject(jsonString)
        val scenariosJson = json.optJSONArray("escenarios") ?: JSONArray()
        val scenarios = (0 until scenariosJson.length()).mapNotNull { idx ->
            val obj = scenariosJson.optJSONObject(idx) ?: return@mapNotNull null
            ProceduralScenario(
                nombre = obj.optString("nombre", "Escenario ${idx + 1}"),
                descripcion = obj.optString("descripcion", ""),
                supuestosClave = obj.optString("supuestosClave", "")
            )
        }

        return ProceduralStrategyResult(
            diagnosticoInicial = json.optString("diagnosticoInicial", ""),
            competenciaYLegitimacion = json.optString("competenciaYLegitimacion", ""),
            fodaFortalezas = json.optStringList("fodaFortalezas"),
            fodaDebilidades = json.optStringList("fodaDebilidades"),
            fodaOportunidades = json.optStringList("fodaOportunidades"),
            fodaAmenazas = json.optStringList("fodaAmenazas"),
            pruebaFaltante = json.optStringList("pruebaFaltante"),
            riesgosProcesales = json.optStringList("riesgosProcesales"),
            escenarios = scenarios,
            hojaDeRuta = json.optStringList("hojaDeRuta"),
            advertenciaProfesional = json.optString(
                "advertenciaProfesional",
                "Los escenarios evalúan supuestos cualitativos; nunca garantizan resultado judicial."
            ),
            modelUsed = usedModel
        )
    }

    // =========================================================================
    // 4. Dossier Jurídico Profesional (Sección 5.6)
    // =========================================================================

    private val dossierSchema = Schema.obj(
        properties = mapOf(
            "portadaTitulo" to Schema.string(),
            "cuestionJuridica" to Schema.string(),
            "metodologiaYAlcance" to Schema.string(),
            "marcoNormativoPrelacion" to Schema.array(Schema.string()),
            "analisisSistematico" to Schema.string(),
            "criteriosJurisprudenciales" to Schema.string(),
            "conclusiones" to Schema.array(Schema.string()),
            "recomendacionesPracticas" to Schema.array(Schema.string()),
            "bibliografiaYFuentes" to Schema.array(Schema.string()),
            "advertenciaVerificacion" to Schema.string()
        )
    )

    private val primaryDossierModel by lazy {
        buildStructuredModel(MODEL_PRIMARY, ThinkingLevel.LOW, dossierSchema, maxTokens = 8192)
    }
    private val fallbackDossierModel by lazy {
        buildStructuredModel(MODEL_FALLBACK, ThinkingLevel.MINIMAL, dossierSchema, maxTokens = 8192)
    }

    suspend fun generateResearchDossier(
        topic: String,
        corpusMatches: List<VectorSearchMatch>
    ): ResearchDossierResult {
        val sourcesText = corpusMatches.take(6).joinToString("\n") { m ->
            val projectMark = if (m.chunk.isLegislativeProject) " [PROYECTO NO VIGENTE]" else ""
            "- ${m.chunk.documentTitle} | ${m.chunk.articleRef} | Estado: ${m.chunk.normativeStatus}$projectMark | Fuente: ${m.chunk.sourceUrl}\n  ${m.chunk.content.take(360)}"
        }
        val prompt = """
            Genera un Dossier Jurídico Profesional sobre derecho paraguayo acerca de: "$topic".
            Fragmentos del corpus local disponibles:
            ${sourcesText.ifBlank { "Sin fragmentos locales coincidentes — indica explícitamente qué normas deben cotejarse en BACN, Gaceta Oficial y CSJ." }}
            
            Aplica el orden de prelación del Art. 137 CN. Si algún registro aparece como 'por_verificar' o 'Proyecto', señálalo en la advertencia de verificación.
        """.trimIndent()

        val (jsonString, usedModel) = runWithFallback(primaryDossierModel, fallbackDossierModel) { model, modelName ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString() to modelName
        }

        if (jsonString.isBlank()) throw IllegalStateException("No se pudo generar el dossier.")
        val json = JSONObject(jsonString)

        return ResearchDossierResult(
            portadaTitulo = json.optString("portadaTitulo", "Dossier Jurídico: $topic"),
            cuestionJuridica = json.optString("cuestionJuridica", topic),
            metodologiaYAlcance = json.optString("metodologiaYAlcance", ""),
            marcoNormativoPrelacion = json.optStringList("marcoNormativoPrelacion"),
            analisisSistematico = json.optString("analisisSistematico", ""),
            criteriosJurisprudenciales = json.optString("criteriosJurisprudenciales", ""),
            conclusiones = json.optStringList("conclusiones"),
            recomendacionesPracticas = json.optStringList("recomendacionesPracticas"),
            bibliografiaYFuentes = json.optStringList("bibliografiaYFuentes"),
            advertenciaVerificacion = json.optString(
                "advertenciaVerificacion",
                "Dossier de investigación asistida; verificar textos oficiales en Gaceta Oficial, BACN y CSJ."
            ),
            modelUsed = usedModel
        )
    }

    suspend fun synthesizeSpeech(text: String): GeneratedAudioPayload {
        val clipped = text.trim().take(1800)
        require(clipped.isNotEmpty()) { "No hay texto para sintetizar." }
        return withTimeout(TTS_TIMEOUT_MS) {
            val response = ttsModel.generateContent(
                "Lee en voz alta con tono jurídico profesional, claro y pausado en español paraguayo el siguiente texto:\n\n$clipped"
            )
            val audioPart = response.candidates.firstOrNull()?.content?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull { it.mimeType.contains("audio", ignoreCase = true) }
                ?: throw IllegalStateException("El modelo TTS no devolvió audio compatible.")
            GeneratedAudioPayload(
                bytes = audioPart.inlineData,
                mimeType = audioPart.mimeType
            )
        }
    }

    private fun JSONObject.optStringList(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { idx ->
            arr.optString(idx).takeIf { it.isNotBlank() }
        }
    }
}

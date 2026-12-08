package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.DocumentAnalysisResult
import com.example.data.ai.LegalAiService
import com.example.data.ai.LegalDraftResult
import com.example.data.ai.ProceduralStrategyResult
import com.example.data.legal.DeadlineCalculationOutcome
import com.example.data.legal.DocumentSecurityUtils
import com.example.data.legal.FueroProcesal
import com.example.data.legal.ModalidadNotificacion
import com.example.data.legal.ProceduralDeadlineEngine
import com.example.data.legal.ProceduralDeadlineRequest
import com.example.data.local.LegalVectorRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AsyncToolState<out T> {
    data object Idle : AsyncToolState<Nothing>
    data object Loading : AsyncToolState<Nothing>
    data class Success<T>(val data: T) : AsyncToolState<T>
    data class Error(val message: String) : AsyncToolState<Nothing>
}

data class LoadedDocumentPayload(
    val title: String,
    val rawText: String,
    val inlineBytes: ByteArray?,
    val mimeType: String?,
    val sha256: String,
    val anonymizeApplied: Boolean
)

class ProToolsViewModel(
    private val aiService: LegalAiService,
    private val vectorRepo: LegalVectorRepository
) : ViewModel() {

    private companion object {
        const val TAG = "ProToolsViewModel"
    }

    // 1. Analizador de Documentos y Expedientes + Preguntar al Expediente
    private val _loadedDocument = MutableStateFlow<LoadedDocumentPayload?>(null)
    val loadedDocument: StateFlow<LoadedDocumentPayload?> = _loadedDocument.asStateFlow()

    private val _docAnalysisState = MutableStateFlow<AsyncToolState<DocumentAnalysisResult>>(AsyncToolState.Idle)
    val docAnalysisState: StateFlow<AsyncToolState<DocumentAnalysisResult>> = _docAnalysisState.asStateFlow()

    private val _docQuestionState = MutableStateFlow<AsyncToolState<Pair<String, String>>>(AsyncToolState.Idle)
    val docQuestionState: StateFlow<AsyncToolState<Pair<String, String>>> = _docQuestionState.asStateFlow()

    // 2. Redacción Jurídica e Informes para Clientes
    private val _draftState = MutableStateFlow<AsyncToolState<LegalDraftResult>>(AsyncToolState.Idle)
    val draftState: StateFlow<AsyncToolState<LegalDraftResult>> = _draftState.asStateFlow()

    // 3. Estrategia Procesal FODA y Escenarios
    private val _strategyState = MutableStateFlow<AsyncToolState<ProceduralStrategyResult>>(AsyncToolState.Idle)
    val strategyState: StateFlow<AsyncToolState<ProceduralStrategyResult>> = _strategyState.asStateFlow()

    // 4. Calculadora Determinística de Plazos CPC/COJ
    private val _deadlineOutcome = MutableStateFlow<DeadlineCalculationOutcome?>(null)
    val deadlineOutcome: StateFlow<DeadlineCalculationOutcome?> = _deadlineOutcome.asStateFlow()

    fun analyzeDocument(
        title: String,
        rawText: String,
        inlineBytes: ByteArray?,
        mimeType: String?,
        anonymizePii: Boolean
    ) {
        val processedText = if (anonymizePii && rawText.isNotBlank()) {
            DocumentSecurityUtils.anonymizeSensitiveLegalText(rawText, protectMinors = true)
        } else {
            rawText
        }
        val sha256 = when {
            inlineBytes != null -> DocumentSecurityUtils.computeSha256Hex(inlineBytes)
            processedText.isNotBlank() -> DocumentSecurityUtils.computeSha256Hex(processedText)
            else -> ""
        }
        if (sha256.isEmpty()) {
            _docAnalysisState.value = AsyncToolState.Error("Ingresa texto o selecciona un archivo PDF/imagen/TXT legible.")
            return
        }

        _loadedDocument.value = LoadedDocumentPayload(
            title = title.ifBlank { "Expediente sin título" },
            rawText = processedText,
            inlineBytes = inlineBytes,
            mimeType = mimeType,
            sha256 = sha256,
            anonymizeApplied = anonymizePii
        )

        viewModelScope.launch {
            _docAnalysisState.value = AsyncToolState.Loading
            try {
                val result = aiService.analyzeDocumentOrCase(
                    title = title.ifBlank { "Documento Jurídico" },
                    rawText = processedText,
                    inlineBytes = inlineBytes,
                    mimeType = mimeType,
                    anonymizeApplied = anonymizePii
                )
                _docAnalysisState.value = AsyncToolState.Success(result)
            } catch (e: TimeoutCancellationException) {
                _docAnalysisState.value = AsyncToolState.Error("Tiempo de espera agotado al analizar el expediente.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document analysis error", e)
                _docAnalysisState.value = AsyncToolState.Error(
                    e.localizedMessage ?: "No se pudo analizar el documento."
                )
            }
        }
    }

    fun askLoadedDocument(question: String) {
        val doc = _loadedDocument.value
        if (doc == null) {
            _docQuestionState.value = AsyncToolState.Error("Primero carga y analiza un documento o expediente.")
            return
        }
        val cleanQ = question.trim()
        if (cleanQ.isEmpty()) return

        viewModelScope.launch {
            _docQuestionState.value = AsyncToolState.Loading
            try {
                val answer = aiService.askDocumentOrDossier(
                    documentTitle = doc.title,
                    documentText = doc.rawText,
                    question = cleanQ,
                    inlineBytes = doc.inlineBytes,
                    mimeType = doc.mimeType
                )
                _docQuestionState.value = AsyncToolState.Success(answer)
            } catch (e: TimeoutCancellationException) {
                _docQuestionState.value = AsyncToolState.Error("Tiempo agotado al interrogar el expediente.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _docQuestionState.value = AsyncToolState.Error(e.localizedMessage ?: "Error al responder sobre el expediente.")
            }
        }
    }

    fun generateDraft(
        kind: String,
        fuero: String,
        audience: String,
        factsAndInstructions: String
    ) {
        val clean = factsAndInstructions.trim()
        if (clean.isEmpty()) {
            _draftState.value = AsyncToolState.Error("Describe los hechos o instrucciones para redactar el documento.")
            return
        }
        viewModelScope.launch {
            _draftState.value = AsyncToolState.Loading
            try {
                val matches = vectorRepo.searchHybrid(
                    query = "$kind $clean",
                    fueroFilter = if (fuero == "General") "Todos" else fuero,
                    includeProjects = false,
                    limit = 4
                )
                val result = aiService.generateLegalDraftOrReport(
                    kind = kind,
                    fuero = fuero,
                    audience = audience,
                    factsAndInstructions = clean,
                    corpusSnippets = matches
                )
                _draftState.value = AsyncToolState.Success(result)
            } catch (e: TimeoutCancellationException) {
                _draftState.value = AsyncToolState.Error("Tiempo agotado al redactar el borrador.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _draftState.value = AsyncToolState.Error(e.localizedMessage ?: "No se pudo generar el borrador.")
            }
        }
    }

    fun generateStrategy(
        fuero: String,
        facts: String,
        claims: String,
        availableEvidence: String
    ) {
        if (facts.isBlank() || claims.isBlank()) {
            _strategyState.value = AsyncToolState.Error("Completa los hechos principales y la pretensión/defensa.")
            return
        }
        viewModelScope.launch {
            _strategyState.value = AsyncToolState.Loading
            try {
                val matches = vectorRepo.searchHybrid(
                    query = "$fuero $claims $facts",
                    fueroFilter = if (fuero == "General") "Todos" else fuero,
                    includeProjects = false,
                    limit = 4
                )
                val result = aiService.generateProceduralStrategy(
                    fuero = fuero,
                    facts = facts.trim(),
                    claims = claims.trim(),
                    availableEvidence = availableEvidence.trim(),
                    corpusSnippets = matches
                )
                _strategyState.value = AsyncToolState.Success(result)
            } catch (e: TimeoutCancellationException) {
                _strategyState.value = AsyncToolState.Error("Tiempo agotado al modelar la estrategia procesal.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _strategyState.value = AsyncToolState.Error(e.localizedMessage ?: "Error en el análisis estratégico.")
            }
        }
    }

    fun calculateDeadline(
        fuero: FueroProcesal,
        tipoPlazo: String,
        cantidadDiasRaw: String,
        fechaNotificacionRaw: String,
        modalidad: ModalidadNotificacion,
        diasCorridosPenal: Boolean,
        feriaHabilitada: Boolean,
        aplicarDistancia: Boolean,
        distanciaKmRaw: String
    ) {
        val dias = cantidadDiasRaw.trim().toIntOrNull() ?: 0
        val km = distanciaKmRaw.trim().toIntOrNull() ?: 0
        val outcome = ProceduralDeadlineEngine.calculate(
            ProceduralDeadlineRequest(
                fuero = fuero,
                tipoPlazo = tipoPlazo.trim(),
                cantidadDias = dias,
                fechaNotificacionRaw = fechaNotificacionRaw.trim(),
                modalidadNotificacion = modalidad,
                diasCorridosPenal = diasCorridosPenal,
                feriaJudicialHabilitada = feriaHabilitada,
                distanciaKm = km,
                aplicarAmpliacionDistancia = aplicarDistancia
            )
        )
        _deadlineOutcome.value = outcome
    }
}

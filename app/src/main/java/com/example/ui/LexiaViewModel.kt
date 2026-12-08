package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiFailureKind
import com.example.data.ai.AiResiliencePolicy
import com.example.data.ai.LegalAiQuotaOrServiceException
import com.example.data.ai.LegalAiService
import com.example.data.ai.LegalTtsPlayer
import com.example.data.ai.ResearchDossierResult
import com.example.data.catalog.OfficialLegalPortal
import com.example.data.legal.DocumentSecurityUtils
import com.example.data.legal.SimpleDate
import com.example.data.local.LegalChunkEntity
import com.example.data.local.LegalVectorRepository
import com.example.data.local.VectorSearchMatch
import com.example.data.notifications.LegalAlertCategory
import com.example.data.notifications.LegalNotificationPlanner
import com.example.data.notifications.NotificationHelper
import com.example.data.notifications.PlannedNotificationSpec
import com.example.data.remote.AuditEventRecord
import com.example.data.remote.ChatMessageRecord
import com.example.data.remote.CongressProbeResponse
import com.example.data.remote.ConversationRecord
import com.example.data.remote.CorpusValidationRecord
import com.example.data.remote.CustomDocumentRecord
import com.example.data.remote.LegalCaseRecord
import com.example.data.remote.LegalFirestoreRepository
import com.example.data.remote.LegalQueryMode
import com.example.data.remote.OfficialSourcesProbe
import com.example.data.remote.ProceduralDeadlineRecord
import com.example.data.remote.SavedCitationRecord
import com.example.data.remote.ScheduledNotificationRecord
import com.example.data.remote.SourceProbeResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface StreamingChatState {
    data object Idle : StreamingChatState
    data object Preparing : StreamingChatState
    data class Streaming(
        val text: String,
        val thinkingText: String,
        val sources: List<String>,
        val modelUsed: String = LegalAiService.MODEL_PRIMARY
    ) : StreamingChatState
    data class Error(
        val message: String,
        val isQuotaExceeded: Boolean = false,
        val failedPrompt: String = ""
    ) : StreamingChatState
}

private data class FailedChatAttempt(
    val conversationId: String?,
    val prompt: String,
    val fuero: String,
    val mode: LegalQueryMode,
    val userMessagePersisted: Boolean
)

data class AttachedChatDocument(
    val id: String,
    val title: String,
    val content: String
)

data class VectorSearchUiState(
    val query: String = "",
    val fueroFilter: String = "Todos",
    val statusFilter: String = "Todos",
    val onlyCustom: Boolean = false,
    val onlyProjects: Boolean = false,
    val aiExpansionEnabled: Boolean = true,
    val expandedTerms: String = "",
    val isSearching: Boolean = false,
    val matches: List<VectorSearchMatch> = emptyList()
)

data class TtsPlaybackState(
    val activeMessageId: String? = null,
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false
)

sealed interface DossierUiState {
    data object Idle : DossierUiState
    data object Loading : DossierUiState
    data class Ready(val dossier: ResearchDossierResult) : DossierUiState
    data class Error(val message: String) : DossierUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class LexiaViewModel(
    private val firestoreRepo: LegalFirestoreRepository,
    private val vectorRepo: LegalVectorRepository,
    private val aiService: LegalAiService,
    private val ttsPlayer: LegalTtsPlayer,
    private val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "LexiaViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun Throwable.unwrapFirestoreError(): Throwable {
        val firestoreError = generateSequence(this) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && this is CancellationException) throw this
        return firestoreError ?: this
    }

    val conversationsState: StateFlow<UiState<List<ConversationRecord>>> =
        firestoreRepo.observeConversations(currentUserId)
            .map<List<ConversationRecord>, UiState<List<ConversationRecord>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                Log.w(TAG, "Error observing conversations", root)
                emit(UiState.Error(root.message ?: "No se pudieron cargar las conversaciones."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val messagesState: StateFlow<UiState<List<ChatMessageRecord>>> =
        _activeConversationId
            .flatMapLatest { convId ->
                if (convId.isNullOrBlank()) {
                    flowOf<UiState<List<ChatMessageRecord>>>(UiState.Success(emptyList()))
                } else {
                    firestoreRepo.observeMessages(currentUserId, convId)
                        .map<List<ChatMessageRecord>, UiState<List<ChatMessageRecord>>> { UiState.Success(it) }
                        .catch { error ->
                            val root = error.unwrapFirestoreError()
                            Log.w(TAG, "Error observing messages", root)
                            emit(UiState.Error(root.message ?: "No se pudieron cargar los mensajes."))
                        }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val savedCitationsState: StateFlow<UiState<List<SavedCitationRecord>>> =
        firestoreRepo.observeSavedCitations(currentUserId)
            .map<List<SavedCitationRecord>, UiState<List<SavedCitationRecord>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                emit(UiState.Error(root.message ?: "No se pudieron cargar las citas guardadas."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val customDocumentsState: StateFlow<UiState<List<CustomDocumentRecord>>> =
        firestoreRepo.observeCustomDocuments(currentUserId)
            .map<List<CustomDocumentRecord>, UiState<List<CustomDocumentRecord>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                emit(UiState.Error(root.message ?: "No se pudieron cargar los documentos."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val casesState: StateFlow<UiState<List<LegalCaseRecord>>> =
        firestoreRepo.observeCases(currentUserId)
            .map<List<LegalCaseRecord>, UiState<List<LegalCaseRecord>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                emit(UiState.Error(root.message ?: "No se pudieron cargar los expedientes."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val deadlinesState: StateFlow<UiState<List<ProceduralDeadlineRecord>>> =
        firestoreRepo.observeDeadlines(currentUserId)
            .map<List<ProceduralDeadlineRecord>, UiState<List<ProceduralDeadlineRecord>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                emit(UiState.Error(root.message ?: "No se pudieron cargar los plazos procesales."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val corpusReviewsState: StateFlow<UiState<List<CorpusValidationRecord>>> =
        firestoreRepo.observeCorpusReviews(currentUserId)
            .map<List<CorpusValidationRecord>, UiState<List<CorpusValidationRecord>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                emit(UiState.Error(root.message ?: "No se pudieron cargar las validaciones del corpus."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val auditLogsState: StateFlow<UiState<List<AuditEventRecord>>> =
        firestoreRepo.observeAuditLogs(currentUserId)
            .map<List<AuditEventRecord>, UiState<List<AuditEventRecord>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                emit(UiState.Error(root.message ?: "No se pudieron cargar los logs de auditoría."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val scheduledNotificationsState: StateFlow<UiState<List<ScheduledNotificationRecord>>> =
        firestoreRepo.observeScheduledNotifications(currentUserId)
            .map<List<ScheduledNotificationRecord>, UiState<List<ScheduledNotificationRecord>>> { UiState.Success(it) }
            .catch { error ->
                val root = error.unwrapFirestoreError()
                emit(UiState.Error(root.message ?: "No se pudieron cargar las alertas programadas."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val localChunks: StateFlow<List<LegalChunkEntity>> =
        vectorRepo.observeAllChunks()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private var lastFailedChatAttempt: FailedChatAttempt? = null

    private val _selectedMode = MutableStateFlow(LegalQueryMode.RESPUESTA_FUNDAMENTADA)
    val selectedMode: StateFlow<LegalQueryMode> = _selectedMode.asStateFlow()

    private val _selectedFuero = MutableStateFlow("General")
    val selectedFuero: StateFlow<String> = _selectedFuero.asStateFlow()

    private val _attachedChatDoc = MutableStateFlow<AttachedChatDocument?>(null)
    val attachedChatDoc: StateFlow<AttachedChatDocument?> = _attachedChatDoc.asStateFlow()

    private val _streamingState = MutableStateFlow<StreamingChatState>(StreamingChatState.Idle)
    val streamingState: StateFlow<StreamingChatState> = _streamingState.asStateFlow()

    private val _vectorSearchState = MutableStateFlow(VectorSearchUiState())
    val vectorSearchState: StateFlow<VectorSearchUiState> = _vectorSearchState.asStateFlow()

    private val _dossierState = MutableStateFlow<DossierUiState>(DossierUiState.Idle)
    val dossierState: StateFlow<DossierUiState> = _dossierState.asStateFlow()

    private val _portalProbeResults = MutableStateFlow<Map<String, SourceProbeResult>>(emptyMap())
    val portalProbeResults: StateFlow<Map<String, SourceProbeResult>> = _portalProbeResults.asStateFlow()

    private val _probingPortalId = MutableStateFlow<String?>(null)
    val probingPortalId: StateFlow<String?> = _probingPortalId.asStateFlow()

    private val _congressProbeState = MutableStateFlow<CongressProbeResponse?>(null)
    val congressProbeState: StateFlow<CongressProbeResponse?> = _congressProbeState.asStateFlow()

    private val _isProbingCongress = MutableStateFlow(false)
    val isProbingCongress: StateFlow<Boolean> = _isProbingCongress.asStateFlow()

    private val _ttsState = MutableStateFlow(TtsPlaybackState())
    val ttsState: StateFlow<TtsPlaybackState> = _ttsState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            vectorRepo.ensureSeeded()
            searchVectorDatabase(
                query = "",
                fueroFilter = "Todos",
                statusFilter = "Todos",
                onlyCustom = false,
                onlyProjects = false,
                useAiExpansion = false
            )
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun setMode(mode: LegalQueryMode) {
        _selectedMode.value = mode
        val convId = _activeConversationId.value ?: return
        viewModelScope.launch {
            firestoreRepo.updateConversationMode(convId, mode, _selectedFuero.value)
        }
    }

    fun setFuero(fuero: String) {
        _selectedFuero.value = fuero
        val convId = _activeConversationId.value ?: return
        viewModelScope.launch {
            firestoreRepo.updateConversationMode(convId, _selectedMode.value, fuero)
        }
    }

    fun attachDocumentToChat(doc: AttachedChatDocument?) {
        _attachedChatDoc.value = doc
        if (doc != null && _selectedMode.value == LegalQueryMode.RESPUESTA_FUNDAMENTADA) {
            _selectedMode.value = LegalQueryMode.ANALISIS_EXPEDIENTE
        }
    }

    fun selectConversation(conversation: ConversationRecord) {
        _activeConversationId.value = conversation.id
        _selectedMode.value = LegalQueryMode.safeFrom(conversation.mode)
        _selectedFuero.value = conversation.fuero.ifBlank { "General" }
        _streamingState.value = StreamingChatState.Idle
    }

    fun startNewConversation() {
        _activeConversationId.value = null
        _streamingState.value = StreamingChatState.Idle
    }

    fun sendChatPrompt(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _streamingState.value is StreamingChatState.Streaming || _streamingState.value is StreamingChatState.Preparing) {
            return
        }

        val mode = _selectedMode.value
        val fuero = _selectedFuero.value
        executeChatTurn(
            prompt = prompt,
            fuero = fuero,
            mode = mode,
            existingConversationId = _activeConversationId.value,
            userMessageAlreadyPersisted = false,
            preferLiteModel = false
        )
    }

    fun retryLastChatPrompt(preferLite: Boolean = false) {
        val failed = lastFailedChatAttempt ?: return
        if (_streamingState.value is StreamingChatState.Streaming || _streamingState.value is StreamingChatState.Preparing) {
            return
        }
        executeChatTurn(
            prompt = failed.prompt,
            fuero = failed.fuero,
            mode = failed.mode,
            existingConversationId = failed.conversationId ?: _activeConversationId.value,
            userMessageAlreadyPersisted = failed.userMessagePersisted,
            preferLiteModel = preferLite
        )
    }

    fun consumeFailedChatPrompt(): String? {
        val failedPrompt = (lastFailedChatAttempt?.prompt
            ?: (_streamingState.value as? StreamingChatState.Error)?.failedPrompt)
            ?.takeIf { it.isNotBlank() }
        if (_streamingState.value is StreamingChatState.Error) {
            _streamingState.value = StreamingChatState.Idle
        }
        return failedPrompt
    }

    private fun executeChatTurn(
        prompt: String,
        fuero: String,
        mode: LegalQueryMode,
        existingConversationId: String?,
        userMessageAlreadyPersisted: Boolean,
        preferLiteModel: Boolean
    ) {
        val attached = _attachedChatDoc.value
        lastFailedChatAttempt = FailedChatAttempt(
            conversationId = existingConversationId,
            prompt = prompt,
            fuero = fuero,
            mode = mode,
            userMessagePersisted = userMessageAlreadyPersisted
        )

        viewModelScope.launch {
            _streamingState.value = StreamingChatState.Preparing
            var activeConvId = existingConversationId
            var persistedUserMsg = userMessageAlreadyPersisted
            try {
                if (activeConvId.isNullOrBlank()) {
                    val created = firestoreRepo.createConversation(
                        title = prompt.take(80),
                        fuero = fuero,
                        mode = mode,
                        lastPreview = prompt
                    )
                    activeConvId = created.getOrElse { err ->
                        _streamingState.value = StreamingChatState.Error(
                            message = err.localizedMessage ?: "No se pudo crear la conversación en Firestore.",
                            isQuotaExceeded = false,
                            failedPrompt = prompt
                        )
                        return@launch
                    }
                    _activeConversationId.value = activeConvId
                }

                val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
                val historyPairs = currentMessages.map { it.role to it.text }

                if (!persistedUserMsg) {
                    val userMsgResult = firestoreRepo.addMessage(
                        conversationId = activeConvId,
                        role = "USER",
                        text = prompt,
                        modelUsed = mode.modelLabel,
                        citations = emptyList()
                    )
                    if (userMsgResult.isFailure) {
                        _streamingState.value = StreamingChatState.Error(
                            message = userMsgResult.exceptionOrNull()?.localizedMessage
                                ?: "No se pudo guardar la consulta en Firestore.",
                            isQuotaExceeded = false,
                            failedPrompt = prompt
                        )
                        return@launch
                    }
                    persistedUserMsg = true
                }

                lastFailedChatAttempt = FailedChatAttempt(
                    conversationId = activeConvId,
                    prompt = prompt,
                    fuero = fuero,
                    mode = mode,
                    userMessagePersisted = true
                )

                val fueroFilter = if (fuero == "General") "Todos" else fuero
                val localMatches = vectorRepo.searchHybrid(
                    query = prompt,
                    expandedTerms = "",
                    fueroFilter = fueroFilter,
                    includeProjects = false,
                    limit = 4
                )
                val vectorMatches = if (!preferLiteModel && localMatches.size < 2 && prompt.length >= 10) {
                    val expanded = aiService.expandLegalSearchQuery(prompt)
                    if (expanded.isNotBlank()) {
                        vectorRepo.searchHybrid(
                            query = prompt,
                            expandedTerms = expanded,
                            fueroFilter = fueroFilter,
                            includeProjects = false,
                            limit = 4
                        )
                    } else {
                        localMatches
                    }
                } else {
                    localMatches
                }

                var finalAnswer = ""
                var finalThinking = ""
                var finalSources = emptyList<String>()
                var finalModel = mode.modelLabel

                aiService.streamLegalAnswer(
                    userPrompt = prompt,
                    fuero = fuero,
                    mode = mode,
                    vectorContext = vectorMatches,
                    conversationHistory = historyPairs,
                    attachedDocumentTitle = attached?.title,
                    attachedDocumentText = attached?.content,
                    preferLiteModel = preferLiteModel
                ).collect { chunk ->
                    finalAnswer = chunk.accumulatedText
                    finalThinking = chunk.thinkingText
                    finalSources = chunk.groundingSources
                    finalModel = chunk.modelUsed
                    _streamingState.value = StreamingChatState.Streaming(
                        text = chunk.accumulatedText,
                        thinkingText = chunk.thinkingText,
                        sources = chunk.groundingSources,
                        modelUsed = chunk.modelUsed
                    )
                }

                val assistantResult = firestoreRepo.addMessage(
                    conversationId = activeConvId,
                    role = "ASSISTANT",
                    text = finalAnswer,
                    modelUsed = finalModel,
                    citations = finalSources,
                    thinkingSummary = finalThinking.takeIf { it.isNotBlank() }
                )
                if (assistantResult.isFailure) {
                    _statusBanner.value = "Respuesta generada, pero no se pudo sincronizar en Firestore."
                }
                firestoreRepo.logAuditEvent("CONSULTA_COPILOTO", "Copiloto", "${mode.label} · $fuero ($finalModel)", activeConvId, "OK")
                lastFailedChatAttempt = null
                _streamingState.value = StreamingChatState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat request timed out", e)
                _streamingState.value = StreamingChatState.Error(
                    message = "La consulta superó el tiempo límite entre modelos. Puedes reintentar o usar el modo ligero sin perder tu pregunta.",
                    isQuotaExceeded = false,
                    failedPrompt = prompt
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat request failed", e)
                val failureKind = (e as? LegalAiQuotaOrServiceException)?.failureKind
                    ?: AiResiliencePolicy.classifyFailure(e)
                val formatted = (e as? LegalAiQuotaOrServiceException)?.message
                    ?: AiResiliencePolicy.formatSpanishError(e)
                _streamingState.value = StreamingChatState.Error(
                    message = formatted,
                    isQuotaExceeded = failureKind == AiFailureKind.QUOTA_EXCEEDED,
                    failedPrompt = prompt
                )
            }
        }
    }

    fun toggleSpeechForMessage(messageId: String, text: String) {
        val current = _ttsState.value
        if (current.activeMessageId == messageId && (current.isPlaying || current.isLoading)) {
            ttsPlayer.stop()
            _ttsState.value = TtsPlaybackState()
            return
        }

        viewModelScope.launch {
            _ttsState.value = TtsPlaybackState(
                activeMessageId = messageId,
                isLoading = true,
                isPlaying = false
            )
            try {
                val audio = aiService.synthesizeSpeech(text)
                _ttsState.value = TtsPlaybackState(
                    activeMessageId = messageId,
                    isLoading = false,
                    isPlaying = true
                )
                ttsPlayer.play(audio) {
                    _ttsState.value = TtsPlaybackState()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TTS failed", e)
                _ttsState.value = TtsPlaybackState()
                _statusBanner.value = e.localizedMessage ?: "No se pudo sintetizar el audio con ${LegalAiService.MODEL_TTS}."
            }
        }
    }

    fun saveCitation(
        title: String,
        fuero: String,
        sourceName: String,
        sourceUrl: String,
        excerpt: String,
        academicNote: String = ""
    ) {
        viewModelScope.launch {
            val result = firestoreRepo.saveCitation(
                title = title,
                fuero = fuero,
                sourceName = sourceName,
                sourceUrl = sourceUrl,
                excerpt = excerpt,
                academicNote = academicNote
            )
            _statusBanner.value = if (result.isSuccess) {
                "Cita guardada en tu biblioteca personal."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "No se pudo guardar la cita."
            }
        }
    }

    fun deleteCitation(citationId: String) {
        viewModelScope.launch {
            val result = firestoreRepo.deleteCitation(citationId)
            if (result.isFailure) {
                _statusBanner.value = result.exceptionOrNull()?.localizedMessage
                    ?: "No se pudo eliminar la cita."
            }
        }
    }

    fun searchVectorDatabase(
        query: String,
        fueroFilter: String = _vectorSearchState.value.fueroFilter,
        statusFilter: String = _vectorSearchState.value.statusFilter,
        onlyCustom: Boolean = _vectorSearchState.value.onlyCustom,
        onlyProjects: Boolean = _vectorSearchState.value.onlyProjects,
        useAiExpansion: Boolean = _vectorSearchState.value.aiExpansionEnabled
    ) {
        viewModelScope.launch {
            _vectorSearchState.value = _vectorSearchState.value.copy(
                query = query,
                fueroFilter = fueroFilter,
                statusFilter = statusFilter,
                onlyCustom = onlyCustom,
                onlyProjects = onlyProjects,
                aiExpansionEnabled = useAiExpansion,
                isSearching = true
            )
            try {
                val expanded = if (useAiExpansion && query.trim().length >= 4) {
                    aiService.expandLegalSearchQuery(query)
                } else {
                    ""
                }
                val results = vectorRepo.searchHybrid(
                    query = query,
                    expandedTerms = expanded,
                    fueroFilter = fueroFilter,
                    statusFilter = statusFilter,
                    onlyCustom = onlyCustom,
                    onlyProjects = onlyProjects,
                    includeProjects = true,
                    limit = 22
                )
                _vectorSearchState.value = _vectorSearchState.value.copy(
                    expandedTerms = expanded,
                    isSearching = false,
                    matches = results
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vector search error", e)
                _vectorSearchState.value = _vectorSearchState.value.copy(isSearching = false)
                _statusBanner.value = e.localizedMessage ?: "Error en el buscador vectorial."
            }
        }
    }

    fun indexCustomDocument(
        title: String,
        fuero: String,
        rawText: String,
        sourceType: String,
        isLegislativeProject: Boolean = false,
        anonymizePii: Boolean = true
    ) {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty()) {
            _statusBanner.value = "El documento está vacío."
            return
        }
        val textToIndex = if (anonymizePii) {
            DocumentSecurityUtils.anonymizeSensitiveLegalText(cleanText, protectMinors = true)
        } else {
            cleanText
        }
        viewModelScope.launch {
            try {
                val docId = "doc_${System.currentTimeMillis()}"
                val (chunkCount, sha256) = vectorRepo.indexCustomDocument(
                    documentId = docId,
                    title = title.trim().ifEmpty { "Documento Jurídico" },
                    fuero = fuero,
                    rawText = textToIndex,
                    sourceLabel = if (sourceType == "ESTRUCTURA") "Estructura Adjunta" else "Documento Propio",
                    isLegislativeProject = isLegislativeProject,
                    requiresMinorAnonymization = anonymizePii
                )
                firestoreRepo.saveCustomDocumentMetadata(
                    documentId = docId,
                    title = title.trim().ifEmpty { "Documento Jurídico" },
                    fuero = fuero,
                    sourceType = sourceType,
                    chunkCount = chunkCount.toLong(),
                    charCount = textToIndex.length.toLong(),
                    summary = textToIndex.take(280),
                    sha256 = sha256
                )
                _statusBanner.value = "Indexado ($chunkCount fragmentos · SHA-256 ${sha256.take(10)}…) como 'por_verificar'."
                searchVectorDatabase(
                    query = _vectorSearchState.value.query,
                    fueroFilter = _vectorSearchState.value.fueroFilter,
                    statusFilter = _vectorSearchState.value.statusFilter,
                    onlyCustom = _vectorSearchState.value.onlyCustom,
                    onlyProjects = _vectorSearchState.value.onlyProjects,
                    useAiExpansion = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Custom document indexing error", e)
                _statusBanner.value = e.localizedMessage ?: "No se pudo indexar el documento."
            }
        }
    }

    fun validateCorpusDocument(
        chunk: LegalChunkEntity,
        normativeStatus: String,
        editorialStatus: String,
        reviewerName: String,
        sourceUrl: String,
        relationsSummary: String,
        anonymizationValidated: Boolean,
        observaciones: String
    ) {
        val reviewDate = SimpleDate.today().formatIso()
        val captureDate = chunk.captureDate.ifBlank { reviewDate }
        val sha = chunk.sha256.ifBlank { DocumentSecurityUtils.computeSha256Hex(chunk.content) }

        if (editorialStatus == "publicado") {
            val gate = DocumentSecurityUtils.evaluatePublicationGate(
                reviewerName = reviewerName,
                reviewDate = reviewDate,
                sha256 = sha,
                captureDate = captureDate,
                sourceUrl = sourceUrl,
                relationsResolved = relationsSummary.isNotBlank(),
                anonymizationValidated = anonymizationValidated
            )
            if (!gate.canPublish) {
                _statusBanner.value = "Compuerta bloqueada: falta ${gate.missingRequirements.joinToString("; ")}"
                return
            }
        }

        viewModelScope.launch {
            vectorRepo.applyHumanValidation(
                chunkId = chunk.id,
                normativeStatus = normativeStatus,
                editorialStatus = editorialStatus,
                verifiedBy = reviewerName.trim().ifEmpty { "Abogado Revisor" },
                relationsSummary = relationsSummary
            )
            val result = firestoreRepo.saveCorpusValidation(
                documentId = chunk.id,
                documentTitle = "${chunk.documentTitle} · ${chunk.articleRef}",
                estadoNormativo = normativeStatus,
                estadoEditorial = editorialStatus,
                revisorNombre = reviewerName,
                sha256 = sha,
                fuenteUrl = sourceUrl,
                observaciones = observaciones
            )
            _statusBanner.value = if (result.isSuccess) {
                "Validación humana registrada ($normativeStatus · $editorialStatus)."
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Guardado local, pero falló sincronización en Firestore."
            }
            searchVectorDatabase(
                query = _vectorSearchState.value.query,
                useAiExpansion = false
            )
        }
    }

    fun generateDossier(topic: String) {
        val clean = topic.trim()
        if (clean.isEmpty()) {
            _statusBanner.value = "Escribe un tema jurídico para generar el Dossier."
            return
        }
        viewModelScope.launch {
            _dossierState.value = DossierUiState.Loading
            try {
                val matches = vectorRepo.searchHybrid(
                    query = clean,
                    expandedTerms = aiService.expandLegalSearchQuery(clean),
                    includeProjects = true,
                    limit = 6
                )
                val dossier = aiService.generateResearchDossier(clean, matches)
                _dossierState.value = DossierUiState.Ready(dossier)
                firestoreRepo.logAuditEvent("GENERAR_DOSSIER", "Biblioteca", clean.take(120), "", "OK")
            } catch (e: TimeoutCancellationException) {
                _dossierState.value = DossierUiState.Error("Tiempo de espera agotado al generar el Dossier.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _dossierState.value = DossierUiState.Error(e.localizedMessage ?: "Error al generar Dossier.")
            }
        }
    }

    fun createCase(
        caratula: String,
        expedienteNro: String,
        fuero: String,
        juzgado: String,
        circunscripcion: String,
        riesgoNivel: String,
        involucraNinez: Boolean,
        resumen: String,
        siguientePaso: String
    ) {
        val safeCaratula = if (involucraNinez) {
            DocumentSecurityUtils.anonymizeSensitiveLegalText(caratula, protectMinors = true)
        } else {
            caratula
        }
        val safeResumen = if (involucraNinez) {
            DocumentSecurityUtils.anonymizeSensitiveLegalText(resumen, protectMinors = true)
        } else {
            resumen
        }
        viewModelScope.launch {
            val res = firestoreRepo.createCase(
                caratula = safeCaratula,
                expedienteNro = expedienteNro,
                fuero = fuero,
                juzgado = juzgado,
                circunscripcion = circunscripcion,
                riesgoNivel = riesgoNivel,
                involucraNinez = involucraNinez,
                resumen = safeResumen,
                siguientePaso = siguientePaso
            )
            _statusBanner.value = if (res.isSuccess) {
                if (involucraNinez) "Expediente guardado con anonimización Art. 29 CNA." else "Expediente creado en tu estudio privado."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "No se pudo crear el expediente."
            }
        }
    }

    fun updateCaseStatus(caseId: String, nuevoEstado: String, siguientePaso: String) {
        viewModelScope.launch {
            val res = firestoreRepo.updateCaseStatus(caseId, nuevoEstado, siguientePaso)
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "No se pudo actualizar el expediente."
            }
        }
    }

    fun deleteCase(caseId: String) {
        viewModelScope.launch {
            val res = firestoreRepo.deleteCase(caseId)
            _statusBanner.value = if (res.isSuccess) "Expediente eliminado." else "No se pudo eliminar el expediente."
        }
    }

    fun saveDeadlineToCases(
        caseId: String,
        titulo: String,
        fuero: String,
        tipoPlazo: String,
        fechaNotificacion: String,
        fechaVencimiento: String,
        fechaGracia: String,
        fundamentoLegal: String
    ) {
        viewModelScope.launch {
            val res = firestoreRepo.saveProceduralDeadline(
                caseId = caseId,
                titulo = titulo,
                fuero = fuero,
                tipoPlazo = tipoPlazo,
                fechaNotificacion = fechaNotificacion,
                fechaVencimiento = fechaVencimiento,
                fechaGracia = fechaGracia,
                fundamentoLegal = fundamentoLegal
            )
            if (res.isSuccess) {
                val deadlineId = res.getOrNull().orEmpty().ifBlank { titulo.take(40) }
                val specs = LegalNotificationPlanner.buildDeadlineReminderSpecs(
                    resourceId = deadlineId,
                    titulo = titulo,
                    fuero = fuero,
                    fechaVencimientoRaw = fechaVencimiento,
                    fechaGraciaRaw = fechaGracia
                )
                var scheduledCount = 0
                specs.forEach { spec ->
                    if (firestoreRepo.scheduleNotification(spec).getOrNull() == true) {
                        scheduledCount++
                    }
                }
                _statusBanner.value = if (scheduledCount > 0) {
                    "Plazo guardado con $scheduledCount alertas programadas (48h antes y día de vencimiento)."
                } else {
                    "Plazo guardado en tu agenda de Gestión."
                }
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "No se pudo guardar el plazo."
            }
        }
    }

    fun markDeadlineStatus(deadlineId: String, estado: String) {
        viewModelScope.launch {
            val res = firestoreRepo.markDeadlineStatus(deadlineId, estado)
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Error al actualizar plazo."
            } else if (estado == "CUMPLIDO") {
                val list = (scheduledNotificationsState.value as? UiState.Success)?.data.orEmpty()
                list.filter { it.resourceId == deadlineId && it.status == "PROGRAMADA" }.forEach { notif ->
                    firestoreRepo.cancelScheduledNotification(notif.id)
                }
            }
        }
    }

    fun syncFcmDeviceToken(context: Context, showFeedback: Boolean = false) {
        viewModelScope.launch {
            val res = NotificationHelper.syncDeviceTokenWithFirestore(context.applicationContext, firestoreRepo)
            if (showFeedback) {
                _statusBanner.value = if (res.isSuccess) {
                    "Dispositivo registrado en Firebase Cloud Messaging."
                } else {
                    res.exceptionOrNull()?.localizedMessage ?: "No se pudo registrar el token FCM."
                }
            }
        }
    }

    suspend fun unregisterDeviceBeforeSignOut(context: Context) {
        try {
            val deviceId = NotificationHelper.getOrCreateInstallDeviceId(context.applicationContext)
            firestoreRepo.disableMessagingDevice(deviceId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Do not block sign-out
        }
    }

    fun scheduleCustomNotification(
        category: LegalAlertCategory,
        title: String,
        body: String,
        scheduledAtIso: String,
        resourceId: String = "manual"
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            _statusBanner.value = "Ingresa un título para programar la alerta."
            return
        }
        val epochMs = LegalNotificationPlanner.parseScheduledIsoToEpoch(scheduledAtIso)
        if (epochMs == null) {
            _statusBanner.value = "Fecha/hora inválida. Usa formato AAAA-MM-DDTHH:MM (ej. 2026-12-15T08:30)."
            return
        }
        val cleanIso = scheduledAtIso.trim()
        val dedupKey = LegalNotificationPlanner.buildDedupKey(
            category = category,
            resourceId = resourceId.ifBlank { cleanTitle.take(24) },
            scheduledDateTimeIso = cleanIso,
            offsetTag = "manual"
        )
        val spec = PlannedNotificationSpec(
            dedupKey = dedupKey,
            category = category,
            title = cleanTitle,
            body = body.trim().ifBlank { "${category.label} · Programada para $cleanIso" },
            resourceId = resourceId.trim().ifBlank { "manual" },
            scheduledAtIso = cleanIso,
            scheduledEpochMs = epochMs
        )
        viewModelScope.launch {
            val res = firestoreRepo.scheduleNotification(spec)
            _statusBanner.value = when {
                res.isFailure -> res.exceptionOrNull()?.localizedMessage ?: "No se pudo programar la notificación."
                res.getOrNull() == true -> "Alerta '${cleanTitle}' programada (clave anti-duplicados: ${dedupKey.take(18)}…)."
                else -> "Alerta duplicada evitada: ya existe una notificación idéntica programada o enviada."
            }
        }
    }

    fun cancelNotification(notificationId: String) {
        viewModelScope.launch {
            val res = firestoreRepo.cancelScheduledNotification(notificationId)
            _statusBanner.value = if (res.isSuccess) {
                "Alerta cancelada."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "No se pudo cancelar la alerta."
            }
        }
    }

    fun probePortal(portal: OfficialLegalPortal) {
        viewModelScope.launch {
            _probingPortalId.value = portal.id
            val result = OfficialSourcesProbe.probePortalUrl(portal.id, portal.url)
            _portalProbeResults.value = _portalProbeResults.value + (portal.id to result)
            _probingPortalId.value = null
            firestoreRepo.logAuditEvent(
                accion = "SONDEO_FUENTE_OFICIAL",
                modulo = "Fuentes",
                detalle = "${portal.title}: ${result.detail}",
                recursoId = portal.id,
                estado = if (result.reachable) "OK" else "ALERTA"
            )
        }
    }

    fun probeCongressApi(endpointSuffix: String) {
        viewModelScope.launch {
            _isProbingCongress.value = true
            val result = OfficialSourcesProbe.probeCongressOpenData(endpointSuffix)
            _congressProbeState.value = result
            _isProbingCongress.value = false
            firestoreRepo.logAuditEvent(
                accion = "PRUEBA_API_CONGRESO",
                modulo = "Fuentes",
                detalle = "$endpointSuffix -> HTTP ${result.httpCode ?: "sin respuesta"}",
                recursoId = "congreso_api",
                estado = if (result.success) "OK" else "ERROR"
            )
        }
    }

    fun exportWorkspaceJson(userLabel: String): String {
        val conversations = (conversationsState.value as? UiState.Success)?.data.orEmpty()
        val citations = (savedCitationsState.value as? UiState.Success)?.data.orEmpty()
        val docs = (customDocumentsState.value as? UiState.Success)?.data.orEmpty()
        val cases = (casesState.value as? UiState.Success)?.data.orEmpty()
        val deadlines = (deadlinesState.value as? UiState.Success)?.data.orEmpty()
        val reviews = (corpusReviewsState.value as? UiState.Success)?.data.orEmpty()

        val root = JSONObject().apply {
            put("aplicacion", "Corporate Gold — Paraguay")
            put("exportadoEl", SimpleDate.today().formatIso())
            put("titular", userLabel)
            put("uid", currentUserId)
            put("totalConversaciones", conversations.size)
            put("citasGuardadas", JSONArray(citations.map { "${it.title} (${it.sourceName})" }))
            put("documentosPropios", JSONArray(docs.map { "${it.title} [SHA256:${it.sha256.orEmpty()}]" }))
            put("expedientes", JSONArray(cases.map { "${it.caratula} [${it.estado}] - ${it.fuero}" }))
            put("plazos", JSONArray(deadlines.map { "${it.titulo}: vence ${it.fechaVencimiento} (gracia: ${it.fechaGracia})" }))
            put("validacionesCorpus", JSONArray(reviews.map { "${it.documentTitle}: ${it.estadoNormativo}/${it.estadoEditorial}" }))
        }
        val raw = root.toString(2)
        val sha = DocumentSecurityUtils.computeSha256Hex(raw)
        viewModelScope.launch {
            firestoreRepo.logAuditEvent("EXPORTAR_RESPALDO_JSON", "Seguridad", "SHA-256 $sha", currentUserId, "OK")
        }
        return "/* SHA-256: $sha */\n$raw"
    }

    fun stopAllAudio() {
        ttsPlayer.stop()
        _ttsState.value = TtsPlaybackState()
    }

    override fun onCleared() {
        super.onCleared()
        ttsPlayer.stop()
    }
}

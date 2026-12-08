package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.notifications.PlannedNotificationSpec
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class LegalFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google antes de acceder a Firestore.")
    }

    private inline fun <reified T> observeUserCollection(
        userId: String,
        collectionName: String,
        orderByField: String = "createdAt",
        direction: Query.Direction = Query.Direction.DESCENDING
    ): Flow<List<T>> = flow {
        require(userId.isNotBlank()) { "El identificador de usuario no puede estar vacío." }
        val path = "users/$userId/$collectionName"
        emitAll(
            db.collection("users").document(userId).collection(collectionName)
                .orderBy(orderByField, direction)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        T::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeConversations(userId: String): Flow<List<ConversationRecord>> =
        observeUserCollection(userId, "conversations", "updatedAt", Query.Direction.DESCENDING)

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessageRecord>> = flow {
        require(userId.isNotBlank() && conversationId.isNotBlank())
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessageRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSavedCitations(userId: String): Flow<List<SavedCitationRecord>> =
        observeUserCollection(userId, "savedCitations", "createdAt", Query.Direction.DESCENDING)

    fun observeCustomDocuments(userId: String): Flow<List<CustomDocumentRecord>> =
        observeUserCollection(userId, "customDocuments", "createdAt", Query.Direction.DESCENDING)

    fun observeCases(userId: String): Flow<List<LegalCaseRecord>> =
        observeUserCollection(userId, "cases", "updatedAt", Query.Direction.DESCENDING)

    fun observeDeadlines(userId: String): Flow<List<ProceduralDeadlineRecord>> =
        observeUserCollection(userId, "deadlines", "createdAt", Query.Direction.DESCENDING)

    fun observeCorpusReviews(userId: String): Flow<List<CorpusValidationRecord>> =
        observeUserCollection(userId, "corpusReviews", "createdAt", Query.Direction.DESCENDING)

    fun observeAuditLogs(userId: String): Flow<List<AuditEventRecord>> =
        observeUserCollection(userId, "auditLogs", "createdAt", Query.Direction.DESCENDING)

    fun observeScheduledNotifications(userId: String): Flow<List<ScheduledNotificationRecord>> =
        observeUserCollection(userId, "scheduledNotifications", "scheduledEpochMs", Query.Direction.ASCENDING)

    suspend fun createConversation(
        title: String,
        fuero: String,
        mode: LegalQueryMode,
        lastPreview: String = ""
    ): Result<String> {
        var docPath = "users/unauthenticated/conversations"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("conversations").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifEmpty { "Consulta jurídica" }.take(140),
                "fuero" to fuero.trim().ifEmpty { "General" }.take(60),
                "mode" to mode.name,
                "lastPreview" to lastPreview.trim().take(300),
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        text: String,
        modelUsed: String,
        citations: List<String>,
        thinkingSummary: String? = null
    ): Result<String> {
        var docPath = "users/unauthenticated/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            require(conversationId.isNotBlank())
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()
            docPath = msgRef.path

            val cleanText = text.trim().ifEmpty { "Sin contenido" }.take(20000)
            val cleanCitations = citations.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(15)
            val cleanThinking = thinkingSummary?.trim()?.takeIf { it.isNotEmpty() }?.take(8000)
            val payload = mapOf(
                "userId" to uid,
                "conversationId" to conversationId,
                "role" to if (role == "ASSISTANT") "ASSISTANT" else "USER",
                "text" to cleanText,
                "thinkingSummary" to cleanThinking,
                "modelUsed" to modelUsed.trim().ifEmpty { "gemini-4-hydrogen" }.take(80),
                "citations" to cleanCitations,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            msgRef.set(payload).await()
            convRef.update(
                mapOf(
                    "lastPreview" to cleanText.take(280),
                    "messageCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConversationMode(
        conversationId: String,
        mode: LegalQueryMode,
        fuero: String
    ): Result<Unit> {
        var docPath = "users/unauthenticated/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            docPath = convRef.path
            convRef.update(
                mapOf(
                    "mode" to mode.name,
                    "fuero" to fuero.trim().ifEmpty { "General" }.take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCitation(
        title: String,
        fuero: String,
        sourceName: String,
        sourceUrl: String,
        excerpt: String,
        academicNote: String = ""
    ): Result<String> {
        var docPath = "users/unauthenticated/savedCitations"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("savedCitations").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifEmpty { "Cita jurídica" }.take(180),
                "fuero" to fuero.trim().ifEmpty { "General" }.take(60),
                "sourceName" to sourceName.trim().ifEmpty { "Corporate Gold" }.take(120),
                "sourceUrl" to sourceUrl.trim().take(500),
                "excerpt" to excerpt.trim().ifEmpty { "Sin extracto" }.take(4000),
                "academicNote" to academicNote.trim().take(2000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logAuditEventInternal(uid, "GUARDAR_CITA", "Biblioteca", title.take(120), docRef.id, "OK")
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCitation(citationId: String): Result<Unit> {
        var docPath = "users/unauthenticated/savedCitations/$citationId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("savedCitations").document(citationId)
            docPath = docRef.path
            docRef.delete().await()
            logAuditEventInternal(uid, "ELIMINAR_CITA", "Biblioteca", "Cita eliminada", citationId, "OK")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCustomDocumentMetadata(
        documentId: String,
        title: String,
        fuero: String,
        sourceType: String,
        chunkCount: Long,
        charCount: Long,
        summary: String,
        sha256: String? = null
    ): Result<Unit> {
        var docPath = "users/unauthenticated/customDocuments/$documentId"
        return try {
            val uid = requireUserId()
            val safeId = documentId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            val docRef = db.collection("users").document(uid)
                .collection("customDocuments").document(safeId)
            docPath = docRef.path
            val allowedTypes = setOf("IMPORTADO", "TEXTO", "ESTRUCTURA", "EXPEDIENTE", "CORPUS")
            val safeSourceType = if (sourceType in allowedTypes) sourceType else "IMPORTADO"
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifEmpty { "Documento jurídico" }.take(180),
                "fuero" to fuero.trim().ifEmpty { "General" }.take(60),
                "sourceType" to safeSourceType,
                "chunkCount" to chunkCount.coerceIn(1L, 500L),
                "charCount" to charCount.coerceIn(1L, 2_000_000L),
                "summary" to summary.trim().take(1000),
                "sha256" to sha256?.trim()?.take(64)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            logAuditEventInternal(uid, "INDEXAR_DOCUMENTO", "Biblioteca", title.take(120), safeId, "OK")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createCase(
        caratula: String,
        expedienteNro: String,
        fuero: String,
        juzgado: String,
        circunscripcion: String,
        riesgoNivel: String,
        involucraNinez: Boolean,
        resumen: String,
        siguientePaso: String
    ): Result<String> {
        var docPath = "users/unauthenticated/cases"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("cases").document()
            docPath = docRef.path
            val safeRisk = if (riesgoNivel in listOf("BAJO", "MEDIO", "ALTO", "CRITICO")) riesgoNivel else "MEDIO"
            val payload = mapOf(
                "userId" to uid,
                "caratula" to caratula.trim().ifEmpty { "Asunto sin carátula" }.take(220),
                "expedienteNro" to expedienteNro.trim().take(80),
                "fuero" to fuero.trim().ifEmpty { "Civil y Comercial" }.take(60),
                "juzgado" to juzgado.trim().take(140),
                "circunscripcion" to circunscripcion.trim().ifEmpty { "1ª Circunscripción — Capital" }.take(100),
                "estado" to "ACTIVO",
                "riesgoNivel" to safeRisk,
                "involucraNinez" to involucraNinez,
                "resumen" to resumen.trim().take(3000),
                "siguientePaso" to siguientePaso.trim().take(400),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logAuditEventInternal(uid, "CREAR_EXPEDIENTE", "Gestión", caratula.take(120), docRef.id, "OK")
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCaseStatus(caseId: String, nuevoEstado: String, siguientePaso: String): Result<Unit> {
        var docPath = "users/unauthenticated/cases/$caseId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("cases").document(caseId)
            docPath = docRef.path
            val safeEstado = if (nuevoEstado in listOf("ACTIVO", "EN_TRAMITE", "SUSPENDIDO", "ARCHIVADO")) {
                nuevoEstado
            } else {
                "EN_TRAMITE"
            }
            docRef.update(
                mapOf(
                    "estado" to safeEstado,
                    "siguientePaso" to siguientePaso.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEventInternal(uid, "ACTUALIZAR_EXPEDIENTE", "Gestión", "Estado: $safeEstado", caseId, "OK")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCase(caseId: String): Result<Unit> {
        var docPath = "users/unauthenticated/cases/$caseId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("cases").document(caseId)
            docPath = docRef.path
            docRef.delete().await()
            logAuditEventInternal(uid, "ELIMINAR_EXPEDIENTE", "Gestión", "Expediente eliminado por titular", caseId, "OK")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProceduralDeadline(
        caseId: String,
        titulo: String,
        fuero: String,
        tipoPlazo: String,
        fechaNotificacion: String,
        fechaVencimiento: String,
        fechaGracia: String,
        fundamentoLegal: String
    ): Result<String> {
        var docPath = "users/unauthenticated/deadlines"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("deadlines").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "caseId" to caseId.trim().take(128),
                "titulo" to titulo.trim().ifEmpty { "Vencimiento procesal" }.take(180),
                "fuero" to fuero.trim().ifEmpty { "Civil y Comercial (CPC)" }.take(60),
                "tipoPlazo" to tipoPlazo.trim().ifEmpty { "Plazo legal" }.take(120),
                "fechaNotificacion" to fechaNotificacion.trim().take(40),
                "fechaVencimiento" to fechaVencimiento.trim().take(40),
                "fechaGracia" to fechaGracia.trim().take(60),
                "fundamentoLegal" to fundamentoLegal.trim().ifEmpty { "Cómputo CPC/COJ" }.take(600),
                "estado" to "PENDIENTE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logAuditEventInternal(uid, "REGISTRAR_PLAZO", "Plazos", "$titulo ($fechaVencimiento)", docRef.id, "OK")
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markDeadlineStatus(deadlineId: String, estado: String): Result<Unit> {
        var docPath = "users/unauthenticated/deadlines/$deadlineId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("deadlines").document(deadlineId)
            docPath = docRef.path
            val safe = if (estado in listOf("PENDIENTE", "CUMPLIDO", "VENCIDO")) estado else "CUMPLIDO"
            docRef.update(
                mapOf(
                    "estado" to safe,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCorpusValidation(
        documentId: String,
        documentTitle: String,
        estadoNormativo: String,
        estadoEditorial: String,
        revisorNombre: String,
        sha256: String,
        fuenteUrl: String,
        observaciones: String
    ): Result<String> {
        var docPath = "users/unauthenticated/corpusReviews"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("corpusReviews").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "documentId" to documentId.trim().take(128),
                "documentTitle" to documentTitle.trim().take(220),
                "estadoNormativo" to estadoNormativo,
                "estadoEditorial" to estadoEditorial,
                "revisorNombre" to revisorNombre.trim().ifEmpty { "Abogado Revisor" }.take(120),
                "sha256" to sha256.trim().padEnd(16, '0').take(64),
                "fuenteUrl" to fuenteUrl.trim().ifEmpty { "https://www.gacetaoficial.gov.py/" }.take(500),
                "observaciones" to observaciones.trim().take(1500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logAuditEventInternal(
                uid,
                "VALIDACION_HUMANA_NORMA",
                "Biblioteca",
                "$documentTitle -> $estadoNormativo ($estadoEditorial)",
                documentId,
                "OK"
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun logAuditEvent(
        accion: String,
        modulo: String,
        detalle: String,
        recursoId: String = "",
        estado: String = "OK"
    ) {
        try {
            val uid = auth.currentUser?.uid ?: return
            logAuditEventInternal(uid, accion, modulo, detalle, recursoId, estado)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Audit logging never crashes main UX flow
        }
    }

    private suspend fun logAuditEventInternal(
        uid: String,
        accion: String,
        modulo: String,
        detalle: String,
        recursoId: String,
        estado: String
    ) {
        val docRef = db.collection("users").document(uid).collection("auditLogs").document()
        val payload = mapOf(
            "userId" to uid,
            "accion" to accion.trim().take(100),
            "modulo" to modulo.trim().take(80),
            "detalle" to detalle.trim().take(600),
            "recursoId" to recursoId.trim().take(128),
            "estado" to estado.trim().take(40),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload).await()
    }

    suspend fun registerMessagingDevice(
        deviceId: String,
        fcmToken: String,
        appVersion: String,
        notificationsEnabled: Boolean
    ): Result<Unit> {
        var docPath = "users/unauthenticated/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val safeId = deviceId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            require(safeId.isNotBlank() && fcmToken.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("devices").document(safeId)
            docPath = docRef.path
            val existingSnap = docRef.get().await()
            val cleanToken = fcmToken.trim().take(512)
            val cleanVersion = appVersion.trim().ifEmpty { "1.0" }.take(32)
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "fcmToken" to cleanToken,
                        "platform" to "ANDROID",
                        "appVersion" to cleanVersion,
                        "notificationsEnabled" to notificationsEnabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceId" to safeId,
                        "fcmToken" to cleanToken,
                        "platform" to "ANDROID",
                        "appVersion" to cleanVersion,
                        "notificationsEnabled" to notificationsEnabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun disableMessagingDevice(deviceId: String): Result<Unit> {
        var docPath = "users/unauthenticated/devices/$deviceId"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            val safeId = deviceId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            val docRef = db.collection("users").document(uid).collection("devices").document(safeId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "notificationsEnabled" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Programa una notificación de forma idempotente usando dedupKey como ID del documento.
     * Devuelve true si se creó/reactivó una nueva alerta, o false si ya estaba programada/enviada.
     */
    suspend fun scheduleNotification(spec: PlannedNotificationSpec): Result<Boolean> {
        var docPath = "users/unauthenticated/scheduledNotifications/${spec.dedupKey}"
        return try {
            val uid = requireUserId()
            val safeId = spec.dedupKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
            require(safeId.isNotBlank())
            val docRef = db.collection("users").document(uid)
                .collection("scheduledNotifications").document(safeId)
            docPath = docRef.path

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val currentStatus = existingSnap.getString("status").orEmpty()
                if (currentStatus == "PROGRAMADA" || currentStatus == "ENVIADA") {
                    return Result.success(false)
                }
                docRef.update(
                    mapOf(
                        "title" to spec.title.trim().ifEmpty { "Recordatorio Corporate Gold" }.take(180),
                        "body" to spec.body.trim().ifEmpty { spec.category.label }.take(600),
                        "scheduledAtIso" to spec.scheduledAtIso.trim().take(40),
                        "scheduledEpochMs" to spec.scheduledEpochMs.coerceAtLeast(0L),
                        "status" to "PROGRAMADA",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(true)
            }

            val payload = mapOf(
                "userId" to uid,
                "dedupKey" to safeId,
                "category" to spec.category.name,
                "title" to spec.title.trim().ifEmpty { "Recordatorio Corporate Gold" }.take(180),
                "body" to spec.body.trim().ifEmpty { spec.category.label }.take(600),
                "resourceId" to spec.resourceId.trim().take(128),
                "scheduledAtIso" to spec.scheduledAtIso.trim().take(40),
                "scheduledEpochMs" to spec.scheduledEpochMs.coerceAtLeast(0L),
                "status" to "PROGRAMADA",
                "sentCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logAuditEventInternal(
                uid,
                "PROGRAMAR_ALERTA_FCM",
                "Notificaciones",
                "${spec.category.name}: ${spec.title.take(100)} (${spec.scheduledAtIso})",
                safeId,
                "OK"
            )
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelScheduledNotification(notificationId: String): Result<Unit> {
        var docPath = "users/unauthenticated/scheduledNotifications/$notificationId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("scheduledNotifications").document(notificationId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to "CANCELADA",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEventInternal(uid, "CANCELAR_ALERTA_FCM", "Notificaciones", "Alerta cancelada", notificationId, "OK")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteScheduledNotification(notificationId: String): Result<Unit> {
        var docPath = "users/unauthenticated/scheduledNotifications/$notificationId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("scheduledNotifications").document(notificationId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}

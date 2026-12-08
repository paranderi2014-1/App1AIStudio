package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.catalog.ParaguayLegalCatalog
import com.example.data.legal.DocumentSecurityUtils
import com.example.data.legal.SimpleDate
import com.example.data.local.LegalChunkEntity
import com.example.data.local.VectorSearchMatch
import com.example.data.remote.CorpusValidationRecord
import com.example.data.remote.CustomDocumentRecord
import com.example.data.remote.SavedCitationRecord
import com.example.ui.DossierUiState
import com.example.ui.UiState
import com.example.ui.VectorSearchUiState
import com.example.ui.theme.StatusEstimatedColor
import com.example.ui.theme.StatusPendingColor
import com.example.ui.theme.StatusReviewRequiredColor
import com.example.ui.theme.StatusVerifiedColor
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VectorSearchScreen(
    initialSubTab: Int = 0,
    searchState: VectorSearchUiState,
    savedCitationsState: UiState<List<SavedCitationRecord>>,
    customDocumentsState: UiState<List<CustomDocumentRecord>>,
    corpusReviewsState: UiState<List<CorpusValidationRecord>>,
    dossierState: DossierUiState,
    allLocalChunks: List<LegalChunkEntity>,
    onSearch: (
        query: String,
        fuero: String,
        status: String,
        onlyCustom: Boolean,
        onlyProjects: Boolean,
        aiExpansion: Boolean
    ) -> Unit,
    onImportDocument: (
        title: String,
        fuero: String,
        text: String,
        sourceType: String,
        isLegislativeProject: Boolean,
        anonymizePii: Boolean
    ) -> Unit,
    onValidateNorm: (
        chunk: LegalChunkEntity,
        normativeStatus: String,
        editorialStatus: String,
        reviewerName: String,
        sourceUrl: String,
        relationsSummary: String,
        anonymizationValidated: Boolean,
        observaciones: String
    ) -> Unit,
    onGenerateDossier: (String) -> Unit,
    onAskInChat: (String) -> Unit,
    onSaveCitation: (title: String, fuero: String, sourceName: String, sourceUrl: String, excerpt: String) -> Unit,
    onDeleteCitation: (String) -> Unit,
    onFeedback: (String) -> Unit
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(initialSubTab.coerceIn(0, 2)) }
    LaunchedEffect(initialSubTab) {
        selectedSubTab = initialSubTab.coerceIn(0, 2)
    }

    var searchInput by rememberSaveable { mutableStateOf(searchState.query) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var chunkToValidate by remember { mutableStateOf<LegalChunkEntity?>(null) }

    val context = LocalContext.current
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream)).readText()
                }.orEmpty()
                if (text.isBlank()) {
                    onFeedback("El archivo seleccionado no contiene texto legible.")
                } else {
                    val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Documento adjunto"
                    val fuero = if (searchState.fueroFilter == "Todos") "General" else searchState.fueroFilter
                    onImportDocument(fileName, fuero, text, "IMPORTADO", false, true)
                }
            } catch (e: Exception) {
                onFeedback("No se pudo leer el archivo: ${e.localizedMessage ?: "error de lectura"}")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        PrimaryTabRow(
            selectedTabIndex = selectedSubTab,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                text = { Text("Corpus y Dossier") },
                modifier = Modifier.testTag("subtab_vector_index")
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                text = { Text("Validación") },
                modifier = Modifier.testTag("subtab_corpus_validation")
            )
            Tab(
                selected = selectedSubTab == 2,
                onClick = { selectedSubTab = 2 },
                text = { Text("Citas") },
                modifier = Modifier.testTag("subtab_saved_citations")
            )
        }

        when (selectedSubTab) {
            0 -> {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchInput,
                    onValueChange = {
                        searchInput = it
                        onSearch(
                            it,
                            searchState.fueroFilter,
                            searchState.statusFilter,
                            searchState.onlyCustom,
                            searchState.onlyProjects,
                            searchState.aiExpansionEnabled
                        )
                    },
                    placeholder = { Text(stringResource(R.string.vector_search_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vector_search_input")
                )

                // Filtros compactos (Expansión IA, Propios, Proyectos SILpy, Fuero y Vigencia)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = searchState.aiExpansionEnabled,
                        onClick = {
                            onSearch(
                                searchInput,
                                searchState.fueroFilter,
                                searchState.statusFilter,
                                searchState.onlyCustom,
                                searchState.onlyProjects,
                                !searchState.aiExpansionEnabled
                            )
                        },
                        label = { Text("Expansión IA") },
                        leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("vector_ai_expansion_chip")
                    )

                    FilterChip(
                        selected = searchState.onlyCustom,
                        onClick = {
                            onSearch(
                                searchInput,
                                searchState.fueroFilter,
                                searchState.statusFilter,
                                !searchState.onlyCustom,
                                searchState.onlyProjects,
                                searchState.aiExpansionEnabled
                            )
                        },
                        label = { Text("Mis documentos") },
                        modifier = Modifier.testTag("vector_only_custom_chip")
                    )

                    FilterChip(
                        selected = searchState.onlyProjects,
                        onClick = {
                            onSearch(
                                searchInput,
                                searchState.fueroFilter,
                                searchState.statusFilter,
                                searchState.onlyCustom,
                                !searchState.onlyProjects,
                                searchState.aiExpansionEnabled
                            )
                        },
                        label = { Text("Proyectos SILpy (No vigentes)") },
                        modifier = Modifier.testTag("vector_only_projects_chip")
                    )

                    ParaguayLegalCatalog.fueros.forEach { fuero ->
                        FilterChip(
                            selected = searchState.fueroFilter == fuero,
                            onClick = {
                                onSearch(
                                    searchInput,
                                    fuero,
                                    searchState.statusFilter,
                                    searchState.onlyCustom,
                                    searchState.onlyProjects,
                                    searchState.aiExpansionEnabled
                                )
                            },
                            label = { Text(fuero) }
                        )
                    }

                    (listOf("Todos") + ParaguayLegalCatalog.normativeStates).forEach { st ->
                        FilterChip(
                            selected = searchState.statusFilter == st,
                            onClick = {
                                onSearch(
                                    searchInput,
                                    searchState.fueroFilter,
                                    st,
                                    searchState.onlyCustom,
                                    searchState.onlyProjects,
                                    searchState.aiExpansionEnabled
                                )
                            },
                            label = { Text("Estado: $st") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            documentPicker.launch(arrayOf("text/plain", "text/markdown", "text/csv", "application/json"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_document_button")
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.vector_import_doc), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = { showPasteDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("paste_document_button")
                    ) {
                        Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.vector_paste_doc), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                // Generador rápido de Dossier Jurídico sobre la búsqueda
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            val topic = searchInput.ifBlank {
                                if (searchState.fueroFilter == "Todos") "Prelación normativa y plazos procesales en Paraguay"
                                else "Régimen vigente en fuero ${searchState.fueroFilter} del Paraguay"
                            }
                            onGenerateDossier(topic)
                        },
                        enabled = dossierState !is DossierUiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generate_dossier_button")
                    ) {
                        Icon(Icons.Outlined.LibraryBooks, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generar Dossier Jurídico Estructurado del Tema")
                    }
                }

                if (searchState.isSearching || dossierState is DossierUiState.Loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                }

                if (searchState.expandedTerms.isNotBlank()) {
                    Text(
                        text = "Sinónimos jurídicos: ${searchState.expandedTerms}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                val customDocsCount = (customDocumentsState as? UiState.Success)?.data?.size ?: 0
                Text(
                    text = "${searchState.matches.size} normas/fragmentos · $customDocsCount propios sincronizados",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (dossierState is DossierUiState.Ready) {
                        item(key = "dossier_ready_card") {
                            DossierResultCard(dossier = dossierState.dossier)
                        }
                    } else if (dossierState is DossierUiState.Error) {
                        item(key = "dossier_error_card") {
                            GoldNoticeBanner(
                                icon = Icons.Outlined.Description,
                                title = "No se pudo generar el Dossier",
                                body = dossierState.message,
                                accentColor = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (searchState.matches.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Sin coincidencias en el corpus actual.", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Prueba otro término, limpia los filtros o carga un documento propio.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(searchState.matches, key = { it.chunk.id }) { match ->
                            VectorMatchCard(
                                match = match,
                                onValidateClick = { chunkToValidate = match.chunk },
                                onAskInChat = {
                                    onAskInChat(
                                        "Analiza jurídicamente (${match.chunk.documentTitle} - ${match.chunk.articleRef} [Estado: ${match.chunk.normativeStatus}]): ${match.chunk.content}"
                                    )
                                },
                                onSaveCitation = {
                                    onSaveCitation(
                                        "${match.chunk.documentTitle} · ${match.chunk.articleRef}",
                                        match.chunk.fuero,
                                        match.chunk.sourceName,
                                        match.chunk.sourceUrl,
                                        match.chunk.content
                                    )
                                }
                            )
                        }
                    }
                }
            }

            1 -> {
                CorpusValidationTab(
                    allChunks = allLocalChunks,
                    reviewsState = corpusReviewsState,
                    onValidateChunk = { chunkToValidate = it }
                )
            }

            else -> {
                SavedCitationsTab(
                    savedCitationsState = savedCitationsState,
                    onAskInChat = onAskInChat,
                    onDeleteCitation = onDeleteCitation
                )
            }
        }
    }

    if (showPasteDialog) {
        PasteLegalDocumentDialog(
            onDismiss = { showPasteDialog = false },
            onConfirm = { title, fuero, text, isProject, anonymize ->
                showPasteDialog = false
                onImportDocument(title, fuero, text, "ESTRUCTURA", isProject, anonymize)
            }
        )
    }

    val validatingChunk = chunkToValidate
    if (validatingChunk != null) {
        HumanValidationGateDialog(
            chunk = validatingChunk,
            onDismiss = { chunkToValidate = null },
            onSubmit = { normStatus, editStatus, reviewer, url, relations, anonOk, notes ->
                onValidateNorm(validatingChunk, normStatus, editStatus, reviewer, url, relations, anonOk, notes)
                chunkToValidate = null
            }
        )
    }
}

@Composable
private fun DossierResultCard(dossier: com.example.data.ai.ResearchDossierResult) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(dossier.portadaTitulo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                GoldStatusBadge(label = "Dossier · ${dossier.modelUsed}", color = StatusVerifiedColor)
            }
            Text("Cuestión jurídica: ${dossier.cuestionJuridica}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Text("Metodología: ${dossier.metodologiaYAlcance}", style = MaterialTheme.typography.bodySmall)
            if (dossier.marcoNormativoPrelacion.isNotEmpty()) {
                Text("MARCO NORMATIVO (PRELACIÓN CN ART. 137)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                dossier.marcoNormativoPrelacion.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
            Text(dossier.analisisSistematico, style = MaterialTheme.typography.bodySmall)
            Text("Criterios jurisprudenciales: ${dossier.criteriosJurisprudenciales}", style = MaterialTheme.typography.bodySmall)
            if (dossier.conclusiones.isNotEmpty()) {
                Text("CONCLUSIONES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                dossier.conclusiones.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
            if (dossier.recomendacionesPracticas.isNotEmpty()) {
                Text("RECOMENDACIONES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                dossier.recomendacionesPracticas.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
            Text(dossier.advertenciaVerificacion, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    val exportText = buildString {
                        appendLine(dossier.portadaTitulo)
                        appendLine("\nCuestión: ${dossier.cuestionJuridica}")
                        appendLine("\nMarco normativo:")
                        dossier.marcoNormativoPrelacion.forEach { appendLine("- $it") }
                        appendLine("\nAnálisis:\n${dossier.analisisSistematico}")
                        appendLine("\nConclusiones:")
                        dossier.conclusiones.forEach { appendLine("- $it") }
                    }
                    shareLegalText(context, dossier.portadaTitulo, exportText)
                }) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Exportar Dossier")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VectorMatchCard(
    match: VectorSearchMatch,
    onValidateClick: () -> Unit,
    onAskInChat: () -> Unit,
    onSaveCitation: () -> Unit
) {
    val chunk = match.chunk
    val pct = (match.score * 100).roundToInt().coerceIn(1, 100)
    val (statusLabel, statusColor) = normativeBadgeColor(chunk.normativeStatus)
    var showHistorical by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (chunk.isLegislativeProject) StatusReviewRequiredColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GoldStatusBadge(label = "Prelación ${chunk.prelacionLevel} · ${chunk.fuero}", color = StatusEstimatedColor)
                GoldStatusBadge(label = statusLabel, color = statusColor)
                GoldStatusBadge(
                    label = if (chunk.editorialStatus == "publicado") "Publicado" else chunk.editorialStatus,
                    color = if (chunk.editorialStatus == "publicado") StatusVerifiedColor else StatusPendingColor
                )
                if (chunk.isLegislativeProject) {
                    GoldStatusBadge(label = "PROYECTO EN TRÁMITE · NO VIGENTE", color = StatusReviewRequiredColor)
                }
                GoldStatusBadge(
                    label = if (chunk.customDoc) "Propio · $pct%" else "Similitud $pct%",
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(chunk.documentTitle, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "${chunk.articleRef} · ${chunk.versionLabel}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = chunk.content,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (chunk.relationsSummary.isNotBlank()) {
                Text(
                    text = "Relaciones: ${chunk.relationsSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            if (chunk.historicalText.isNotBlank()) {
                TextButton(
                    onClick = { showHistorical = !showHistorical },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (showHistorical) "Ocultar redacción histórica" else "Comparar redacción histórica vs. modificada")
                }
                AnimatedVisibility(visible = showHistorical) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("VERSIÓN HISTÓRICA", style = MaterialTheme.typography.labelSmall, color = StatusPendingColor)
                            Text(chunk.historicalText, style = MaterialTheme.typography.bodySmall)
                            if (chunk.amendmentNote.isNotBlank()) {
                                Text("Nota: ${chunk.amendmentNote}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            if (chunk.sha256.isNotBlank()) {
                Text(
                    text = "SHA-256: ${chunk.sha256.take(18)}… · Captura: ${chunk.captureDate.ifBlank { "Semilla" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onValidateClick) {
                    Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Validar")
                }
                TextButton(onClick = onSaveCitation) {
                    Icon(Icons.Outlined.BookmarkAdded, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Guardar")
                }
                TextButton(onClick = onAskInChat) {
                    Icon(Icons.Outlined.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Copiloto")
                }
            }
        }
    }
}

@Composable
private fun CorpusValidationTab(
    allChunks: List<LegalChunkEntity>,
    reviewsState: UiState<List<CorpusValidationRecord>>,
    onValidateChunk: (LegalChunkEntity) -> Unit
) {
    val reviews = (reviewsState as? UiState.Success)?.data.orEmpty()
    val pendingChunks = allChunks.filter { it.editorialStatus != "publicado" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GoldNoticeBanner(
                icon = Icons.Outlined.FactCheck,
                title = "Compuerta de Publicación (Sección 7.1)",
                body = "Ninguna norma pasa a estado 'publicado' sin revisor abogado, fecha, SHA-256, procedencia verificable, relaciones normativas y validación de anonimización.",
                accentColor = StatusPendingColor
            )
        }

        item {
            Text(
                text = "Pendientes de validación humana (${pendingChunks.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        items(pendingChunks.take(15), key = { "val_${it.id}" }) { chunk ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(chunk.documentTitle, style = MaterialTheme.typography.titleSmall)
                        Text("${chunk.articleRef} · ${chunk.normativeStatus}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Button(onClick = { onValidateChunk(chunk) }) {
                        Text("Revisar")
                    }
                }
            }
        }

        if (reviews.isNotEmpty()) {
            item {
                Text(
                    text = "Historial de validaciones firmadas (${reviews.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(reviews, key = { it.id }) { rev ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${rev.documentTitle} -> ${rev.estadoNormativo} (${rev.estadoEditorial})", style = MaterialTheme.typography.labelLarge)
                        Text("Revisor: ${rev.revisorNombre} · SHA: ${rev.sha256.take(14)}…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun HumanValidationGateDialog(
    chunk: LegalChunkEntity,
    onDismiss: () -> Unit,
    onSubmit: (
        normStatus: String,
        editStatus: String,
        reviewer: String,
        sourceUrl: String,
        relations: String,
        anonValidated: Boolean,
        observaciones: String
    ) -> Unit
) {
    var normStatus by remember { mutableStateOf(chunk.normativeStatus) }
    var editStatus by remember { mutableStateOf("publicado") }
    var reviewer by remember { mutableStateOf(chunk.verifiedBy) }
    var sourceUrl by remember { mutableStateOf(chunk.sourceUrl) }
    var relations by remember { mutableStateOf(chunk.relationsSummary) }
    var anonValidated by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf("") }
    var normMenu by remember { mutableStateOf(false) }
    var editMenu by remember { mutableStateOf(false) }

    val sha = chunk.sha256.ifBlank { DocumentSecurityUtils.computeSha256Hex(chunk.content) }
    val gate = DocumentSecurityUtils.evaluatePublicationGate(
        reviewerName = reviewer,
        reviewDate = SimpleDate.today().formatIso(),
        sha256 = sha,
        captureDate = chunk.captureDate.ifBlank { SimpleDate.today().formatIso() },
        sourceUrl = sourceUrl,
        relationsResolved = relations.isNotBlank(),
        anonymizationValidated = anonValidated
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Validación Humana de Norma") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${chunk.documentTitle} · ${chunk.articleRef}", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { normMenu = true }, modifier = Modifier.weight(1f)) {
                        Text(normStatus, maxLines = 1)
                    }
                    DropdownMenu(expanded = normMenu, onDismissRequest = { normMenu = false }) {
                        ParaguayLegalCatalog.normativeStates.forEach { st ->
                            DropdownMenuItem(text = { Text(st) }, onClick = { normStatus = st; normMenu = false })
                        }
                    }

                    OutlinedButton(onClick = { editMenu = true }, modifier = Modifier.weight(1f)) {
                        Text(editStatus, maxLines = 1)
                    }
                    DropdownMenu(expanded = editMenu, onDismissRequest = { editMenu = false }) {
                        ParaguayLegalCatalog.editorialStates.forEach { ed ->
                            DropdownMenuItem(text = { Text(ed) }, onClick = { editStatus = ed; editMenu = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = reviewer,
                    onValueChange = { reviewer = it },
                    label = { Text("Abogado revisor (Matrícula / Nombre)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sourceUrl,
                    onValueChange = { sourceUrl = it },
                    label = { Text("URL fuente oficial verificada (Gaceta / BACN / CSJ)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = relations,
                    onValueChange = { relations = it },
                    label = { Text("Relaciones normativas (reglamenta, modifica, deroga)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = anonValidated, onCheckedChange = { anonValidated = it })
                    Text("Anonimización/privacidad verificada (Art. 29 CNA)", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones de cotejo") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (editStatus == "publicado" && !gate.canPublish) {
                    Text(
                        text = "Compuerta bloqueada: falta ${gate.missingRequirements.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(normStatus, editStatus, reviewer, sourceUrl, relations, anonValidated, notes) },
                enabled = editStatus != "publicado" || gate.canPublish
            ) {
                Text("Registrar Validación")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun SavedCitationsTab(
    savedCitationsState: UiState<List<SavedCitationRecord>>,
    onAskInChat: (String) -> Unit,
    onDeleteCitation: (String) -> Unit
) {
    when (savedCitationsState) {
        is UiState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
        is UiState.Error -> Text(savedCitationsState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
        is UiState.Success -> {
            val items = savedCitationsState.data
            if (items.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.BookmarkAdded, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Aún no guardaste citas normativas.", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Guarda artículos desde el corpus o respuestas del Copiloto para sincronizarlos en tu estudio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items, key = { it.id }) { cit ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${cit.fuero} · ${cit.sourceName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    TextButton(onClick = { onDeleteCitation(cit.id) }) {
                                        Icon(Icons.Outlined.BookmarkRemove, contentDescription = "Eliminar cita", modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(cit.title, style = MaterialTheme.typography.titleMedium)
                                Text(cit.excerpt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 5, overflow = TextOverflow.Ellipsis)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = {
                                        onAskInChat("Profundiza el alcance jurídico de: ${cit.title}\n\n${cit.excerpt.take(600)}")
                                    }) {
                                        Icon(Icons.Outlined.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Analizar en Copiloto")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasteLegalDocumentDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, fuero: String, text: String, isProject: Boolean, anonymize: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var fuero by remember { mutableStateOf("Constitucional") }
    var bodyText by remember { mutableStateOf("") }
    var isProject by remember { mutableStateOf(false) }
    var anonymize by remember { mutableStateOf(true) }
    var fueroExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Indexar documento o norma") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título del cuerpo legal o estructura") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Fuero:", style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(onClick = { fueroExpanded = true }) { Text(fuero) }
                    DropdownMenu(expanded = fueroExpanded, onDismissRequest = { fueroExpanded = false }) {
                        ParaguayLegalCatalog.fueros.filter { it != "Todos" }.forEach { f ->
                            DropdownMenuItem(text = { Text(f) }, onClick = { fuero = f; fueroExpanded = false })
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isProject, onCheckedChange = { isProject = it })
                    Text("Es Proyecto de Ley en trámite (no vigente)", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = anonymize, onCheckedChange = { anonymize = it })
                    Text("Anonimizar datos personales / Art. 29 CNA", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = bodyText,
                    onValueChange = { bodyText = it },
                    label = { Text("Contenido (ingresa como 'por_verificar')") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, fuero, bodyText, isProject, anonymize) },
                enabled = bodyText.isNotBlank()
            ) { Text("Indexar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

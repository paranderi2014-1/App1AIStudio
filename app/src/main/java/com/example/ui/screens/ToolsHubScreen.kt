package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.ai.DocumentAnalysisResult
import com.example.data.ai.LegalDraftResult
import com.example.data.ai.ProceduralStrategyResult
import com.example.data.catalog.ParaguayLegalCatalog
import com.example.data.legal.DeadlineCalculationOutcome
import com.example.data.legal.FueroProcesal
import com.example.data.legal.ModalidadNotificacion
import com.example.ui.AsyncToolState
import com.example.ui.LoadedDocumentPayload
import com.example.ui.theme.StatusPendingColor
import com.example.ui.theme.StatusVerifiedColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsHubScreen(
    initialSubTab: Int,
    loadedDocument: LoadedDocumentPayload?,
    docAnalysisState: AsyncToolState<DocumentAnalysisResult>,
    docQuestionState: AsyncToolState<Pair<String, String>>,
    draftState: AsyncToolState<LegalDraftResult>,
    strategyState: AsyncToolState<ProceduralStrategyResult>,
    deadlineOutcome: DeadlineCalculationOutcome?,
    onAnalyzeDocument: (title: String, rawText: String, inlineBytes: ByteArray?, mimeType: String?, anonymize: Boolean) -> Unit,
    onAskDocument: (String) -> Unit,
    onGenerateDraft: (kind: String, fuero: String, audience: String, facts: String) -> Unit,
    onGenerateStrategy: (fuero: String, facts: String, claims: String, evidence: String) -> Unit,
    onCalculateDeadline: (
        fuero: FueroProcesal,
        tipoPlazo: String,
        cantidadDiasRaw: String,
        fechaNotificacionRaw: String,
        modalidad: ModalidadNotificacion,
        diasCorridosPenal: Boolean,
        feriaHabilitada: Boolean,
        aplicarDistancia: Boolean,
        distanciaKmRaw: String
    ) -> Unit,
    onSaveDeadlineToCases: (
        titulo: String,
        fuero: String,
        tipoPlazo: String,
        fechaNotif: String,
        fechaVenc: String,
        fechaGracia: String,
        fundamento: String
    ) -> Unit,
    onFeedback: (String) -> Unit
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(initialSubTab.coerceIn(0, 2)) }
    LaunchedEffect(initialSubTab) {
        selectedSubTab = initialSubTab.coerceIn(0, 2)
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
                text = { Text("Analizador OCR") },
                modifier = Modifier.testTag("workshop_tab_ocr")
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                text = { Text("Redacción") },
                modifier = Modifier.testTag("workshop_tab_draft")
            )
            Tab(
                selected = selectedSubTab == 2,
                onClick = { selectedSubTab = 2 },
                text = { Text("Plazos y FODA") },
                modifier = Modifier.testTag("workshop_tab_strategy")
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                when (selectedSubTab) {
                    0 -> DocumentAnalyzerPanel(
                        loadedDocument = loadedDocument,
                        analysisState = docAnalysisState,
                        questionState = docQuestionState,
                        onAnalyzeDocument = onAnalyzeDocument,
                        onAskDocument = onAskDocument,
                        onFeedback = onFeedback
                    )

                    1 -> LegalDraftingPanel(
                        draftState = draftState,
                        onGenerateDraft = onGenerateDraft,
                        onFeedback = onFeedback
                    )

                    else -> StrategyAndDeadlinesPanel(
                        deadlineOutcome = deadlineOutcome,
                        strategyState = strategyState,
                        onCalculateDeadline = onCalculateDeadline,
                        onSaveDeadlineToCases = onSaveDeadlineToCases,
                        onGenerateStrategy = onGenerateStrategy
                    )
                }
            }
        }
    }
}

@Composable
private fun LegalDraftingPanel(
    draftState: AsyncToolState<LegalDraftResult>,
    onGenerateDraft: (kind: String, fuero: String, audience: String, facts: String) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val kinds = listOf(
        "Escrito de Demanda",
        "Contestación / Excepción",
        "Recurso de Apelación",
        "Contrato Civil / Comercial",
        "NDA / Confidencialidad",
        "Intimación / Carta Documento",
        "Informe para Cliente"
    )
    val audiences = listOf("Técnico-Procesal", "Cliente Ejecutivo", "Cliente Corporativo", "Cliente Litigioso")

    var selectedKind by rememberSaveable { mutableStateOf(kinds.first()) }
    var selectedFuero by rememberSaveable { mutableStateOf("Civil y Comercial") }
    var selectedAudience by rememberSaveable { mutableStateOf(audiences.first()) }
    var factsInput by rememberSaveable { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Redacción Jurídica e Informes", style = MaterialTheme.typography.titleMedium)
                    GoldStatusBadge(label = "[TEXTO SUGERIDO]", color = StatusPendingColor)
                }

                Text(
                    text = "Genera borradores procesales, contratos e informes adaptados por audiencia, marcando explícitamente datos faltantes y decisiones profesionales.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text("Tipo de instrumento:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    kinds.forEach { k ->
                        FilterChip(selected = selectedKind == k, onClick = { selectedKind = k }, label = { Text(k) })
                    }
                }

                Text("Audiencia y tono:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    audiences.forEach { a ->
                        FilterChip(selected = selectedAudience == a, onClick = { selectedAudience = a }, label = { Text(a) })
                    }
                }

                Text("Fuero:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ParaguayLegalCatalog.fueros.filter { it != "Todos" }.forEach { f ->
                        FilterChip(selected = selectedFuero == f, onClick = { selectedFuero = f }, label = { Text(f) })
                    }
                }

                OutlinedTextField(
                    value = factsInput,
                    onValueChange = { factsInput = it },
                    label = { Text("Hechos, cláusulas clave o instrucciones del encargo") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_facts_input")
                )

                Button(
                    onClick = { onGenerateDraft(selectedKind, selectedFuero, selectedAudience, factsInput) },
                    enabled = factsInput.isNotBlank() && draftState !is AsyncToolState.Loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_draft_button")
                ) {
                    Icon(Icons.Outlined.Create, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generar Borrador Trazable")
                }
            }
        }

        when (draftState) {
            AsyncToolState.Idle -> Unit
            AsyncToolState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            is AsyncToolState.Error -> GoldNoticeBanner(
                icon = Icons.Outlined.WarningAmber,
                title = "Error al redactar",
                body = draftState.message,
                accentColor = MaterialTheme.colorScheme.error
            )
            is AsyncToolState.Success -> {
                val res = draftState.data
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(res.titulo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            GoldStatusBadge(label = res.modelUsed, color = StatusVerifiedColor)
                        }

                        if (res.datosFaltantes.isNotEmpty()) {
                            GoldNoticeBanner(
                                icon = Icons.Outlined.WarningAmber,
                                title = "Datos faltantes antes de presentar/firmar",
                                body = res.datosFaltantes.joinToString("\n• ", prefix = "• "),
                                accentColor = StatusPendingColor
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = res.borradorCompleto,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        if (res.decisionesProfesionales.isNotEmpty()) {
                            Text("DECISIONES DEL ABOGADO RESPONSABLE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            res.decisionesProfesionales.forEach { d -> Text("• $d", style = MaterialTheme.typography.bodySmall) }
                        }

                        if (res.baseNormativaCitada.isNotEmpty()) {
                            Text("NORMATIVA CITADA (VERIFICAR VIGENCIA)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            res.baseNormativaCitada.forEach { n -> Text("• $n", style = MaterialTheme.typography.bodySmall) }
                        }

                        Text(res.advertenciaRevision, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(res.borradorCompleto))
                                onFeedback("Borrador copiado al portapapeles.")
                            }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copiar")
                            }
                            TextButton(onClick = {
                                shareLegalText(context, res.titulo, res.borradorCompleto)
                            }) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Exportar")
                            }
                        }
                    }
                }
            }
        }
    }
}

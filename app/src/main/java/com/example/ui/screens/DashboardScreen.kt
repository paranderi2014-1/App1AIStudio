package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.LegalChunkEntity
import com.example.data.remote.AuditEventRecord
import com.example.data.remote.ConversationRecord
import com.example.data.remote.CorpusValidationRecord
import com.example.data.remote.CustomDocumentRecord
import com.example.data.remote.LegalCaseRecord
import com.example.data.remote.ProceduralDeadlineRecord
import com.example.data.remote.SavedCitationRecord
import com.example.ui.UiState
import com.example.ui.theme.StatusEstimatedColor
import com.example.ui.theme.StatusPendingColor
import com.example.ui.theme.StatusReviewRequiredColor
import com.example.ui.theme.StatusVerifiedColor

@Composable
fun DashboardScreen(
    userDisplayName: String,
    conversationsState: UiState<List<ConversationRecord>>,
    casesState: UiState<List<LegalCaseRecord>>,
    deadlinesState: UiState<List<ProceduralDeadlineRecord>>,
    savedCitationsState: UiState<List<SavedCitationRecord>>,
    customDocumentsState: UiState<List<CustomDocumentRecord>>,
    corpusReviewsState: UiState<List<CorpusValidationRecord>>,
    auditLogsState: UiState<List<AuditEventRecord>>,
    localChunks: List<LegalChunkEntity>,
    onNavigateToChat: (prefill: String?) -> Unit,
    onNavigateToWorkshop: (subTabIndex: Int) -> Unit,
    onNavigateToLibrary: (subTabIndex: Int) -> Unit,
    onNavigateToOperations: (subTabIndex: Int) -> Unit
) {
    val conversations = (conversationsState as? UiState.Success)?.data.orEmpty()
    val cases = (casesState as? UiState.Success)?.data.orEmpty()
    val deadlines = (deadlinesState as? UiState.Success)?.data.orEmpty()
    val citations = (savedCitationsState as? UiState.Success)?.data.orEmpty()
    val customDocs = (customDocumentsState as? UiState.Success)?.data.orEmpty()
    val reviews = (corpusReviewsState as? UiState.Success)?.data.orEmpty()
    val auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()

    val pendingDeadlines = deadlines.filter { it.estado == "PENDIENTE" }
    val highRiskCases = cases.filter { it.riesgoNivel == "ALTO" || it.riesgoNivel == "CRITICO" }
    val verifiedCorpusCount = localChunks.count { it.editorialStatus == "publicado" }
    val pendingReviewCount = localChunks.count { it.normativeStatus == "por_verificar" || it.editorialStatus != "publicado" }

    // Estimación transparente (siempre rotulada como Estimado en la UI)
    val estimatedMinutesSaved = (conversations.size * 18) + (customDocs.size * 25) + (pendingDeadlines.size * 12)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Panel Ejecutivo Jurídico",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = userDisplayName.ifBlank { "Estudio Jurídico · Paraguay" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        GoldStatusBadge(
                            label = "Sesión Google Verificada",
                            color = StatusVerifiedColor
                        )
                    }

                    Text(
                        text = "Supervisión centralizada de expedientes, vencimientos CPC/COJ, análisis documental IA y trazabilidad normativa del Paraguay.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // KPI reales medidos vs estimación explícita
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GoldMetricCard(
                    title = "Expedientes activos",
                    value = cases.size.toString(),
                    subtitle = "${highRiskCases.size} con riesgo alto/crítico",
                    badgeLabel = "Medido",
                    badgeColor = StatusVerifiedColor,
                    icon = Icons.Outlined.FolderCopy,
                    modifier = Modifier.weight(1f)
                )
                GoldMetricCard(
                    title = "Plazos pendientes",
                    value = pendingDeadlines.size.toString(),
                    subtitle = "${deadlines.size} cómputos guardados",
                    badgeLabel = if (pendingDeadlines.isNotEmpty()) "Atención" else "Al día",
                    badgeColor = if (pendingDeadlines.isNotEmpty()) StatusReviewRequiredColor else StatusVerifiedColor,
                    icon = Icons.Outlined.CalendarMonth,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GoldMetricCard(
                    title = "Corpus local / Citas",
                    value = "${localChunks.size} / ${citations.size}",
                    subtitle = "$verifiedCorpusCount validadas · $pendingReviewCount por revisar",
                    badgeLabel = if (pendingReviewCount > 0) "Por verificar" else "Verificado",
                    badgeColor = if (pendingReviewCount > 0) StatusPendingColor else StatusVerifiedColor,
                    icon = Icons.Outlined.MenuBook,
                    modifier = Modifier.weight(1f)
                )
                GoldMetricCard(
                    title = "Ahorro operativo est.",
                    value = "${estimatedMinutesSaved} min",
                    subtitle = "Basado en ${conversations.size} consultas y ${customDocs.size} docs",
                    badgeLabel = "Estimado",
                    badgeColor = StatusEstimatedColor,
                    icon = Icons.Outlined.Timer,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Alertas de riesgo y vencimientos
        if (pendingDeadlines.isNotEmpty() || highRiskCases.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, StatusReviewRequiredColor.copy(alpha = 0.55f)),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = StatusReviewRequiredColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Vencimientos y Riesgos Prioritarios",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            TextButton(onClick = { onNavigateToOperations(0) }) {
                                Text("Abrir Gestión")
                            }
                        }

                        pendingDeadlines.take(3).forEach { dl ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "${dl.titulo} · ${dl.fuero}",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = "Vence: ${dl.fechaVencimiento} · Gracia: ${dl.fechaGracia.ifBlank { "No aplica" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        highRiskCases.take(2).forEach { legalCase ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = legalCase.caratula,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${legalCase.fuero} · ${legalCase.siguientePaso.ifBlank { "Definir siguiente paso" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    GoldStatusBadge(
                                        label = "Riesgo ${legalCase.riesgoNivel}",
                                        color = StatusReviewRequiredColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Accesos rápidos a las capacidades profesionales
        item {
            Text(
                text = "Módulos Profesionales",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardActionTile(
                        icon = Icons.Outlined.Forum,
                        title = "Copiloto Jurídico IA",
                        subtitle = "6 modos + Dictamen JSON",
                        onClick = { onNavigateToChat(null) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dash_action_chat")
                    )
                    DashboardActionTile(
                        icon = Icons.Outlined.DocumentScanner,
                        title = "Analizador OCR",
                        subtitle = "PDF, imágenes y matriz",
                        onClick = { onNavigateToWorkshop(0) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dash_action_ocr")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardActionTile(
                        icon = Icons.Outlined.Create,
                        title = "Redacción e Informes",
                        subtitle = "Escritos, NDA y clientes",
                        onClick = { onNavigateToWorkshop(1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dash_action_draft")
                    )
                    DashboardActionTile(
                        icon = Icons.Outlined.Gavel,
                        title = "Estrategia y Plazos",
                        subtitle = "FODA y cálculo CPC/COJ",
                        onClick = { onNavigateToWorkshop(2) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dash_action_strategy")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardActionTile(
                        icon = Icons.Outlined.FactCheck,
                        title = "Biblioteca y Dossier",
                        subtitle = "Versiones y compuerta humana",
                        onClick = { onNavigateToLibrary(0) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dash_action_library")
                    )
                    DashboardActionTile(
                        icon = Icons.Outlined.Public,
                        title = "Fuentes y Sedes CSJ",
                        subtitle = "API Congreso y Mapa",
                        onClick = { onNavigateToOperations(1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dash_action_sources")
                    )
                }
            }
        }

        // Actividad reciente auditable
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trazabilidad Reciente (${reviews.size} validaciones)",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = { onNavigateToOperations(3) }) {
                    Text("Auditoría completa")
                }
            }
        }

        if (auditLogs.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Las acciones sobre consultas, expedientes, plazos y validaciones normativas se registran automáticamente en tu bitácora inmutable.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(auditLogs.take(4), key = { it.id }) { event ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${event.modulo} · ${event.accion}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = event.detalle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        GoldStatusBadge(
                            label = event.estado,
                            color = if (event.estado == "OK") StatusVerifiedColor else StatusReviewRequiredColor
                        )
                    }
                }
            }
        }

        item {
            GoldNoticeBanner(
                icon = Icons.Outlined.Shield,
                title = "Soporte jurídico asistido — Responsabilidad profesional",
                body = "Corporate Gold organiza y fundamenta información con trazabilidad documental, pero exige validación final en Gaceta Oficial/CSJ y nunca sustituye el patrocinio ni el criterio del abogado."
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DashboardActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

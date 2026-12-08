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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.catalog.OfficialLegalPortal
import com.example.data.catalog.ParaguayLegalCatalog
import com.example.data.remote.AuditEventRecord
import com.example.data.remote.CongressProbeResponse
import com.example.data.remote.LegalCaseRecord
import com.example.data.remote.ProceduralDeadlineRecord
import com.example.data.remote.SourceProbeResult
import com.example.ui.UiState
import com.example.ui.theme.StatusEstimatedColor
import com.example.ui.theme.StatusPendingColor
import com.example.ui.theme.StatusReviewRequiredColor
import com.example.ui.theme.StatusVerifiedColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperationsAndSecurityScreen(
    initialSubTab: Int,
    userDisplayName: String,
    casesState: UiState<List<LegalCaseRecord>>,
    deadlinesState: UiState<List<ProceduralDeadlineRecord>>,
    auditLogsState: UiState<List<AuditEventRecord>>,
    probeResults: Map<String, SourceProbeResult>,
    probingPortalId: String?,
    congressProbe: CongressProbeResponse?,
    isProbingCongress: Boolean,
    onCreateCase: (
        caratula: String,
        expedienteNro: String,
        fuero: String,
        juzgado: String,
        circunscripcion: String,
        riesgoNivel: String,
        involucraNinez: Boolean,
        resumen: String,
        siguientePaso: String
    ) -> Unit,
    onUpdateCaseStatus: (caseId: String, nuevoEstado: String, siguientePaso: String) -> Unit,
    onDeleteCase: (caseId: String) -> Unit,
    onMarkDeadlineStatus: (deadlineId: String, estado: String) -> Unit,
    onProbePortal: (OfficialLegalPortal) -> Unit,
    onProbeCongressApi: (String) -> Unit,
    onConsultPortalInChat: (String) -> Unit,
    onExportWorkspaceJson: () -> String,
    onFeedback: (String) -> Unit
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(initialSubTab.coerceIn(0, 3)) }
    LaunchedEffect(initialSubTab) {
        selectedSubTab = initialSubTab.coerceIn(0, 3)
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
                text = { Text("Expedientes") },
                modifier = Modifier.testTag("ops_tab_cases")
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                text = { Text("Fuentes") },
                modifier = Modifier.testTag("ops_tab_sources")
            )
            Tab(
                selected = selectedSubTab == 2,
                onClick = { selectedSubTab = 2 },
                text = { Text("Sedes") },
                modifier = Modifier.testTag("ops_tab_courts")
            )
            Tab(
                selected = selectedSubTab == 3,
                onClick = { selectedSubTab = 3 },
                text = { Text("Seguridad") },
                modifier = Modifier.testTag("ops_tab_security")
            )
        }

        when (selectedSubTab) {
            0 -> CasesAndDeadlinesTab(
                casesState = casesState,
                deadlinesState = deadlinesState,
                onCreateCase = onCreateCase,
                onUpdateCaseStatus = onUpdateCaseStatus,
                onDeleteCase = onDeleteCase,
                onMarkDeadlineStatus = onMarkDeadlineStatus
            )

            1 -> OfficialPortalsScreen(
                probeResults = probeResults,
                probingPortalId = probingPortalId,
                congressProbe = congressProbe,
                isProbingCongress = isProbingCongress,
                onProbePortal = onProbePortal,
                onProbeCongressApi = onProbeCongressApi,
                onConsultPortalInChat = onConsultPortalInChat
            )

            2 -> JudicialCourtsMapScreen()

            else -> SecurityAndAuditTab(
                userDisplayName = userDisplayName,
                auditLogsState = auditLogsState,
                onExportWorkspaceJson = onExportWorkspaceJson,
                onFeedback = onFeedback
            )
        }
    }
}

@Composable
private fun CasesAndDeadlinesTab(
    casesState: UiState<List<LegalCaseRecord>>,
    deadlinesState: UiState<List<ProceduralDeadlineRecord>>,
    onCreateCase: (
        caratula: String,
        expedienteNro: String,
        fuero: String,
        juzgado: String,
        circunscripcion: String,
        riesgoNivel: String,
        involucraNinez: Boolean,
        resumen: String,
        siguientePaso: String
    ) -> Unit,
    onUpdateCaseStatus: (caseId: String, nuevoEstado: String, siguientePaso: String) -> Unit,
    onDeleteCase: (caseId: String) -> Unit,
    onMarkDeadlineStatus: (deadlineId: String, estado: String) -> Unit
) {
    var showNewCaseDialog by remember { mutableStateOf(false) }

    val cases = (casesState as? UiState.Success)?.data.orEmpty()
    val deadlines = (deadlinesState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Expedientes Privados (${cases.size})", style = MaterialTheme.typography.titleMedium)
                Button(
                    onClick = { showNewCaseDialog = true },
                    modifier = Modifier.testTag("create_case_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Nuevo")
                }
            }
        }

        if (casesState is UiState.Loading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        } else if (cases.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.FolderCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Sin expedientes registrados.", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Crea tu primer expediente privado con control de riesgo y anonimización automática de menores (Art. 29 CNA).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(cases, key = { it.id }) { c ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GoldStatusBadge(label = "${c.fuero} · ${c.estado}", color = StatusEstimatedColor)
                            GoldStatusBadge(
                                label = "Riesgo ${c.riesgoNivel}",
                                color = if (c.riesgoNivel == "ALTO" || c.riesgoNivel == "CRITICO") StatusReviewRequiredColor else StatusVerifiedColor
                            )
                        }
                        Text(c.caratula, style = MaterialTheme.typography.titleSmall)
                        if (c.expedienteNro.isNotBlank() || c.juzgado.isNotBlank()) {
                            Text(
                                text = "N° ${c.expedienteNro.ifBlank { "S/N" }} · ${c.juzgado} (${c.circunscripcion})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (c.involucraNinez) {
                            GoldStatusBadge(label = "Reserva Art. 29 CNA / Ley 6083/18", color = StatusPendingColor)
                        }
                        if (c.resumen.isNotBlank()) {
                            Text(c.resumen, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (c.siguientePaso.isNotBlank()) {
                            Text("Siguiente paso: ${c.siguientePaso}", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (c.estado == "ACTIVO") {
                                TextButton(onClick = { onUpdateCaseStatus(c.id, "EN_TRAMITE", c.siguientePaso) }) {
                                    Text("Pasar a Trámite")
                                }
                            } else if (c.estado != "ARCHIVADO") {
                                TextButton(onClick = { onUpdateCaseStatus(c.id, "ARCHIVADO", "Concluido") }) {
                                    Text("Archivar")
                                }
                            }
                            TextButton(onClick = { onDeleteCase(c.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Vencimientos y Plazos Guardados (${deadlines.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (deadlines.isEmpty()) {
            item {
                Text(
                    text = "Calcula un plazo en Taller IA > Plazos y FODA y guárdalo para seguirlo aquí.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(deadlines, key = { it.id }) { dl ->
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
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GoldStatusBadge(
                                    label = dl.estado,
                                    color = if (dl.estado == "CUMPLIDO") StatusVerifiedColor else StatusReviewRequiredColor
                                )
                                Text(dl.fuero, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(dl.titulo, style = MaterialTheme.typography.titleSmall)
                            Text("Vence: ${dl.fechaVencimiento} · Gracia 09:00: ${dl.fechaGracia.ifBlank { "N/A" }}", style = MaterialTheme.typography.bodySmall)
                            Text(dl.fundamentoLegal, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (dl.estado != "CUMPLIDO") {
                            TextButton(onClick = { onMarkDeadlineStatus(dl.id, "CUMPLIDO") }) {
                                Icon(Icons.Outlined.CheckCircleOutline, contentDescription = "Marcar cumplido", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewCaseDialog) {
        NewLegalCaseDialog(
            onDismiss = { showNewCaseDialog = false },
            onConfirm = { car, nro, fuero, juz, circ, riesgo, ninez, res, paso ->
                showNewCaseDialog = false
                onCreateCase(car, nro, fuero, juz, circ, riesgo, ninez, res, paso)
            }
        )
    }
}

@Composable
private fun NewLegalCaseDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String, String, Boolean, String, String) -> Unit
) {
    var caratula by remember { mutableStateOf("") }
    var expedienteNro by remember { mutableStateOf("") }
    var fuero by remember { mutableStateOf("Civil y Comercial") }
    var juzgado by remember { mutableStateOf("") }
    var riesgo by remember { mutableStateOf("MEDIO") }
    var ninez by remember { mutableStateOf(false) }
    var resumen by remember { mutableStateOf("") }
    var paso by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Expediente Privado") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = caratula, onValueChange = { caratula = it }, label = { Text("Carátula") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = expedienteNro, onValueChange = { expedienteNro = it }, label = { Text("N° de Expediente / Año") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = juzgado, onValueChange = { juzgado = it }, label = { Text("Juzgado / Tribunal y Turno") }, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ParaguayLegalCatalog.fueros.filter { it != "Todos" }.forEach { f ->
                        FilterChip(selected = fuero == f, onClick = { fuero = f }, label = { Text(f) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("BAJO", "MEDIO", "ALTO", "CRITICO").forEach { r ->
                        FilterChip(selected = riesgo == r, onClick = { riesgo = r }, label = { Text(r) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = ninez, onCheckedChange = { ninez = it })
                    Text("Involucra Niñez/Adolescencia (anonimizar Art. 29)", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(value = resumen, onValueChange = { resumen = it }, label = { Text("Síntesis del asunto") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = paso, onValueChange = { paso = it }, label = { Text("Próxima actuación / control") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(caratula, expedienteNro, fuero, juzgado, "1ª Circunscripción — Capital", riesgo, ninez, resumen, paso) },
                enabled = caratula.isNotBlank()
            ) { Text("Crear") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun SecurityAndAuditTab(
    userDisplayName: String,
    auditLogsState: UiState<List<AuditEventRecord>>,
    onExportWorkspaceJson: () -> String,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val logs = (auditLogsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GoldNoticeBanner(
                icon = Icons.Outlined.Security,
                title = "Arquitectura Zero-Trust y Cumplimiento Paraguay",
                body = "Autenticación con Google (CredentialManager), App Check activo, aislamiento por UID en Firestore (users/{uid}/...), hashing SHA-256 documental y anonimización preventiva (Art. 29 CNA / Ley 6083/18 y Ley 7593/2025).\n\nNota transparente de infraestructura: La exigencia de MFA global se habilita en la consola de Firebase Auth; las alertas automáticas en segundo plano sin abrir la app requieren Cloud Functions + FCM del lado servidor.",
                accentColor = StatusVerifiedColor
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Portabilidad y Respaldo de Datos", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Exporta un respaldo JSON íntegro con resumen de tus expedientes, plazos, citas y validaciones firmado con SHA-256.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val json = onExportWorkspaceJson()
                                shareLegalText(context, "Respaldo Corporate Gold ($userDisplayName)", json)
                            },
                            modifier = Modifier.weight(1f).testTag("export_workspace_button")
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Exportar JSON")
                        }
                        OutlinedButton(
                            onClick = {
                                val json = onExportWorkspaceJson()
                                clipboard.setText(AnnotatedString(json))
                                onFeedback("Respaldo JSON copiado al portapapeles.")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Copiar JSON")
                        }
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("Bitácora Inmutable de Auditoría (${logs.size})", style = MaterialTheme.typography.titleMedium)
            }
        }

        if (logs.isEmpty()) {
            item {
                Text(
                    text = "Aún no hay eventos registrados en tu sesión actual.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(logs, key = { it.id }) { ev ->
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
                            Text("${ev.modulo} · ${ev.accion}", style = MaterialTheme.typography.labelLarge)
                            Text(ev.detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        GoldStatusBadge(
                            label = ev.estado,
                            color = if (ev.estado == "OK") StatusVerifiedColor else StatusReviewRequiredColor
                        )
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhoneAndroid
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.catalog.OfficialLegalPortal
import com.example.data.catalog.ParaguayLegalCatalog
import com.example.data.legal.SimpleDate
import com.example.data.notifications.LegalAlertCategory
import com.example.data.notifications.NotificationHelper
import com.example.data.remote.AuditEventRecord
import com.example.data.remote.CongressProbeResponse
import com.example.data.remote.EnrolledMfaFactorUi
import com.example.data.remote.FirebaseMfaManager
import com.example.data.remote.LegalCaseRecord
import com.example.data.remote.ProceduralDeadlineRecord
import com.example.data.remote.ScheduledNotificationRecord
import com.example.data.remote.SourceProbeResult
import com.example.ui.UiState
import com.example.ui.theme.StatusEstimatedColor
import com.example.ui.theme.StatusPendingColor
import com.example.ui.theme.StatusReviewRequiredColor
import com.example.ui.theme.StatusVerifiedColor
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperationsAndSecurityScreen(
    initialSubTab: Int,
    userDisplayName: String,
    casesState: UiState<List<LegalCaseRecord>>,
    deadlinesState: UiState<List<ProceduralDeadlineRecord>>,
    auditLogsState: UiState<List<AuditEventRecord>>,
    scheduledNotificationsState: UiState<List<ScheduledNotificationRecord>>,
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
    onSyncFcmToken: (showFeedback: Boolean) -> Unit,
    onScheduleNotification: (LegalAlertCategory, String, String, String) -> Unit,
    onCancelNotification: (String) -> Unit,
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
                scheduledNotificationsState = scheduledNotificationsState,
                onSyncFcmToken = onSyncFcmToken,
                onScheduleNotification = onScheduleNotification,
                onCancelNotification = onCancelNotification,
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
    scheduledNotificationsState: UiState<List<ScheduledNotificationRecord>>,
    onSyncFcmToken: (showFeedback: Boolean) -> Unit,
    onScheduleNotification: (LegalAlertCategory, String, String, String) -> Unit,
    onCancelNotification: (String) -> Unit,
    onExportWorkspaceJson: () -> String,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val logs = (auditLogsState as? UiState.Success)?.data.orEmpty()
    val scheduledNotifs = (scheduledNotificationsState as? UiState.Success)?.data.orEmpty()

    // MFA SMS State
    var enrolledFactors by remember { mutableStateOf<List<EnrolledMfaFactorUi>>(FirebaseMfaManager.getEnrolledFactors()) }
    var mfaPhoneInput by rememberSaveable { mutableStateOf("+595") }
    var mfaLabelInput by rememberSaveable { mutableStateOf("Teléfono Estudio") }
    var mfaVerificationId by remember { mutableStateOf<String?>(null) }
    var mfaOtpInput by rememberSaveable { mutableStateOf("") }
    var mfaBusy by remember { mutableStateOf(false) }
    var mfaNeedsReauth by remember { mutableStateOf(false) }
    var mfaNotice by remember { mutableStateOf<String?>(null) }

    // FCM & Notifications State
    var notificationsGranted by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    var cachedFcmToken by remember { mutableStateOf(NotificationHelper.getCachedFcmToken(context)) }
    val installDeviceId = remember { NotificationHelper.getOrCreateInstallDeviceId(context) }
    var alertCategoryName by rememberSaveable { mutableStateOf(LegalAlertCategory.AUDIENCIA.name) }
    var alertTitle by rememberSaveable { mutableStateOf("") }
    var alertBody by rememberSaveable { mutableStateOf("") }
    var alertDateTimeIso by rememberSaveable {
        mutableStateOf("${SimpleDate.today().plusDays(1).formatIso()}T08:30")
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted || NotificationHelper.hasNotificationPermission(context)
        onSyncFcmToken(true)
        cachedFcmToken = NotificationHelper.getCachedFcmToken(context)
        if (!granted) {
            onFeedback("Permiso de notificaciones denegado en Android. Puedes habilitarlo en Ajustes > Aplicaciones.")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GoldNoticeBanner(
                icon = Icons.Outlined.Security,
                title = "Arquitectura Zero-Trust y Cumplimiento Paraguay",
                body = "Autenticación con Google (CredentialManager), soporte de segundo factor SMS MFA, App Check activo, aislamiento por UID en Firestore (users/{uid}/...), hashing SHA-256 documental y anonimización preventiva (Art. 29 CNA / Ley 6083/18 y Ley 7593/2025).",
                accentColor = StatusVerifiedColor
            )
        }

        // Tarjeta MFA SMS
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mfa_security_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("Autenticación Multifactor (MFA SMS)", style = MaterialTheme.typography.titleMedium)
                        }
                        GoldStatusBadge(
                            label = if (enrolledFactors.isNotEmpty()) "${enrolledFactors.size} activo(s)" else "Opcional / Inactivo",
                            color = if (enrolledFactors.isNotEmpty()) StatusVerifiedColor else StatusEstimatedColor
                        )
                    }

                    Text(
                        text = "Vincula un número paraguayo (+595...) o internacional en formato E.164 como segundo factor sobre Google Sign-In. Requiere Identity Platform y SMS (+595) habilitados en Firebase Console.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    enrolledFactors.forEach { factor ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(factor.displayName, style = MaterialTheme.typography.labelLarge)
                                    Text(factor.phoneNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                                TextButton(
                                    onClick = {
                                        mfaBusy = true
                                        scope.launch {
                                            val res = FirebaseMfaManager.unenrollFactor(factor.uid)
                                            mfaBusy = false
                                            res.onSuccess {
                                                enrolledFactors = FirebaseMfaManager.getEnrolledFactors()
                                                mfaNotice = "Segundo factor desvinculado."
                                            }.onFailure { err ->
                                                if (err.cause is FirebaseAuthRecentLoginRequiredException || err.localizedMessage?.contains("reautentic", true) == true) {
                                                    mfaNeedsReauth = true
                                                }
                                                mfaNotice = err.localizedMessage
                                            }
                                        }
                                    },
                                    enabled = !mfaBusy
                                ) {
                                    Text("Desvincular")
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = mfaPhoneInput,
                        onValueChange = { mfaPhoneInput = it },
                        label = { Text("Número SMS E.164 (ej: +595981123456)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mfa_phone_input")
                    )

                    OutlinedTextField(
                        value = mfaLabelInput,
                        onValueChange = { mfaLabelInput = it },
                        label = { Text("Etiqueta del dispositivo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!mfaNotice.isNullOrBlank()) {
                        Text(
                            text = mfaNotice.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (mfaNotice.orEmpty().contains("habilita", true) || mfaNotice.orEmpty().contains("error", true) || mfaNotice.orEmpty().contains("inválid", true)) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val activity = context as? Activity
                                if (activity == null) {
                                    mfaNotice = "Se requiere una Activity activa para enviar el código SMS."
                                    return@Button
                                }
                                mfaBusy = true
                                mfaNotice = null
                                mfaNeedsReauth = false
                                FirebaseMfaManager.sendEnrollmentSmsCode(
                                    activity = activity,
                                    phoneE164 = mfaPhoneInput,
                                    credentialManager = credentialManager,
                                    onResult = { result ->
                                        result.onSuccess { dispatch ->
                                            if (dispatch.autoCredential != null) {
                                                scope.launch {
                                                    val done = FirebaseMfaManager.completeEnrollment(
                                                        verificationId = null,
                                                        smsCode = null,
                                                        autoCredential = dispatch.autoCredential,
                                                        displayName = mfaLabelInput
                                                    )
                                                    mfaBusy = false
                                                    done.onSuccess {
                                                        enrolledFactors = FirebaseMfaManager.getEnrolledFactors()
                                                        mfaVerificationId = null
                                                        mfaOtpInput = ""
                                                        mfaNotice = "MFA SMS verificado y activado en tu cuenta."
                                                    }.onFailure { err ->
                                                        if (err.cause is FirebaseAuthRecentLoginRequiredException || err.localizedMessage?.contains("reautentic", true) == true) {
                                                            mfaNeedsReauth = true
                                                        }
                                                        mfaNotice = err.localizedMessage
                                                    }
                                                }
                                            } else {
                                                mfaBusy = false
                                                mfaVerificationId = dispatch.verificationId
                                                mfaNotice = "Código SMS enviado. Ingresa los 6 dígitos para confirmar el enrolamiento."
                                            }
                                        }.onFailure { err ->
                                            mfaBusy = false
                                            if (err.cause is FirebaseAuthRecentLoginRequiredException || err.localizedMessage?.contains("reautentic", true) == true) {
                                                mfaNeedsReauth = true
                                            }
                                            mfaNotice = err.localizedMessage
                                        }
                                    }
                                )
                            },
                            enabled = !mfaBusy,
                            modifier = Modifier.weight(1f).testTag("mfa_send_sms_button")
                        ) {
                            Text(if (mfaBusy) "Enviando…" else "Enviar código SMS")
                        }

                        if (mfaNeedsReauth) {
                            OutlinedButton(
                                onClick = {
                                    val activity = context as? Activity ?: return@OutlinedButton
                                    mfaBusy = true
                                    scope.launch {
                                        val res = FirebaseMfaManager.reauthenticateWithGoogle(activity, credentialManager)
                                        mfaBusy = false
                                        res.onSuccess {
                                            mfaNeedsReauth = false
                                            mfaNotice = "Sesión Google reautenticada. Ahora vuelve a pulsar 'Enviar código SMS'."
                                        }.onFailure { err ->
                                            mfaNotice = err.localizedMessage
                                        }
                                    }
                                },
                                enabled = !mfaBusy,
                                modifier = Modifier.testTag("mfa_reauth_button")
                            ) {
                                Text("Reautenticar")
                            }
                        }
                    }

                    if (mfaVerificationId != null) {
                        OutlinedTextField(
                            value = mfaOtpInput,
                            onValueChange = { if (it.length <= 8) mfaOtpInput = it },
                            label = { Text("Código SMS recibido") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mfa_otp_input")
                        )
                        Button(
                            onClick = {
                                mfaBusy = true
                                scope.launch {
                                    val done = FirebaseMfaManager.completeEnrollment(
                                        verificationId = mfaVerificationId,
                                        smsCode = mfaOtpInput,
                                        autoCredential = null,
                                        displayName = mfaLabelInput
                                    )
                                    mfaBusy = false
                                    done.onSuccess {
                                        enrolledFactors = FirebaseMfaManager.getEnrolledFactors()
                                        mfaVerificationId = null
                                        mfaOtpInput = ""
                                        mfaNotice = "Segundo factor SMS activado correctamente."
                                    }.onFailure { err ->
                                        mfaNotice = err.localizedMessage
                                    }
                                }
                            },
                            enabled = !mfaBusy && mfaOtpInput.trim().length >= 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mfa_verify_enroll_button")
                        ) {
                            Text("Confirmar MFA SMS")
                        }
                    }
                }
            }
        }

        // Tarjeta Notificaciones FCM y Alertas Procesales
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fcm_notifications_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("Notificaciones FCM y Alertas", style = MaterialTheme.typography.titleMedium)
                        }
                        GoldStatusBadge(
                            label = if (notificationsGranted) "Permiso concedido" else "Permiso pendiente",
                            color = if (notificationsGranted) StatusVerifiedColor else StatusPendingColor
                        )
                    }

                    Text(
                        text = "Dispositivo: $installDeviceId · Token FCM: ${cachedFcmToken?.let { "${it.take(12)}…" } ?: "sin sincronizar"}.\nLas alertas programadas aquí y al guardar plazos procesales usan clave anti-duplicados para despacho seguro vía Cloud Functions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    notificationsGranted = NotificationHelper.hasNotificationPermission(context)
                                    onSyncFcmToken(true)
                                    cachedFcmToken = NotificationHelper.getCachedFcmToken(context)
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("fcm_permission_sync_button")
                        ) {
                            Text(if (notificationsGranted) "Sincronizar token FCM" else "Activar permisos y FCM")
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LegalAlertCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = alertCategoryName == cat.name,
                                onClick = { alertCategoryName = cat.name },
                                label = { Text(cat.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = alertTitle,
                        onValueChange = { alertTitle = it },
                        label = { Text("Título de audiencia / tarea / alerta") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("alert_title_input")
                    )
                    OutlinedTextField(
                        value = alertBody,
                        onValueChange = { alertBody = it },
                        label = { Text("Detalle o juzgado (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = alertDateTimeIso,
                        onValueChange = { alertDateTimeIso = it },
                        label = { Text("Fecha/hora Paraguay (AAAA-MM-DDTHH:MM)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("alert_datetime_input")
                    )

                    OutlinedButton(
                        onClick = {
                            onScheduleNotification(
                                LegalAlertCategory.safeFrom(alertCategoryName),
                                alertTitle,
                                alertBody,
                                alertDateTimeIso
                            )
                            alertTitle = ""
                            alertBody = ""
                        },
                        enabled = alertTitle.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("schedule_notification_button")
                    ) {
                        Text("Programar alerta procesal con anti-duplicados")
                    }

                    if (scheduledNotifs.isNotEmpty()) {
                        Text(
                            text = "Alertas programadas (${scheduledNotifs.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        scheduledNotifs.take(8).forEach { notif ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("${notif.category} · ${notif.status}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(notif.title, style = MaterialTheme.typography.labelLarge)
                                        Text("${notif.scheduledAtIso} (Asunción)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (notif.status == "PROGRAMADA") {
                                        TextButton(onClick = { onCancelNotification(notif.id) }) {
                                            Text("Cancelar")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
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

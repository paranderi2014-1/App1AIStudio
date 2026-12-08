package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ai.ProceduralStrategyResult
import com.example.data.catalog.ParaguayLegalCatalog
import com.example.data.legal.DayTraceStatus
import com.example.data.legal.DeadlineCalculationOutcome
import com.example.data.legal.FueroProcesal
import com.example.data.legal.ModalidadNotificacion
import com.example.data.legal.SimpleDate
import com.example.ui.AsyncToolState
import com.example.ui.theme.StatusEstimatedColor
import com.example.ui.theme.StatusPendingColor
import com.example.ui.theme.StatusReviewRequiredColor
import com.example.ui.theme.StatusVerifiedColor

@Composable
fun StrategyAndDeadlinesPanel(
    deadlineOutcome: DeadlineCalculationOutcome?,
    strategyState: AsyncToolState<ProceduralStrategyResult>,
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
    onGenerateStrategy: (fuero: String, facts: String, claims: String, evidence: String) -> Unit
) {
    val context = LocalContext.current
    var showStrategySection by rememberSaveable { mutableStateOf(false) }

    // Estados de Calculadora CPC/COJ
    var selectedFueroProc by remember { mutableStateOf(FueroProcesal.CIVIL_COMERCIAL) }
    var fueroMenu by remember { mutableStateOf(false) }
    var selectedModalidad by remember { mutableStateOf(ModalidadNotificacion.CEDULA_O_ELECTRONICA) }
    var modalidadMenu by remember { mutableStateOf(false) }
    var tipoPlazo by rememberSaveable { mutableStateOf("Contestación de demanda ordinaria") }
    var diasInput by rememberSaveable { mutableStateOf("18") }
    var notifDateInput by rememberSaveable { mutableStateOf(SimpleDate.today().formatIso()) }
    var diasCorridosPenal by rememberSaveable { mutableStateOf(false) }
    var feriaHabilitada by rememberSaveable { mutableStateOf(false) }
    var aplicarDistancia by rememberSaveable { mutableStateOf(false) }
    var kmInput by rememberSaveable { mutableStateOf("") }
    var showTrace by rememberSaveable { mutableStateOf(false) }

    // Estados de Estrategia Procesal
    var stratFuero by rememberSaveable { mutableStateOf("Civil y Comercial") }
    var stratFacts by rememberSaveable { mutableStateOf("") }
    var stratClaims by rememberSaveable { mutableStateOf("") }
    var stratEvidence by rememberSaveable { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !showStrategySection,
                onClick = { showStrategySection = false },
                label = { Text("Calculadora Plazos CPC/COJ") },
                modifier = Modifier.testTag("toggle_deadline_calc")
            )
            FilterChip(
                selected = showStrategySection,
                onClick = { showStrategySection = true },
                label = { Text("Estrategia FODA") },
                modifier = Modifier.testTag("toggle_strategy_foda")
            )
        }

        if (!showStrategySection) {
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
                        Text("Cómputo de Plazos Procesales", style = MaterialTheme.typography.titleMedium)
                        GoldStatusBadge(label = "Motor Determinístico", color = StatusVerifiedColor)
                    }

                    Text(
                        text = selectedFueroProc.notaRegimen,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { fueroMenu = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(selectedFueroProc.label, maxLines = 1)
                            }
                            DropdownMenu(expanded = fueroMenu, onDismissRequest = { fueroMenu = false }) {
                                FueroProcesal.entries.forEach { f ->
                                    DropdownMenuItem(
                                        text = { Text(f.label) },
                                        onClick = {
                                            selectedFueroProc = f
                                            fueroMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { modalidadMenu = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Notif.: ${selectedModalidad.name.take(10)}", maxLines = 1)
                            }
                            DropdownMenu(expanded = modalidadMenu, onDismissRequest = { modalidadMenu = false }) {
                                ModalidadNotificacion.entries.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(m.label) },
                                        onClick = {
                                            selectedModalidad = m
                                            modalidadMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = tipoPlazo,
                        onValueChange = { tipoPlazo = it },
                        label = { Text("Tipo de plazo (ej: Apelación 5 días / Demanda 18 días)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = diasInput,
                            onValueChange = { diasInput = it },
                            label = { Text("Días") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.35f)
                                .testTag("deadline_days_input")
                        )
                        OutlinedTextField(
                            value = notifDateInput,
                            onValueChange = { notifDateInput = it },
                            label = { Text("Notificación (AAAA-MM-DD o DD/MM/AAAA)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.65f)
                                .testTag("deadline_date_input")
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = feriaHabilitada, onCheckedChange = { feriaHabilitada = it })
                        Text("Feria judicial de enero habilitada (COJ Art. 363)", style = MaterialTheme.typography.bodySmall)
                    }

                    if (selectedFueroProc == FueroProcesal.PENAL) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = diasCorridosPenal, onCheckedChange = { diasCorridosPenal = it })
                            Text("Computar días corridos (etapa penal)", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = aplicarDistancia, onCheckedChange = { aplicarDistancia = it })
                        Text("Ampliación por distancia (Art. 149 CPC)", style = MaterialTheme.typography.bodySmall)
                    }
                    if (aplicarDistancia) {
                        OutlinedTextField(
                            value = kmInput,
                            onValueChange = { kmInput = it },
                            label = { Text("Distancia en km desde la sede") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        onClick = {
                            onCalculateDeadline(
                                selectedFueroProc,
                                tipoPlazo,
                                diasInput,
                                notifDateInput,
                                selectedModalidad,
                                diasCorridosPenal,
                                feriaHabilitada,
                                aplicarDistancia,
                                kmInput
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calculate_deadline_button")
                    ) {
                        Icon(Icons.Outlined.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Calcular Vencimiento y Gracia")
                    }
                }
            }

            when (deadlineOutcome) {
                null -> Unit
                is DeadlineCalculationOutcome.IncompleteInput -> {
                    GoldNoticeBanner(
                        icon = Icons.Outlined.WarningAmber,
                        title = "Faltan datos para calcular el plazo",
                        body = deadlineOutcome.missingFields.joinToString("\n• ", prefix = "• "),
                        accentColor = StatusReviewRequiredColor
                    )
                }
                is DeadlineCalculationOutcome.Computed -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("deadline_result_card")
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
                                Text(deadlineOutcome.tipoPlazo, style = MaterialTheme.typography.titleMedium)
                                GoldStatusBadge(label = "Cómputo Auditado", color = StatusVerifiedColor)
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Inicio de cómputo: ${deadlineOutcome.fechaInicioComputo.formatPy()}", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "Vencimiento ordinario: ${deadlineOutcome.fechaVencimientoOrdinario.formatPy()}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Plazo de gracia (Art. 150 CPC): ${deadlineOutcome.fechaPlazoGracia?.formatPy() ?: "No aplica"} — ${deadlineOutcome.horaLimiteGracia ?: "Régimen especial"}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "Base: ${deadlineOutcome.diasBase} d · Distancia: +${deadlineOutcome.diasAmpliacionDistancia} d · Inhábiles excluidos: ${deadlineOutcome.diasExcluidos} d",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text("FUNDAMENTO LEGAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            deadlineOutcome.fundamentosLegales.forEach { f ->
                                Text("• $f", style = MaterialTheme.typography.bodySmall)
                            }

                            TextButton(onClick = { showTrace = !showTrace }) {
                                Text(if (showTrace) "Ocultar trazabilidad día por día" else "Ver trazabilidad día por día (${deadlineOutcome.trace.size} registros)")
                                Icon(
                                    imageVector = if (showTrace) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null
                                )
                            }

                            AnimatedVisibility(visible = showTrace) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    deadlineOutcome.trace.forEach { step ->
                                        val color = when (step.status) {
                                            DayTraceStatus.VENCIMIENTO, DayTraceStatus.PLAZO_GRACIA -> StatusVerifiedColor
                                            DayTraceStatus.FERIA_JUDICIAL, DayTraceStatus.FERIADO -> StatusReviewRequiredColor
                                            DayTraceStatus.NOTIFICACION -> StatusPendingColor
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${step.date.formatPy()} — ${step.detail}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = color,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            GoldNoticeBanner(
                                icon = Icons.Outlined.WarningAmber,
                                title = "Control del abogado responsable",
                                body = deadlineOutcome.advertenciaProfesional,
                                accentColor = StatusPendingColor
                            )

                            Button(
                                onClick = {
                                    onSaveDeadlineToCases(
                                        deadlineOutcome.tipoPlazo,
                                        deadlineOutcome.fuero.label,
                                        deadlineOutcome.tipoPlazo,
                                        deadlineOutcome.fechaNotificacion.formatPy(),
                                        deadlineOutcome.fechaVencimientoOrdinario.formatPy(),
                                        deadlineOutcome.fechaPlazoGracia?.formatPy().orEmpty(),
                                        deadlineOutcome.fundamentosLegales.firstOrNull().orEmpty()
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_deadline_button")
                            ) {
                                Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Guardar Vencimiento en Gestión")
                            }
                        }
                    }
                }
            }
        } else {
            // Subsección B: Estrategia Procesal FODA y Escenarios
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
                        Text("Estrategia Procesal y Escenarios", style = MaterialTheme.typography.titleMedium)
                        GoldStatusBadge(label = "FODA Cualitativo", color = StatusEstimatedColor)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ParaguayLegalCatalog.fueros.filter { it != "Todos" }.forEach { f ->
                            FilterChip(
                                selected = stratFuero == f,
                                onClick = { stratFuero = f },
                                label = { Text(f) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = stratFacts,
                        onValueChange = { stratFacts = it },
                        label = { Text("Hechos principales del litigio o contingencia") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = stratClaims,
                        onValueChange = { stratClaims = it },
                        label = { Text("Pretensión jurídica o línea de defensa") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = stratEvidence,
                        onValueChange = { stratEvidence = it },
                        label = { Text("Prueba disponible (documentos, testigos, pericias)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { onGenerateStrategy(stratFuero, stratFacts, stratClaims, stratEvidence) },
                        enabled = stratFacts.isNotBlank() && stratClaims.isNotBlank() && strategyState !is AsyncToolState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generate_strategy_button")
                    ) {
                        Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Modelar Matriz FODA y Escenarios")
                    }
                }
            }

            when (strategyState) {
                AsyncToolState.Idle -> Unit
                AsyncToolState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                is AsyncToolState.Error -> GoldNoticeBanner(
                    icon = Icons.Outlined.WarningAmber,
                    title = "Error en análisis estratégico",
                    body = strategyState.message,
                    accentColor = MaterialTheme.colorScheme.error
                )
                is AsyncToolState.Success -> {
                    val s = strategyState.data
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
                                Text("Diagnóstico Estratégico", style = MaterialTheme.typography.titleMedium)
                                GoldStatusBadge(label = s.modelUsed, color = StatusVerifiedColor)
                            }
                            Text(s.diagnosticoInicial, style = MaterialTheme.typography.bodySmall)
                            Text("Competencia y legitimación: ${s.competenciaYLegitimacion}", style = MaterialTheme.typography.bodySmall)
                            StrategyBulletGroup("Fortalezas", s.fodaFortalezas)
                            StrategyBulletGroup("Debilidades", s.fodaDebilidades)
                            StrategyBulletGroup("Oportunidades", s.fodaOportunidades)
                            StrategyBulletGroup("Amenazas y Riesgos", s.fodaAmenazas + s.riesgosProcesales)
                            StrategyBulletGroup("Prueba Faltante a Producir", s.pruebaFaltante)

                            Text("ESCENARIOS (SIN PROBABILIDADES INVENTADAS)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            s.escenarios.forEach { esc ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(esc.nombre, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(esc.descripcion, style = MaterialTheme.typography.bodySmall)
                                        Text("Supuestos: ${esc.supuestosClave}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }

                            StrategyBulletGroup("Hoja de Ruta Recomendada", s.hojaDeRuta)
                            GoldNoticeBanner(
                                icon = Icons.Outlined.WarningAmber,
                                title = "Alcance estratégico",
                                body = s.advertenciaProfesional,
                                accentColor = StatusPendingColor
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = {
                                    val txt = buildString {
                                        appendLine("ESTRATEGIA PROCESAL CORPORATE GOLD ($stratFuero)")
                                        appendLine(s.diagnosticoInicial)
                                        appendLine("\nESCENARIOS:")
                                        s.escenarios.forEach { appendLine("- ${it.nombre}: ${it.descripcion} (Supuestos: ${it.supuestosClave})") }
                                    }
                                    shareLegalText(context, "Estrategia Procesal — $stratFuero", txt)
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
}

@Composable
private fun StrategyBulletGroup(title: String, items: List<String>) {
    val clean = items.filter { it.isNotBlank() }
    if (clean.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        clean.forEach { item -> Text("• $item", style = MaterialTheme.typography.bodySmall) }
    }
}

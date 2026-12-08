package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.ai.DocumentAnalysisResult
import com.example.ui.AsyncToolState
import com.example.ui.LoadedDocumentPayload
import com.example.ui.theme.StatusEstimatedColor
import com.example.ui.theme.StatusReviewRequiredColor
import com.example.ui.theme.StatusVerifiedColor

@Composable
fun DocumentAnalyzerPanel(
    loadedDocument: LoadedDocumentPayload?,
    analysisState: AsyncToolState<DocumentAnalysisResult>,
    questionState: AsyncToolState<Pair<String, String>>,
    onAnalyzeDocument: (title: String, rawText: String, inlineBytes: ByteArray?, mimeType: String?, anonymize: Boolean) -> Unit,
    onAskDocument: (String) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var docTitle by rememberSaveable { mutableStateOf("") }
    var docText by rememberSaveable { mutableStateOf("") }
    var anonymizePii by rememberSaveable { mutableStateOf(true) }
    var docQuestion by rememberSaveable { mutableStateOf("") }
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingMime by remember { mutableStateOf<String?>(null) }
    var pendingFileLabel by rememberSaveable { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null || bytes.isEmpty()) {
                    onFeedback("El archivo seleccionado está vacío.")
                    return@rememberLauncherForActivityResult
                }
                if (bytes.size > 18 * 1024 * 1024) {
                    onFeedback("Archivo demasiado grande (>18 MB). Reduce la resolución o divide el PDF.")
                    return@rememberLauncherForActivityResult
                }
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Documento adjunto"
                docTitle = fileName
                pendingFileLabel = "$fileName (${bytes.size / 1024} KB · $mime)"
                if (mime.startsWith("text/") || mime == "application/json" || fileName.endsWith(".txt", true)) {
                    docText = bytes.toString(Charsets.UTF_8)
                    pendingBytes = null
                    pendingMime = null
                } else {
                    pendingBytes = bytes
                    pendingMime = mime
                    onFeedback("Archivo binario/PDF cargado para análisis OCR multimodal con Gemini.")
                }
            } catch (e: Exception) {
                onFeedback("Error al abrir archivo: ${e.localizedMessage ?: "desconocido"}")
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null || bytes.isEmpty()) {
                    onFeedback("No se pudo leer la imagen seleccionada.")
                    return@rememberLauncherForActivityResult
                }
                if (bytes.size > 18 * 1024 * 1024) {
                    onFeedback("Imagen superior a 18 MB; selecciona una copia más liviana.")
                    return@rememberLauncherForActivityResult
                }
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Foja escaneada"
                docTitle = fileName
                pendingBytes = bytes
                pendingMime = mime
                pendingFileLabel = "$fileName (${bytes.size / 1024} KB · Imagen OCR)"
                onFeedback("Imagen cargada lista para extracción OCR y análisis jurídico.")
            } catch (e: Exception) {
                onFeedback("Error al leer imagen: ${e.localizedMessage ?: "desconocido"}")
            }
        }
    }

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
                    Text(
                        text = "Analizador de Expedientes y OCR",
                        style = MaterialTheme.typography.titleMedium
                    )
                    GoldStatusBadge(label = "Multimodal + SHA-256", color = StatusEstimatedColor)
                }

                Text(
                    text = "Carga resoluciones, contratos, actas, PDF o fotografías de fojas. Se extraen partes, plazos, contradicciones, cronología y matriz hechos-pruebas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            filePicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "text/markdown",
                                    "text/csv",
                                    "application/json"
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("analyzer_pick_doc_button")
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PDF / TXT")
                    }

                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("analyzer_pick_image_button")
                    ) {
                        Icon(Icons.Outlined.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Imagen OCR")
                    }
                }

                if (pendingFileLabel != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Archivo: $pendingFileLabel",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                pendingBytes = null
                                pendingMime = null
                                pendingFileLabel = null
                            }) {
                                Text("Quitar")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = docTitle,
                    onValueChange = { docTitle = it },
                    label = { Text("Carátula o referencia del documento") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = docText,
                    onValueChange = { docText = it },
                    label = { Text("Texto pegado u observaciones previas (opcional si subes PDF/imagen)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analyzer_text_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = anonymizePii,
                        onCheckedChange = { anonymizePii = it }
                    )
                    Text(
                        text = "Anonimizar C.I., RUC, teléfonos y menores (Art. 29 CNA / Ley 6083/18)",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = {
                        onAnalyzeDocument(
                            docTitle.ifBlank { "Expediente Jurídico" },
                            docText,
                            pendingBytes,
                            pendingMime,
                            anonymizePii
                        )
                    },
                    enabled = (docText.isNotBlank() || pendingBytes != null) && analysisState !is AsyncToolState.Loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analyzer_run_button")
                ) {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Analizar Documento y Extraer Matriz")
                }
            }
        }

        if (loadedDocument != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "SHA-256: ${loadedDocument.sha256}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        when (analysisState) {
            is AsyncToolState.Idle -> Unit
            is AsyncToolState.Loading -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Ejecutando extracción OCR y análisis procesal/contractual…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            is AsyncToolState.Error -> {
                GoldNoticeBanner(
                    icon = Icons.Outlined.WarningAmber,
                    title = "No se pudo completar el análisis",
                    body = analysisState.message,
                    accentColor = MaterialTheme.colorScheme.error
                )
            }
            is AsyncToolState.Success -> {
                val res = analysisState.data
                DocumentAnalysisResultCard(
                    result = res,
                    onCopy = {
                        val full = buildAnalysisExport(res)
                        clipboard.setText(AnnotatedString(full))
                        onFeedback("Análisis copiado al portapapeles.")
                    },
                    onShare = {
                        shareLegalText(context, "Análisis: ${res.caratulaODocumento}", buildAnalysisExport(res))
                    }
                )

                // Sección Preguntar al Expediente
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.QuestionAnswer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("Preguntar al Expediente Cargado", style = MaterialTheme.typography.titleSmall)
                        }
                        OutlinedTextField(
                            value = docQuestion,
                            onValueChange = { docQuestion = it },
                            label = { Text("Ej: ¿Qué plazo de entrega o cláusula penal figura exactamente?") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onAskDocument(docQuestion) },
                            enabled = docQuestion.isNotBlank() && questionState !is AsyncToolState.Loading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Consultar solo en este expediente")
                        }
                        when (questionState) {
                            is AsyncToolState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            is AsyncToolState.Error -> Text(
                                text = questionState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                            is AsyncToolState.Success -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        GoldStatusBadge(label = "Respuesta acotada · ${questionState.data.second}", color = StatusVerifiedColor)
                                        Text(questionState.data.first, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            AsyncToolState.Idle -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentAnalysisResultCard(
    result: DocumentAnalysisResult,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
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
                Text(
                    text = result.caratulaODocumento,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                GoldStatusBadge(label = result.modelUsed, color = StatusVerifiedColor)
            }

            if (result.segmentosOcrDudosos.isNotEmpty()) {
                GoldNoticeBanner(
                    icon = Icons.Outlined.WarningAmber,
                    title = "Segmentos OCR dudosos — Revisión humana obligatoria",
                    body = result.segmentosOcrDudosos.joinToString("\n• ", prefix = "• "),
                    accentColor = StatusReviewRequiredColor
                )
            }

            Text("Órgano / Expediente: ${result.organoYExpediente}", style = MaterialTheme.typography.bodySmall)
            ResultListBlock("Resumen Ejecutivo", listOf(result.resumenEjecutivo))
            ResultListBlock("Resumen Jurídico", listOf(result.resumenJuridico))
            ResultListBlock("Partes", result.partes)
            ResultListBlock("Fechas Clave", result.fechasClave)
            ResultListBlock("Montos y Obligaciones", result.montosYObligaciones)
            ResultListBlock("Pretensiones / Cláusulas", result.pretensionesOClausulas)
            ResultListBlock("Plazos Detectados", result.plazosDetectados)
            ResultListBlock("Contradicciones y Vacíos", result.contradiccionesYVacios)
            ResultListBlock("Riesgos Procesales", result.riesgosProcesales)
            ResultListBlock("Cronología", result.cronologia)
            ResultListBlock("Matriz Hechos - Pruebas", result.matrizHechosPruebas)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onCopy) { Text("Copiar") }
                TextButton(onClick = onShare) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Exportar")
                }
            }
        }
    }
}

@Composable
private fun ResultListBlock(title: String, items: List<String>) {
    val clean = items.filter { it.isNotBlank() }
    if (clean.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        clean.forEach { item ->
            Text(
                text = if (clean.size > 1) "• $item" else item,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun buildAnalysisExport(res: DocumentAnalysisResult): String = buildString {
    appendLine("CORPORATE GOLD — ANÁLISIS DE EXPEDIENTE")
    appendLine("Carátula: ${res.caratulaODocumento}")
    appendLine("Órgano/Expediente: ${res.organoYExpediente}")
    appendLine("\nRESUMEN EJECUTIVO:\n${res.resumenEjecutivo}")
    appendLine("\nRESUMEN JURÍDICO:\n${res.resumenJuridico}")
    if (res.riesgosProcesales.isNotEmpty()) {
        appendLine("\nRIESGOS PROCESALES:")
        res.riesgosProcesales.forEach { appendLine("- $it") }
    }
    if (res.contradiccionesYVacios.isNotEmpty()) {
        appendLine("\nCONTRADICCIONES Y VACÍOS:")
        res.contradiccionesYVacios.forEach { appendLine("- $it") }
    }
    if (res.matrizHechosPruebas.isNotEmpty()) {
        appendLine("\nMATRIZ HECHOS - PRUEBAS:")
        res.matrizHechosPruebas.forEach { appendLine("- $it") }
    }
}

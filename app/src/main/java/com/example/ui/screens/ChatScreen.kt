package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.catalog.ParaguayLegalCatalog
import com.example.data.local.LegalChunkEntity
import com.example.data.remote.ChatMessageRecord
import com.example.data.remote.ConversationRecord
import com.example.data.remote.LegalQueryMode
import com.example.ui.AttachedChatDocument
import com.example.ui.ChatUiState
import com.example.ui.StreamingChatState
import com.example.ui.TtsPlaybackState
import com.example.ui.UiState
import com.example.ui.theme.StatusEstimatedColor
import com.example.ui.theme.StatusPendingColor

@Composable
fun ChatScreen(
    conversationsState: UiState<List<ConversationRecord>>,
    activeConversationId: String?,
    messagesState: UiState<List<ChatMessageRecord>>,
    streamingState: StreamingChatState,
    selectedMode: LegalQueryMode,
    selectedFuero: String,
    attachedDoc: AttachedChatDocument?,
    availableChunks: List<LegalChunkEntity>,
    ttsState: TtsPlaybackState,
    prefilledPrompt: String?,
    structuredUiState: ChatUiState,
    isStructuredMode: Boolean,
    onToggleStructuredMode: (Boolean) -> Unit,
    onSendStructuredPrompt: (String) -> Unit,
    onRetryStructured: (preferLite: Boolean) -> Unit,
    onClearStructuredConversation: () -> Unit,
    onClearPrefilledPrompt: () -> Unit,
    onSelectMode: (LegalQueryMode) -> Unit,
    onSelectFuero: (String) -> Unit,
    onAttachDoc: (AttachedChatDocument?) -> Unit,
    onSelectConversation: (ConversationRecord) -> Unit,
    onNewConversation: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onRetryChat: (preferLite: Boolean) -> Unit,
    onEditFailedChatPrompt: () -> String?,
    onToggleTts: (String, String) -> Unit,
    onSaveCitation: (title: String, fuero: String, sourceName: String, sourceUrl: String, excerpt: String) -> Unit,
    onCopyFeedback: (String) -> Unit
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var fueroMenuExpanded by remember { mutableStateOf(false) }
    var showAttachDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(prefilledPrompt) {
        if (!prefilledPrompt.isNullOrBlank()) {
            inputText = prefilledPrompt
            onClearPrefilledPrompt()
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(messages.size, streamingState) {
        val total = messages.size + if (streamingState !is StreamingChatState.Idle) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
    ) {
        // Fila compacta de hilos recientes + botón Nueva Consulta
        val conversations = (conversationsState as? UiState.Success)?.data.orEmpty()
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                AssistChip(
                    onClick = {
                        if (isStructuredMode) onClearStructuredConversation() else onNewConversation()
                    },
                    label = { Text(stringResource(R.string.chat_new_thread)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.AddComment,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (activeConversationId == null || isStructuredMode) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    modifier = Modifier.testTag("new_conversation_chip")
                )
            }
            items(conversations, key = { it.id }) { conv ->
                FilterChip(
                    selected = !isStructuredMode && conv.id == activeConversationId,
                    onClick = {
                        onToggleStructuredMode(false)
                        onSelectConversation(conv)
                    },
                    label = {
                        Text(
                            text = conv.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 170.dp)
                        )
                    },
                    modifier = Modifier.testTag("conversation_chip_${conv.id}")
                )
            }
        }

        // Selector de los 6 modos Corporate Gold + Dictamen Estructurado + Fuero + Adjuntar doc
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegalQueryMode.primaryModes.forEach { mode ->
                val isSelected = !isStructuredMode && selectedMode == mode
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        onToggleStructuredMode(false)
                        onSelectMode(mode)
                    },
                    label = { Text(mode.label) },
                    leadingIcon = if (mode == LegalQueryMode.INVESTIGACION_PROFUNDA) {
                        {
                            Icon(
                                imageVector = Icons.Outlined.Psychology,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}")
                )
            }

            FilterChip(
                selected = isStructuredMode,
                onClick = { onToggleStructuredMode(true) },
                label = { Text(stringResource(R.string.mode_structured_legal)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Article,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier.testTag("mode_structured_chip")
            )

            Box {
                AssistChip(
                    onClick = { fueroMenuExpanded = true },
                    label = { Text("Fuero: $selectedFuero") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Gavel,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("fuero_selector_chip")
                )
                DropdownMenu(
                    expanded = fueroMenuExpanded,
                    onDismissRequest = { fueroMenuExpanded = false }
                ) {
                    val fueroOptions = listOf("General") + ParaguayLegalCatalog.fueros.filter { it != "Todos" }
                    fueroOptions.forEach { fuero ->
                        DropdownMenuItem(
                            text = { Text(fuero) },
                            onClick = {
                                onSelectFuero(fuero)
                                fueroMenuExpanded = false
                            }
                        )
                    }
                }
            }

            AssistChip(
                onClick = { showAttachDialog = true },
                label = { Text(if (attachedDoc == null) "Adjuntar norma/doc" else "Adjunto activo") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.AttachFile,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("attach_doc_chip")
            )
        }

        if (attachedDoc != null && !isStructuredMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Contexto adjunto: ${attachedDoc.title}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Quitar documento adjunto",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onAttachDoc(null) }
                    )
                }
            }
        }

        // Zona central de conversación
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (isStructuredMode) {
                StructuredChatPanel(
                    uiState = structuredUiState,
                    ttsState = ttsState,
                    onPickStarter = { inputText = it },
                    onRetry = onRetryStructured,
                    onEditFailedQuery = { failed -> inputText = failed },
                    onToggleTts = onToggleTts,
                    onSaveCitation = { title, sourceName, excerpt ->
                        onSaveCitation(
                            title,
                            selectedFuero,
                            sourceName,
                            "https://www.bacn.gov.py/leyes-paraguayas",
                            excerpt.take(2500)
                        )
                    }
                )
            } else {
                when {
                    messagesState is UiState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp)
                        ) {
                            Text(
                                text = messagesState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }

                    messages.isEmpty() && streamingState is StreamingChatState.Idle -> {
                        ChatEmptyState(
                            selectedMode = selectedMode,
                            onPickStarter = { starter -> inputText = starter }
                        )
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                if (msg.role == "USER") {
                                    UserMessageBubble(text = msg.text)
                                } else {
                                    AssistantMessageCard(
                                        message = msg,
                                        ttsState = ttsState,
                                        onToggleTts = { onToggleTts(msg.id, msg.text) },
                                        onCopy = {
                                            clipboard.setText(AnnotatedString(msg.text))
                                            onCopyFeedback("Respuesta copiada al portapapeles.")
                                        },
                                        onSaveCitation = {
                                            onSaveCitation(
                                                msg.text.lineSequence().firstOrNull().orEmpty().take(90)
                                                    .ifBlank { "Consulta jurídica" },
                                                selectedFuero,
                                                msg.citations.firstOrNull() ?: "Corporate Gold (${msg.modelUsed})",
                                                "https://www.bacn.gov.py/leyes-paraguayas",
                                                msg.text.take(2500)
                                            )
                                        }
                                    )
                                }
                            }

                            when (streamingState) {
                                is StreamingChatState.Preparing -> {
                                    item(key = "streaming_preparing") {
                                        StreamingStatusCard(
                                            label = "Consultando corpus paraguayo y fuentes verificables (${selectedMode.label})…",
                                            text = "",
                                            sources = emptyList()
                                        )
                                    }
                                }

                                is StreamingChatState.Streaming -> {
                                    item(key = "streaming_active") {
                                        StreamingStatusCard(
                                            label = "${selectedMode.label} · ${streamingState.modelUsed}",
                                            text = streamingState.text,
                                            sources = streamingState.sources
                                        )
                                    }
                                }

                                is StreamingChatState.Error -> {
                                    item(key = "streaming_error") {
                                        Surface(
                                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                            shape = MaterialTheme.shapes.medium,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("chat_streaming_error_card")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = if (streamingState.isQuotaExceeded) {
                                                        "Límite de cuota / tráfico Gemini (429)"
                                                    } else {
                                                        "No se pudo completar la respuesta"
                                                    },
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                                Text(
                                                    text = streamingState.message,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Button(
                                                        onClick = { onRetryChat(false) },
                                                        modifier = Modifier.testTag("chat_retry_button")
                                                    ) {
                                                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Reintentar")
                                                    }
                                                    if (streamingState.isQuotaExceeded) {
                                                        OutlinedButton(
                                                            onClick = { onRetryChat(true) },
                                                            modifier = Modifier.testTag("chat_retry_lite_button")
                                                        ) {
                                                            Text("Modo ligero")
                                                        }
                                                    }
                                                    TextButton(
                                                        onClick = {
                                                            val restored = onEditFailedChatPrompt()
                                                            if (!restored.isNullOrBlank()) {
                                                                inputText = restored
                                                            } else if (streamingState.failedPrompt.isNotBlank()) {
                                                                inputText = streamingState.failedPrompt
                                                            }
                                                        },
                                                        modifier = Modifier.testTag("chat_edit_failed_button")
                                                    ) {
                                                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Editar")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                StreamingChatState.Idle -> Unit
                            }
                        }
                    }
                }
            }
        }

        // Barra inferior de redacción fija
        val isBusy = if (isStructuredMode) {
            structuredUiState is ChatUiState.Loading
        } else {
            streamingState is StreamingChatState.Preparing || streamingState is StreamingChatState.Streaming
        }
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.chat_input_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2
                        )
                    },
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("chat_prompt_input")
                )

                FilledIconButton(
                    onClick = {
                        val toSend = inputText
                        inputText = ""
                        if (isStructuredMode) {
                            onSendStructuredPrompt(toSend)
                        } else {
                            onSendPrompt(toSend)
                        }
                    },
                    enabled = inputText.isNotBlank() && !isBusy,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_send_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chat_send)
                        )
                    }
                }
            }
        }
    }

    if (showAttachDialog) {
        AttachDocumentToChatDialog(
            chunks = availableChunks,
            onDismiss = { showAttachDialog = false },
            onSelectChunk = { chunk ->
                onAttachDoc(
                    AttachedChatDocument(
                        id = chunk.id,
                        title = "${chunk.documentTitle} · ${chunk.articleRef}",
                        content = chunk.content
                    )
                )
                showAttachDialog = false
            }
        )
    }
}

@Composable
private fun AttachDocumentToChatDialog(
    chunks: List<LegalChunkEntity>,
    onDismiss: () -> Unit,
    onSelectChunk: (LegalChunkEntity) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjuntar norma o documento al Copiloto") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(chunks.take(25), key = { it.id }) { chunk ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectChunk(chunk) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = chunk.documentTitle,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "${chunk.articleRef} · Estado: ${chunk.normativeStatus}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
private fun ChatEmptyState(
    selectedMode: LegalQueryMode,
    onPickStarter: (String) -> Unit
) {
    val starters = listOf(
        "Explica el orden de prelación normativa según el Art. 137 de la Constitución Nacional del Paraguay y qué ocurre ante una ley contraria.",
        "¿Qué exige el Art. 29 del Código de la Niñez y la Adolescencia (modificado por Ley 6083/2018) sobre anonimización en medios y sistemas digitales?",
        "Detalla cómo se computan los plazos procesales civiles (Arts. 145–150 CPC) y el efecto de la feria judicial de enero (COJ Arts. 362–363).",
        "Redacta un cuadro comparativo de requisitos del Art. 215 CPC para promover demanda ordinaria en Paraguay."
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Gavel,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column {
                        Text(
                            text = "Copiloto Jurídico Corporate Gold",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${selectedMode.label} · ${selectedMode.modelLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text(
                    text = selectedMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                starters.forEachIndexed { index, prompt ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPickStarter(prompt) }
                            .testTag("starter_prompt_$index")
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserMessageBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
            modifier = Modifier.widthIn(max = 540.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantMessageCard(
    message: ChatMessageRecord,
    ttsState: TtsPlaybackState,
    onToggleTts: () -> Unit,
    onCopy: () -> Unit,
    onSaveCitation: () -> Unit
) {
    var showThinking by remember { mutableStateOf(false) }
    val isThisAudioActive = ttsState.activeMessageId == message.id && (ttsState.isPlaying || ttsState.isLoading)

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GoldStatusBadge(
                        label = "Corporate Gold · ${message.modelUsed}",
                        color = StatusPendingColor
                    )
                    if (message.citations.isEmpty()) {
                        GoldStatusBadge(label = "Cotejo sugerido", color = StatusEstimatedColor)
                    }
                }

                if (!message.thinkingSummary.isNullOrBlank()) {
                    TextButton(
                        onClick = { showThinking = !showThinking },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = if (showThinking) "Ocultar análisis" else "Ver razonamiento",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Icon(
                            imageVector = if (showThinking) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showThinking && !message.thinkingSummary.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = message.thinkingSummary.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (message.citations.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    message.citations.forEach { source ->
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = source,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onToggleTts,
                    modifier = Modifier.testTag("tts_button_${message.id}")
                ) {
                    if (ttsState.activeMessageId == message.id && ttsState.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = if (isThisAudioActive) Icons.Outlined.StopCircle else Icons.Outlined.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isThisAudioActive) {
                            stringResource(R.string.chat_stop_tts)
                        } else {
                            stringResource(R.string.chat_listen_tts)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                TextButton(
                    onClick = onSaveCitation,
                    modifier = Modifier.testTag("save_citation_button_${message.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.chat_save_citation),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                TextButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copiar respuesta",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingStatusCard(
    label: String,
    text: String,
    sources: List<String>
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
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
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (text.isNotBlank()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (sources.isNotEmpty()) {
                Text(
                    text = "Fuentes recuperadas: ${sources.joinToString(" · ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

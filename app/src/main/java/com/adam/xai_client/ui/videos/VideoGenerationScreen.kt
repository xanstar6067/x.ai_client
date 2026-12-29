package com.adam.xai_client.ui.videos

import android.Manifest
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.adam.xai_client.domain.model.AiModel
import com.adam.xai_client.domain.model.GeneratedVideo
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.VideoChat
import com.adam.xai_client.domain.model.VideoChatMessage
import com.adam.xai_client.ui.components.DropdownSelector
import com.adam.xai_client.ui.components.ModelInfoDialog
import com.adam.xai_client.ui.components.MediaStudioScaffold
import com.adam.xai_client.ui.components.StudioGenerationCost
import com.adam.xai_client.ui.components.StudioComposer
import com.adam.xai_client.ui.components.StudioEmptyPreview
import com.adam.xai_client.ui.components.StudioHistoryCard
import com.adam.xai_client.ui.components.StudioSettingsSheet
import com.adam.xai_client.ui.components.StudioSourceChip
import com.adam.xai_client.ui.components.studioModelName
import com.adam.xai_client.ui.components.TransientSnackbar
import com.adam.xai_client.ui.haptics.UiHapticSignal
import com.adam.xai_client.ui.haptics.rememberHapticClick
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoGenerationScreen(
    state: VideoGenerationUiState,
    onPromptChange: (String) -> Unit,
    onSourceImageUrlChange: (String) -> Unit,
    onSourceImageFileSelected: (Uri) -> Unit,
    onDurationChange: (Int) -> Unit,
    onAspectRatioChange: (String) -> Unit,
    onResolutionChange: (String) -> Unit,
    onModelSelected: (String) -> Unit,
    onChatSelected: (Long?) -> Unit,
    onNewChat: () -> Unit,
    onDeleteChat: (Long) -> Unit,
    onDuplicateChat: (Long) -> Unit,
    onVideoSettingsOpenChange: (Boolean) -> Unit,
    onModelInfoOpenChange: (Boolean) -> Unit,
    onSwitchMode: () -> Unit,
    onUpdateUserMessage: (Long, String) -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onGenerate: () -> Unit,
    onStopGeneration: () -> Unit,
    onGenerateFromMessage: (Long) -> Unit,
    onRegenerate: (Long) -> Unit,
    onSwitchMessageVersion: (Long, Int) -> Unit,
    onSave: (Long) -> Unit,
    onStoragePermissionDenied: () -> Unit,
    onBack: () -> Unit,
    onMessageShown: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var pendingSaveMessageId by remember { mutableLongStateOf(0L) }
    var chatPendingDeletion by remember { mutableStateOf<VideoChat?>(null) }
    var chatPendingDuplication by remember { mutableStateOf<VideoChat?>(null) }
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    val chatTitle = state.chats.firstOrNull { it.id == state.selectedChatId }?.title
    val fallbackTitle = "Видео"
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val messageId = pendingSaveMessageId
        if (granted && messageId != 0L) {
            onSave(messageId)
        } else if (!granted) {
            onStoragePermissionDenied()
        }
        pendingSaveMessageId = 0L
    }
    val sourceImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(onSourceImageFileSelected)
    }

    TransientSnackbar(
        message = state.error ?: state.message,
        snackbarHostState = snackbarHostState,
        onShown = onMessageShown
    )

    MediaStudioScaffold(
        title = if (historyOpen) "История" else chatTitle ?: fallbackTitle,
        isVideo = true,
        historyOpen = historyOpen,
        hasModel = state.selectedModelId != null,
        isGenerating = state.isGenerating,
        snackbarHostState = snackbarHostState,
        onSwitchMode = onSwitchMode,
        onHistoryChange = { historyOpen = it },
        onModelInfo = { onModelInfoOpenChange(true) },
        onNewChat = {
            onNewChat()
            historyOpen = false
        },
        onBack = onBack
    ) { padding ->
        if (historyOpen) {
            VideoChatList(
                state = state,
                padding = padding,
                onOpenChat = {
                    if (state.selectedChatId != it) onChatSelected(it)
                    historyOpen = false
                },
                onDuplicateChat = { chatPendingDuplication = it },
                onDeleteChat = { chatPendingDeletion = it }
            )
        } else {
            VideoChatContent(
                state = state,
                padding = padding,
                onPromptChange = onPromptChange,
                onSourceImageUrlChange = onSourceImageUrlChange,
                onPickSourceImage = { sourceImagePicker.launch(arrayOf("image/jpeg", "image/png")) },
                onSettings = { onVideoSettingsOpenChange(true) },
                onUpdateUserMessage = onUpdateUserMessage,
                onDeleteMessage = onDeleteMessage,
                onCopyMessage = { text -> clipboardManager.setText(AnnotatedString(text)) },
                onGenerate = onGenerate,
                onStopGeneration = onStopGeneration,
                onGenerateFromMessage = onGenerateFromMessage,
                onRegenerate = onRegenerate,
                onSwitchMessageVersion = onSwitchMessageVersion,
                onSaveRequested = { messageId ->
                    if (requiresWritePermission(context)) {
                        pendingSaveMessageId = messageId
                        permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        onSave(messageId)
                    }
                }
            )
        }
    }

    if (state.isVideoSettingsOpen) {
        VideoSettingsDialog(
            models = state.videoModels,
            modelId = state.selectedModelId,
            onModelSelected = onModelSelected,
            durationSeconds = state.durationSeconds,
            aspectRatio = state.aspectRatio,
            resolution = state.resolution,
            resolutions = state.resolutionOptions,
            onDurationChange = onDurationChange,
            onAspectRatioChange = onAspectRatioChange,
            onResolutionChange = onResolutionChange,
            onDismiss = { onVideoSettingsOpenChange(false) }
        )
    }

    if (state.isModelInfoOpen) {
        ModelInfoDialog(
            modelId = state.selectedModelId,
            limits = state.selectedModelLimits,
            onDismiss = { onModelInfoOpenChange(false) }
        )
    }

    chatPendingDeletion?.let { chat ->
        val confirmDelete = rememberHapticClick(UiHapticSignal.Destructive) {
            onDeleteChat(chat.id)
            chatPendingDeletion = null
        }
        val cancelDelete = rememberHapticClick { chatPendingDeletion = null }
        AlertDialog(
            onDismissRequest = { chatPendingDeletion = null },
            title = { Text("Удалить чат?") },
            text = {
                Text("Чат \"${chat.title}\" и все сгенерированные видео будут удалены без восстановления.")
            },
            confirmButton = {
                TextButton(
                    onClick = confirmDelete
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = cancelDelete) {
                    Text("Отмена")
                }
            }
        )
    }

    chatPendingDuplication?.let { chat ->
        val confirmDuplicate = rememberHapticClick(UiHapticSignal.Confirm) {
            onDuplicateChat(chat.id)
            chatPendingDuplication = null
        }
        val cancelDuplicate = rememberHapticClick { chatPendingDuplication = null }
        AlertDialog(
            onDismissRequest = { chatPendingDuplication = null },
            title = { Text("Скопировать чат?") },
            text = { Text("Будет создана копия чата \"${chat.title}\" со всеми сообщениями.") },
            confirmButton = {
                TextButton(
                    onClick = confirmDuplicate
                ) {
                    Text("Скопировать")
                }
            },
            dismissButton = {
                TextButton(onClick = cancelDuplicate) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun VideoChatList(
    state: VideoGenerationUiState,
    padding: PaddingValues,
    onOpenChat: (Long) -> Unit,
    onDuplicateChat: (VideoChat) -> Unit,
    onDeleteChat: (VideoChat) -> Unit
) {
    if (state.chats.isEmpty()) {
        StudioEmptyPreview(Icons.Default.Movie, "Здесь будут проекты с видео", Modifier.padding(padding))
        return
    }
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(state.chats, key = { it.id }) { chat ->
            StudioHistoryCard(
                title = chat.title,
                date = dateFormat.format(Date(chat.updatedAt)),
                icon = Icons.Default.Movie,
                onOpen = { onOpenChat(chat.id) },
                onDuplicate = { onDuplicateChat(chat) },
                onDelete = { onDeleteChat(chat) }
            )
        }
    }
}

@Composable
private fun VideoChatContent(
    state: VideoGenerationUiState,
    padding: PaddingValues,
    onPromptChange: (String) -> Unit,
    onSourceImageUrlChange: (String) -> Unit,
    onPickSourceImage: () -> Unit,
    onSettings: () -> Unit,
    onUpdateUserMessage: (Long, String) -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onCopyMessage: (String) -> Unit,
    onGenerate: () -> Unit,
    onStopGeneration: () -> Unit,
    onGenerateFromMessage: (Long) -> Unit,
    onRegenerate: (Long) -> Unit,
    onSwitchMessageVersion: (Long, Int) -> Unit,
    onSaveRequested: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.isGenerating) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = buildString {
                    append("Генерация видео")
                    state.generationProgress?.let { append(" $it%") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        if (state.messages.isEmpty()) {
            StudioEmptyPreview(
                icon = Icons.Default.Movie,
                text = if (state.videoModels.isEmpty()) "Включите видеомодель в каталоге" else "Здесь появится видео",
                modifier = Modifier.weight(1f)
            )
        } else {
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.messages.lastIndex)
            LaunchedEffect(state.selectedChatId, state.messages.last().id, state.messages.size) {
                listState.scrollToItem(state.messages.lastIndex)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterHorizontally)
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = state.messages,
                    key = { it.id }
                ) { message ->
                    VideoMessageCard(
                        message = message,
                        isSaving = state.isSavingMessageId == message.id,
                        isGenerating = state.isGenerating,
                        onCopy = { onCopyMessage(message.content) },
                        onUpdateUserMessage = { text -> onUpdateUserMessage(message.id, text) },
                        onDelete = { onDeleteMessage(message.id) },
                        onGenerateFromUser = { onGenerateFromMessage(message.id) },
                        onRegenerate = { onRegenerate(message.id) },
                        onPreviousVersion = { onSwitchMessageVersion(message.id, -1) },
                        onNextVersion = { onSwitchMessageVersion(message.id, 1) },
                        onSave = { onSaveRequested(message.id) }
                    )
                }
            }
        }
        VideoPromptBar(
            state = state,
            onPromptChange = onPromptChange,
            onSettings = onSettings,
            onSourceImageUrlChange = onSourceImageUrlChange,
            onPickSourceImage = onPickSourceImage,
            onGenerate = onGenerate,
            onStopGeneration = onStopGeneration
        )
    }
}

@Composable
private fun VideoSettingsDialog(
    models: List<AiModel>,
    modelId: String?,
    onModelSelected: (String) -> Unit,
    durationSeconds: Int,
    aspectRatio: String,
    resolution: String,
    resolutions: List<String>,
    onDurationChange: (Int) -> Unit,
    onAspectRatioChange: (String) -> Unit,
    onResolutionChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    StudioSettingsSheet(onDismiss = onDismiss) {
        DropdownSelector(
            label = if (models.isEmpty()) "Включите модель в каталоге" else "Модель",
            options = models,
            selectedOption = models.firstOrNull { it.id == modelId },
            optionLabel = { studioModelName(it.id, it.name) },
            onOptionSelected = { onModelSelected(it.id) },
            modifier = Modifier.fillMaxWidth()
        )
        DropdownSelector(
            label = "Длительность",
            options = durationOptions,
            selectedOption = durationSeconds,
            optionLabel = { "$it с" },
            onOptionSelected = onDurationChange,
            modifier = Modifier.fillMaxWidth()
        )
        DropdownSelector(
            label = "Формат",
            options = aspectRatios,
            selectedOption = aspectRatio,
            optionLabel = { it },
            onOptionSelected = onAspectRatioChange,
            modifier = Modifier.fillMaxWidth()
        )
        DropdownSelector(
            label = "Разрешение",
            options = resolutions,
            selectedOption = resolution,
            optionLabel = { it },
            onOptionSelected = onResolutionChange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun VideoPromptBar(
    state: VideoGenerationUiState,
    onPromptChange: (String) -> Unit,
    onSettings: () -> Unit,
    onSourceImageUrlChange: (String) -> Unit,
    onPickSourceImage: () -> Unit,
    onGenerate: () -> Unit,
    onStopGeneration: () -> Unit
) {
    val model = state.videoModels.firstOrNull { it.id == state.selectedModelId }
    val modelName = studioModelName(state.selectedModelId, model?.name)
    StudioComposer(
        prompt = state.prompt,
        placeholder = "Что происходит в кадре?",
        settingsSummary = if (modelName.isEmpty()) "Настройки" else "$modelName · ${state.resolution} · ${state.durationSeconds} с",
        sourceLabel = "Стартовый кадр",
        sourceUrl = state.sourceImageUrl.takeIf { state.sourceImageAttachment == null },
        canPickSource = true,
        isGenerating = state.isGenerating,
        canGenerate = state.prompt.isNotBlank() && state.selectedModelId != null,
        actionLabel = "Создать видео",
        actionIcon = Icons.Default.Movie,
        onPromptChange = onPromptChange,
        onSettings = onSettings,
        onPickSource = onPickSourceImage,
        onSourceUrlChange = onSourceImageUrlChange,
        onGenerate = onGenerate,
        onStop = onStopGeneration
    ) {
        state.sourceImageUrl.takeIf { it.isNotBlank() }?.let { source ->
            StudioSourceChip(
                modifier = Modifier.padding(horizontal = 8.dp),
                label = source,
                uri = state.sourceImageAttachment?.filePath?.let { Uri.fromFile(File(it)) },
                enabled = !state.isGenerating,
                onRemove = { onSourceImageUrlChange("") }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoMessageCard(
    message: VideoChatMessage,
    isSaving: Boolean,
    isGenerating: Boolean,
    onCopy: () -> Unit,
    onUpdateUserMessage: (String) -> Unit,
    onDelete: () -> Unit,
    onGenerateFromUser: () -> Unit,
    onRegenerate: () -> Unit,
    onPreviousVersion: () -> Unit,
    onNextVersion: () -> Unit,
    onSave: () -> Unit
) {
    var isDeleteConfirmationOpen by remember(message.id) { mutableStateOf(false) }
    var isTextEditOpen by remember(message.id) { mutableStateOf(false) }
    var editedText by rememberSaveable(message.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(
            TextFieldValue(
                text = message.content,
                selection = TextRange(message.content.length)
            )
        )
    }
    val hapticSave = rememberHapticClick(UiHapticSignal.Confirm, onSave)
    val hapticOpenTextEdit = rememberHapticClick {
        editedText = TextFieldValue(
            text = message.content,
            selection = TextRange(message.content.length)
        )
        isTextEditOpen = true
    }
    val hapticRequestDelete = rememberHapticClick(UiHapticSignal.Destructive) {
        isDeleteConfirmationOpen = true
    }
    val hapticCopy = rememberHapticClick(onCopy)
    val hapticRegenerate = rememberHapticClick(UiHapticSignal.Confirm, onRegenerate)
    val hapticPreviousVersion = rememberHapticClick(UiHapticSignal.Selection, onPreviousVersion)
    val hapticNextVersion = rememberHapticClick(UiHapticSignal.Selection, onNextVersion)
    val hapticGenerateFromUser = rememberHapticClick(UiHapticSignal.Confirm, onGenerateFromUser)
    val confirmDelete = rememberHapticClick(UiHapticSignal.Destructive) {
        isDeleteConfirmationOpen = false
        onDelete()
    }
    val cancelDelete = rememberHapticClick { isDeleteConfirmationOpen = false }
    val confirmTextEdit = rememberHapticClick(UiHapticSignal.Confirm) {
        onUpdateUserMessage(editedText.text)
        isTextEditOpen = false
    }
    val cancelTextEdit = rememberHapticClick { isTextEditOpen = false }

    val result = message.generatedVideo
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (result == null) 16.dp else 20.dp),
        color = if (result == null) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column {
            result?.let { VideoPreview(video = it, aspectRatio = message.aspectRatio) }
            Column(Modifier.padding(horizontal = 10.dp, vertical = if (result == null) 8.dp else 2.dp)) {
                if (result == null) {
                    SelectionContainer {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                if (result != null) {
                    val format = listOfNotNull(message.resolution, message.aspectRatio)
                    if (format.isNotEmpty()) {
                        Text(
                            text = format.joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    message.sourceImageUrl?.takeIf { it.isNotBlank() }?.let { url ->
                        Text(
                            text = "Стартовый кадр · ${if (url.startsWith("/")) url.substringAfterLast('/') else url}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StudioGenerationCost(message.costInUsdTicks)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    if (result != null) {
                        IconButton(onClick = hapticSave, enabled = !isSaving) {
                            if (isSaving) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Save, contentDescription = "Сохранить")
                            }
                        }
                    }
                    if (message.role == MessageRole.USER) {
                        IconButton(
                            onClick = hapticOpenTextEdit,
                            enabled = !isGenerating
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Редактировать")
                        }
                    }
                    IconButton(
                        onClick = hapticRequestDelete,
                        enabled = !isGenerating
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить")
                    }
                    if (message.content.isNotBlank()) {
                        IconButton(onClick = hapticCopy) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Копировать")
                        }
                    }
                    if (message.role == MessageRole.ASSISTANT) {
                        IconButton(
                            onClick = hapticRegenerate,
                            enabled = !isGenerating
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Сгенерировать заново")
                        }
                    }
                    if (message.versionCount > 1) {
                        Text(
                            text = "${message.versionIndex}/${message.versionCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = hapticPreviousVersion,
                            enabled = !isGenerating
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Предыдущая версия")
                        }
                        IconButton(
                            onClick = hapticNextVersion,
                            enabled = !isGenerating
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Следующая версия")
                        }
                    }
                    if (message.role == MessageRole.USER) {
                        IconButton(
                            onClick = hapticGenerateFromUser,
                            enabled = !isGenerating
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Отправить снова")
                        }
                    }
                }
            }
        }
    }

    if (isDeleteConfirmationOpen) {
        AlertDialog(
            onDismissRequest = { isDeleteConfirmationOpen = false },
            title = { Text("Удалить сообщение?") },
            text = { Text("Сообщение будет удалено без восстановления.") },
            confirmButton = {
                TextButton(
                    onClick = confirmDelete
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = cancelDelete) {
                    Text("Отмена")
                }
            }
        )
    }

    if (isTextEditOpen) {
        AlertDialog(
            onDismissRequest = { isTextEditOpen = false },
            title = { Text("Редактировать сообщение") },
            text = {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 10
                )
            },
            confirmButton = {
                TextButton(
                    onClick = confirmTextEdit,
                    enabled = editedText.text.isNotBlank()
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = cancelTextEdit) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun VideoPreview(video: GeneratedVideo, aspectRatio: String?) {
    val file = remember(video.filePath) { File(video.filePath) }
    var playerView by remember(video.filePath) { mutableStateOf<VideoView?>(null) }
    var ready by remember(video.filePath) { mutableStateOf(false) }
    var started by remember(video.filePath) { mutableStateOf(false) }
    var failed by remember(video.filePath) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio.toPreviewRatio().coerceIn(0.75f, 2f)),
        contentAlignment = Alignment.Center
    ) {
        if (!file.exists()) {
            Text("Не удалось открыть видео")
            return@Box
        }
        key(video.filePath) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    VideoView(context).apply {
                        val controller = MediaController(context)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setOnPreparedListener { player ->
                            player.isLooping = false
                            seekTo(1)
                            ready = true
                        }
                        setOnCompletionListener { started = false }
                        setOnErrorListener { _, _, _ ->
                            failed = true
                            true
                        }
                        setVideoPath(file.absolutePath)
                    }
                },
                update = { playerView = it },
                onRelease = { it.stopPlayback() }
            )
        }
        if (failed) {
            Text("Не удалось открыть видео")
        } else if (!started) {
            Surface(shape = RoundedCornerShape(28.dp), color = Color(0xE81B2636), contentColor = Color.White) {
                IconButton(
                    onClick = rememberHapticClick {
                        playerView?.start()
                        started = true
                    },
                    enabled = ready,
                    modifier = Modifier.size(52.dp)
                ) {
                    if (ready) Icon(Icons.Default.PlayArrow, contentDescription = "Воспроизвести видео")
                    else CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                }
            }
        }
        video.durationSeconds?.let { duration ->
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                shape = RoundedCornerShape(8.dp),
                color = Color(0xE81B2636),
                contentColor = Color.White
            ) {
                Text("$duration с", Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

private fun requiresWritePermission(context: android.content.Context): Boolean {
    return Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) != PackageManager.PERMISSION_GRANTED
}

private fun String?.toPreviewRatio(): Float {
    val parts = this?.split(":").orEmpty()
    val width = parts.getOrNull(0)?.toFloatOrNull()
    val height = parts.getOrNull(1)?.toFloatOrNull()
    return if (width != null && height != null && height > 0f) {
        width / height
    } else {
        16f / 9f
    }
}

private val durationOptions = (1..15).toList()

private val aspectRatios = listOf(
    "1:1",
    "16:9",
    "9:16",
    "4:3",
    "3:4",
    "3:2",
    "2:3"
)

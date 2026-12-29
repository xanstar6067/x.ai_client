package com.adam.xai_client.ui.images

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.adam.xai_client.domain.model.AiModel
import com.adam.xai_client.domain.model.GeneratedImage
import com.adam.xai_client.domain.model.ImageQuality
import com.adam.xai_client.domain.model.supportsImageQuality
import com.adam.xai_client.domain.model.ImageChat
import com.adam.xai_client.domain.model.ImageChatMessage
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.toUsdPerImage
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageGenerationScreen(
    state: ImageGenerationUiState,
    onPromptChange: (String) -> Unit,
    onSourceImageUrlChange: (String) -> Unit,
    onSourceImageFilesSelected: (List<Uri>) -> Unit,
    onRemoveSourceImage: (Uri) -> Unit,
    onAspectRatioChange: (String) -> Unit,
    onResolutionChange: (String) -> Unit,
    onQualityChange: (ImageQuality) -> Unit,
    onModelSelected: (String) -> Unit,
    onChatSelected: (Long?) -> Unit,
    onNewChat: () -> Unit,
    onDeleteChat: (Long) -> Unit,
    onDuplicateChat: (Long) -> Unit,
    onImageSettingsOpenChange: (Boolean) -> Unit,
    onModelInfoOpenChange: (Boolean) -> Unit,
    onSwitchMode: () -> Unit,
    onEditFromMessage: (Long) -> Unit,
    onUpdateUserMessage: (Long, String) -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onClearEditSource: () -> Unit,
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
    var chatPendingDeletion by remember { mutableStateOf<ImageChat?>(null) }
    var chatPendingDuplication by remember { mutableStateOf<ImageChat?>(null) }
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    val chatTitle = state.chats.firstOrNull { it.id == state.selectedChatId }?.title
    val fallbackTitle = "Изображения"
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
        uri?.let { onSourceImageFilesSelected(listOf(it)) }
    }
    val multiSourceImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = onSourceImageFilesSelected
    )

    TransientSnackbar(
        message = state.error ?: state.message,
        snackbarHostState = snackbarHostState,
        onShown = onMessageShown
    )

    MediaStudioScaffold(
        title = if (historyOpen) "История" else chatTitle ?: fallbackTitle,
        isVideo = false,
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
            ImageChatList(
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
            ImageChatContent(
                state = state,
                padding = padding,
                onPromptChange = onPromptChange,
                onSourceImageUrlChange = onSourceImageUrlChange,
                onPickSourceImage = {
                    val types = arrayOf("image/jpeg", "image/png")
                    if (state.sourceImageLimit > 1) multiSourceImagePicker.launch(types)
                    else sourceImagePicker.launch(types)
                },
                onRemoveSourceImage = onRemoveSourceImage,
                onSettings = { onImageSettingsOpenChange(true) },
                onEditFromMessage = onEditFromMessage,
                onUpdateUserMessage = onUpdateUserMessage,
                onDeleteMessage = onDeleteMessage,
                onCopyMessage = { text -> clipboardManager.setText(AnnotatedString(text)) },
                onClearEditSource = onClearEditSource,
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

    if (state.isImageSettingsOpen) {
        ImageSettingsDialog(
            models = state.imageModels,
            modelId = state.selectedModelId,
            onModelSelected = onModelSelected,
            aspectRatio = state.aspectRatio,
            resolution = state.resolution,
            quality = state.quality.takeIf { state.selectedModelId.supportsImageQuality() },
            onAspectRatioChange = onAspectRatioChange,
            onResolutionChange = onResolutionChange,
            onQualityChange = onQualityChange,
            onDismiss = { onImageSettingsOpenChange(false) }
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
                Text("Чат \"${chat.title}\" и все сгенерированные изображения будут удалены без восстановления.")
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
private fun ImageChatList(
    state: ImageGenerationUiState,
    padding: PaddingValues,
    onOpenChat: (Long) -> Unit,
    onDuplicateChat: (ImageChat) -> Unit,
    onDeleteChat: (ImageChat) -> Unit
) {
    if (state.chats.isEmpty()) {
        StudioEmptyPreview(Icons.Default.Image, "Здесь будут проекты с изображениями", Modifier.padding(padding))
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
                icon = Icons.Default.Image,
                onOpen = { onOpenChat(chat.id) },
                onDuplicate = { onDuplicateChat(chat) },
                onDelete = { onDeleteChat(chat) }
            )
        }
    }
}

@Composable
private fun ImageChatContent(
    state: ImageGenerationUiState,
    padding: PaddingValues,
    onPromptChange: (String) -> Unit,
    onSourceImageUrlChange: (String) -> Unit,
    onPickSourceImage: () -> Unit,
    onRemoveSourceImage: (Uri) -> Unit,
    onSettings: () -> Unit,
    onEditFromMessage: (Long) -> Unit,
    onUpdateUserMessage: (Long, String) -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onCopyMessage: (String) -> Unit,
    onClearEditSource: () -> Unit,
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
        }
        if (state.messages.isEmpty()) {
            StudioEmptyPreview(
                icon = Icons.Default.Image,
                text = if (state.imageModels.isEmpty()) "Включите модель изображений в каталоге" else "Здесь появится изображение",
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
                    ImageMessageCard(
                        message = message,
                        isSaving = state.isSavingMessageId == message.id,
                        isGenerating = state.isGenerating,
                        onCopy = { onCopyMessage(message.content) },
                        onEdit = { onEditFromMessage(message.id) },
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
        ImagePromptBar(
            state = state,
            onPromptChange = onPromptChange,
            onSettings = onSettings,
            onSourceImageUrlChange = onSourceImageUrlChange,
            onPickSourceImage = onPickSourceImage,
            onRemoveSourceImage = onRemoveSourceImage,
            onClearEditSource = onClearEditSource,
            onGenerate = onGenerate,
            onStopGeneration = onStopGeneration
        )
    }
}

@Composable
private fun ImageSettingsDialog(
    models: List<AiModel>,
    modelId: String?,
    onModelSelected: (String) -> Unit,
    aspectRatio: String,
    resolution: String,
    quality: ImageQuality?,
    onAspectRatioChange: (String) -> Unit,
    onResolutionChange: (String) -> Unit,
    onQualityChange: (ImageQuality) -> Unit,
    onDismiss: () -> Unit
) {
    StudioSettingsSheet(onDismiss = onDismiss) {
        DropdownSelector(
            label = if (models.isEmpty()) "Включите модель в каталоге" else "Модель",
            options = models,
            selectedOption = models.firstOrNull { it.id == modelId },
            optionLabel = { model ->
                val name = studioModelName(model.id, model.name)
                model.imagePrice?.let { "$name · ${it.toUsdPerImage()}" } ?: name
            },
            onOptionSelected = { onModelSelected(it.id) },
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
        if (quality != null) {
            DropdownSelector(
                label = "Качество",
                options = ImageQuality.entries,
                selectedOption = quality,
                optionLabel = { "Качество · ${it.label}" },
                onOptionSelected = onQualityChange,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SourceImageChip(uri: Uri, enabled: Boolean, onRemove: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val name by produceState("Фото", uri, resolver) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() ?: "Фото"
        }
    }
    StudioSourceChip(name, uri, enabled, onRemove)
}

@Composable
private fun ImagePromptBar(
    state: ImageGenerationUiState,
    onPromptChange: (String) -> Unit,
    onSettings: () -> Unit,
    onSourceImageUrlChange: (String) -> Unit,
    onPickSourceImage: () -> Unit,
    onRemoveSourceImage: (Uri) -> Unit,
    onClearEditSource: () -> Unit,
    onGenerate: () -> Unit,
    onStopGeneration: () -> Unit
) {
    val model = state.imageModels.firstOrNull { it.id == state.selectedModelId }
    val modelName = studioModelName(state.selectedModelId, model?.name)
    val canPickSource = if (state.sourceImageLimit == 1) {
        state.editingMessageId == null && state.sourceImageUris.size <= 1
    } else {
        state.sourceImageUris.isEmpty() || state.sourceImageCount < state.sourceImageLimit
    }
    StudioComposer(
        prompt = state.prompt,
        placeholder = "Что создать или изменить?",
        settingsSummary = if (modelName.isEmpty()) "Настройки" else "$modelName · ${state.resolution.uppercase()}",
        sourceLabel = "Исходники ${state.sourceImageCount}/${state.sourceImageLimit}",
        sourceUrl = state.sourceImageUrl.takeIf { state.editingMessageId == null && state.sourceImageUris.isEmpty() },
        canPickSource = canPickSource,
        isGenerating = state.isGenerating,
        canGenerate = state.prompt.isNotBlank() && state.selectedModelId != null &&
            state.sourceImageCount <= state.sourceImageLimit,
        actionLabel = if (state.sourceImageCount > 0) "Редактировать" else "Создать",
        actionIcon = Icons.Default.Image,
        onPromptChange = onPromptChange,
        onSettings = onSettings,
        onPickSource = onPickSourceImage,
        onSourceUrlChange = onSourceImageUrlChange,
        onGenerate = onGenerate,
        onStop = onStopGeneration
    ) {
        if (state.sourceImageCount > 0) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (state.editingMessageId != null) {
                    item {
                        val path = state.messages.firstOrNull { it.id == state.editingMessageId }?.imageFilePath
                        StudioSourceChip(
                            label = "Картинка из истории",
                            uri = path?.let { Uri.fromFile(java.io.File(it)) },
                            enabled = !state.isGenerating,
                            onRemove = onClearEditSource
                        )
                    }
                }
                if (state.sourceImageUrl.isNotBlank()) {
                    item {
                        AssistChip(
                            onClick = rememberHapticClick(UiHapticSignal.Destructive) { onSourceImageUrlChange("") },
                            enabled = !state.isGenerating,
                            label = { Text(state.sourceImageUrl, Modifier.widthIn(max = 160.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Убрать ссылку") }
                        )
                    }
                }
                items(state.sourceImageUris, key = { it.toString() }) { uri ->
                    SourceImageChip(uri, enabled = !state.isGenerating, onRemove = { onRemoveSourceImage(uri) })
                }
            }
        }
        if (state.sourceImageCount > state.sourceImageLimit) {
            Text(
                text = "Для этой модели оставьте одно исходное изображение.",
                modifier = Modifier.padding(horizontal = 8.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ImageMessageCard(
    message: ImageChatMessage,
    isSaving: Boolean,
    isGenerating: Boolean,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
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
    val hapticImageEdit = rememberHapticClick(onEdit)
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

    val result = message.generatedImage
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (result == null) 16.dp else 20.dp),
        color = if (result == null) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column {
            result?.let { ImagePreview(image = it) }
            Column(Modifier.padding(horizontal = 10.dp, vertical = if (result == null) 8.dp else 2.dp)) {
                if (result == null) {
                    SelectionContainer {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyMedium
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
                        IconButton(onClick = hapticImageEdit, enabled = !isGenerating) {
                            Icon(Icons.Default.Edit, contentDescription = "Взять за исходник")
                        }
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
private fun ImagePreview(image: GeneratedImage) {
    val loaded by produceState<Result<android.graphics.Bitmap?>?>(null, image) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                image.filePath?.let(BitmapFactory::decodeFile)
                    ?: image.bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            }
        }
    }
    val bitmap = loaded?.getOrNull()
    val ratio = bitmap?.let { it.width.toFloat() / it.height }?.coerceIn(0.75f, 2f) ?: 1.5f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Сгенерированное изображение",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else if (loaded == null) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            Text("Не удалось открыть изображение")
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

private val aspectRatios = listOf(
    "auto",
    "1:1",
    "16:9",
    "9:16",
    "4:3",
    "3:4",
    "3:2",
    "2:3",
    "2:1",
    "1:2"
)

private val resolutions = listOf("1k", "2k")

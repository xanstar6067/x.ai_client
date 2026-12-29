package com.adam.xai_client.ui.chat

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.adam.xai_client.domain.model.AiModel
import com.adam.xai_client.ui.characters.CharacterPickerDialog
import com.adam.xai_client.ui.compaction.CompactChatDialog
import com.adam.xai_client.ui.compaction.ChatSummaryDialog
import com.adam.xai_client.domain.model.onBranch
import com.adam.xai_client.domain.model.ChatModelSettings
import com.adam.xai_client.domain.model.GROK_43_MODEL_NAME
import com.adam.xai_client.domain.model.Message
import com.adam.xai_client.domain.model.MessageAttachment
import com.adam.xai_client.domain.model.MessageAttachmentKind
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.ModelLimits
import com.adam.xai_client.domain.model.ModelRole
import com.adam.xai_client.domain.model.ReasoningEffort
import com.adam.xai_client.domain.model.reasoningEffortOptions
import com.adam.xai_client.domain.model.XaiModelLimits
import com.adam.xai_client.domain.model.toUsdCost
import com.adam.xai_client.ui.components.DropdownSelector
import com.adam.xai_client.ui.components.MarkdownInlineText
import com.adam.xai_client.ui.components.MessageBubble
import com.adam.xai_client.ui.components.SafeSnackbarHost
import com.adam.xai_client.ui.components.TransientSnackbar
import com.adam.xai_client.ui.haptics.StreamingResponseHaptics
import com.adam.xai_client.ui.haptics.UiHapticSignal
import com.adam.xai_client.ui.haptics.rememberHapticClick
import com.adam.xai_client.ui.haptics.rememberHapticValueChange
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    onInputChange: (String) -> Unit,
    onModelSelected: (String) -> Unit,
    onRoleSelected: (Long) -> Unit,
    onCharacterSelection: (Long, Boolean?) -> Unit,
    onOpenCharacters: () -> Unit,
    onCompactionPromptSelected: (Long) -> Unit,
    onCompactChat: () -> Unit,
    onUndoCompaction: (Long) -> Unit,
    onSend: () -> Unit,
    onStopSending: () -> Unit,
    onRegenerate: (Long) -> Unit,
    onResendMessage: (Long) -> Unit,
    onSwitchMessageVersion: (Long, Int) -> Unit,
    onUpdateMessage: (Long, String) -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onModelInfoOpenChange: (Boolean) -> Unit,
    onModelSettingsOpenChange: (Boolean) -> Unit,
    onMaxTokensChange: (Int?) -> Unit,
    onTemperatureChange: (Double?) -> Unit,
    onTopPChange: (Double?) -> Unit,
    onFrequencyPenaltyChange: (Double?) -> Unit,
    onPresencePenaltyChange: (Double?) -> Unit,
    onReasoningEffortChange: (ReasoningEffort?) -> Unit,
    onContextMessageLimitChange: (Int) -> Unit,
    onWebSearchEnabledChange: (Boolean) -> Unit,
    onAttachmentSelected: (Uri, MessageAttachmentKind) -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    onResetModelSettings: () -> Unit,
    onBack: () -> Unit,
    onErrorShown: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var hasPositionedInitialMessages by remember(state.chatId) { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    val hapticBack = rememberHapticClick(onBack)
    val hapticModelInfoOpen = rememberHapticClick { onModelInfoOpenChange(true) }
    val hapticModelSettingsOpen = rememberHapticClick { onModelSettingsOpenChange(true) }
    var isTokenInfoOpen by remember { mutableStateOf(false) }
    var isCharacterPickerOpen by remember { mutableStateOf(false) }
    var isChatMenuOpen by remember { mutableStateOf(false) }
    var isCompactionDialogOpen by remember { mutableStateOf(false) }
    var openedSummaryId by remember(state.chatId) { mutableStateOf<Long?>(null) }
    val branchCompactions = remember(state.messages, state.compactions) { state.compactions.onBranch(state.messages) }
    val markersByMessage = remember(branchCompactions) { branchCompactions.groupBy { it.boundaryMessageId } }
    val activeSummary = branchCompactions.lastOrNull()
    val requestModel = state.requestModelLabel
    val canCompact = state.chatId != null && requestModel != null && state.messages.isNotEmpty() &&
        state.messages.last().id != activeSummary?.boundaryMessageId && !state.isBusy
    val hapticTokenInfoOpen = rememberHapticClick { isTokenInfoOpen = true }
    var pendingAttachmentKind by remember { mutableStateOf(MessageAttachmentKind.IMAGE) }
    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { onAttachmentSelected(it, pendingAttachmentKind) }
    }
    TransientSnackbar(
        message = state.error,
        snackbarHostState = snackbarHostState,
        onShown = onErrorShown
    )
    StreamingResponseHaptics(
        messages = state.messages,
        isSending = state.isSending,
        enabled = state.streamingHapticsEnabled
    )

    LaunchedEffect(state.chatId, state.messages.size) {
        if (state.messages.isNotEmpty()) {
            if (hasPositionedInitialMessages) {
                listState.animateScrollToItem(state.messages.lastIndex)
            } else {
                listState.scrollToItem(state.messages.lastIndex)
                hasPositionedInitialMessages = true
            }
        }
    }

    val observedWebSearchState = remember { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
    LaunchedEffect(state.modelSettings.webSearchEnabled) {
        val previous = observedWebSearchState.value
        observedWebSearchState.value = state.modelSettings.webSearchEnabled
        if (previous != null && previous != state.modelSettings.webSearchEnabled) {
            snackbarHostState.showSnackbar(
                if (state.modelSettings.webSearchEnabled) "Веб-поиск включен" else "Веб-поиск отключен"
            )
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SafeSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    MarkdownInlineText(
                        markdown = if (state.chatId == null) "Новый чат" else state.chatTitle.ifBlank { "Чат" },
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = hapticBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(
                        onClick = hapticTokenInfoOpen
                    ) {
                        Icon(Icons.Filled.AttachMoney, contentDescription = "Счетчики токенов")
                    }
                    IconButton(
                        onClick = hapticModelInfoOpen,
                        enabled = state.selectedModelId != null
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = "Лимиты модели")
                    }
                    IconButton(
                        onClick = hapticModelSettingsOpen,
                        enabled = state.selectedModelId != null && !state.isCompacting
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Настройки модели")
                    }
                    Box {
                        IconButton(onClick = rememberHapticClick { isChatMenuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Меню чата")
                        }
                        DropdownMenu(expanded = isChatMenuOpen, onDismissRequest = { isChatMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Сжать контекст") },
                                leadingIcon = { Icon(Icons.Default.Summarize, contentDescription = null) },
                                enabled = canCompact,
                                onClick = {
                                    isChatMenuOpen = false
                                    isCompactionDialogOpen = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ChatSelectors(
                models = state.availableModels,
                roles = state.availableRoles,
                selectedModelId = state.selectedModelId,
                selectedModelLabel = state.requestModelLabel.takeIf { state.redirectedFromModelId != null },
                selectedRoleId = state.selectedRoleId,
                onModelSelected = onModelSelected,
                onRoleSelected = onRoleSelected,
                activeCharacters = state.characterCards.count { state.characterSelections[it.id] == true },
                charactersEnabled = !state.isBusy,
                onOpenCharacters = { isCharacterPickerOpen = true }
            )
            state.redirectedFromModelId?.let { originalModelId ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "API xAI перенаправляет запросы с $originalModelId на $GROK_43_MODEL_NAME. " +
                            "Оценка стоимости рассчитана по тарифу $GROK_43_MODEL_NAME.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
            if (state.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (state.isCompacting) {
                Text("Сжимаем контекст…", modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            if (state.messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Напишите первое сообщение",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = state.messages,
                            key = { it.id }
                        ) { message ->
                            val isLastMessage = message.id == state.messages.lastOrNull()?.id
                            Column(Modifier.fillMaxWidth()) {
                                MessageBubble(
                                    message = message,
                                    isPending = state.isSending &&
                                        isLastMessage &&
                                        message.role == MessageRole.ASSISTANT &&
                                        message.content.isBlank() &&
                                        message.reasoningContent.isNullOrBlank(),
                                    canRegenerate = !state.isBusy && message.role == MessageRole.ASSISTANT,
                                    canResend = !state.isBusy && message.role == MessageRole.USER,
                                    canEdit = !state.isBusy,
                                    onCopy = { text -> clipboardManager.setText(AnnotatedString(text)) },
                                    onRegenerate = { onRegenerate(message.id) },
                                    onResend = { onResendMessage(message.id) },
                                    onPreviousVersion = { onSwitchMessageVersion(message.id, -1) },
                                    onNextVersion = { onSwitchMessageVersion(message.id, 1) },
                                    onEdit = { text -> onUpdateMessage(message.id, text) },
                                    onDelete = { onDeleteMessage(message.id) }
                                )
                                markersByMessage[message.id].orEmpty().forEach { summary ->
                                    TextButton(
                                        onClick = { openedSummaryId = summary.id },
                                        modifier = Modifier.align(Alignment.CenterHorizontally)
                                    ) {
                                        Icon(Icons.Default.Summarize, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Text("Контекст сжат", modifier = Modifier.padding(start = 8.dp))
                                    }
                                }
                            }
                        }
                    }
                    ChatNavigationButtons(
                        messages = state.messages,
                        listState = listState,
                        chatViewportHeight = maxHeight,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
            ChatInput(
                inputText = state.inputText,
                attachments = state.pendingAttachments,
                supportsImageAttachments = state.supportsImageAttachments,
                supportsDocumentAttachments = state.supportsDocumentAttachments,
                webSearchEnabled = state.modelSettings.webSearchEnabled,
                isSending = state.isSending,
                isCompacting = state.isCompacting,
                onInputChange = onInputChange,
                onWebSearchEnabledChange = onWebSearchEnabledChange,
                onPickAttachment = { kind ->
                    pendingAttachmentKind = kind
                    attachmentPicker.launch(kind.openDocumentMimeTypes())
                },
                onRemoveAttachment = onRemoveAttachment,
                onSend = onSend,
                onStopSending = onStopSending
            )
        }
    }

    if (isCharacterPickerOpen) {
        CharacterPickerDialog(
            cards = state.characterCards,
            selections = state.characterSelections,
            onSelection = onCharacterSelection,
            onOpenLibrary = {
                isCharacterPickerOpen = false
                onOpenCharacters()
            },
            onDismiss = { isCharacterPickerOpen = false }
        )
    }

    if (isCompactionDialogOpen && requestModel != null) {
        CompactChatDialog(
            model = requestModel,
            prompts = state.compactionPrompts,
            onSelectPrompt = onCompactionPromptSelected,
            onConfirm = {
                isCompactionDialogOpen = false
                onCompactChat()
            },
            onDismiss = { isCompactionDialogOpen = false }
        )
    }

    branchCompactions.firstOrNull { it.id == openedSummaryId }?.let { summary ->
        ChatSummaryDialog(
            summary = summary,
            canUndo = !state.isBusy && summary.id == activeSummary?.id,
            onUndo = {
                openedSummaryId = null
                onUndoCompaction(summary.id)
            },
            onDismiss = { openedSummaryId = null }
        )
    }

    if (state.isModelInfoOpen) {
        ModelInfoDialog(
            modelId = state.requestModelLabel,
            limits = state.selectedModelLimits,
            onDismiss = { onModelInfoOpenChange(false) }
        )
    }

    if (isTokenInfoOpen) {
        TokenInfoDialog(
            chatTokenCount = state.chatTokenCount,
            cachedTokenCount = state.cachedTokenCount,
            lastPromptTokenCount = state.lastPromptTokenCount,
            lastCompletionTokenCount = state.lastCompletionTokenCount,
            lastCachedTokenCount = state.lastCachedTokenCount,
            lastReasoningTokenCount = state.lastReasoningTokenCount,
            totalPromptTokenCount = state.totalPromptTokenCount,
            totalCompletionTokenCount = state.totalCompletionTokenCount,
            totalImageTokenCount = state.totalImageTokenCount,
            totalReasoningTokenCount = state.totalReasoningTokenCount,
            accumulatedCostMicros = state.accumulatedCostMicros,
            lastRequestCostMicros = state.lastRequestCostMicros,
            nextPromptCostMicros = state.nextPromptCostMicros,
            hasSelectedModelPromptPrice = state.hasSelectedModelPromptPrice,
            inputTokenCount = state.inputTokenCount,
            onDismiss = { isTokenInfoOpen = false }
        )
    }

    if (state.isModelSettingsOpen) {
        ModelSettingsDialog(
            modelId = state.selectedModelId,
            settings = state.modelSettings,
            limits = state.selectedModelLimits,
            onDismiss = { onModelSettingsOpenChange(false) },
            onMaxTokensChange = onMaxTokensChange,
            onTemperatureChange = onTemperatureChange,
            onTopPChange = onTopPChange,
            onFrequencyPenaltyChange = onFrequencyPenaltyChange,
            onPresencePenaltyChange = onPresencePenaltyChange,
            onReasoningEffortChange = onReasoningEffortChange,
            onContextMessageLimitChange = onContextMessageLimitChange,
            onReset = onResetModelSettings
        )
    }
}

private data class ChatNavigationPlacement(
    val alignStart: Boolean,
    val yFraction: Float
)

@Composable
private fun ChatNavigationButtons(
    messages: List<Message>,
    listState: LazyListState,
    chatViewportHeight: Dp,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    if (!listState.canScrollBackward && !listState.canScrollForward) return
    val placement by remember(messages, listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            val viewportStart = layoutInfo.viewportStartOffset
            val viewportEnd = layoutInfo.viewportEndOffset
            val viewportHeightPx = (viewportEnd - viewportStart).coerceAtLeast(1)
            val viewportCenter = viewportStart + viewportHeightPx / 2
            val anchorItem = visibleItems.minByOrNull { item ->
                abs(item.offset + item.size / 2 - viewportCenter)
            }
            val anchorIndex = anchorItem?.index
                ?: listState.firstVisibleItemIndex
            val anchorMessage = messages.getOrNull(anchorIndex)
            val alignStart = anchorMessage?.role == MessageRole.USER
            val anchorCenter = anchorItem?.let { it.offset + it.size / 2 }
                ?: viewportCenter
            val yFraction = ((anchorCenter - viewportStart).toFloat() / viewportHeightPx)
                .coerceIn(0.25f, 0.75f)

            ChatNavigationPlacement(
                alignStart = alignStart,
                yFraction = yFraction
            )
        }
    }
    val columnHeight = 88.dp
    val targetY = chatViewportHeight * placement.yFraction - columnHeight / 2
    val minY = chatViewportHeight * 0.25f - columnHeight / 2
    val maxY = chatViewportHeight * 0.75f - columnHeight / 2
    val yOffset = targetY.coerceIn(minY, maxY)
    val jumpToStart = rememberHapticClick(UiHapticSignal.Selection) {
        coroutineScope.launch {
            listState.animateScrollToItem(0)
        }
    }
    val jumpToEnd = rememberHapticClick(UiHapticSignal.Selection) {
        coroutineScope.launch {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = if (placement.alignStart) Alignment.TopStart else Alignment.TopEnd
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .offset(y = yOffset),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SmallFloatingActionButton(
                onClick = jumpToStart,
                modifier = Modifier.size(40.dp),
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Icon(
                    Icons.Filled.ArrowUpward,
                    contentDescription = "К началу чата"
                )
            }
            SmallFloatingActionButton(
                onClick = jumpToEnd,
                modifier = Modifier.size(40.dp),
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Icon(
                    Icons.Filled.ArrowDownward,
                    contentDescription = "К концу чата"
                )
            }
        }
    }
}

@Composable
private fun TokenInfoDialog(
    chatTokenCount: Int,
    cachedTokenCount: Int,
    lastPromptTokenCount: Int,
    lastCompletionTokenCount: Int,
    lastCachedTokenCount: Int,
    lastReasoningTokenCount: Int,
    totalPromptTokenCount: Int,
    totalCompletionTokenCount: Int,
    totalImageTokenCount: Int,
    totalReasoningTokenCount: Int,
    accumulatedCostMicros: Long,
    lastRequestCostMicros: Long,
    nextPromptCostMicros: Long,
    hasSelectedModelPromptPrice: Boolean,
    inputTokenCount: Int,
    onDismiss: () -> Unit
) {
    val hapticDismiss = rememberHapticClick(onDismiss)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Стоимость и токены") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LimitRow("Накопленная стоимость", accumulatedCostMicros.toUsdCost())
                LimitRow("Последний запрос", lastRequestCostMicros.toUsdCost())
                LimitRow(
                    "Следующая отправка",
                    if (hasSelectedModelPromptPrice) {
                        "${nextPromptCostMicros.toUsdCost()} за вход"
                    } else {
                        "цена ввода не задана"
                    }
                )
                Text(
                    text = "Оценка следующей отправки считает только входной контекст. Итоговая стоимость ответа появится после usage от API.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                LimitRow("Ввод", "$inputTokenCount токенов")
                LimitRow("Всего", "${chatTokenCount + inputTokenCount} токенов")
                LimitRow("Кэш", "$cachedTokenCount токенов")
                if (totalPromptTokenCount > 0 || totalCompletionTokenCount > 0) {
                    LimitRow("API вход всего", "$totalPromptTokenCount токенов")
                    LimitRow("API вывод всего", "$totalCompletionTokenCount токенов")
                }
                if (totalImageTokenCount > 0) {
                    LimitRow("Image-токены всего", "$totalImageTokenCount токенов")
                }
                if (totalReasoningTokenCount > 0) {
                    LimitRow("Рассуждение всего", "$totalReasoningTokenCount токенов")
                }
                HorizontalDivider()
                LimitRow("Последний запрос: кэш", "$lastCachedTokenCount токенов")
                LimitRow("Последний запрос: вход", "$lastPromptTokenCount токенов")
                LimitRow("Последний ответ", "$lastCompletionTokenCount токенов")
                if (lastReasoningTokenCount > 0) {
                    LimitRow("Последнее рассуждение", "$lastReasoningTokenCount токенов")
                }
                Text(
                    text = "«Всего» — локальная оценка текста в активной ветке чата. «Последний запрос: вход» — фактический prompt/input_tokens, который вернул API для последней отправки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = hapticDismiss) {
                Text("ОК")
            }
        }
    )
}

@Composable
private fun ChatSelectors(
    models: List<AiModel>,
    roles: List<ModelRole>,
    selectedModelId: String?,
    selectedModelLabel: String?,
    selectedRoleId: Long?,
    onModelSelected: (String) -> Unit,
    onRoleSelected: (Long) -> Unit,
    activeCharacters: Int,
    charactersEnabled: Boolean,
    onOpenCharacters: () -> Unit
) {
    val selectedModel = models.firstOrNull { it.id == selectedModelId }
    val selectedRole = roles.firstOrNull { it.id == selectedRoleId }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChatPicker(
            title = "Модель",
            icon = Icons.Outlined.Layers,
            label = selectedModelLabel ?: selectedModel?.name
                ?.replaceFirst(Regex("^grok-"), "Grok ")
                ?.replace("-non-reasoning", " NR")
                ?.replace("-reasoning", " R")
                ?: if (models.isEmpty()) "Нет моделей" else "Модель",
            options = models,
            selected = selectedModel,
            name = { it.name },
            onSelect = { onModelSelected(it.id) },
            modifier = Modifier.weight(0.44f),
            highlighted = true
        )
        ChatPicker(
            title = "Роль",
            icon = Icons.Outlined.Person,
            label = selectedRole?.name ?: if (roles.isEmpty()) "Нет ролей" else "Роль",
            options = roles,
            selected = selectedRole,
            name = { it.name },
            onSelect = { onRoleSelected(it.id) },
            modifier = Modifier.weight(0.56f)
        )
        IconButton(onClick = rememberHapticClick(onOpenCharacters), enabled = charactersEnabled) {
            BadgedBox(badge = { if (activeCharacters > 0) Badge { Text(activeCharacters.toString()) } }) {
                Icon(Icons.Default.Groups, contentDescription = "Персонажи")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChatPicker(
    title: String,
    icon: ImageVector,
    label: String,
    options: List<T>,
    selected: T?,
    name: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier,
    highlighted: Boolean = false
) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        onClick = rememberHapticClick(UiHapticSignal.Selection) { open = true },
        enabled = options.isNotEmpty(),
        shape = CircleShape,
        color = if (highlighted) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (highlighted) colors.onPrimaryContainer else colors.onSurfaceVariant
    ) {
        Row(
            modifier = Modifier.heightIn(min = 36.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            Icon(icon, contentDescription = title, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }) {
            Text(title, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium)
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(options) { option ->
                    val active = option == selected
                    DropdownMenuItem(
                        text = { Text(name(option), color = if (active) colors.primary else colors.onSurface) },
                        trailingIcon = if (active) {
                            { Icon(Icons.Filled.Check, contentDescription = "Выбрано", tint = colors.primary) }
                        } else null,
                        onClick = rememberHapticClick(UiHapticSignal.Selection) {
                            open = false
                            onSelect(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatInput(
    inputText: String,
    attachments: List<MessageAttachment>,
    supportsImageAttachments: Boolean,
    supportsDocumentAttachments: Boolean,
    webSearchEnabled: Boolean,
    isSending: Boolean,
    isCompacting: Boolean,
    onInputChange: (String) -> Unit,
    onWebSearchEnabledChange: (Boolean) -> Unit,
    onPickAttachment: (MessageAttachmentKind) -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    onSend: () -> Unit,
    onStopSending: () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val toggleWebSearch = rememberHapticClick(UiHapticSignal.Toggle) {
        onWebSearchEnabledChange(!webSearchEnabled)
    }
    val sendAndHideKeyboard = {
        keyboardController?.hide()
        onSend()
    }
    val hapticSendOrStop = rememberHapticClick(
        if (isSending) UiHapticSignal.Destructive else UiHapticSignal.Confirm,
        if (isSending) onStopSending else sendAndHideKeyboard
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        if (attachments.isNotEmpty()) {
            AttachmentChips(
                attachments = attachments,
                onRemoveAttachment = onRemoveAttachment,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(25.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Row(
                    modifier = Modifier.heightIn(min = 50.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        AttachmentMenuButton(
                            enabled = !isSending && !isCompacting && (supportsImageAttachments || supportsDocumentAttachments),
                            supportsImageAttachments = supportsImageAttachments,
                            supportsDocumentAttachments = supportsDocumentAttachments,
                            onPickAttachment = onPickAttachment
                        )
                    }
                    val style = MaterialTheme.typography.bodyLarge
                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Default
                        ),
                        maxLines = 6,
                        decorationBox = { field ->
                            Box {
                                if (inputText.isEmpty()) Text("Сообщение", style = style)
                                field()
                            }
                        }
                    )
                    IconButton(onClick = toggleWebSearch, enabled = !isSending && !isCompacting) {
                        Icon(
                            Icons.Filled.Public,
                            contentDescription = if (webSearchEnabled) "Отключить веб-поиск" else "Включить веб-поиск",
                            tint = if (webSearchEnabled) MaterialTheme.colorScheme.primary
                                else androidx.compose.material3.LocalContentColor.current
                        )
                    }
                }
            }
            FilledIconButton(
                modifier = Modifier.size(50.dp),
                onClick = hapticSendOrStop,
                enabled = !isCompacting && (isSending || inputText.isNotBlank() || attachments.isNotEmpty())
            ) {
                if (isSending) {
                    Icon(Icons.Filled.Stop, contentDescription = "Остановить")
                } else {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Отправить")
                }
            }
        }
    }
}

@Composable
private fun AttachmentMenuButton(
    enabled: Boolean,
    supportsImageAttachments: Boolean,
    supportsDocumentAttachments: Boolean,
    onPickAttachment: (MessageAttachmentKind) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val hapticOpen = rememberHapticClick { expanded = true }
    IconButton(
        onClick = hapticOpen,
        enabled = enabled
    ) {
        Icon(Icons.Filled.Add, contentDescription = "Прикрепить файл")
    }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false }
    ) {
        if (supportsImageAttachments) {
            DropdownMenuItem(
                text = { Text("Изображение") },
                leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null) },
                onClick = {
                    expanded = false
                    onPickAttachment(MessageAttachmentKind.IMAGE)
                }
            )
        }
        if (supportsDocumentAttachments) {
            DropdownMenuItem(
                text = { Text("Документ") },
                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                onClick = {
                    expanded = false
                    onPickAttachment(MessageAttachmentKind.DOCUMENT)
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttachmentChips(
    attachments: List<MessageAttachment>,
    onRemoveAttachment: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        attachments.forEachIndexed { index, attachment ->
            androidx.compose.material3.InputChip(
                selected = false,
                onClick = {},
                label = {
                    Text(
                        text = attachment.displayName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (attachment.kind == MessageAttachmentKind.IMAGE) {
                            Icons.Filled.Image
                        } else {
                            Icons.Filled.Description
                        },
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    IconButton(onClick = { onRemoveAttachment(index) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Убрать вложение")
                    }
                }
            )
        }
    }
}

private fun MessageAttachmentKind.openDocumentMimeTypes(): Array<String> {
    return when (this) {
        MessageAttachmentKind.IMAGE -> arrayOf("image/jpeg", "image/png")
        MessageAttachmentKind.DOCUMENT -> arrayOf(
            "text/*",
            "application/pdf",
            "application/json",
            "application/xml",
            "application/octet-stream"
        )
        MessageAttachmentKind.VIDEO -> arrayOf("video/*")
    }
}

@Composable
private fun ModelInfoDialog(
    modelId: String?,
    limits: ModelLimits?,
    onDismiss: () -> Unit
) {
    val hapticDismiss = rememberHapticClick(onDismiss)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(modelId ?: "Модель") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (limits == null) {
                    Text("Для этой модели в приложении пока нет проверенного описания лимитов.")
                    Text(
                        text = "Источник для проверки: ${XaiModelLimits.sourceForRateLimitDetails()}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    return@Column
                }
                LimitRow("Контекст", limits.contextWindowTokens?.let { "$it токенов" } ?: "Нет в ответе API")
                LimitRow("Лимит запросов", limits.publicRateLimit)
                LimitRow("Цена ввода", "${limits.inputPricePerMillion} / 1 млн токенов")
                limits.cachedInputPricePerMillion?.let {
                    LimitRow("Цена кэшированного ввода", "$it / 1 млн токенов")
                }
                LimitRow("Цена вывода", "${limits.outputPricePerMillion} / 1 млн токенов")
                limits.imagePrice?.let {
                    LimitRow("Цена изображения", "$it / изображение")
                }
                HorizontalDivider()
                limits.notes.forEach { note ->
                    Text("• $note", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = "Источник: ${limits.sourceLabel} (${limits.sourceUrl})",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = hapticDismiss) {
                Text("ОК")
            }
        }
    )
}

@Composable
private fun LimitRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ModelSettingsDialog(
    modelId: String?,
    settings: ChatModelSettings,
    limits: ModelLimits?,
    onDismiss: () -> Unit,
    onMaxTokensChange: (Int?) -> Unit,
    onTemperatureChange: (Double?) -> Unit,
    onTopPChange: (Double?) -> Unit,
    onFrequencyPenaltyChange: (Double?) -> Unit,
    onPresencePenaltyChange: (Double?) -> Unit,
    onReasoningEffortChange: (ReasoningEffort?) -> Unit,
    onContextMessageLimitChange: (Int) -> Unit,
    onReset: () -> Unit
) {
    val hapticDismiss = rememberHapticClick(onDismiss)
    val hapticReset = rememberHapticClick(UiHapticSignal.Destructive, onReset)
    val hapticReasoningReset = rememberHapticClick(UiHapticSignal.Destructive) {
        onReasoningEffortChange(null)
    }
    val maxContext = limits?.contextWindowTokens ?: 131_072
    val normalizedModelId = modelId.orEmpty().lowercase()
    val isGrok420MultiAgent = normalizedModelId.startsWith("grok-4.20-multi-agent")
    val reasoningEffortOptions = modelId.reasoningEffortOptions()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки модели") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = modelId.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ContextMessageLimitSetting(
                    value = settings.contextMessageLimit,
                    onValueChange = onContextMessageLimitChange
                )
                if (isGrok420MultiAgent) {
                    DropdownSelector(
                        label = "Количество агентов",
                        options = reasoningEffortOptions,
                        selectedOption = when (settings.reasoningEffort) {
                            ReasoningEffort.LOW, ReasoningEffort.MEDIUM -> ReasoningEffort.LOW
                            ReasoningEffort.HIGH, ReasoningEffort.XHIGH -> ReasoningEffort.HIGH
                            null -> null
                        },
                        optionLabel = {
                            if (it == ReasoningEffort.LOW) "4 агента" else "16 агентов"
                        },
                        onOptionSelected = onReasoningEffortChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = hapticReasoningReset) {
                        Text("Сбросить выбор агентов")
                    }
                }
                if (isGrok420MultiAgent) {
                    Text(
                        text = "xAI сопоставляет 4 агентов с reasoning.effort=low/medium, а 16 агентов - с high/xhigh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Максимум токенов ответа не поддерживается для multi-agent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    NumericTextSetting(
                        label = "Максимум токенов ответа",
                        value = settings.maxTokens,
                        placeholder = "По умолчанию API",
                        onValueChange = onMaxTokensChange,
                        maxValue = maxContext
                    )
                }
                SliderSetting(
                    label = "Температура",
                    value = settings.temperature,
                    defaultValue = 1.0,
                    valueRange = 0f..2f,
                    steps = 19,
                    onValueChange = onTemperatureChange
                )
                SliderSetting(
                    label = "Top P",
                    value = settings.topP,
                    defaultValue = 1.0,
                    valueRange = 0f..1f,
                    steps = 19,
                    onValueChange = onTopPChange
                )
                if (!isGrok420MultiAgent) {
                    SliderSetting(
                        label = "Штраф частоты",
                        value = settings.frequencyPenalty,
                        defaultValue = 0.0,
                        valueRange = -2f..2f,
                        steps = 39,
                        onValueChange = onFrequencyPenaltyChange
                    )
                    SliderSetting(
                        label = "Штраф присутствия",
                        value = settings.presencePenalty,
                        defaultValue = 0.0,
                        valueRange = -2f..2f,
                        steps = 39,
                        onValueChange = onPresencePenaltyChange
                    )
                }
                if (reasoningEffortOptions.isNotEmpty() && !isGrok420MultiAgent) {
                    DropdownSelector(
                        label = "Глубина рассуждения",
                        options = reasoningEffortOptions,
                        selectedOption = settings.reasoningEffort,
                        optionLabel = { it.label },
                        onOptionSelected = onReasoningEffortChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = hapticReasoningReset) {
                        Text("Сбросить глубину рассуждения")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = hapticDismiss) {
                Text("Готово")
            }
        },
        dismissButton = {
            TextButton(onClick = hapticReset) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null)
                Spacer(Modifier.padding(2.dp))
                Text("Сброс")
            }
        }
    )
}

@Composable
private fun ContextMessageLimitSetting(
    value: Int,
    onValueChange: (Int) -> Unit
) {
    val hapticValueChange = rememberHapticValueChange<Float>(UiHapticSignal.Selection) { raw ->
        onValueChange(raw.roundToInt().coerceIn(0, 99))
    }
    Column {
        Text("Сообщений в контексте", style = MaterialTheme.typography.labelLarge)
        Text(
            text = if (value == 0) "Без ограничения" else "Последние $value сообщений",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value.toFloat(),
            onValueChange = hapticValueChange,
            valueRange = 0f..99f,
            steps = 98
        )
    }
}

@Composable
private fun NumericTextSetting(
    label: String,
    value: Int?,
    placeholder: String,
    onValueChange: (Int?) -> Unit,
    maxValue: Int
) {
    OutlinedTextField(
        value = value?.toString().orEmpty(),
        onValueChange = { text ->
            val digits = text.filter { it.isDigit() }
            onValueChange(digits.toIntOrNull()?.coerceIn(1, maxValue))
        },
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SliderSetting(
    label: String,
    value: Double?,
    defaultValue: Double,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Double?) -> Unit
) {
    val enabled = value != null
    val sliderValue = (value ?: defaultValue).toFloat()
    val hapticEnabledChange = rememberHapticValueChange<Boolean> { checked ->
        onValueChange(if (checked) defaultValue else null)
    }
    val hapticSliderChange = rememberHapticValueChange<Float>(UiHapticSignal.Selection) { raw ->
        val rounded = (raw * 100).roundToInt() / 100.0
        onValueChange(rounded)
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = enabled,
                onCheckedChange = hapticEnabledChange
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                Text(
                    text = value?.let { ((it * 100).roundToInt() / 100.0).toString() }
                        ?: "По умолчанию API",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Slider(
            value = sliderValue,
            onValueChange = hapticSliderChange,
            enabled = enabled,
            valueRange = valueRange,
            steps = steps
        )
        Spacer(modifier = Modifier.height(2.dp))
    }
}

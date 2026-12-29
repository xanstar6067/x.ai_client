package com.adam.xai_client.ui.chat

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.adam.xai_client.AppContainer
import com.adam.xai_client.data.repository.ChatAttachmentStorage
import com.adam.xai_client.data.repository.ChatRepository
import com.adam.xai_client.data.repository.ModelRepository
import com.adam.xai_client.data.repository.RoleRepository
import com.adam.xai_client.data.repository.SettingsRepository
import com.adam.xai_client.domain.model.AiModel
import com.adam.xai_client.domain.model.ChatModelSettings
import com.adam.xai_client.domain.model.GROK_43_MODEL_ID
import com.adam.xai_client.domain.model.GROK_43_MODEL_NAME
import com.adam.xai_client.domain.model.Message
import com.adam.xai_client.domain.model.MessageAttachment
import com.adam.xai_client.domain.model.MessageAttachmentKind
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.ModelLimits
import com.adam.xai_client.domain.model.ModelRole
import com.adam.xai_client.domain.model.ReasoningEffort
import com.adam.xai_client.domain.model.reasoningEffortOptions
import com.adam.xai_client.domain.model.redirectsToGrok43
import com.adam.xai_client.domain.model.XaiModelLimits
import com.adam.xai_client.domain.model.estimatedPromptCostMicros
import com.adam.xai_client.domain.model.isTextChatModel
import com.adam.xai_client.domain.model.supportsFileAttachments
import com.adam.xai_client.domain.model.supportsImageInput
import com.adam.xai_client.domain.model.withChatTokenPricing
import com.adam.xai_client.domain.token.TokenCounter
import com.adam.xai_client.domain.usecase.MessageSendFailedException
import com.adam.xai_client.domain.usecase.SendMessageUseCase
import com.adam.xai_client.ui.components.toUserMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class ChatUiState(
    val chatId: Long? = null,
    val chatTitle: String = "",
    val messages: List<Message> = emptyList(),
    val inputText: String = "",
    val selectedModelId: String? = null,
    val selectedRoleId: Long? = null,
    val modelSettings: ChatModelSettings = ChatModelSettings(),
    val selectedModelLimits: ModelLimits? = null,
    val pendingAttachments: List<MessageAttachment> = emptyList(),
    val supportsImageAttachments: Boolean = false,
    val supportsDocumentAttachments: Boolean = false,
    val chatTokenCount: Int = 0,
    val cachedTokenCount: Int = 0,
    val totalPromptTokenCount: Int = 0,
    val totalCompletionTokenCount: Int = 0,
    val totalImageTokenCount: Int = 0,
    val totalReasoningTokenCount: Int = 0,
    val lastPromptTokenCount: Int = 0,
    val lastCompletionTokenCount: Int = 0,
    val lastCachedTokenCount: Int = 0,
    val lastReasoningTokenCount: Int = 0,
    val accumulatedCostMicros: Long = 0,
    val lastRequestCostMicros: Long = 0,
    val nextPromptCostMicros: Long = 0,
    val hasSelectedModelPromptPrice: Boolean = false,
    val inputTokenCount: Int = 0,
    val availableModels: List<AiModel> = emptyList(),
    val availableRoles: List<ModelRole> = emptyList(),
    val streamingHapticsEnabled: Boolean = true,
    val isSending: Boolean = false,
    val isModelInfoOpen: Boolean = false,
    val isModelSettingsOpen: Boolean = false,
    val error: String? = null
) {
    val redirectedFromModelId: String?
        get() = selectedModelId?.takeIf { it.redirectsToGrok43() }

    val requestModelLabel: String?
        get() = if (redirectedFromModelId != null) GROK_43_MODEL_NAME else selectedModelId
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val initialChatId: Long?,
    private val attachmentStorage: ChatAttachmentStorage,
    private val chatRepository: ChatRepository,
    private val modelRepository: ModelRepository,
    private val roleRepository: RoleRepository,
    private val settingsRepository: SettingsRepository,
    private val sendMessageUseCase: SendMessageUseCase,
    private val tokenCounter: TokenCounter
) : ViewModel() {
    private val chatIdFlow = MutableStateFlow(initialChatId)
    private val _uiState = MutableStateFlow(ChatUiState(chatId = initialChatId))
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var latestModels: List<AiModel> = emptyList()
    private var sendJob: Job? = null
    private var chatContextUpdateJob: Job? = null

    private fun queueChatContextUpdate(update: suspend () -> Unit) {
        val previousUpdate = chatContextUpdateJob
        chatContextUpdateJob = viewModelScope.launch {
            previousUpdate?.join()
            update()
        }
    }

    init {
        viewModelScope.launch {
            roleRepository.ensureBuiltInRole()
            if (initialChatId == null) {
                val lastModel = settingsRepository.lastSelectedModelId.first()
                val lastRole = settingsRepository.lastSelectedRoleId.first()
                    ?: roleRepository.getDefaultRole()?.id
                _uiState.update {
                    it.copy(
                        selectedModelId = lastModel,
                        selectedRoleId = lastRole
                    )
                }
                updateAvailableModels(lastModel)
            }
        }

        viewModelScope.launch {
            chatIdFlow.flatMapLatest { chatRepository.observeChat(it) }
                .collect { chat ->
                    if (chat != null) {
                        _uiState.update {
                            it.copy(
                                chatId = chat.id,
                                chatTitle = chat.title,
                                selectedModelId = chat.selectedModelId ?: it.selectedModelId,
                                selectedRoleId = chat.selectedRoleId ?: it.selectedRoleId,
                                cachedTokenCount = chat.cachedTokenCount,
                                totalPromptTokenCount = chat.totalPromptTokenCount,
                                totalCompletionTokenCount = chat.totalCompletionTokenCount,
                                totalImageTokenCount = chat.totalImageTokenCount,
                                totalReasoningTokenCount = chat.totalReasoningTokenCount,
                                lastPromptTokenCount = chat.lastPromptTokenCount,
                                lastCompletionTokenCount = chat.lastCompletionTokenCount,
                                lastCachedTokenCount = chat.lastCachedTokenCount,
                                lastReasoningTokenCount = chat.lastReasoningTokenCount,
                                accumulatedCostMicros = chat.accumulatedCostMicros,
                                lastRequestCostMicros = chat.lastRequestCostMicros
                            ).withEstimatedNextPromptCost()
                        }
                        updateAvailableModels(chat.selectedModelId)
                    }
                }
        }

        viewModelScope.launch {
            chatIdFlow.flatMapLatest { chatRepository.observeMessages(it) }
                .collectLatest { messages ->
                    updateMessages(messages)

                    if (_uiState.value.isSending) return@collectLatest
                    val messagesWithTokenCounts = withContext(Dispatchers.Default) {
                        messages.withMissingTokenCountsCalculated(tokenCounter)
                    }
                    if (messagesWithTokenCounts != messages) {
                        updateMessages(messagesWithTokenCounts)
                    }
                }
        }

        viewModelScope.launch {
            chatIdFlow.flatMapLatest { chatRepository.observeModelSettings(it) }
                .collect { settings ->
                    _uiState.update { state ->
                        val normalized = settings.normalizedForModel(state.selectedModelId)
                        state.copy(modelSettings = normalized).withEstimatedNextPromptCost()
                    }
                }
        }

        viewModelScope.launch {
            modelRepository.models.collect { models ->
                latestModels = models
                val selectedModelId = _uiState.value.selectedModelId
                    ?.takeIf { it.isTextChatModelId(models) }
                    ?: models.firstOrNull { it.isEnabledForChat && it.isTextChatModel() }?.id
                _uiState.update {
                    it.copy(
                        selectedModelId = selectedModelId,
                        selectedModelLimits = limitsForModelId(selectedModelId),
                        supportsImageAttachments = supportsImageAttachments(selectedModelId),
                        supportsDocumentAttachments = supportsDocumentAttachments(selectedModelId),
                        modelSettings = it.modelSettings.normalizedForModel(selectedModelId)
                    ).withEstimatedNextPromptCost()
                }
                updateAvailableModels(selectedModelId)
            }
        }

        viewModelScope.launch {
            roleRepository.roles.collect { roles ->
                val selectedRoleId = _uiState.value.selectedRoleId
                    ?.takeIf { id -> roles.any { it.id == id } }
                    ?: roles.firstOrNull { it.isDefault }?.id
                    ?: roles.firstOrNull()?.id
                _uiState.update {
                    it.copy(
                        availableRoles = roles,
                        selectedRoleId = selectedRoleId
                    )
                }
            }
        }

        viewModelScope.launch {
            settingsRepository.streamingHapticsEnabled.collect { enabled ->
                _uiState.update { it.copy(streamingHapticsEnabled = enabled) }
            }
        }
    }

    fun onInputChange(value: String) {
        _uiState.update {
            it.copy(
                inputText = value,
                inputTokenCount = tokenCounter.count(value),
                error = null
            ).withEstimatedNextPromptCost()
        }
    }

    fun updateMessageText(messageId: Long, content: String) {
        queueChatContextUpdate {
            if (content.isBlank()) {
                _uiState.update { it.copy(error = "Нельзя сохранить пустое сообщение.") }
                return@queueChatContextUpdate
            }
            runCatching {
                val message = _uiState.value.messages.firstOrNull { it.id == messageId }
                val tokenCount = withContext(Dispatchers.Default) {
                    tokenCounter.countMessage(content, message?.reasoningContent)
                }
                chatRepository.updateMessageText(
                    messageId = messageId,
                    content = content,
                    reasoningContent = message?.reasoningContent,
                    tokenCount = tokenCount
                )
            }.onFailure { throwable ->
                _uiState.update { it.copy(error = throwable.toUserMessage()) }
            }
        }
    }

    fun deleteMessage(messageId: Long) {
        viewModelScope.launch {
            if (_uiState.value.isSending) return@launch
            runCatching {
                chatRepository.deleteMessage(messageId)
                _uiState.value.chatId?.let { chatRepository.touchChat(it) }
            }.onFailure { throwable ->
                _uiState.update { it.copy(error = throwable.toUserMessage()) }
            }
        }
    }

    fun onModelSelected(modelId: String) {
        _uiState.update {
            it.copy(
                selectedModelId = modelId,
                selectedModelLimits = limitsForModelId(modelId),
                supportsImageAttachments = supportsImageAttachments(modelId),
                supportsDocumentAttachments = supportsDocumentAttachments(modelId),
                modelSettings = it.modelSettings.normalizedForModel(modelId),
                error = null
            ).withEstimatedNextPromptCost()
        }
        updateAvailableModels(modelId)
        val selection = _uiState.value
        queueChatContextUpdate {
            settingsRepository.setLastSelectedModelId(modelId)
            selection.chatId?.let { chatId ->
                chatRepository.updateChatSelection(
                    chatId = chatId,
                    selectedModelId = modelId,
                    selectedRoleId = selection.selectedRoleId
                )
            }
        }
        persistModelSettings()
    }

    fun onRoleSelected(roleId: Long) {
        _uiState.update { it.copy(selectedRoleId = roleId, error = null) }
        val selection = _uiState.value
        queueChatContextUpdate {
            settingsRepository.setLastSelectedRoleId(roleId)
            selection.chatId?.let { chatId ->
                chatRepository.updateChatSelection(
                    chatId = chatId,
                    selectedModelId = selection.selectedModelId,
                    selectedRoleId = roleId
                )
            }
        }
    }

    fun sendMessage() {
        if (sendJob?.isActive == true) return
        sendJob = viewModelScope.launch {
            val outgoingText = _uiState.value.inputText
            val outgoingAttachments = _uiState.value.pendingAttachments
            _uiState.update {
                it.copy(
                    isSending = true,
                    error = null,
                    inputText = "",
                    inputTokenCount = 0,
                    pendingAttachments = emptyList()
                )
            }

            runCatching {
                withTimeout(SEND_TIMEOUT_MS) {
                    chatContextUpdateJob?.join()
                    val state = _uiState.value
                    sendMessageUseCase(
                        chatId = state.chatId,
                        input = outgoingText,
                        selectedModelId = state.selectedModelId,
                        selectedRoleId = state.selectedRoleId,
                        modelSettings = state.modelSettings,
                        attachments = outgoingAttachments,
                        onChatReady = { newChatId ->
                            chatIdFlow.value = newChatId
                            _uiState.update { it.copy(chatId = newChatId) }
                        }
                    )
                }
            }.onSuccess { newChatId ->
                chatIdFlow.value = newChatId
                _uiState.update {
                    it.copy(
                        chatId = newChatId,
                        inputText = "",
                        isSending = false,
                        error = null
                    )
                }
            }.onFailure { throwable ->
                if (throwable is CancellationException) {
                    _uiState.update {
                        it.copy(
                            isSending = false,
                            error = null
                        )
                    }
                    return@launch
                }
                val failedChatId = (throwable as? MessageSendFailedException)?.chatId
                if (failedChatId != null) {
                    chatIdFlow.value = failedChatId
                }
                _uiState.update {
                    it.copy(
                        chatId = failedChatId ?: it.chatId,
                        inputText = if (failedChatId == null) outgoingText else "",
                        inputTokenCount = if (failedChatId == null) tokenCounter.count(outgoingText) else 0,
                        pendingAttachments = if (failedChatId == null) outgoingAttachments else emptyList(),
                        isSending = false,
                        error = throwable.toUserMessage()
                    )
                }
            }.also {
                _uiState.update { it.copy(isSending = false) }
                sendJob = null
            }
        }
    }

    fun stopSending() {
        sendJob?.cancel()
        sendJob = null
        _uiState.update { it.copy(isSending = false, error = null) }
    }

    fun attachFile(uri: Uri, kind: MessageAttachmentKind) {
        viewModelScope.launch {
            val state = _uiState.value
            if (state.isSending) return@launch
            if (kind == MessageAttachmentKind.IMAGE && !state.supportsImageAttachments) {
                _uiState.update { it.copy(error = "Выбранная модель не поддерживает изображения.") }
                return@launch
            }
            if (kind == MessageAttachmentKind.DOCUMENT && !state.supportsDocumentAttachments) {
                _uiState.update { it.copy(error = "Выбранная модель не поддерживает документы.") }
                return@launch
            }
            runCatching { attachmentStorage.copyAttachment(uri, kind) }
                .onSuccess { attachment ->
                    _uiState.update {
                        it.copy(
                            pendingAttachments = (it.pendingAttachments + attachment).takeLast(MAX_ATTACHMENTS),
                            error = null
                        )
                    }
                }
                .onFailure { throwable ->
                    _uiState.update { it.copy(error = throwable.toUserMessage()) }
                }
        }
    }

    fun removePendingAttachment(index: Int) {
        val attachment = _uiState.value.pendingAttachments.getOrNull(index) ?: return
        attachmentStorage.deleteAttachment(attachment)
        _uiState.update {
            it.copy(pendingAttachments = it.pendingAttachments.filterIndexed { i, _ -> i != index })
        }
    }

    fun regenerateLastResponse() {
        val messageId = _uiState.value.messages
            .lastOrNull { it.role == MessageRole.ASSISTANT }
            ?.id
            ?: return
        regenerateResponse(messageId)
    }

    fun regenerateResponse(messageId: Long) {
        if (sendJob?.isActive == true) return
        sendJob = viewModelScope.launch {
            chatContextUpdateJob?.join()
            val state = _uiState.value
            if (state.isSending || state.chatId == null) return@launch

            val assistantIndex = state.messages.indexOfFirst {
                it.id == messageId && it.role == MessageRole.ASSISTANT
            }
            if (assistantIndex <= 0) return@launch

            val userMessage = state.messages
                .take(assistantIndex)
                .lastOrNull { it.role == MessageRole.USER }
                ?: return@launch

            _uiState.update { it.copy(isSending = true, error = null) }
            runCatching {
                withTimeout(SEND_TIMEOUT_MS) {
                    sendMessageUseCase(
                        chatId = state.chatId,
                        input = userMessage.content,
                        selectedModelId = state.selectedModelId,
                        selectedRoleId = state.selectedRoleId,
                        modelSettings = state.modelSettings,
                        addUserMessage = false,
                        parentMessageId = userMessage.id
                    )
                }
            }.onSuccess { newChatId ->
                chatIdFlow.value = newChatId
                _uiState.update {
                    it.copy(chatId = newChatId, isSending = false, error = null)
                }
            }.onFailure { throwable ->
                if (throwable is CancellationException) {
                    _uiState.update { it.copy(isSending = false, error = null) }
                    return@launch
                }
                val failedChatId = (throwable as? MessageSendFailedException)?.chatId
                if (failedChatId != null) {
                    chatIdFlow.value = failedChatId
                }
                _uiState.update {
                    it.copy(
                        chatId = failedChatId ?: it.chatId,
                        isSending = false,
                        error = throwable.toUserMessage()
                    )
                }
            }.also {
                _uiState.update { it.copy(isSending = false) }
                sendJob = null
            }
        }
    }

    fun resendFromUserMessage(messageId: Long) {
        if (sendJob?.isActive == true) return
        sendJob = viewModelScope.launch {
            chatContextUpdateJob?.join()
            val state = _uiState.value
            if (state.isSending || state.chatId == null) return@launch

            val userIndex = state.messages.indexOfFirst {
                it.id == messageId && it.role == MessageRole.USER
            }
            if (userIndex < 0) return@launch

            val userMessage = state.messages[userIndex]

            _uiState.update { it.copy(isSending = true, error = null) }
            runCatching {
                withTimeout(SEND_TIMEOUT_MS) {
                    sendMessageUseCase(
                        chatId = state.chatId,
                        input = userMessage.content,
                        selectedModelId = state.selectedModelId,
                        selectedRoleId = state.selectedRoleId,
                        modelSettings = state.modelSettings,
                        addUserMessage = false,
                        parentMessageId = userMessage.id
                    )
                }
            }.onSuccess { newChatId ->
                chatIdFlow.value = newChatId
                _uiState.update {
                    it.copy(chatId = newChatId, isSending = false, error = null)
                }
            }.onFailure { throwable ->
                if (throwable is CancellationException) {
                    _uiState.update { it.copy(isSending = false, error = null) }
                    return@launch
                }
                val failedChatId = (throwable as? MessageSendFailedException)?.chatId
                if (failedChatId != null) {
                    chatIdFlow.value = failedChatId
                }
                _uiState.update {
                    it.copy(
                        chatId = failedChatId ?: it.chatId,
                        isSending = false,
                        error = throwable.toUserMessage()
                    )
                }
            }.also {
                _uiState.update { it.copy(isSending = false) }
                sendJob = null
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun setModelInfoOpen(isOpen: Boolean) {
        _uiState.update { it.copy(isModelInfoOpen = isOpen) }
    }

    fun setModelSettingsOpen(isOpen: Boolean) {
        _uiState.update { it.copy(isModelSettingsOpen = isOpen) }
    }

    fun updateMaxTokens(maxTokens: Int?) {
        updateModelSettings { current ->
            val limit = limitsForModelId(_uiState.value.selectedModelId)?.contextWindowTokens
            current.copy(maxTokens = maxTokens?.coerceIn(1, limit ?: 131_072))
        }
    }

    fun updateTemperature(temperature: Double?) {
        updateModelSettings { current -> current.copy(temperature = temperature?.coerceIn(0.0, 2.0)) }
    }

    fun updateTopP(topP: Double?) {
        updateModelSettings { current -> current.copy(topP = topP?.coerceIn(0.0, 1.0)) }
    }

    fun updateFrequencyPenalty(frequencyPenalty: Double?) {
        updateModelSettings { current ->
            current.copy(frequencyPenalty = frequencyPenalty?.coerceIn(-2.0, 2.0))
        }
    }

    fun updatePresencePenalty(presencePenalty: Double?) {
        updateModelSettings { current ->
            current.copy(presencePenalty = presencePenalty?.coerceIn(-2.0, 2.0))
        }
    }

    fun updateReasoningEffort(reasoningEffort: ReasoningEffort?) {
        updateModelSettings { it.copy(reasoningEffort = reasoningEffort) }
    }

    fun switchMessageVersion(messageId: Long, direction: Int) {
        viewModelScope.launch {
            val state = _uiState.value
            if (state.isSending) return@launch
            runCatching {
                chatRepository.switchToSiblingVersion(messageId, direction)
            }.onFailure { throwable ->
                _uiState.update { it.copy(error = throwable.toUserMessage()) }
            }
        }
    }

    fun updateContextMessageLimit(contextMessageLimit: Int) {
        updateModelSettings { current ->
            current.copy(contextMessageLimit = contextMessageLimit.coerceIn(0, 99))
        }
    }

    fun updateWebSearchEnabled(enabled: Boolean) {
        updateModelSettings { current ->
            current.copy(webSearchEnabled = enabled)
        }
    }

    fun resetModelSettings() {
        updateModelSettings { ChatModelSettings(chatId = it.chatId) }
    }

    private fun updateAvailableModels(selectedModelId: String?) {
        val enabledModels = latestModels.filter { it.isEnabledForChat && it.isTextChatModel() }
        val selectedModel = selectedModelId?.let { selected ->
            latestModels.firstOrNull { it.id == selected } ?: AiModel(
                id = selected,
                name = selected,
                isEnabledForChat = true
            )
        }?.takeIf { it.isTextChatModel() }
        val effectiveSelectedModel = selectedModel ?: enabledModels.firstOrNull()
        val available = (enabledModels + listOfNotNull(selectedModel))
            .distinctBy { it.id }
            .sortedBy { it.name.lowercase() }
        _uiState.update {
            it.copy(
                availableModels = available,
                selectedModelId = effectiveSelectedModel?.id,
                selectedModelLimits = limitsForModelId(effectiveSelectedModel?.id),
                supportsImageAttachments = supportsImageAttachments(effectiveSelectedModel?.id),
                supportsDocumentAttachments = supportsDocumentAttachments(effectiveSelectedModel?.id)
            ).withEstimatedNextPromptCost()
        }
    }

    private fun updateModelSettings(transform: (ChatModelSettings) -> ChatModelSettings) {
        _uiState.update { state ->
            state.copy(
                modelSettings = transform(state.modelSettings)
                    .copy(chatId = state.chatId)
                    .normalizedForModel(state.selectedModelId),
                error = null
            ).withEstimatedNextPromptCost()
        }
        persistModelSettings()
    }

    private fun persistModelSettings() {
        val state = _uiState.value
        val chatId = state.chatId ?: return
        viewModelScope.launch {
            chatRepository.updateModelSettings(chatId, state.modelSettings.copy(chatId = chatId))
        }
    }

    private fun ChatModelSettings.normalizedForModel(modelId: String?): ChatModelSettings {
        val limit = limitsForModelId(modelId)?.contextWindowTokens
        val isMultiAgent = modelId.isGrok420MultiAgent()
        return copy(
            maxTokens = maxTokens
                ?.takeUnless { isMultiAgent }
                ?.coerceIn(1, limit ?: 131_072),
            frequencyPenalty = frequencyPenalty.takeUnless { isMultiAgent },
            presencePenalty = presencePenalty.takeUnless { isMultiAgent },
            reasoningEffort = reasoningEffort.takeIf {
                isMultiAgent || it in modelId.reasoningEffortOptions()
            },
            contextMessageLimit = contextMessageLimit.coerceIn(0, 99),
            webSearchEnabled = webSearchEnabled
        )
    }

    private fun String?.isGrok420MultiAgent(): Boolean {
        return orEmpty().lowercase().startsWith("grok-4.20-multi-agent")
    }

    private fun limitsForModelId(modelId: String?): ModelLimits? {
        if (modelId.redirectsToGrok43()) return XaiModelLimits.forModel(GROK_43_MODEL_ID)
        val model = modelId?.let { selected ->
            latestModels.firstOrNull { it.id == selected || selected in it.aliases }
        }
        return XaiModelLimits.forModel(model) ?: XaiModelLimits.forModel(modelId)
    }

    private fun supportsImageAttachments(modelId: String?): Boolean {
        return modelId?.let { selected ->
            latestModels.firstOrNull { it.id == selected || selected in it.aliases }
        }?.supportsImageInput() == true
    }

    private fun updateMessages(messages: List<Message>) {
        _uiState.update {
            it.copy(
                messages = messages,
                chatTokenCount = messages.sumOf { message -> message.tokenCount }
            ).withEstimatedNextPromptCost()
        }
    }

    private fun supportsDocumentAttachments(modelId: String?): Boolean {
        return modelId?.let { selected ->
            latestModels.firstOrNull { it.id == selected || selected in it.aliases }
        }?.supportsFileAttachments() == true
    }

    private fun String.isTextChatModelId(models: List<AiModel>): Boolean {
        val model = models.firstOrNull { it.id == this || this in it.aliases }
            ?: AiModel(id = this, name = this, isEnabledForChat = true)
        return model.isTextChatModel()
    }

    private fun ChatUiState.withEstimatedNextPromptCost(): ChatUiState {
        val model = selectedModelId?.let { selected ->
            val catalogModel = latestModels.firstOrNull { it.id == selected || selected in it.aliases }
                ?: AiModel(id = selected, name = selected, isEnabledForChat = true)
            catalogModel.withChatTokenPricing(selected)
        }
        val contextTokens = modelSettings.contextMessageLimit
            .takeIf { it > 0 }
            ?.let { limit -> messages.takeLast(limit).sumOf { it.tokenCount } }
            ?: chatTokenCount
        val promptTokens = (contextTokens + inputTokenCount).coerceAtLeast(0)
        return copy(
            nextPromptCostMicros = estimatedPromptCostMicros(promptTokens, model),
            hasSelectedModelPromptPrice = model?.promptTextTokenPrice != null
        )
    }

    companion object {
        private const val SEND_TIMEOUT_MS = 360_000L
        private const val MAX_ATTACHMENTS = 6

        fun factory(
            container: AppContainer,
            chatId: Long?
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    initialChatId = chatId,
                    attachmentStorage = container.chatAttachmentStorage,
                    chatRepository = container.chatRepository,
                    modelRepository = container.modelRepository,
                    roleRepository = container.roleRepository,
                    settingsRepository = container.settingsRepository,
                    sendMessageUseCase = container.sendMessageUseCase,
                    tokenCounter = container.tokenCounter
                )
            }
        }
    }
}

internal fun List<Message>.withMissingTokenCountsCalculated(
    tokenCounter: TokenCounter
): List<Message> {
    val hasMissingCounts = any { message ->
        message.tokenCount <= 0 &&
            (message.content.isNotBlank() || !message.reasoningContent.isNullOrBlank())
    }
    if (!hasMissingCounts) return this

    return map { message ->
        if (
            message.tokenCount > 0 ||
            (message.content.isBlank() && message.reasoningContent.isNullOrBlank())
        ) {
            message
        } else {
            message.copy(
                tokenCount = tokenCounter.countMessage(
                    message.content,
                    message.reasoningContent
                )
            )
        }
    }
}

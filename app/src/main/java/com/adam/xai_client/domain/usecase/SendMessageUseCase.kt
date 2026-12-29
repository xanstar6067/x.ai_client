package com.adam.xai_client.domain.usecase

import com.adam.xai_client.data.remote.api.ChatStreamDelta
import com.adam.xai_client.data.remote.api.TokenUsage
import com.adam.xai_client.data.remote.api.XaiApiClient
import com.adam.xai_client.data.remote.client.XaiApiException
import com.adam.xai_client.data.remote.dto.ApiChatMessage
import com.adam.xai_client.data.remote.dto.ApiMessageAttachment
import com.adam.xai_client.data.remote.dto.ApiMessageAttachmentKind
import com.adam.xai_client.data.repository.ChatRepository
import com.adam.xai_client.data.repository.ModelRepository
import com.adam.xai_client.data.repository.RoleRepository
import com.adam.xai_client.data.repository.SettingsRepository
import com.adam.xai_client.domain.model.ChatModelSettings
import com.adam.xai_client.domain.model.AiModel
import com.adam.xai_client.domain.model.Message
import com.adam.xai_client.domain.model.MessageAttachment
import com.adam.xai_client.domain.model.MessageAttachmentKind
import com.adam.xai_client.domain.model.MessageUsage
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.asPrompt
import com.adam.xai_client.domain.model.withCompactedContext
import com.adam.xai_client.domain.model.estimatedTokenUsageCostMicros
import com.adam.xai_client.domain.model.withChatTokenPricing
import com.adam.xai_client.domain.token.TokenCounter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import java.io.File
import java.io.IOException
import java.util.Base64
import kotlin.time.Duration.Companion.days

class SendMessageUseCase(
    private val chatRepository: ChatRepository,
    private val roleRepository: RoleRepository,
    private val settingsRepository: SettingsRepository,
    private val apiClient: XaiApiClient,
    private val modelRepository: ModelRepository,
    private val generateChatTitleUseCase: GenerateChatTitleUseCase,
    private val tokenCounter: TokenCounter
) {
    suspend operator fun invoke(
        chatId: Long?,
        input: String,
        selectedModelId: String?,
        selectedRoleId: Long?,
        modelSettings: ChatModelSettings = ChatModelSettings(),
        onChatReady: suspend (Long) -> Unit = {},
        addUserMessage: Boolean = true,
        parentMessageId: Long? = null,
        attachments: List<MessageAttachment> = emptyList(),
        characterSelections: Map<Long, Boolean> = emptyMap()
    ): Long {
        val text = input.trim()
        if (text.isBlank() && attachments.isEmpty() && (addUserMessage || parentMessageId == null)) {
            throw UserFacingException("Нельзя отправить пустое сообщение.")
        }

        val modelId = selectedModelId ?: throw UserFacingException("Модель не выбрана.")
        val settings = settingsRepository.currentApiSettings()
        if (settings.apiKey.isBlank()) {
            throw UserFacingException("API-ключ не задан.")
        }

        if (attachments.isNotEmpty()) {
            withContext(Dispatchers.IO) { attachments.forEach { it.requireReadableFile() } }
        }

        val effectiveRole = selectedRoleId?.let { roleRepository.getRole(it) }
            ?: roleRepository.getDefaultRole()
        val effectiveRoleId = effectiveRole?.id
        val now = System.currentTimeMillis()
        val isFirstUserMessage = chatId == null && addUserMessage
        val titleSeed = text.ifBlank { attachments.firstOrNull()?.displayName.orEmpty() }
        val targetChatId = chatId ?: chatRepository.createChat(
            title = titleSeed.asChatTitle(),
            selectedModelId = modelId,
            selectedRoleId = effectiveRoleId,
            now = now,
            characterSelections = characterSelections
        )
        val effectiveModelSettings = modelSettings.copy(chatId = targetChatId)

        val chatUpdatedAt = if (chatId != null) {
            chatRepository.updateChatSelection(
                chatId = targetChatId,
                selectedModelId = modelId,
                selectedRoleId = effectiveRoleId,
                updatedAt = now
            )
        } else {
            now
        }
        if (effectiveModelSettings.hasCustomValues) {
            chatRepository.updateModelSettings(targetChatId, effectiveModelSettings, now)
        }

        val userMessageId = if (addUserMessage) {
            val userParentMessageId = parentMessageId ?: chatRepository.getVisibleTailMessageId(targetChatId)
            chatRepository.addMessage(
                chatId = targetChatId,
                role = MessageRole.USER,
                content = text,
                attachments = attachments,
                tokenCount = tokenCounter.countMessage(text),
                parentMessageId = userParentMessageId,
                now = now
            )
        } else {
            parentMessageId
        }
        onChatReady(targetChatId)
        settingsRepository.setLastSelectedModelId(modelId)
        settingsRepository.setLastSelectedRoleId(effectiveRoleId)
        val selectedModel = (modelRepository.getModel(modelId) ?: AiModel(id = modelId))
            .withChatTokenPricing(modelId)

        val context = chatRepository.getRequestContext(targetChatId, userMessageId)
        val instructions = listOf(effectiveRole?.prompt.orEmpty().trim(), context.characters.asPrompt())
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        val compacted = context.messages.withCompactedContext(context.compactions, effectiveModelSettings.contextMessageLimit)
        val contextHistory = compacted.messages
        val canUseResponsesContinuation = modelId.usesResponsesApiPath(effectiveModelSettings, contextHistory)
        val responseContinuation = if (
            canUseResponsesContinuation &&
            effectiveModelSettings.contextMessageLimit == 0 &&
            !modelId.usesMultiAgentResponsesApiPath()
        ) {
            contextHistory.responseContinuation(now)
        } else {
            null
        }
        suspend fun buildRequestMessages(history: List<Message>, includePrefix: Boolean): List<ApiChatMessage> = buildList {
            if (includePrefix) {
                if (instructions.isNotBlank()) add(ApiChatMessage(role = MessageRole.SYSTEM.apiName, content = instructions))
                compacted.summary?.let { add(it.toApiMessage()) }
            }
            history
                .filter { it.role != MessageRole.SYSTEM }
                .forEach { message ->
                    add(
                        ApiChatMessage(
                            role = message.role.apiName,
                            content = message.content,
                            reasoningContent = message.reasoningContent.takeIf {
                                message.role == MessageRole.ASSISTANT
                            },
                            attachments = message.attachments.toApiAttachments(
                                apiClient = apiClient,
                                apiKey = settings.apiKey,
                                baseUrl = settings.baseUrl
                            )
                        )
                    )
                }
        }
        val continuedHistory = responseContinuation?.messagesAfterPreviousResponse
        val requestMessages = buildRequestMessages(
            history = continuedHistory ?: contextHistory,
            includePrefix = responseContinuation == null
        )
        fun stream(messages: List<ApiChatMessage>, previousResponseId: String?) = apiClient.streamChatRequest(
            apiKey = settings.apiKey,
            baseUrl = settings.baseUrl,
            modelId = modelId,
            messages = messages,
            modelSettings = effectiveModelSettings,
            promptCacheKey = targetChatId.toPromptCacheKey().takeIf { settings.promptCachingEnabled },
            previousResponseId = previousResponseId
        )

        val assistantReply = StringBuilder()
        val reasoningContent = StringBuilder()
        var assistantResponseId: String? = null
        var latestUsage: TokenUsage? = null
        var reportedCostTicks: Long? = null
        withPendingReply(
            create = {
                chatRepository.addMessage(
                    chatId = targetChatId,
                    role = MessageRole.ASSISTANT,
                    content = "",
                    parentMessageId = userMessageId
                )
            },
            discard = chatRepository::discardPendingReply
        ) { assistantMessageId ->
            val initialRequest = stream(requestMessages, responseContinuation?.previousResponseId)
            val response = if (continuedHistory != null) {
                initialRequest.recoverMissingPreviousResponse {
                    val earlierMessages = buildRequestMessages(
                        history = contextHistory.dropLast(continuedHistory.size),
                        includePrefix = true
                    )
                    stream(earlierMessages + requestMessages, previousResponseId = null)
                }
            } else {
                initialRequest
            }
            response.collect { delta ->
                if (delta.content.isNotEmpty()) {
                    assistantReply.append(delta.content)
                }
                if (delta.reasoningContent.isNotEmpty()) {
                    reasoningContent.append(delta.reasoningContent)
                }
                delta.responseId?.takeIf { it.isNotBlank() }?.let { assistantResponseId = it }
                delta.tokenUsage?.let { usage ->
                    latestUsage = usage
                    usage.costInUsdTicks?.let { reportedCostTicks = it }
                }
                if (delta.content.isNotEmpty() || delta.reasoningContent.isNotEmpty()) {
                    chatRepository.updateMessageContent(
                        messageId = assistantMessageId,
                        content = assistantReply.toString(),
                        reasoningContent = reasoningContent.toString().ifBlank { null }
                    )
                }
            }
            val messageUsage = latestUsage?.toMessageUsage(reportedCostTicks, selectedModel)
            val finalReply = assistantReply.toString().trim()
            val finalReasoning = reasoningContent.toString().trim()
            if (finalReply.isBlank() && finalReasoning.isBlank()) {
                throw MessageSendFailedException(
                    chatId = targetChatId,
                    message = "Модель вернула пустой ответ.",
                    cause = null
                )
            }

            val tokenCount = tokenCounter.countMessage(finalReply, finalReasoning)
            currentCoroutineContext().ensureActive()
            withContext(NonCancellable) {
                chatRepository.completeAssistantMessage(
                    chatId = targetChatId,
                    messageId = assistantMessageId,
                    content = finalReply,
                    reasoningContent = finalReasoning.ifBlank { null },
                    responseId = assistantResponseId,
                    tokenCount = tokenCount,
                    expectedChatUpdatedAt = chatUpdatedAt,
                    usage = messageUsage
                )
            }
        }
        chatRepository.touchChat(targetChatId)
        if (isFirstUserMessage && text.isNotBlank()) {
            runCatching { generateChatTitleUseCase(text) }
                .getOrNull()
                ?.let { title -> chatRepository.updateChatTitle(targetChatId, title) }
        }

        return targetChatId
    }

    private fun String.asChatTitle(): String {
        val firstLine = lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
        return firstLine.take(48).ifBlank { "Новый чат" }
    }

    private fun Long.toPromptCacheKey(): String = "xai-chat-$this"

    private fun String.usesResponsesApiPath(
        settings: ChatModelSettings,
        history: List<Message>
    ): Boolean {
        return lowercase().startsWith("grok-4") ||
            settings.webSearchEnabled ||
            history.any { message ->
                message.attachments.any { it.kind == MessageAttachmentKind.DOCUMENT }
            }
    }

    private fun String.usesMultiAgentResponsesApiPath(): Boolean {
        return lowercase().startsWith("grok-4.20-multi-agent")
    }

    private data class ResponseContinuation(
        val previousResponseId: String,
        val messagesAfterPreviousResponse: List<Message>
    )

    private fun List<Message>.responseContinuation(now: Long): ResponseContinuation? {
        if (isEmpty() || last().role != MessageRole.USER) return null
        val previousResponseIndex = dropLast(1).indexOfLast { message ->
            message.role == MessageRole.ASSISTANT && !message.responseId.isNullOrBlank()
        }
        if (previousResponseIndex < 0) return null
        val previousResponse = this[previousResponseIndex]
        if (previousResponse.createdAt <= now - 30.days.inWholeMilliseconds) return null
        val previousResponseId = previousResponse.responseId ?: return null
        val messagesAfterPreviousResponse = drop(previousResponseIndex + 1)
        if (messagesAfterPreviousResponse.none { it.role == MessageRole.USER }) return null
        return ResponseContinuation(
            previousResponseId = previousResponseId,
            messagesAfterPreviousResponse = messagesAfterPreviousResponse
        )
    }

}

internal suspend fun List<MessageAttachment>.toApiAttachments(
    apiClient: XaiApiClient,
    apiKey: String,
    baseUrl: String
): List<ApiMessageAttachment> = map { attachment ->
    val bytes = attachment.readChatBytes()
    when (attachment.kind) {
        MessageAttachmentKind.IMAGE -> ApiMessageAttachment(
            kind = ApiMessageAttachmentKind.IMAGE,
            dataUrl = "data:${attachment.mimeType};base64,${Base64.getEncoder().encodeToString(bytes)}"
        )
        MessageAttachmentKind.DOCUMENT -> {
            val uploaded = apiClient.uploadFile(
                apiKey = apiKey,
                baseUrl = baseUrl,
                fileName = attachment.displayName,
                mimeType = attachment.mimeType,
                bytes = bytes
            )
            ApiMessageAttachment(
                kind = ApiMessageAttachmentKind.DOCUMENT,
                fileId = uploaded.id
            )
        }
        MessageAttachmentKind.VIDEO -> throw UserFacingException("Видео в текстовом чате не поддерживается.")
    }
}

private fun MessageAttachment.unavailable() = UserFacingException(
    "Не удалось прочитать вложение «$displayName». Прикрепите файл заново или удалите сообщение с ним."
)

private fun MessageAttachment.requireReadableFile(): File {
    val file = File(filePath)
    if (!file.isFile || !file.canRead() || file.length() == 0L) throw unavailable()
    return file
}

internal suspend fun MessageAttachment.readChatBytes(): ByteArray = withContext(Dispatchers.IO) {
    try {
        requireReadableFile().readBytes().also { if (it.isEmpty()) throw unavailable() }
    } catch (_: IOException) {
        throw unavailable()
    } catch (_: SecurityException) {
        throw unavailable()
    }
}

internal suspend fun withPendingReply(
    create: suspend () -> Long,
    discard: suspend (Long) -> Unit,
    receive: suspend (Long) -> Unit
) {
    currentCoroutineContext().ensureActive()
    // Keep ownership of the row even if cancellation arrives as Room commits the insert.
    val id = withContext(NonCancellable) { create() }
    try {
        currentCoroutineContext().ensureActive()
        receive(id)
    } catch (failure: Throwable) {
        withContext(NonCancellable) { discard(id) }
        throw failure
    }
}

internal fun Flow<ChatStreamDelta>.recoverMissingPreviousResponse(
    replay: suspend () -> Flow<ChatStreamDelta>
): Flow<ChatStreamDelta> = flow {
    var started = false
    val response = onEach { started = true }.catch { failure ->
        // The Responses API returns 404 when it cannot resolve previous_response_id.
        if (started || failure !is XaiApiException || failure.statusCode != 404) throw failure
        emitAll(replay())
    }
    emitAll(response)
}

class UserFacingException(
    override val message: String
) : Exception(message)

class MessageSendFailedException(
    val chatId: Long,
    override val message: String,
    cause: Throwable?
) : Exception(message, cause)

internal fun TokenUsage.toMessageUsage(reportedTicks: Long?, model: AiModel?): MessageUsage =
    MessageUsage(
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        totalTokens = totalTokens.takeIf { it > 0 } ?: (promptTokens + completionTokens),
        cachedTokens = cachedTokens,
        reasoningTokens = reasoningTokens,
        imageTokens = imageTokens,
        costInUsdTicks = reportedTicks,
        estimatedCostMicros = if (reportedTicks == null && model != null &&
            (model.promptTextTokenPrice != null || model.completionTextTokenPrice != null)
        ) {
            estimatedTokenUsageCostMicros(promptTokens, completionTokens, cachedTokens, imageTokens, model)
        } else null
    )

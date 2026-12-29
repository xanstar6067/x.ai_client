package com.adam.xai_client.domain.usecase

import com.adam.xai_client.data.remote.api.TokenUsage
import com.adam.xai_client.data.remote.api.XaiApiClient
import com.adam.xai_client.data.remote.dto.ApiChatMessage
import com.adam.xai_client.data.repository.ChatRepository
import com.adam.xai_client.data.repository.CompactionPromptRepository
import com.adam.xai_client.data.repository.ModelRepository
import com.adam.xai_client.data.repository.SettingsRepository
import com.adam.xai_client.domain.model.AiModel
import com.adam.xai_client.domain.model.ChatCompaction
import com.adam.xai_client.domain.model.MessageAttachmentKind
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.supportsFileAttachments
import com.adam.xai_client.domain.model.supportsImageInput
import com.adam.xai_client.domain.model.withChatTokenPricing
import com.adam.xai_client.domain.model.withCompactedContext
import com.adam.xai_client.domain.token.TokenCounter
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

class CompactChatUseCase(
    private val chatRepository: ChatRepository,
    private val promptRepository: CompactionPromptRepository,
    private val settingsRepository: SettingsRepository,
    private val modelRepository: ModelRepository,
    private val apiClient: XaiApiClient,
    private val tokenCounter: TokenCounter
) {
    suspend operator fun invoke(chatId: Long, boundaryId: Long, modelId: String) {
        val settings = settingsRepository.currentApiSettings()
        if (settings.apiKey.isBlank()) throw UserFacingException("API-ключ не задан.")

        val snapshot = chatRepository.getRequestContext(chatId, messageId = null)
        val boundary = snapshot.messages.lastOrNull()
        val updatedAt = snapshot.chatUpdatedAt
        if (boundary?.id != boundaryId || updatedAt == null) throw branchChanged()
        if (boundary.role == MessageRole.ASSISTANT && boundary.content.isBlank() && boundary.tokenCount == 0) {
            throw UserFacingException("Дождитесь завершения ответа перед сжатием.")
        }
        val context = snapshot.messages.withCompactedContext(snapshot.compactions)
        if (context.messages.isEmpty()) throw UserFacingException("После сводки пока нет новых сообщений.")

        val prompt = promptRepository.activePrompt()
        val model = (modelRepository.getModel(modelId)
            ?: modelRepository.models.first().firstOrNull { modelId in it.aliases }
            ?: AiModel(id = modelId)).withChatTokenPricing(modelId)
        val allowsImages = model.supportsImageInput()
        val allowsDocuments = model.supportsFileAttachments()
        val transcript = context.messages.filter { it.role != MessageRole.SYSTEM }.mapNotNull { message ->
            val attachments = message.attachments.filter {
                when (it.kind) {
                    MessageAttachmentKind.IMAGE -> allowsImages
                    MessageAttachmentKind.DOCUMENT -> allowsDocuments
                    MessageAttachmentKind.VIDEO -> false
                }
            }.toApiAttachments(apiClient, settings.apiKey, settings.baseUrl)
            if (message.content.isNotBlank() || attachments.isNotEmpty()) {
                ApiChatMessage(message.role.apiName, message.content, attachments = attachments)
            } else {
                null
            }
        }
        if (transcript.isEmpty()) {
            throw UserFacingException("В ветке нет новых сообщений, которые может обработать эта модель.")
        }
        val messages = buildList {
            add(ApiChatMessage(MessageRole.SYSTEM.apiName, prompt.text))
            context.summary?.let { add(it.toApiMessage()) }
            addAll(transcript)
            add(ApiChatMessage(MessageRole.USER.apiName, "Составь сводку переписки по промпту сжатия."))
        }

        val summary = StringBuilder()
        var usage: TokenUsage? = null
        var costTicks: Long? = null
        apiClient.streamChatRequest(settings.apiKey, settings.baseUrl, modelId, messages).collect { delta ->
            summary.append(delta.content)
            delta.tokenUsage?.let {
                usage = it
                if (it.costInUsdTicks != null) costTicks = it.costInUsdTicks
            }
        }
        val text = summary.toString().trim()
        if (text.isBlank()) throw UserFacingException("Модель вернула пустую сводку.")

        currentCoroutineContext().ensureActive()
        val saved = chatRepository.saveCompaction(
            chatId = chatId,
            boundaryMessageId = boundaryId,
            expectedChatUpdatedAt = updatedAt,
            text = text,
            tokenCount = tokenCounter.countMessage(text),
            usage = usage?.toMessageUsage(costTicks, model)
        )
        if (!saved) throw branchChanged()
    }

    private fun branchChanged() = UserFacingException("Ветка изменилась. Запустите сжатие ещё раз.")
}

internal fun ChatCompaction.toApiMessage(): ApiChatMessage =
    ApiChatMessage(MessageRole.ASSISTANT.apiName, "Сводка ранней части разговора:\n$text")

package com.adam.xai_client.domain.model

data class Message(
    val id: Long,
    val chatId: Long,
    val role: MessageRole,
    val content: String,
    val attachments: List<MessageAttachment> = emptyList(),
    val reasoningContent: String? = null,
    val responseId: String? = null,
    val tokenCount: Int = 0,
    val parentMessageId: Long? = null,
    val activeChildMessageId: Long? = null,
    val versionIndex: Int = 1,
    val versionCount: Int = 1,
    val createdAt: Long,
    val usage: MessageUsage? = null
)

@kotlinx.serialization.Serializable
data class MessageUsage(
    val promptTokens: Int,
    val completionTokens: Int,
    val totalTokens: Int,
    val cachedTokens: Int,
    val reasoningTokens: Int,
    val imageTokens: Int,
    val costInUsdTicks: Long?,
    val estimatedCostMicros: Long?
) {
    val costMicros: Long get() = costInUsdTicks?.div(10_000L) ?: estimatedCostMicros ?: 0L
    val cacheFraction: Float get() = if (promptTokens > 0) {
        (cachedTokens.toFloat() / promptTokens).coerceIn(0f, 1f)
    } else 0f
}

enum class MessageRole(val apiName: String) {
    USER("user"),
    ASSISTANT("assistant"),
    SYSTEM("system")
}

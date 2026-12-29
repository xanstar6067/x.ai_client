package com.adam.xai_client.domain.model

data class ChatCompaction(
    val id: Long,
    val boundaryMessageId: Long,
    val text: String,
    val tokenCount: Int
)

internal data class CompactedChatContext(val summary: ChatCompaction?, val messages: List<Message>)

internal fun List<ChatCompaction>.onBranch(messages: List<Message>): List<ChatCompaction> {
    if (isEmpty() || messages.isEmpty()) return emptyList()
    val positions = messages.withIndex().associate { it.value.id to it.index }
    return filter { it.boundaryMessageId in positions }
        .sortedWith(compareBy<ChatCompaction> { positions.getValue(it.boundaryMessageId) }.thenBy { it.id })
}

internal fun List<Message>.withCompactedContext(
    compactions: List<ChatCompaction>,
    messageLimit: Int = 0
): CompactedChatContext {
    val summary = compactions.onBranch(this).lastOrNull()
    val remaining = if (summary == null) this else drop(indexOfFirst { it.id == summary.boundaryMessageId } + 1)
    return CompactedChatContext(summary, if (messageLimit > 0) remaining.takeLast(messageLimit) else remaining)
}

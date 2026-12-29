package com.adam.xai_client.data.repository

import androidx.room.withTransaction
import com.adam.xai_client.domain.model.MessageUsage
import com.adam.xai_client.data.local.database.AppDatabase
import com.adam.xai_client.data.local.entity.ChatEntity
import com.adam.xai_client.data.local.entity.ChatCharacterEntity
import com.adam.xai_client.data.local.entity.ChatCompactionEntity
import com.adam.xai_client.data.local.entity.MessageEntity
import com.adam.xai_client.domain.model.Chat
import com.adam.xai_client.domain.model.ChatModelSettings
import com.adam.xai_client.domain.model.Message
import com.adam.xai_client.domain.model.MessageAttachment
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.CharacterReference
import com.adam.xai_client.domain.model.ChatCompaction
import com.adam.xai_client.domain.model.onBranch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class ChatRepository(
    private val database: AppDatabase
) {
    private val chatDao = database.chatDao()
    private val messageDao = database.messageDao()
    private val chatModelSettingsDao = database.chatModelSettingsDao()
    private val characterDao = database.characterDao()
    private val compactionDao = database.chatCompactionDao()

    val chats: Flow<List<Chat>> = chatDao.observeChats()
        .map { entities -> entities.map { it.asDomain() } }

    fun observeChat(chatId: Long?): Flow<Chat?> {
        return if (chatId == null) {
            flowOf(null)
        } else {
            chatDao.observeChat(chatId).map { it?.asDomain() }
        }
    }

    fun observeMessages(chatId: Long?): Flow<List<Message>> {
        return if (chatId == null) {
            flowOf(emptyList())
        } else {
            messageDao.observeMessages(chatId).map { entities ->
                entities.activePath().mapActivePathWithVersions(entities)
            }.flowOn(Dispatchers.Default)
        }
    }

    fun observeModelSettings(chatId: Long?): Flow<ChatModelSettings> {
        return if (chatId == null) {
            flowOf(ChatModelSettings())
        } else {
            chatModelSettingsDao.observeSettings(chatId).map { entity ->
                entity?.asDomain() ?: ChatModelSettings(chatId = chatId)
            }
        }
    }

    fun observeCompactions(chatId: Long?): Flow<List<ChatCompaction>> {
        if (chatId == null) return flowOf(emptyList())
        return compactionDao.observe(chatId).map { compactions -> compactions.map { it.asDomain() } }
    }

    suspend fun createChat(
        title: String,
        selectedModelId: String?,
        selectedRoleId: Long?,
        now: Long = System.currentTimeMillis(),
        characterSelections: Map<Long, Boolean> = emptyMap()
    ): Long = database.withTransaction {
        val chatId = chatDao.insertChat(
            ChatEntity(
                title = title,
                createdAt = now,
                updatedAt = now,
                selectedModelId = selectedModelId,
                selectedRoleId = selectedRoleId
            )
        )
        val selections = characterSelections.mapNotNull { (id, enabled) ->
            if (characterDao.cardExists(id)) ChatCharacterEntity(chatId, id, enabled) else null
        }
        if (selections.isNotEmpty()) characterDao.insertSelections(selections)
        chatId
    }

    suspend fun addMessage(
        chatId: Long,
        role: MessageRole,
        content: String,
        attachments: List<MessageAttachment> = emptyList(),
        reasoningContent: String? = null,
        responseId: String? = null,
        tokenCount: Int? = null,
        parentMessageId: Long? = null,
        now: Long = System.currentTimeMillis()
    ): Long {
        return database.withTransaction {
            val messageId = messageDao.insertMessage(
                MessageEntity(
                    chatId = chatId,
                    role = role,
                    content = content,
                    attachments = attachments,
                    reasoningContent = reasoningContent,
                    responseId = responseId,
                    tokenCount = tokenCount,
                    parentMessageId = parentMessageId,
                    createdAt = now
                )
            )
            parentMessageId?.let { parentId ->
                messageDao.updateActiveChild(parentId, messageId)
            }
            messageId
        }
    }

    suspend fun updateMessageContent(
        messageId: Long,
        content: String,
        reasoningContent: String?,
        responseId: String? = null,
        tokenCount: Int? = null
    ) {
        messageDao.updateMessageContent(
            messageId = messageId,
            content = content,
            reasoningContent = reasoningContent,
            responseId = responseId,
            tokenCount = tokenCount
        )
    }

    suspend fun completeAssistantMessage(
        chatId: Long,
        messageId: Long,
        content: String,
        reasoningContent: String?,
        responseId: String?,
        tokenCount: Int,
        expectedChatUpdatedAt: Long,
        usage: MessageUsage? = null
    ) = database.withTransaction {
        val chat = chatDao.getChat(chatId) ?: return@withTransaction
        messageDao.updateMessageContent(
            messageId = messageId,
            content = content,
            reasoningContent = reasoningContent,
            responseId = responseId.takeIf { chat.updatedAt == expectedChatUpdatedAt },
            tokenCount = tokenCount,
            usage = usage
        )
        if (usage != null) updateTokenUsage(chatId, usage)
    }

    suspend fun updateMessageText(
        messageId: Long,
        content: String,
        reasoningContent: String?,
        tokenCount: Int
    ) {
        database.withTransaction {
            val message = messageDao.getMessage(messageId) ?: return@withTransaction
            val trimmedContent = content.trim()
            if (message.content == trimmedContent) return@withTransaction
            invalidateCompactionsCovering(message)
            messageDao.updateMessageContent(
                messageId = messageId,
                content = trimmedContent,
                reasoningContent = reasoningContent,
                responseId = null,
                tokenCount = tokenCount
            )
            messageDao.clearChatResponseIds(message.chatId)
            touchChat(message.chatId)
        }
    }

    suspend fun deleteMessage(messageId: Long) = database.withTransaction {
        val message = messageDao.getMessage(messageId) ?: return@withTransaction
        invalidateCompactionsCovering(message)
        removeFromBranch(message)
        messageDao.clearChatResponseIds(message.chatId)
        touchChat(message.chatId)
    }

    private suspend fun invalidateCompactionsCovering(message: MessageEntity) {
        val compactions = compactionDao.getForChat(message.chatId)
        if (compactions.isEmpty()) return
        val childrenByParent = messageDao.getMessages(message.chatId).groupBy { it.parentMessageId }
        val descendants = mutableSetOf<Long>()
        val pending = ArrayDeque(listOf(message.id))
        while (pending.isNotEmpty()) {
            val id = pending.removeFirst()
            if (descendants.add(id)) childrenByParent[id].orEmpty().forEach { pending.addLast(it.id) }
        }
        compactions.filter { it.boundaryMessageId in descendants }.forEach { compactionDao.delete(it.id) }
    }

    internal suspend fun discardPendingReply(messageId: Long) = database.withTransaction {
        val message = messageDao.getMessage(messageId) ?: return@withTransaction
        // A pending leaf was never part of a completed server conversation.
        check(message.role == MessageRole.ASSISTANT && message.responseId == null)
        removeFromBranch(message)
        touchChat(message.chatId)
    }

    private suspend fun removeFromBranch(message: MessageEntity) {
        val messageId = message.id
        val children = messageDao.getChildMessages(messageId)
        val replacementChildId = message.activeChildMessageId
            ?.takeIf { activeChildId -> children.any { it.id == activeChildId } }
            ?: children.firstOrNull()?.id
            ?: message.parentMessageId?.let { parentId ->
                messageDao.getChildMessages(parentId)
                    .firstOrNull { it.id != messageId }
                    ?.id
            }
        messageDao.updateParentForChildren(
            oldParentMessageId = messageId,
            parentMessageId = message.parentMessageId
        )
        message.parentMessageId?.let { parentId ->
            val parent = messageDao.getMessage(parentId)
            if (parent?.activeChildMessageId == messageId) {
                messageDao.updateActiveChild(parentId, replacementChildId)
            }
        }
        messageDao.deleteMessageById(messageId)
    }

    suspend fun deleteMessages(messageIds: List<Long>) = database.withTransaction {
        messageIds.forEach { deleteMessage(it) }
    }

    suspend fun getMessages(chatId: Long): List<Message> {
        val entities = messageDao.getMessages(chatId)
        return entities.activePath().mapActivePathWithVersions(entities)
    }

    suspend fun getMessageLineage(chatId: Long, messageId: Long): List<Message> {
        val entities = messageDao.getMessages(chatId)
        return entities.lineage(messageId).mapActivePathWithVersions(entities)
    }

    internal suspend fun getRequestContext(chatId: Long, messageId: Long?): ChatRequestContext =
        database.withTransaction {
            val entities = messageDao.getMessages(chatId)
            val path = messageId?.let { entities.lineage(it) } ?: entities.activePath()
            ChatRequestContext(
                messages = path.map { it.asDomain() },
                characters = characterDao.getActiveReferences(chatId),
                compactions = compactionDao.getForChat(chatId).map { it.asDomain() },
                chatUpdatedAt = chatDao.getChat(chatId)?.updatedAt
            )
        }

    internal suspend fun saveCompaction(
        chatId: Long,
        boundaryMessageId: Long,
        expectedChatUpdatedAt: Long,
        text: String,
        tokenCount: Int,
        usage: MessageUsage?
    ): Boolean = database.withTransaction {
        val chat = chatDao.getChat(chatId) ?: return@withTransaction false
        if (chat.updatedAt != expectedChatUpdatedAt || getVisibleTailMessageId(chatId) != boundaryMessageId) {
            return@withTransaction false
        }
        compactionDao.insert(ChatCompactionEntity(
            chatId = chatId,
            boundaryMessageId = boundaryMessageId,
            text = text,
            tokenCount = tokenCount
        ))
        if (usage != null) updateTokenUsage(chatId, usage)
        invalidateServerContext(chatId)
        true
    }

    suspend fun undoCompaction(chatId: Long, compactionId: Long): Boolean = database.withTransaction {
        val messages = messageDao.getMessages(chatId).activePath().map { it.asDomain() }
        val current = compactionDao.getForChat(chatId).map { it.asDomain() }.onBranch(messages).lastOrNull()
        if (current?.id != compactionId) return@withTransaction false
        compactionDao.delete(compactionId)
        invalidateServerContext(chatId)
        true
    }

    private fun List<MessageEntity>.lineage(messageId: Long): List<MessageEntity> {
        val byId = associateBy { it.id }
        val lineage = ArrayDeque<MessageEntity>()
        var current = byId[messageId]
        val visited = mutableSetOf<Long>()
        while (current != null && visited.add(current.id)) {
            lineage.addFirst(current)
            current = current.parentMessageId?.let { byId[it] }
        }
        return lineage.toList()
    }

    suspend fun getVisibleTailMessageId(chatId: Long): Long? {
        return messageDao.getMessages(chatId).activePath().lastOrNull()?.id
    }

    suspend fun switchToSiblingVersion(messageId: Long, direction: Int) {
        if (direction == 0) return
        database.withTransaction {
            val message = messageDao.getMessage(messageId) ?: return@withTransaction
            val parentId = message.parentMessageId ?: return@withTransaction
            val siblings = messageDao.getMessages(message.chatId)
                .filter { it.parentMessageId == parentId && it.role == message.role }
                .sortedWith(compareBy<MessageEntity> { it.createdAt }.thenBy { it.id })
            if (siblings.size <= 1) return@withTransaction
            val currentIndex = siblings.indexOfFirst { it.id == messageId }
            if (currentIndex < 0) return@withTransaction
            val nextIndex = Math.floorMod(currentIndex + direction, siblings.size)
            messageDao.updateActiveChild(parentId, siblings[nextIndex].id)
            touchChat(message.chatId)
        }
    }

    suspend fun getModelSettings(chatId: Long): ChatModelSettings {
        return chatModelSettingsDao.getSettings(chatId)?.asDomain()
            ?: ChatModelSettings(chatId = chatId)
    }

    suspend fun updateModelSettings(
        chatId: Long,
        modelSettings: ChatModelSettings,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        chatModelSettingsDao.upsertSettings(
            modelSettings.asEntity(
                chatId = chatId,
                updatedAt = updatedAt
            )
        )
    }

    suspend fun updateChatSelection(
        chatId: Long,
        selectedModelId: String?,
        selectedRoleId: Long?,
        updatedAt: Long = System.currentTimeMillis()
    ): Long = database.withTransaction {
        val current = chatDao.getChat(chatId) ?: return@withTransaction updatedAt
        if (current.selectedModelId == selectedModelId && current.selectedRoleId == selectedRoleId) {
            return@withTransaction current.updatedAt
        }
        val selectionUpdatedAt = maxOf(updatedAt, current.updatedAt + 1)
        chatDao.updateChat(
            current.copy(
                selectedModelId = selectedModelId,
                selectedRoleId = selectedRoleId,
                updatedAt = selectionUpdatedAt
            )
        )
        messageDao.clearChatResponseIds(chatId)
        selectionUpdatedAt
    }

    suspend fun touchChat(chatId: Long, updatedAt: Long = System.currentTimeMillis()) = database.withTransaction {
        val current = chatDao.getChat(chatId) ?: return@withTransaction
        chatDao.updateChat(current.copy(updatedAt = maxOf(updatedAt, current.updatedAt + 1)))
    }

    internal suspend fun invalidateServerContext(chatId: Long) = database.withTransaction {
        messageDao.clearChatResponseIds(chatId)
        touchChat(chatId)
    }

    private suspend fun updateTokenUsage(
        chatId: Long,
        usage: MessageUsage
    ) {
        chatDao.updateTokenUsage(
            chatId = chatId,
            promptTokens = usage.promptTokens,
            completionTokens = usage.completionTokens,
            cachedTokens = usage.cachedTokens,
            reasoningTokens = usage.reasoningTokens,
            imageTokens = usage.imageTokens,
            costMicros = usage.costMicros
        )
    }

    suspend fun updateChatTitle(
        chatId: Long,
        title: String,
        updatedAt: Long = System.currentTimeMillis()
    ) = database.withTransaction {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isBlank()) return@withTransaction
        val current = chatDao.getChat(chatId) ?: return@withTransaction
        chatDao.updateChat(current.copy(title = trimmedTitle, updatedAt = maxOf(updatedAt, current.updatedAt + 1)))
    }

    suspend fun deleteChat(chatId: Long) {
        chatDao.deleteChatById(chatId)
    }

    suspend fun duplicateChat(chatId: Long, now: Long = System.currentTimeMillis()): Long {
        return database.withTransaction {
            val chat = chatDao.getChat(chatId) ?: return@withTransaction 0L
            val newChatId = chatDao.insertChat(
                chat.copy(
                    id = 0,
                    title = chat.title.asCopyTitle(),
                    createdAt = now,
                    updatedAt = now,
                    cachedTokenCount = 0,
                    totalPromptTokenCount = 0,
                    totalCompletionTokenCount = 0,
                    totalImageTokenCount = 0,
                    totalReasoningTokenCount = 0,
                    lastPromptTokenCount = 0,
                    lastCompletionTokenCount = 0,
                    lastCachedTokenCount = 0,
                    lastReasoningTokenCount = 0,
                    accumulatedCostMicros = 0,
                    lastRequestCostMicros = 0
                )
            )

            chatModelSettingsDao.getSettings(chatId)?.let { settings ->
                chatModelSettingsDao.upsertSettings(
                    settings.copy(
                        chatId = newChatId,
                        updatedAt = now
                    )
                )
            }

            characterDao.insertSelections(characterDao.getSelections(chatId).map { it.copy(chatId = newChatId) })

            val idMap = mutableMapOf<Long, Long>()
            val messages = messageDao.getMessages(chatId)
            messages.forEach { message ->
                val newMessageId = messageDao.insertMessage(
                    message.copy(
                        id = 0,
                        chatId = newChatId,
                        parentMessageId = message.parentMessageId?.let(idMap::get),
                        activeChildMessageId = null
                    )
                )
                idMap[message.id] = newMessageId
            }
            messages.forEach { message ->
                val newMessageId = idMap[message.id] ?: return@forEach
                message.activeChildMessageId
                    ?.let(idMap::get)
                    ?.let { activeChildId -> messageDao.updateActiveChild(newMessageId, activeChildId) }
            }
            val compactions = compactionDao.getForChat(chatId).mapNotNull { compaction ->
                idMap[compaction.boundaryMessageId]?.let { boundary ->
                    compaction.copy(id = 0, chatId = newChatId, boundaryMessageId = boundary)
                }
            }
            if (compactions.isNotEmpty()) compactionDao.insertAll(compactions)
            newChatId
        }
    }

    suspend fun updateChatAfterFirstUserMessage(
        chatId: Long,
        title: String,
        selectedModelId: String?,
        selectedRoleId: Long?,
        updatedAt: Long
    ) {
        database.withTransaction {
            val current = chatDao.getChat(chatId) ?: return@withTransaction
            chatDao.updateChat(
                current.copy(
                    title = title,
                    selectedModelId = selectedModelId,
                    selectedRoleId = selectedRoleId,
                    updatedAt = updatedAt
                )
            )
        }
    }

    private fun MessageEntity.asDomainWithTokens(): Message {
        return asDomain()
    }

    private fun List<MessageEntity>.activePath(): List<MessageEntity> {
        if (isEmpty()) return emptyList()
        val byId = associateBy { it.id }
        val byParent = groupBy { it.parentMessageId }
        val result = mutableListOf<MessageEntity>()
        var parentId: Long? = null
        val visited = mutableSetOf<Long>()
        while (true) {
            val children = byParent[parentId]
                ?.sortedWith(compareBy<MessageEntity> { it.createdAt }.thenBy { it.id })
                .orEmpty()
            if (children.isEmpty()) break
            val activeChildId = parentId?.let { byId[it]?.activeChildMessageId }
            val next = activeChildId
                ?.let { id -> children.firstOrNull { it.id == id } }
                ?: children.first()
            if (!visited.add(next.id)) break
            result += next
            parentId = next.id
        }
        return result
    }

    private fun List<MessageEntity>.mapActivePathWithVersions(
        allMessages: List<MessageEntity>
    ): List<Message> {
        val siblingGroups = allMessages
            .groupBy { Pair(it.parentMessageId, it.role) }
            .mapValues { (_, siblings) ->
                siblings.sortedWith(compareBy<MessageEntity> { it.createdAt }.thenBy { it.id })
            }
        return map { entity ->
            val siblings = siblingGroups[Pair(entity.parentMessageId, entity.role)].orEmpty()
            entity.asDomainWithTokens().copy(
                versionIndex = siblings.indexOfFirst { it.id == entity.id }.takeIf { it >= 0 }?.plus(1) ?: 1,
                versionCount = siblings.size.coerceAtLeast(1)
            )
        }
    }
}

private fun String.asCopyTitle(): String = "$this (копия)"

internal data class ChatRequestContext(
    val messages: List<Message>,
    val characters: List<CharacterReference>,
    val compactions: List<ChatCompaction>,
    val chatUpdatedAt: Long?
)

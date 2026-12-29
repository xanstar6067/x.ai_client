package com.adam.xai_client.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.adam.xai_client.data.local.database.AppDatabase
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.MessageUsage
import com.adam.xai_client.domain.model.withCompactedContext
import com.adam.xai_client.domain.usecase.withPendingReply
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatContinuationTest {
    @Test
    fun undoRestoresPreviousSummaryAndEditDropsSummariesWithOldText() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repository = ChatRepository(database)
            val chat = repository.createChat("Test", "grok-4.7", 1, now = 100)
            val first = repository.addMessage(chat, MessageRole.USER, "Question")
            val answer = repository.addMessage(chat, MessageRole.ASSISTANT, "Answer", parentMessageId = first)
            assertTrue(repository.saveCompaction(chat, answer, 100, "First summary", 3, null))

            val beforeNewMessage = checkNotNull(database.chatDao().getChat(chat)?.updatedAt)
            val followUp = repository.addMessage(chat, MessageRole.USER, "Follow-up", parentMessageId = answer)
            assertFalse(repository.saveCompaction(chat, answer, beforeNewMessage, "Stale", 2, null))
            val response = repository.addMessage(
                chat, MessageRole.ASSISTANT, "More", parentMessageId = followUp, responseId = "cached"
            )
            assertTrue(repository.saveCompaction(chat, response, beforeNewMessage, "New summary", 3, null))

            val compacted = repository.getRequestContext(chat, response)
            val active = checkNotNull(compacted.messages.withCompactedContext(compacted.compactions).summary)
            assertEquals("New summary", active.text)
            assertNull(compacted.messages.last().responseId)

            assertTrue(repository.undoCompaction(chat, active.id))
            val restored = repository.getRequestContext(chat, response)
            assertEquals("First summary", restored.messages.withCompactedContext(restored.compactions).summary?.text)
            assertEquals(listOf(first, answer, followUp, response), restored.messages.map { it.id })

            repository.updateMessageText(first, "Edited", null, 2)
            assertTrue(repository.getRequestContext(chat, response).compactions.isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun editingCharacterInvalidatesOnlyChatsWhereItIsEnabled() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val chats = ChatRepository(database)
            val characters = CharacterRepository(database, chats, context.contentResolver)
            characters.save(null, "Rin", "Before", null)
            val id = database.characterDao().getCards().single().id
            val enabled = chats.createChat("Enabled", "grok-4.7", null, characterSelections = mapOf(id to true))
            val disabled = chats.createChat("Disabled", "grok-4.7", null, characterSelections = mapOf(id to false))
            chats.addMessage(enabled, MessageRole.ASSISTANT, "Answer", responseId = "enabled-id")
            chats.addMessage(disabled, MessageRole.ASSISTANT, "Answer", responseId = "disabled-id")

            characters.save(id, "Rin", "After", null)
            val updated = chats.getRequestContext(enabled, null)
            assertEquals("After", updated.characters.single().description)
            assertNull(updated.messages.single().responseId)
            assertEquals("disabled-id", chats.getMessages(disabled).single().responseId)

            characters.setSelection(enabled, id, false)
            assertTrue(chats.getRequestContext(enabled, null).characters.isEmpty())
            assertEquals(false, database.characterDao().getEnabled(enabled, id))
        } finally {
            database.close()
        }
    }

    @Test
    fun eachAnswerKeepsItsOwnUsageUntilEdited() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repository = ChatRepository(database)
            val chat = repository.createChat("Test", "grok-4.7", 1, now = 100)
            val user = repository.addMessage(chat, MessageRole.USER, "Question")
            val usage = MessageUsage(20, 10, 30, 5, 0, 0, 0L, null)
            val first = repository.addMessage(chat, MessageRole.ASSISTANT, "", parentMessageId = user)
            repository.completeAssistantMessage(chat, first, "A", null, null, 2, 100, usage)
            val second = repository.addMessage(chat, MessageRole.ASSISTANT, "", parentMessageId = user)
            val next = usage.copy(costInUsdTicks = 20000L)
            repository.completeAssistantMessage(chat, second, "B", null, null, 2, 100, next)
            assertEquals(next, repository.getMessages(chat).last().usage)
            repository.switchToSiblingVersion(second, -1)
            assertEquals(usage, repository.getMessages(chat).last().usage)
            repository.updateMessageText(first, "Edited", null, 3)
            assertNull(repository.getMessages(chat).last().usage)
            assertEquals(2L, database.chatDao().getChat(chat)?.accumulatedCostMicros)
        } finally {
            database.close()
        }
    }

    @Test
    fun deletingHistoryReparentsChildrenAndInvalidatesLateResponseIds() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repository = ChatRepository(database)
            val chat = repository.createChat("Test", "grok-4.7", 1, now = 100)
            val first = repository.addMessage(chat, MessageRole.USER, "First")
            val removed = repository.addMessage(
                chat, MessageRole.ASSISTANT, "Removed", parentMessageId = first, responseId = "removed"
            )
            val next = repository.addMessage(chat, MessageRole.USER, "Next", parentMessageId = removed)
            val last = repository.addMessage(
                chat, MessageRole.ASSISTANT, "Last", parentMessageId = next, responseId = "stale"
            )
            val other = repository.createChat("Other", "grok-4.7", 1)
            repository.addMessage(other, MessageRole.ASSISTANT, "Other", responseId = "valid")

            repository.deleteMessage(removed)
            val history = repository.getMessages(chat)
            assertEquals(listOf(first, next, last), history.map { it.id })
            assertEquals(first, history[1].parentMessageId)
            assertNull(history.last().responseId)
            repository.completeAssistantMessage(chat, last, "Late", null, "late", 2, 100)
            assertNull(repository.getMessages(chat).last().responseId)
            assertEquals("valid", repository.getMessages(other).single().responseId)
        } finally {
            database.close()
        }
    }

    @Test
    fun discardingPartialReplyRestoresPreviousVersionWithItsServerId() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repository = ChatRepository(database)
            val chat = repository.createChat("Test", "grok-4.7", 1)
            val user = repository.addMessage(chat, MessageRole.USER, "Question")
            val answer = repository.addMessage(
                chat, MessageRole.ASSISTANT, "Answer", parentMessageId = user, responseId = "valid"
            )
            val started = CompletableDeferred<Long>()
            val job = launch {
                withPendingReply(
                    create = { repository.addMessage(chat, MessageRole.ASSISTANT, "", parentMessageId = user) },
                    discard = repository::discardPendingReply
                ) { id ->
                    repository.updateMessageContent(id, "Partial", null)
                    started.complete(id)
                    awaitCancellation()
                }
            }
            val pending = started.await()
            assertEquals(pending, repository.getVisibleTailMessageId(chat))
            job.cancelAndJoin()
            assertNull(database.messageDao().getMessage(pending))
            assertEquals(answer, repository.getVisibleTailMessageId(chat))
            assertEquals("valid", repository.getMessages(chat).last().responseId)
        } finally {
            database.close()
        }
    }

    @Test
    fun changesInvalidateExistingIdsAndIdsFromRequestsAlreadyInProgress() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repository = ChatRepository(database)
            val chat = repository.createChat("Test", "grok-4.7", 1, now = 100)
            val user = repository.addMessage(chat, MessageRole.USER, "Question")
            val assistant = repository.addMessage(
                chat, MessageRole.ASSISTANT, "Answer", responseId = "old", parentMessageId = user
            )
            val otherChat = repository.createChat("Other", "grok-4.7", 1)
            repository.addMessage(otherChat, MessageRole.ASSISTANT, "Other answer", responseId = "other-id")

            val initialVersion = repository.updateChatSelection(chat, "grok-4.7", 1, updatedAt = 101)
            assertEquals("old", repository.getMessages(chat).last().responseId)

            val roleVersion = repository.updateChatSelection(chat, "grok-4.7", 2, updatedAt = 102)
            assertNull(repository.getMessages(chat).last().responseId)
            repository.completeAssistantMessage(chat, assistant, "Old answer", null, "late", 3, initialVersion)
            assertNull(repository.getMessages(chat).last().responseId)
            repository.completeAssistantMessage(chat, assistant, "New answer", null, "fresh", 3, roleVersion)
            assertEquals("fresh", repository.getMessages(chat).last().responseId)

            val modelVersion = repository.updateChatSelection(chat, "grok-4.3", 2, updatedAt = 103)
            assertNull(repository.getMessages(chat).last().responseId)
            repository.completeAssistantMessage(chat, assistant, "New answer", null, "fresh-model", 3, modelVersion)
            assertEquals("fresh-model", repository.getMessages(chat).last().responseId)

            repository.updateMessageText(user, "Edited question", null, 2)
            val history = repository.getMessages(chat)
            assertEquals("Edited question", history.first().content)
            assertNull(history.last().responseId)
            assertEquals("other-id", repository.getMessages(otherChat).single().responseId)
        } finally {
            database.close()
        }
    }
}

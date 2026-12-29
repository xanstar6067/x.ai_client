package com.adam.xai_client.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.adam.xai_client.data.local.database.AppDatabase
import com.adam.xai_client.domain.model.MessageRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatContinuationTest {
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

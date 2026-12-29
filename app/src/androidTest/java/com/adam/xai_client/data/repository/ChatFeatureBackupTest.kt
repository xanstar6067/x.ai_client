package com.adam.xai_client.data.repository

import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.adam.xai_client.data.local.database.AppDatabase
import com.adam.xai_client.domain.model.MessageRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class ChatFeatureBackupTest {
    @Test
    fun newBackupRestoresCardsPromptsAndSummariesAndOldJsonStillImports() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val backup = BackupRepository(context, database)
        var archive: Uri? = null
        var legacy: File? = null
        try {
            val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            val avatar = try {
                ByteArrayOutputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it))
                    it.toByteArray()
                }
            } finally {
                bitmap.recycle()
            }
            val chats = ChatRepository(database)
            val characters = CharacterRepository(database, chats, context.contentResolver)
            val prompts = CompactionPromptRepository(database.compactionPromptDao())
            characters.save(null, "Rin", "Card text", avatar)
            val characterId = database.characterDao().getCards().single().id
            prompts.save(null, "My prompt", "Prompt text")
            prompts.setActive(database.compactionPromptDao().getPrompts().single().id)
            val chat = chats.createChat("Test", "grok-4.7", null, now = 100, characterSelections = mapOf(characterId to false))
            val message = chats.addMessage(chat, MessageRole.USER, "Source")
            assertTrue(chats.saveCompaction(chat, message, 100, "Summary text", 4, null))

            archive = backup.exportBackup()
            database.chatDao().deleteAllChats()
            database.characterDao().deleteCards()
            database.compactionPromptDao().deleteAll()
            assertEquals(1, backup.importBackup(archive).chatCount)
            assertArrayEquals(avatar, database.characterDao().getCard(characterId)?.avatar)
            assertEquals(false, database.characterDao().getEnabled(chat, characterId))
            assertEquals("My prompt", prompts.activePrompt().name)
            assertEquals("Summary text", database.chatCompactionDao().getForChat(chat).single().text)
            assertEquals("Source", chats.getMessages(chat).single().content)

            legacy = File.createTempFile("legacy-backup", ".json", context.cacheDir)
            legacy.writeText(
                """
                {
                  "schemaVersion": 7,
                  "exportedAt": 99,
                  "chats": [{"id": 55, "title": "Old chat", "createdAt": 1, "updatedAt": 2,
                    "selectedModelId": null, "selectedRoleId": null}],
                  "messages": [{"id": 56, "chatId": 55, "role": "USER", "content": "Old message",
                    "reasoningContent": null, "tokenCount": null, "parentMessageId": null,
                    "activeChildMessageId": null, "createdAt": 2}],
                  "chatModelSettings": [], "imageChats": [], "imageMessages": []
                }
                """.trimIndent()
            )
            assertEquals(1, backup.importBackup(Uri.fromFile(legacy)).chatCount)
            assertEquals("Old message", chats.getMessages(55).single().content)
            assertTrue(database.chatCompactionDao().getAll().isEmpty())
            assertTrue(database.characterDao().getAllSelections().isEmpty())
        } finally {
            archive?.let { context.contentResolver.delete(it, null, null) }
            legacy?.delete()
            database.close()
        }
    }
}

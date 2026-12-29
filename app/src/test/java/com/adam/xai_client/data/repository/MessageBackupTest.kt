package com.adam.xai_client.data.repository

import com.adam.xai_client.data.local.entity.MessageEntity
import com.adam.xai_client.domain.model.MessageAttachment
import com.adam.xai_client.domain.model.MessageAttachmentKind
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.MessageUsage
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class MessageBackupTest {
    @Test
    fun oldMessageWithoutUsageStillImports() {
        val old = """{"id":1,"chatId":2,"role":"ASSISTANT","content":"Old","reasoningContent":null,
            "tokenCount":3,"parentMessageId":null,"activeChildMessageId":null,"createdAt":100}"""
        val message = Json.decodeFromString<BackupMessageDto>(old).toEntity(emptyList())
        assertNull(message.usage)
        assertEquals(3, message.tokenCount)
    }

    @Test
    fun usageAndAttachmentArchivePathSurviveRoundTrip() {
        val file = File.createTempFile("attachment", ".txt")
        try {
            val attachment = MessageAttachment(MessageAttachmentKind.DOCUMENT, "test.txt", "text/plain", file.path, 0)
            val message = MessageEntity(
                id = 4, chatId = 2, role = MessageRole.ASSISTANT, content = "Answer",
                createdAt = 100, attachments = listOf(attachment),
                usage = MessageUsage(10, 4, 14, 8, 2, 0, 0L, null)
            )
            val media = mutableListOf<BackupMediaEntry>()
            val json = Json.encodeToString(BackupMessageDto.serializer(), message.toBackup(media))
            val decoded = Json.decodeFromString<BackupMessageDto>(json)
            assertEquals("media/attachments/msg_4_att_0.txt", decoded.attachments.single().archivePath)
            assertEquals(file, media.single().sourceFile)
            val restored = listOf(attachment.copy(filePath = "restored/test.txt"))
            assertEquals(message.copy(attachments = restored), decoded.toEntity(restored))
        } finally {
            file.delete()
        }
    }
}

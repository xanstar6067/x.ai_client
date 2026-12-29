package com.adam.xai_client.data.local.entity

import com.adam.xai_client.domain.model.MessageUsage
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.adam.xai_client.domain.model.MessageAttachment
import com.adam.xai_client.domain.model.MessageRole

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatEntity::class,
            parentColumns = ["id"],
            childColumns = ["chatId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("chatId"), Index("parentMessageId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val chatId: Long,
    val role: MessageRole,
    val content: String,
    val attachments: List<MessageAttachment> = emptyList(),
    val reasoningContent: String? = null,
    val responseId: String? = null,
    val tokenCount: Int? = null,
    val parentMessageId: Long? = null,
    val activeChildMessageId: Long? = null,
    val createdAt: Long,
    val usage: MessageUsage? = null
)

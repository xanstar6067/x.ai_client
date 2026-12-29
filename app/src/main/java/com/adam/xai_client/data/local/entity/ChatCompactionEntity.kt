package com.adam.xai_client.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.adam.xai_client.domain.model.ChatCompaction

@Entity(
    tableName = "chat_compactions",
    foreignKeys = [
        ForeignKey(entity = ChatEntity::class, parentColumns = ["id"], childColumns = ["chatId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = MessageEntity::class, parentColumns = ["id"], childColumns = ["boundaryMessageId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("chatId"), Index("boundaryMessageId")]
)
data class ChatCompactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chatId: Long,
    val boundaryMessageId: Long,
    val text: String,
    val tokenCount: Int
) {
    fun asDomain() = ChatCompaction(id, boundaryMessageId, text, tokenCount)
}

package com.adam.xai_client.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "character_cards")
data class CharacterCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val avatar: ByteArray?
)

@Entity(
    tableName = "chat_characters",
    primaryKeys = ["chatId", "characterId"],
    foreignKeys = [
        ForeignKey(entity = ChatEntity::class, parentColumns = ["id"], childColumns = ["chatId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CharacterCardEntity::class, parentColumns = ["id"], childColumns = ["characterId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("characterId")]
)
data class ChatCharacterEntity(
    val chatId: Long,
    val characterId: Long,
    val enabled: Boolean
)

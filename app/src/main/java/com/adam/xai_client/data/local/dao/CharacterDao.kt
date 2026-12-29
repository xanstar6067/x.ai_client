package com.adam.xai_client.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.adam.xai_client.data.local.entity.CharacterCardEntity
import com.adam.xai_client.data.local.entity.ChatCharacterEntity
import com.adam.xai_client.domain.model.CharacterReference
import kotlinx.coroutines.flow.Flow

@Dao
interface CharacterDao {
    @Query("SELECT * FROM character_cards ORDER BY name COLLATE NOCASE, id")
    fun observeCards(): Flow<List<CharacterCardEntity>>

    @Query("SELECT * FROM character_cards ORDER BY id")
    suspend fun getCards(): List<CharacterCardEntity>

    @Query("SELECT * FROM character_cards WHERE id = :id")
    suspend fun getCard(id: Long): CharacterCardEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM character_cards WHERE id = :id)")
    suspend fun cardExists(id: Long): Boolean

    @Insert
    suspend fun insertCard(card: CharacterCardEntity)

    @Insert
    suspend fun insertCards(cards: List<CharacterCardEntity>)

    @Update
    suspend fun updateCard(card: CharacterCardEntity)

    @Query("DELETE FROM character_cards WHERE id = :id")
    suspend fun deleteCard(id: Long)

    @Query("DELETE FROM character_cards")
    suspend fun deleteCards()

    @Query("SELECT * FROM chat_characters WHERE chatId = :chatId")
    fun observeSelections(chatId: Long): Flow<List<ChatCharacterEntity>>

    @Query("SELECT * FROM chat_characters WHERE chatId = :chatId")
    suspend fun getSelections(chatId: Long): List<ChatCharacterEntity>

    @Query("SELECT * FROM chat_characters ORDER BY chatId, characterId")
    suspend fun getAllSelections(): List<ChatCharacterEntity>

    @Query("SELECT chatId FROM chat_characters WHERE characterId = :characterId AND enabled = 1")
    suspend fun getEnabledChatIds(characterId: Long): List<Long>

    @Query("SELECT enabled FROM chat_characters WHERE chatId = :chatId AND characterId = :characterId")
    suspend fun getEnabled(chatId: Long, characterId: Long): Boolean?

    @Query("""
        SELECT card.name, card.description FROM character_cards AS card
        JOIN chat_characters AS selection ON card.id = selection.characterId
        WHERE selection.chatId = :chatId AND selection.enabled = 1
        ORDER BY card.id
    """)
    suspend fun getActiveReferences(chatId: Long): List<CharacterReference>

    @Upsert
    suspend fun upsertSelection(selection: ChatCharacterEntity)

    @Insert
    suspend fun insertSelections(selections: List<ChatCharacterEntity>)

    @Query("DELETE FROM chat_characters WHERE chatId = :chatId AND characterId = :characterId")
    suspend fun removeSelection(chatId: Long, characterId: Long)
}

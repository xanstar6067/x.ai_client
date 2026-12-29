package com.adam.xai_client.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.adam.xai_client.data.local.entity.ChatCompactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatCompactionDao {
    @Query("SELECT * FROM chat_compactions WHERE chatId = :chatId ORDER BY id")
    fun observe(chatId: Long): Flow<List<ChatCompactionEntity>>

    @Query("SELECT * FROM chat_compactions WHERE chatId = :chatId ORDER BY id")
    suspend fun getForChat(chatId: Long): List<ChatCompactionEntity>

    @Query("SELECT * FROM chat_compactions ORDER BY id")
    suspend fun getAll(): List<ChatCompactionEntity>

    @Insert
    suspend fun insert(compaction: ChatCompactionEntity)

    @Insert
    suspend fun insertAll(compactions: List<ChatCompactionEntity>)

    @Query("DELETE FROM chat_compactions WHERE id = :id")
    suspend fun delete(id: Long)
}

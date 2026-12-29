package com.adam.xai_client.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.adam.xai_client.data.local.entity.CompactionPromptEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CompactionPromptDao {
    @Query("SELECT * FROM compaction_prompts ORDER BY id")
    fun observePrompts(): Flow<List<CompactionPromptEntity>>

    @Query("SELECT * FROM compaction_prompts ORDER BY id")
    suspend fun getPrompts(): List<CompactionPromptEntity>

    @Query("SELECT * FROM compaction_prompts WHERE active = 1 ORDER BY id LIMIT 1")
    suspend fun getActive(): CompactionPromptEntity?

    @Insert
    suspend fun insert(prompt: CompactionPromptEntity)

    @Insert
    suspend fun insertAll(prompts: List<CompactionPromptEntity>)

    @Query("UPDATE compaction_prompts SET name = :name, text = :text WHERE id = :id")
    suspend fun update(id: Long, name: String, text: String): Int

    @Query("UPDATE compaction_prompts SET active = (id = :id) WHERE active = 1 OR id = :id")
    suspend fun setActive(id: Long)

    @Query("DELETE FROM compaction_prompts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM compaction_prompts")
    suspend fun deleteAll()
}

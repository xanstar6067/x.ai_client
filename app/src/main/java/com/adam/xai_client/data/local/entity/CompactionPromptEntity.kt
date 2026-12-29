package com.adam.xai_client.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.adam.xai_client.domain.model.CompactionPrompt

@Entity(tableName = "compaction_prompts")
data class CompactionPromptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val text: String,
    val active: Boolean
) {
    fun asDomain() = CompactionPrompt(id, name, text)
}

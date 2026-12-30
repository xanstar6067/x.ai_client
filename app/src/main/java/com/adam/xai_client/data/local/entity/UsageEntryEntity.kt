package com.adam.xai_client.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "usage_entries", indices = [Index("createdAt")])
data class UsageEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val modelId: String?,
    val totalTokens: Long?,
    val costInUsdTicks: Long?,
    val estimated: Boolean = false,
    val historical: Boolean = false
)

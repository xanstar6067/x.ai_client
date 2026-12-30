package com.adam.xai_client.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import com.adam.xai_client.data.local.entity.UsageEntryEntity

data class UsageGroup(
    val monthIndex: Int,
    val modelId: String?,
    val requests: Long,
    val totalTokens: Long?,
    val costInUsdTicks: Long?,
    val pricedRequests: Long,
    val estimated: Boolean,
    val historical: Boolean
)

@Dao
interface UsageDao {
    @Insert
    suspend fun insert(entry: UsageEntryEntity)

    @Query("DELETE FROM usage_entries WHERE createdAt < :start")
    suspend fun deleteBefore(start: Long)

    @Query(
        """
        SELECT CASE WHEN createdAt < :secondMonth THEN 0
                    WHEN createdAt < :currentMonth THEN 1 ELSE 2 END AS monthIndex,
               modelId, COUNT(*) AS requests, SUM(totalTokens) AS totalTokens,
               SUM(costInUsdTicks) AS costInUsdTicks, COUNT(costInUsdTicks) AS pricedRequests,
               MAX(estimated) AS estimated, MAX(historical) AS historical
        FROM usage_entries
        WHERE createdAt >= :start AND createdAt < :end
        GROUP BY monthIndex, modelId
        """
    )
    fun observeGroups(start: Long, secondMonth: Long, currentMonth: Long, end: Long): Flow<List<UsageGroup>>
}

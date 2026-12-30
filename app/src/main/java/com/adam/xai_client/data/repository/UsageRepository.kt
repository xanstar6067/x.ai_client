package com.adam.xai_client.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.adam.xai_client.data.local.database.AppDatabase
import com.adam.xai_client.data.local.entity.UsageEntryEntity
import com.adam.xai_client.data.remote.api.TokenUsage
import com.adam.xai_client.domain.model.AiModel
import com.adam.xai_client.domain.model.UsagePeriod
import com.adam.xai_client.domain.model.estimatedTokenUsageCostMicrosOrNull
import com.adam.xai_client.domain.model.withChatTokenPricing
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

internal class UsageRepository(private val database: AppDatabase) {
    private val dao = database.usageDao()

    fun observe(period: UsagePeriod) = dao.observeGroups(
        start = period.starts[0],
        secondMonth = period.starts[1],
        currentMonth = period.starts[2],
        end = period.end
    )

    suspend fun record(modelId: String, usage: TokenUsage?, costInUsdTicks: Long?) {
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val start = UsagePeriod(now.atZone(zone).toLocalDate(), zone).starts.first()
        withContext(NonCancellable) {
            try {
                val estimatedMicros = if (costInUsdTicks == null && usage != null) {
                    val modelDao = database.aiModelDao()
                    val catalogModel = modelDao.getModel(modelId)?.asDomain()
                        ?: modelDao.getModels().asSequence().map { it.asDomain() }.firstOrNull { modelId in it.aliases }
                    val model = (catalogModel ?: AiModel(id = modelId)).withChatTokenPricing(modelId)
                    estimatedTokenUsageCostMicrosOrNull(
                        usage.promptTokens, usage.completionTokens, usage.cachedTokens, usage.imageTokens, model
                    )
                } else null
                database.withTransaction {
                    dao.insert(
                        UsageEntryEntity(
                            createdAt = now.toEpochMilli(),
                            modelId = modelId,
                            totalTokens = usage?.let {
                                it.totalTokens.toLong().takeIf { total -> total > 0 }
                                    ?: (it.promptTokens.toLong() + it.completionTokens)
                            },
                            costInUsdTicks = costInUsdTicks ?: estimatedMicros?.times(10_000),
                            estimated = estimatedMicros != null
                        )
                    )
                    dao.deleteBefore(start)
                }
            } catch (_: Exception) {
                Log.w("UsageRepository", "Could not record completed model request")
            }
        }
    }
}

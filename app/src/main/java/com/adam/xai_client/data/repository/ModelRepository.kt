package com.adam.xai_client.data.repository

import androidx.room.withTransaction
import com.adam.xai_client.data.local.database.AppDatabase
import com.adam.xai_client.data.local.entity.AiModelEntity
import com.adam.xai_client.data.remote.api.XaiApiClient
import com.adam.xai_client.domain.model.AiModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ModelRepository(
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository,
    private val apiClient: XaiApiClient
) {
    private val aiModelDao = database.aiModelDao()
    private val refreshMutex = Mutex()

    val models: Flow<List<AiModel>> = aiModelDao.observeModels()
        .map { entities -> entities.map { it.asDomain() } }

    val enabledModels: Flow<List<AiModel>> = aiModelDao.observeEnabledModels()
        .map { entities -> entities.map { it.asDomain() } }

    suspend fun ensureKnownModels() = refreshMutex.withLock {
        seedKnownModels()
    }

    private suspend fun seedKnownModels() {
        val needsSeedUpdate = settingsRepository.currentModelSeedVersion() < MODEL_SEED_VERSION
        database.withTransaction {
            val existingIds = aiModelDao.getModels().mapTo(mutableSetOf()) { it.id }
            val seeds = when {
                existingIds.isEmpty() -> knownXaiModels()
                needsSeedUpdate -> latestXaiModels().filterNot { it.id in existingIds }
                else -> emptyList()
            }
            if (seeds.isNotEmpty()) {
                aiModelDao.upsertModels(seeds.map { it.asEntity(updatedAt = System.currentTimeMillis()) })
            }
        }
        if (needsSeedUpdate) {
            settingsRepository.setModelSeedVersion(MODEL_SEED_VERSION)
        }
    }

    suspend fun refreshModels(): Boolean = refreshMutex.withLock {
        val settings = settingsRepository.currentApiSettings()
        if (settings.apiKey.isBlank()) {
            throw IllegalStateException("API-ключ не задан.")
        }

        seedKnownModels()
        val catalog = apiClient.getModels(
            apiKey = settings.apiKey,
            baseUrl = settings.baseUrl
        )
        val models = catalog.models
        database.withTransaction {
            upsertModelsPreservingEnabled(models)
            if (catalog.isComplete && models.isNotEmpty()) {
                aiModelDao.deleteModelsNotIn(models.map { it.id })
            }
        }
        catalog.isComplete
    }

    private suspend fun upsertModelsPreservingEnabled(models: List<AiModel>) {
        val existingById = aiModelDao.getModels().associateBy { it.id }
        val now = System.currentTimeMillis()
        aiModelDao.upsertModels(
            models.map { model ->
                val existing = existingById[model.id]?.asDomain()
                model.withFallbackMetadata(existing)
                    .copy(
                        name = model.name.ifBlank { model.id },
                        isEnabledForChat = existingById[model.id]?.isEnabledForChat
                            ?: model.isEnabledForChat
                    )
                    .asEntity(updatedAt = now)
            }
        )
    }

    suspend fun setModelEnabled(modelId: String, enabled: Boolean) {
        aiModelDao.setEnabled(modelId = modelId, enabled = enabled)
    }

    suspend fun updateTokenPrices(
        modelId: String,
        promptTextTokenPrice: Int?,
        cachedPromptTextTokenPrice: Int?,
        completionTextTokenPrice: Int?
    ) {
        val existing = aiModelDao.getModel(modelId) ?: return
        aiModelDao.upsertModels(
            listOf(
                existing.copy(
                    promptTextTokenPrice = promptTextTokenPrice,
                    cachedPromptTextTokenPrice = cachedPromptTextTokenPrice,
                    completionTextTokenPrice = completionTextTokenPrice,
                    updatedAt = System.currentTimeMillis()
                )
            )
        )
    }

    suspend fun getModel(modelId: String): AiModel? {
        return aiModelDao.getModel(modelId)?.asDomain()
    }

    private fun latestXaiModels(): List<AiModel> = listOf(
        AiModel(id = "grok-4.7", inputModalities = listOf("text", "image"), outputModalities = listOf("text")),
        AiModel(id = "grok-imagine-image-2.0"),
        AiModel(id = "grok-imagine-video-1.5"),
        AiModel(id = "grok-imagine-video-1.5-lite")
    )

    private fun knownXaiModels(): List<AiModel> = latestXaiModels() + listOf(
        AiModel(id = "grok-4.20-multi-agent", name = "grok-4.20-multi-agent"),
        AiModel(id = "grok-4.20-reasoning", name = "grok-4.20-reasoning"),
        AiModel(id = "grok-4.20-non-reasoning", name = "grok-4.20-non-reasoning"),
        AiModel(id = "grok-imagine-image", name = "grok-imagine-image"),
        AiModel(id = "grok-imagine-video", name = "grok-imagine-video")
    )

    private companion object {
        const val MODEL_SEED_VERSION = 1L
    }

    private fun AiModel.withFallbackMetadata(fallback: AiModel?): AiModel {
        if (fallback == null) return this
        return copy(
            aliases = aliases.ifEmpty { fallback.aliases },
            fingerprint = fingerprint ?: fallback.fingerprint,
            version = version ?: fallback.version,
            inputModalities = inputModalities.ifEmpty { fallback.inputModalities },
            outputModalities = outputModalities.ifEmpty { fallback.outputModalities },
            maxPromptLength = maxPromptLength ?: fallback.maxPromptLength,
            promptTextTokenPrice = promptTextTokenPrice ?: fallback.promptTextTokenPrice,
            cachedPromptTextTokenPrice = cachedPromptTextTokenPrice ?: fallback.cachedPromptTextTokenPrice,
            completionTextTokenPrice = completionTextTokenPrice ?: fallback.completionTextTokenPrice,
            promptImageTokenPrice = promptImageTokenPrice ?: fallback.promptImageTokenPrice,
            searchPrice = searchPrice ?: fallback.searchPrice,
            imagePrice = imagePrice ?: fallback.imagePrice
        )
    }
}

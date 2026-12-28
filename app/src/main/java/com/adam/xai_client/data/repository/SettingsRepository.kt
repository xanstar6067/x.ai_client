package com.adam.xai_client.data.repository

import com.adam.xai_client.data.local.settings.SettingsDataStore
import com.adam.xai_client.domain.model.ApiSettings
import com.adam.xai_client.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class SettingsRepository(
    private val settingsDataStore: SettingsDataStore
) {
    val apiSettings: Flow<ApiSettings> = settingsDataStore.apiSettings
    val lastSelectedModelId: Flow<String?> = settingsDataStore.lastSelectedModelId
    val lastSelectedRoleId: Flow<Long?> = settingsDataStore.lastSelectedRoleId
    val chatNamingModelId: Flow<String?> = settingsDataStore.chatNamingModelId
    val streamingHapticsEnabled: Flow<Boolean> = settingsDataStore.streamingHapticsEnabled
    val uiHapticsEnabled: Flow<Boolean> = settingsDataStore.uiHapticsEnabled
    val themeMode: Flow<AppThemeMode> = settingsDataStore.themeMode
    val promptCachingEnabled: Flow<Boolean> = apiSettings.map { it.promptCachingEnabled }

    suspend fun currentApiSettings(): ApiSettings = apiSettings.first()

    suspend fun currentModelSeedVersion(): Long = settingsDataStore.currentModelSeedVersion()

    suspend fun setModelSeedVersion(version: Long) = settingsDataStore.setModelSeedVersion(version)

    suspend fun saveApiSettings(apiKey: String, baseUrl: String) {
        settingsDataStore.saveApiSettings(apiKey = apiKey, baseUrl = baseUrl)
    }

    suspend fun setLastSelectedModelId(modelId: String?) {
        settingsDataStore.setLastSelectedModelId(modelId)
    }

    suspend fun setLastSelectedRoleId(roleId: Long?) {
        settingsDataStore.setLastSelectedRoleId(roleId)
    }

    suspend fun setChatNamingModelId(modelId: String?) {
        settingsDataStore.setChatNamingModelId(modelId)
    }

    suspend fun setStreamingHapticsEnabled(enabled: Boolean) {
        settingsDataStore.setStreamingHapticsEnabled(enabled)
    }

    suspend fun setUiHapticsEnabled(enabled: Boolean) {
        settingsDataStore.setUiHapticsEnabled(enabled)
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        settingsDataStore.setThemeMode(themeMode)
    }

    suspend fun setPromptCachingEnabled(enabled: Boolean) {
        settingsDataStore.setPromptCachingEnabled(enabled)
    }
}

package com.adam.xai_client.data.local.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.adam.xai_client.domain.model.ApiSettings
import com.adam.xai_client.ui.theme.AppThemeMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

private val Context.xaiSettingsDataStore by preferencesDataStore(name = "xai_settings")

class SettingsDataStore(private val context: Context) {
    private val apiKeyCipher = ApiKeyCipher()

    val apiSettings: Flow<ApiSettings> = context.xaiSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .onEach { preferences ->
            migrateLegacyApiKey(preferences)
        }
        .map { preferences ->
            ApiSettings(
                apiKey = readApiKey(preferences),
                baseUrl = preferences[BASE_URL]?.takeIf { it.isNotBlank() }
                    ?: ApiSettings.DEFAULT_BASE_URL,
                promptCachingEnabled = preferences[PROMPT_CACHING_ENABLED] ?: true
            )
        }

    val lastSelectedModelId: Flow<String?> = context.xaiSettingsDataStore.data
        .map { preferences -> preferences[LAST_SELECTED_MODEL_ID] }

    val lastSelectedRoleId: Flow<Long?> = context.xaiSettingsDataStore.data
        .map { preferences -> preferences[LAST_SELECTED_ROLE_ID] }

    val chatNamingModelId: Flow<String?> = context.xaiSettingsDataStore.data
        .map { preferences -> preferences[CHAT_NAMING_MODEL_ID] }

    val streamingHapticsEnabled: Flow<Boolean> = context.xaiSettingsDataStore.data
        .map { preferences -> preferences[STREAMING_HAPTICS_ENABLED] ?: true }

    val uiHapticsEnabled: Flow<Boolean> = context.xaiSettingsDataStore.data
        .map { preferences -> preferences[UI_HAPTICS_ENABLED] ?: true }

    val themeMode: Flow<AppThemeMode> = context.xaiSettingsDataStore.data
        .map { preferences -> AppThemeMode.fromStorageValue(preferences[THEME_MODE]) }

    suspend fun currentModelSeedVersion(): Long =
        context.xaiSettingsDataStore.data.first()[MODEL_SEED_VERSION] ?: 0L

    suspend fun setModelSeedVersion(version: Long) {
        context.xaiSettingsDataStore.edit { preferences ->
            preferences[MODEL_SEED_VERSION] = version
        }
    }

    suspend fun saveApiSettings(apiKey: String, baseUrl: String) {
        val trimmedApiKey = apiKey.trim()
        context.xaiSettingsDataStore.edit { preferences ->
            preferences.remove(API_KEY)
            if (trimmedApiKey.isBlank()) {
                preferences.remove(ENCRYPTED_API_KEY)
            } else {
                preferences[ENCRYPTED_API_KEY] = apiKeyCipher.encrypt(trimmedApiKey)
            }
            preferences[BASE_URL] = baseUrl.trim().ifBlank { ApiSettings.DEFAULT_BASE_URL }
        }
    }

    private suspend fun migrateLegacyApiKey(preferences: Preferences) {
        val legacyApiKey = preferences[API_KEY]?.trim().orEmpty()
        val encryptedApiKey = preferences[ENCRYPTED_API_KEY].orEmpty()
        if (legacyApiKey.isBlank() || encryptedApiKey.isNotBlank()) {
            return
        }

        context.xaiSettingsDataStore.edit { mutablePreferences ->
            if (mutablePreferences[API_KEY] == legacyApiKey && mutablePreferences[ENCRYPTED_API_KEY].isNullOrBlank()) {
                mutablePreferences[ENCRYPTED_API_KEY] = apiKeyCipher.encrypt(legacyApiKey)
                mutablePreferences.remove(API_KEY)
            }
        }
    }

    private fun readApiKey(preferences: Preferences): String {
        val encryptedApiKey = preferences[ENCRYPTED_API_KEY].orEmpty()
        if (encryptedApiKey.isNotBlank()) {
            return runCatching { apiKeyCipher.decrypt(encryptedApiKey) }.getOrDefault("")
        }
        return preferences[API_KEY].orEmpty()
    }

    suspend fun setLastSelectedModelId(modelId: String?) {
        context.xaiSettingsDataStore.edit { preferences ->
            if (modelId == null) {
                preferences.remove(LAST_SELECTED_MODEL_ID)
            } else {
                preferences[LAST_SELECTED_MODEL_ID] = modelId
            }
        }
    }

    suspend fun setLastSelectedRoleId(roleId: Long?) {
        context.xaiSettingsDataStore.edit { preferences ->
            if (roleId == null) {
                preferences.remove(LAST_SELECTED_ROLE_ID)
            } else {
                preferences[LAST_SELECTED_ROLE_ID] = roleId
            }
        }
    }

    suspend fun setChatNamingModelId(modelId: String?) {
        context.xaiSettingsDataStore.edit { preferences ->
            if (modelId == null) {
                preferences.remove(CHAT_NAMING_MODEL_ID)
            } else {
                preferences[CHAT_NAMING_MODEL_ID] = modelId
            }
        }
    }

    suspend fun setStreamingHapticsEnabled(enabled: Boolean) {
        context.xaiSettingsDataStore.edit { preferences ->
            preferences[STREAMING_HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun setUiHapticsEnabled(enabled: Boolean) {
        context.xaiSettingsDataStore.edit { preferences ->
            preferences[UI_HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        context.xaiSettingsDataStore.edit { preferences ->
            preferences[THEME_MODE] = themeMode.storageValue
        }
    }

    suspend fun setPromptCachingEnabled(enabled: Boolean) {
        context.xaiSettingsDataStore.edit { preferences ->
            preferences[PROMPT_CACHING_ENABLED] = enabled
        }
    }

    private companion object {
        val API_KEY = stringPreferencesKey("api_key")
        val ENCRYPTED_API_KEY = stringPreferencesKey("encrypted_api_key")
        val BASE_URL = stringPreferencesKey("base_url")
        val PROMPT_CACHING_ENABLED = booleanPreferencesKey("prompt_caching_enabled")
        val LAST_SELECTED_MODEL_ID = stringPreferencesKey("last_selected_model_id")
        val LAST_SELECTED_ROLE_ID = longPreferencesKey("last_selected_role_id")
        val CHAT_NAMING_MODEL_ID = stringPreferencesKey("chat_naming_model_id")
        val STREAMING_HAPTICS_ENABLED = booleanPreferencesKey("streaming_haptics_enabled")
        val UI_HAPTICS_ENABLED = booleanPreferencesKey("ui_haptics_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MODEL_SEED_VERSION = longPreferencesKey("model_seed_version")
    }
}

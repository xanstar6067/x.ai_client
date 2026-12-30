package com.adam.xai_client

import android.content.Context
import androidx.room.Room
import com.adam.xai_client.data.local.database.AppDatabase
import com.adam.xai_client.data.local.settings.SettingsDataStore
import com.adam.xai_client.data.remote.api.XaiApiClient
import com.adam.xai_client.data.remote.client.KtorXaiApiClient
import com.adam.xai_client.data.repository.ChatAttachmentStorage
import com.adam.xai_client.data.repository.ChatRepository
import com.adam.xai_client.data.repository.CharacterRepository
import com.adam.xai_client.data.repository.CompactionPromptRepository
import com.adam.xai_client.data.repository.BackupRepository
import com.adam.xai_client.data.repository.ImageRepository
import com.adam.xai_client.data.repository.ModelRepository
import com.adam.xai_client.data.repository.RoleRepository
import com.adam.xai_client.data.repository.SettingsRepository
import com.adam.xai_client.data.repository.UsageRepository
import com.adam.xai_client.data.repository.VideoRepository
import com.adam.xai_client.domain.token.TokenCounter
import com.adam.xai_client.domain.usecase.GenerateChatTitleUseCase
import com.adam.xai_client.domain.usecase.CompactChatUseCase
import com.adam.xai_client.domain.usecase.SendMessageUseCase

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase = Room.databaseBuilder(
        appContext,
        AppDatabase::class.java,
        "xai_chat.db"
    ).addMigrations(
        AppDatabase.MIGRATION_1_2,
        AppDatabase.MIGRATION_2_3,
        AppDatabase.MIGRATION_3_4,
        AppDatabase.MIGRATION_4_5,
        AppDatabase.MIGRATION_5_6,
        AppDatabase.MIGRATION_6_7,
        AppDatabase.MIGRATION_7_8,
        AppDatabase.MIGRATION_8_9,
        AppDatabase.MIGRATION_9_10,
        AppDatabase.MIGRATION_10_11,
        AppDatabase.MIGRATION_11_12,
        AppDatabase.MIGRATION_12_13,
        AppDatabase.MIGRATION_13_14,
        AppDatabase.MIGRATION_14_15,
        AppDatabase.MIGRATION_15_16,
        AppDatabase.MIGRATION_16_17,
        AppDatabase.MIGRATION_17_18,
        AppDatabase.MIGRATION_18_19,
        AppDatabase.MIGRATION_19_20,
        AppDatabase.MIGRATION_20_21
    ).build()

    val settingsRepository: SettingsRepository = SettingsRepository(
        SettingsDataStore(appContext)
    )

    internal val usageRepository = UsageRepository(database)
    val apiClient: XaiApiClient = KtorXaiApiClient(onUsage = usageRepository::record)

    val tokenCounter: TokenCounter = TokenCounter()

    val backupRepository: BackupRepository = BackupRepository(appContext, database)

    val chatAttachmentStorage: ChatAttachmentStorage = ChatAttachmentStorage(appContext)

    val chatRepository: ChatRepository = ChatRepository(database)
    val characterRepository = CharacterRepository(database, chatRepository, appContext.contentResolver)
    val compactionPromptRepository = CompactionPromptRepository(database.compactionPromptDao())

    val roleRepository: RoleRepository = RoleRepository(
        modelRoleDao = database.modelRoleDao(),
        settingsRepository = settingsRepository
    )

    val modelRepository: ModelRepository = ModelRepository(
        database = database,
        settingsRepository = settingsRepository,
        apiClient = apiClient
    )

    val imageRepository: ImageRepository = ImageRepository(
        context = appContext,
        database = database,
        settingsRepository = settingsRepository,
        apiClient = apiClient
    )

    val videoRepository: VideoRepository = VideoRepository(
        context = appContext,
        database = database,
        settingsRepository = settingsRepository,
        apiClient = apiClient
    )

    val generateChatTitleUseCase: GenerateChatTitleUseCase = GenerateChatTitleUseCase(
        settingsRepository = settingsRepository,
        apiClient = apiClient
    )

    val compactChatUseCase = CompactChatUseCase(
        chatRepository = chatRepository,
        promptRepository = compactionPromptRepository,
        settingsRepository = settingsRepository,
        modelRepository = modelRepository,
        apiClient = apiClient,
        tokenCounter = tokenCounter
    )

    val sendMessageUseCase: SendMessageUseCase = SendMessageUseCase(
        chatRepository = chatRepository,
        roleRepository = roleRepository,
        settingsRepository = settingsRepository,
        apiClient = apiClient,
        modelRepository = modelRepository,
        generateChatTitleUseCase = generateChatTitleUseCase,
        tokenCounter = tokenCounter
    )
}

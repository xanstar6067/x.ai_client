package com.adam.xai_client.navigation

import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.currentBackStackEntryAsState
import com.adam.xai_client.ui.haptics.rememberHapticClick
import com.adam.xai_client.ui.settings.SettingsMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.adam.xai_client.AppContainer
import com.adam.xai_client.ui.backup.BackupScreen
import com.adam.xai_client.ui.backup.BackupViewModel
import com.adam.xai_client.ui.chat.ChatScreen
import com.adam.xai_client.ui.chat.ChatViewModel
import com.adam.xai_client.ui.chatlist.ChatListScreen
import com.adam.xai_client.ui.chatlist.ChatListViewModel
import com.adam.xai_client.ui.haptics.LocalUiHapticsEnabled
import com.adam.xai_client.ui.images.ImageGenerationScreen
import com.adam.xai_client.ui.images.ImageGenerationViewModel
import com.adam.xai_client.ui.models.ModelsScreen
import com.adam.xai_client.ui.models.ModelsViewModel
import com.adam.xai_client.ui.pricing.PricingScreen
import com.adam.xai_client.ui.pricing.PricingViewModel
import com.adam.xai_client.ui.roles.RolesScreen
import com.adam.xai_client.ui.characters.CharactersScreen
import com.adam.xai_client.ui.compaction.CompactionPromptsScreen
import com.adam.xai_client.ui.roles.RolesViewModel
import com.adam.xai_client.ui.settings.SettingsScreen
import com.adam.xai_client.ui.settings.SettingsViewModel
import com.adam.xai_client.ui.usage.UsageScreen
import com.adam.xai_client.ui.usage.UsageViewModel
import com.adam.xai_client.ui.videos.VideoGenerationScreen
import com.adam.xai_client.ui.videos.VideoGenerationViewModel

private const val EXIT_CONFIRMATION_WINDOW_MS = 2_000L

@Composable
fun XaiChatNavHost(container: AppContainer, onExit: () -> Unit) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var videoSelected by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    var exitDeadline by remember(route) { mutableLongStateOf(0L) }
    BackHandler(enabled = route == Screen.ChatList.route) {
        val now = SystemClock.elapsedRealtime()
        if (now < exitDeadline) {
            exitDeadline = 0L
            onExit()
        } else {
            exitDeadline = now + EXIT_CONFIRMATION_WINDOW_MS
            Toast.makeText(context, "Нажмите «Назад» ещё раз, чтобы выйти", Toast.LENGTH_SHORT).show()
        }
    }

    fun showChats() {
        navController.popBackStack(Screen.ChatList.route, inclusive = false, saveState = true)
    }

    fun openSection(screen: Screen) {
        if (screen.route == navController.currentDestination?.route) return
        if (screen == Screen.ChatList) {
            showChats()
            return
        }
        if (screen == Screen.Images || screen == Screen.Videos) {
            videoSelected = screen == Screen.Videos
        }
        navController.navigate(screen.route) {
            popUpTo(Screen.ChatList.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val uiHapticsEnabled = container.settingsRepository.uiHapticsEnabled
        .collectAsStateWithLifecycle(initialValue = true)
        .value

    CompositionLocalProvider(LocalUiHapticsEnabled provides uiHapticsEnabled) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                val studio = route == Screen.Images.route || route == Screen.Videos.route
                if (studio || route == Screen.ChatList.route || route == Screen.SettingsMenu.route) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = route == Screen.ChatList.route,
                            onClick = rememberHapticClick { openSection(Screen.ChatList) },
                            icon = { Icon(Icons.Default.Forum, null) },
                            label = { Text("Чаты") }
                        )
                        NavigationBarItem(
                            selected = studio,
                            onClick = rememberHapticClick {
                                openSection(if (videoSelected) Screen.Videos else Screen.Images)
                            },
                            icon = { Icon(Icons.Default.PermMedia, null) },
                            label = { Text("Студия") }
                        )
                        NavigationBarItem(
                            selected = route == Screen.SettingsMenu.route,
                            onClick = rememberHapticClick { openSection(Screen.SettingsMenu) },
                            icon = { Icon(Icons.Default.Settings, null) },
                            label = { Text("Настройки") }
                        )
                    }
                }
            }
        ) { padding ->
            NavHost(
                modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                navController = navController,
                startDestination = Screen.ChatList.route
            ) {
                composable(Screen.ChatList.route) {
                    val viewModel: ChatListViewModel = viewModel(
                        factory = ChatListViewModel.factory(container)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    ChatListScreen(
                        state = state,
                        onOpenChat = { chatId -> navController.navigate(Screen.Chat.route(chatId)) },
                        onNewChat = { navController.navigate(Screen.NewChat.route) },
                        onDeleteChat = viewModel::deleteChat,
                        onDuplicateChat = viewModel::duplicateChat,
                        onErrorShown = viewModel::clearError
                    )
                }

                composable(Screen.NewChat.route) {
                    val viewModel: ChatViewModel = viewModel(
                        key = "chat-new",
                        factory = ChatViewModel.factory(container = container, chatId = null)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    ChatScreen(
                        state = state,
                        onInputChange = viewModel::onInputChange,
                        onModelSelected = viewModel::onModelSelected,
                        onRoleSelected = viewModel::onRoleSelected,
                        onCharacterSelection = viewModel::onCharacterSelection,
                        onOpenCharacters = { navController.navigate(Screen.Characters.route) },
                        onCompactionPromptSelected = viewModel::onCompactionPromptSelected,
                        onCompactChat = viewModel::compactChat,
                        onUndoCompaction = viewModel::undoCompaction,
                        onSend = viewModel::sendMessage,
                        onStopSending = viewModel::stopSending,
                        onRegenerate = viewModel::regenerateResponse,
                        onResendMessage = viewModel::resendFromUserMessage,
                        onSwitchMessageVersion = viewModel::switchMessageVersion,
                        onUpdateMessage = viewModel::updateMessageText,
                        onDeleteMessage = viewModel::deleteMessage,
                        onModelInfoOpenChange = viewModel::setModelInfoOpen,
                        onModelSettingsOpenChange = viewModel::setModelSettingsOpen,
                        onMaxTokensChange = viewModel::updateMaxTokens,
                        onTemperatureChange = viewModel::updateTemperature,
                        onTopPChange = viewModel::updateTopP,
                        onFrequencyPenaltyChange = viewModel::updateFrequencyPenalty,
                        onPresencePenaltyChange = viewModel::updatePresencePenalty,
                        onReasoningEffortChange = viewModel::updateReasoningEffort,
                        onContextMessageLimitChange = viewModel::updateContextMessageLimit,
                        onWebSearchEnabledChange = viewModel::updateWebSearchEnabled,
                        onAttachmentSelected = viewModel::attachFile,
                        onRemoveAttachment = viewModel::removePendingAttachment,
                        onResetModelSettings = viewModel::resetModelSettings,
                        onBack = { navController.popBackStack() },
                        onErrorShown = viewModel::clearError
                    )
                }

                composable(
                    route = Screen.Chat.pattern,
                    arguments = listOf(navArgument(Screen.Chat.ARG_CHAT_ID) { type = NavType.LongType })
                ) { backStackEntry ->
                    val chatId = backStackEntry.arguments?.getLong(Screen.Chat.ARG_CHAT_ID)
                    val viewModel: ChatViewModel = viewModel(
                        key = "chat-$chatId",
                        factory = ChatViewModel.factory(container = container, chatId = chatId)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    ChatScreen(
                        state = state,
                        onInputChange = viewModel::onInputChange,
                        onModelSelected = viewModel::onModelSelected,
                        onRoleSelected = viewModel::onRoleSelected,
                        onCharacterSelection = viewModel::onCharacterSelection,
                        onOpenCharacters = { navController.navigate(Screen.Characters.route) },
                        onCompactionPromptSelected = viewModel::onCompactionPromptSelected,
                        onCompactChat = viewModel::compactChat,
                        onUndoCompaction = viewModel::undoCompaction,
                        onSend = viewModel::sendMessage,
                        onStopSending = viewModel::stopSending,
                        onRegenerate = viewModel::regenerateResponse,
                        onResendMessage = viewModel::resendFromUserMessage,
                        onSwitchMessageVersion = viewModel::switchMessageVersion,
                        onUpdateMessage = viewModel::updateMessageText,
                        onDeleteMessage = viewModel::deleteMessage,
                        onModelInfoOpenChange = viewModel::setModelInfoOpen,
                        onModelSettingsOpenChange = viewModel::setModelSettingsOpen,
                        onMaxTokensChange = viewModel::updateMaxTokens,
                        onTemperatureChange = viewModel::updateTemperature,
                        onTopPChange = viewModel::updateTopP,
                        onFrequencyPenaltyChange = viewModel::updateFrequencyPenalty,
                        onPresencePenaltyChange = viewModel::updatePresencePenalty,
                        onReasoningEffortChange = viewModel::updateReasoningEffort,
                        onContextMessageLimitChange = viewModel::updateContextMessageLimit,
                        onWebSearchEnabledChange = viewModel::updateWebSearchEnabled,
                        onAttachmentSelected = viewModel::attachFile,
                        onRemoveAttachment = viewModel::removePendingAttachment,
                        onResetModelSettings = viewModel::resetModelSettings,
                        onBack = { navController.popBackStack() },
                        onErrorShown = viewModel::clearError
                    )
                }

                composable(Screen.SettingsMenu.route) {
                    SettingsMenu(
                        onOpenModels = { navController.navigate(Screen.Models.route) },
                        onOpenRoles = { navController.navigate(Screen.Roles.route) },
                        onOpenCharacters = { navController.navigate(Screen.Characters.route) },
                        onOpenCompactionPrompts = { navController.navigate(Screen.CompactionPrompts.route) },
                        onOpenPricing = { navController.navigate(Screen.Pricing.route) },
                        onOpenUsage = { navController.navigate(Screen.Usage.route) },
                        onOpenBackups = { navController.navigate(Screen.Backups.route) },
                        onOpenSettings = { navController.navigate(Screen.Settings.route) }
                    )
                }

                composable(Screen.Characters.route) {
                    CharactersScreen(container.characterRepository, onBack = { navController.popBackStack() })
                }

                composable(Screen.CompactionPrompts.route) {
                    CompactionPromptsScreen(container.compactionPromptRepository, onBack = { navController.popBackStack() })
                }

                composable(Screen.Settings.route) {
                    val viewModel: SettingsViewModel = viewModel(
                        factory = SettingsViewModel.factory(container)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    SettingsScreen(
                        state = state,
                        onApiKeyChange = viewModel::onApiKeyChange,
                        onBaseUrlChange = viewModel::onBaseUrlChange,
                        onPromptCachingChange = viewModel::onPromptCachingChange,
                        onStreamingHapticsChange = viewModel::onStreamingHapticsChange,
                        onUiHapticsChange = viewModel::onUiHapticsChange,
                        onThemeModeChange = viewModel::onThemeModeChange,
                        onNamingModelSelected = viewModel::onNamingModelSelected,
                        onSave = viewModel::save,
                        onCheckConnection = viewModel::checkConnection,
                        onBack = { navController.popBackStack() },
                        onMessageShown = viewModel::clearTransientMessages
                    )
                }

                composable(Screen.Models.route) {
                    val viewModel: ModelsViewModel = viewModel(
                        factory = ModelsViewModel.factory(container)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    ModelsScreen(
                        state = state,
                        onRefresh = viewModel::refreshModels,
                        onToggleModel = viewModel::setModelEnabled,
                        onBack = { navController.popBackStack() },
                        onMessageShown = viewModel::clearTransientMessages
                    )
                }

                composable(Screen.Pricing.route) {
                    val viewModel: PricingViewModel = viewModel(
                        factory = PricingViewModel.factory(container)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    PricingScreen(
                        state = state,
                        onAutofill = viewModel::autofillKnownPrices,
                        onPriceChange = viewModel::updatePrice,
                        onSave = viewModel::save,
                        onBack = { navController.popBackStack() },
                        onMessageShown = viewModel::clearTransientMessages
                    )
                }

                composable(Screen.Usage.route) {
                    val viewModel: UsageViewModel = viewModel(factory = UsageViewModel.factory(container))
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    UsageScreen(state = state, onBack = { navController.popBackStack() })
                }

                composable(Screen.Roles.route) {
                    val viewModel: RolesViewModel = viewModel(
                        factory = RolesViewModel.factory(container)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    RolesScreen(
                        state = state,
                        onCreateRole = viewModel::createRole,
                        onUpdateRole = viewModel::updateRole,
                        onDeleteRole = viewModel::deleteRole,
                        onSetDefaultRole = viewModel::setDefaultRole,
                        onBack = { navController.popBackStack() },
                        onMessageShown = viewModel::clearTransientMessages
                    )
                }

                composable(Screen.Images.route) {
                    val viewModel: ImageGenerationViewModel = viewModel(
                        factory = ImageGenerationViewModel.factory(container)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    ImageGenerationScreen(
                        state = state,
                        onPromptChange = viewModel::onPromptChange,
                        onSourceImageUrlChange = viewModel::onSourceImageUrlChange,
                        onSourceImageFilesSelected = viewModel::onSourceImageFilesSelected,
                        onRemoveSourceImage = viewModel::removeSourceImage,
                        onAspectRatioChange = viewModel::onAspectRatioChange,
                        onResolutionChange = viewModel::onResolutionChange,
                        onQualityChange = viewModel::onQualityChange,
                        onModelSelected = viewModel::onModelSelected,
                        onChatSelected = viewModel::onChatSelected,
                        onNewChat = viewModel::newChat,
                        onDeleteChat = viewModel::deleteChat,
                        onDuplicateChat = viewModel::duplicateChat,
                        onImageSettingsOpenChange = viewModel::setImageSettingsOpen,
                        onModelInfoOpenChange = viewModel::setModelInfoOpen,
                        onSwitchMode = { openSection(Screen.Videos) },
                        onEditFromMessage = viewModel::editFromMessage,
                        onUpdateUserMessage = viewModel::updateUserMessageText,
                        onDeleteMessage = viewModel::deleteMessage,
                        onClearEditSource = viewModel::clearEditSource,
                        onGenerate = viewModel::generate,
                        onStopGeneration = viewModel::stopGeneration,
                        onGenerateFromMessage = viewModel::generateFromUserMessage,
                        onRegenerate = viewModel::regenerateResponse,
                        onSwitchMessageVersion = viewModel::switchMessageVersion,
                        onSave = viewModel::save,
                        onStoragePermissionDenied = viewModel::onStoragePermissionDenied,
                        onBack = ::showChats,
                        onMessageShown = viewModel::clearTransientMessages
                    )
                }

                composable(Screen.Videos.route) {
                    val viewModel: VideoGenerationViewModel = viewModel(
                        factory = VideoGenerationViewModel.factory(container)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    VideoGenerationScreen(
                        state = state,
                        onPromptChange = viewModel::onPromptChange,
                        onSourceImageUrlChange = viewModel::onSourceImageUrlChange,
                        onSourceImageFileSelected = viewModel::onSourceImageFileSelected,
                        onDurationChange = viewModel::onDurationChange,
                        onAspectRatioChange = viewModel::onAspectRatioChange,
                        onResolutionChange = viewModel::onResolutionChange,
                        onModelSelected = viewModel::onModelSelected,
                        onChatSelected = viewModel::onChatSelected,
                        onNewChat = viewModel::newChat,
                        onDeleteChat = viewModel::deleteChat,
                        onDuplicateChat = viewModel::duplicateChat,
                        onVideoSettingsOpenChange = viewModel::setVideoSettingsOpen,
                        onModelInfoOpenChange = viewModel::setModelInfoOpen,
                        onSwitchMode = { openSection(Screen.Images) },
                        onUpdateUserMessage = viewModel::updateUserMessageText,
                        onDeleteMessage = viewModel::deleteMessage,
                        onGenerate = viewModel::generate,
                        onStopGeneration = viewModel::stopGeneration,
                        onGenerateFromMessage = viewModel::generateFromUserMessage,
                        onRegenerate = viewModel::regenerateResponse,
                        onSwitchMessageVersion = viewModel::switchMessageVersion,
                        onSave = viewModel::save,
                        onStoragePermissionDenied = viewModel::onStoragePermissionDenied,
                        onBack = ::showChats,
                        onMessageShown = viewModel::clearTransientMessages
                    )
                }

                composable(Screen.Backups.route) {
                    val viewModel: BackupViewModel = viewModel(
                        factory = BackupViewModel.factory(container)
                    )
                    val state = viewModel.uiState.collectAsStateWithLifecycle().value
                    BackupScreen(
                        state = state,
                        onExport = viewModel::exportBackup,
                        onImport = viewModel::importBackup,
                        onBack = { navController.popBackStack() },
                        onMessageShown = viewModel::clearTransientMessages
                    )
                }
            }
        }
    }
}

private sealed class Screen(val route: String) {
    data object ChatList : Screen("chat_list")
    data object NewChat : Screen("chat/new")
    data object SettingsMenu : Screen("settings_menu")
    data object Settings : Screen("settings")
    data object Models : Screen("models")
    data object Pricing : Screen("pricing")
    data object Usage : Screen("usage")
    data object Roles : Screen("roles")
    data object Characters : Screen("characters")
    data object CompactionPrompts : Screen("compaction_prompts")
    data object Images : Screen("images")
    data object Videos : Screen("videos")
    data object Backups : Screen("backups")

    data object Chat : Screen("chat/{chatId}") {
        const val ARG_CHAT_ID = "chatId"
        val pattern: String = route
        fun route(chatId: Long): String = "chat/$chatId"
    }
}

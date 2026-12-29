package com.adam.xai_client.ui.components

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adam.xai_client.ui.haptics.UiHapticSignal
import com.adam.xai_client.ui.haptics.rememberHapticClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MediaStudioScaffold(
    title: String,
    isVideo: Boolean,
    historyOpen: Boolean,
    hasModel: Boolean,
    isGenerating: Boolean,
    snackbarHostState: SnackbarHostState,
    onSwitchMode: () -> Unit,
    onHistoryChange: (Boolean) -> Unit,
    onModelInfo: () -> Unit,
    onNewChat: () -> Unit,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    BackHandler(enabled = historyOpen) { onHistoryChange(false) }
    MediaStudioTheme {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SafeSnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = {
                            IconButton(onClick = rememberHapticClick {
                                if (historyOpen) onHistoryChange(false) else onBack()
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                            }
                        },
                        actions = {
                            if (!historyOpen) {
                                if (hasModel) {
                                    IconButton(onClick = rememberHapticClick(onModelInfo)) {
                                        Icon(Icons.Default.Info, contentDescription = "Лимиты модели")
                                    }
                                }
                                IconButton(
                                    onClick = rememberHapticClick { onHistoryChange(true) },
                                    enabled = !isGenerating
                                ) {
                                    Icon(Icons.Default.History, contentDescription = "История")
                                }
                            }
                        }
                    )
                    StudioModeTabs(isVideo, onSwitchMode)
                }
            },
            floatingActionButton = {
                if (historyOpen) {
                    FloatingActionButton(
                        modifier = Modifier.navigationBarsPadding(),
                        onClick = rememberHapticClick(UiHapticSignal.Confirm, onNewChat)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Новый проект")
                    }
                }
            },
            content = content
        )
    }
}

@Composable
private fun MediaStudioTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val dark = base.surface.luminance() < 0.4f
    val studio = base.copy(
        primary = if (dark) Color(0xFFB9EFD3) else Color(0xFF145646),
        onPrimary = if (dark) Color(0xFF082D21) else Color.White,
        primaryContainer = if (dark) Color(0xFF2B3833) else Color(0xFFE5EFE9),
        onPrimaryContainer = if (dark) Color(0xFFF1F8F3) else Color(0xFF12221E),
        surface = if (dark) Color(0xFF141918) else Color(0xFFF3F5F2),
        surfaceContainer = if (dark) Color(0xFF212926) else Color.White,
        surfaceVariant = if (dark) Color(0xFF2B3833) else Color(0xFFE5EFE9),
        onSurface = if (dark) Color(0xFFF1F8F3) else Color(0xFF12221E),
        onSurfaceVariant = if (dark) Color(0xFFAABEB4) else Color(0xFF516760),
        outlineVariant = if (dark) Color(0xFF35453E) else Color(0xFFDCE5DF)
    )
    MaterialTheme(colorScheme = studio, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioSettingsSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    MediaStudioTheme {
        ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Настройки генерации", style = MaterialTheme.typography.titleLarge)
                content()
                Button(onClick = rememberHapticClick(onDismiss), modifier = Modifier.align(Alignment.End)) {
                    Text("Готово")
                }
            }
        }
    }
}

@Composable
private fun StudioModeTabs(isVideo: Boolean, onSwitchMode: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(Modifier.selectableGroup().padding(3.dp)) {
            StudioModeTab("Картинка", !isVideo, onSwitchMode, Modifier.weight(1f))
            StudioModeTab("Видео", isVideo, onSwitchMode, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StudioModeTab(label: String, selected: Boolean, onSwitchMode: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier.clip(shape).selectable(
            selected = selected,
            role = Role.Tab,
            onClick = rememberHapticClick(UiHapticSignal.Selection) { if (!selected) onSwitchMode() }
        ),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Box(Modifier.heightIn(min = 46.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun StudioComposer(
    prompt: String,
    placeholder: String,
    settingsSummary: String,
    sourceLabel: String,
    sourceUrl: String?,
    canPickSource: Boolean,
    isGenerating: Boolean,
    canGenerate: Boolean,
    actionLabel: String,
    actionIcon: ImageVector,
    onPromptChange: (String) -> Unit,
    onSettings: () -> Unit,
    onPickSource: () -> Unit,
    onSourceUrlChange: (String) -> Unit,
    onGenerate: () -> Unit,
    onStop: () -> Unit,
    attachments: @Composable () -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var urlDialogOpen by rememberSaveable { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 650.dp).fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = color.surfaceContainer,
            border = BorderStroke(1.dp, color.outlineVariant)
        ) {
            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                TextField(
                    value = prompt,
                    onValueChange = onPromptChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(placeholder) },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
                attachments()
                TextButton(onClick = rememberHapticClick(onSettings), enabled = !isGenerating) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        settingsSummary,
                        modifier = Modifier.padding(start = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = rememberHapticClick(onPickSource),
                        enabled = canPickSource && !isGenerating,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(sourceLabel, maxLines = 2)
                    }
                    if (sourceUrl != null) {
                        IconButton(
                            onClick = rememberHapticClick { urlDialogOpen = true },
                            enabled = !isGenerating,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Link, contentDescription = "Добавить исходник по ссылке")
                        }
                    }
                    Button(
                        onClick = rememberHapticClick(
                            if (isGenerating) UiHapticSignal.Destructive else UiHapticSignal.Confirm
                        ) {
                            if (isGenerating) onStop()
                            else {
                                keyboard?.hide()
                                onGenerate()
                            }
                        },
                        enabled = isGenerating || canGenerate,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 11.dp)
                    ) {
                        Icon(
                            if (isGenerating) Icons.Default.Stop else actionIcon,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            if (isGenerating) "Остановить" else actionLabel,
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
    if (urlDialogOpen && sourceUrl != null) {
        var draft by rememberSaveable { mutableStateOf(sourceUrl) }
        AlertDialog(
            onDismissRequest = { urlDialogOpen = false },
            title = { Text("Исходник по ссылке") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("URL изображения") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = rememberHapticClick {
                    onSourceUrlChange(draft)
                    urlDialogOpen = false
                }) { Text("Готово") }
            },
            dismissButton = {
                TextButton(onClick = rememberHapticClick { urlDialogOpen = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
internal fun StudioEmptyPreview(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.widthIn(max = 470.dp).fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
                Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
internal fun StudioHistoryCard(
    title: String,
    date: String,
    icon: ImageVector,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = rememberHapticClick(onOpen),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
            Column(
                modifier = Modifier.weight(1f).padding(start = 5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = rememberHapticClick(UiHapticSignal.Confirm, onDuplicate)) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Скопировать чат")
            }
            IconButton(onClick = rememberHapticClick(UiHapticSignal.Destructive, onDelete)) {
                Icon(Icons.Default.Delete, contentDescription = "Удалить чат")
            }
        }
    }
}

@Composable
internal fun StudioSourceChip(
    label: String,
    uri: Uri?,
    enabled: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resolver = LocalContext.current.contentResolver
    val bitmap by produceState<Bitmap?>(null, uri, resolver) {
        value = uri?.let {
            withContext(Dispatchers.IO) {
                runCatching {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, it)) { decoder, info, _ ->
                        val scale = 72f / maxOf(info.size.width, info.size.height)
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }.getOrNull()
            }
        }
    }
    AssistChip(
        modifier = modifier,
        onClick = rememberHapticClick(UiHapticSignal.Destructive, onRemove),
        enabled = enabled,
        leadingIcon = bitmap?.let { thumbnail ->
            {
                Image(
                    bitmap = thumbnail.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(5.dp))
                )
            }
        },
        label = { Text(label, Modifier.widthIn(max = 160.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Убрать $label") }
    )
}

internal fun studioModelName(id: String?, name: String?): String = when (id) {
    "grok-imagine-image-2.0" -> "Image 2.0"
    "grok-imagine-video-1.5" -> "Video 1.5"
    "grok-imagine-video-1.5-lite" -> "Video 1.5 Lite"
    "grok-imagine-image" -> "Imagine Image"
    "grok-imagine-video" -> "Imagine Video"
    else -> name?.takeIf { it.isNotBlank() } ?: id.orEmpty()
}

package com.adam.xai_client.ui.chatlist

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adam.xai_client.domain.model.Chat
import com.adam.xai_client.domain.model.redirectsToGrok43
import com.adam.xai_client.ui.components.SafeSnackbarHost
import com.adam.xai_client.ui.components.TransientSnackbar
import com.adam.xai_client.ui.haptics.UiHapticSignal
import com.adam.xai_client.ui.haptics.rememberHapticClick
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    state: ChatListUiState,
    onOpenChat: (Long) -> Unit,
    onNewChat: () -> Unit,
    onDeleteChat: (Long) -> Unit,
    onDuplicateChat: (Long) -> Unit,
    onErrorShown: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var chatPendingDeletion by remember { mutableStateOf<Chat?>(null) }
    var chatPendingDuplication by remember { mutableStateOf<Chat?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    fun closeSearch() {
        searching = false
        query = ""
    }
    BackHandler(enabled = searching, onBack = ::closeSearch)
    val zone = ZoneId.systemDefault()
    val today by produceState(LocalDate.now(zone), zone) {
        while (true) {
            val now = ZonedDateTime.now(zone)
            value = now.toLocalDate()
            val midnight = value.plusDays(1).atStartOfDay(zone)
            delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1))
        }
    }
    val groups = remember(state.chats, query, zone) {
        val filter = query.trim()
        state.chats.filter { it.title.contains(filter, ignoreCase = true) }
            .groupBy { Instant.ofEpochMilli(it.updatedAt).atZone(zone).toLocalDate() }
    }
    val hapticNewChat = rememberHapticClick(UiHapticSignal.Confirm, onNewChat)
    TransientSnackbar(
        message = state.error,
        snackbarHostState = snackbarHostState,
        onShown = onErrorShown
    )

    Scaffold(
        snackbarHost = { SafeSnackbarHost(snackbarHostState) },
        topBar = {
            if (searching) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = rememberHapticClick(::closeSearch)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Закрыть поиск")
                        }
                    },
                    title = {
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { input ->
                                Box {
                                    if (query.isEmpty()) {
                                        Text("Поиск чатов", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyLarge)
                                    }
                                    input()
                                }
                            }
                        )
                    },
                    actions = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, "Очистить поиск")
                            }
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = { Text("xAI Chat") },
                    actions = {
                        IconButton(onClick = rememberHapticClick { searching = true }) {
                            Icon(Icons.Default.Search, "Поиск чатов")
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (!searching) {
                FloatingActionButton(
                    onClick = hapticNewChat,
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Default.Add, "Новый чат")
                }
            }
        }
    ) { padding ->
        if (groups.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.Chat, null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = if (query.isBlank()) "Чатов пока нет" else "Ничего не найдено",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        } else {
            val dateFormat = remember { DateTimeFormatter.ofPattern("d MMMM yyyy") }
            val timeFormat = remember(zone) { DateTimeFormatter.ofPattern("HH:mm").withZone(zone) }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 92.dp)
            ) {
                groups.forEach { (date, chats) ->
                    item(key = date.toString()) {
                        Text(
                            text = when (date) {
                                today -> "Сегодня"
                                today.minusDays(1) -> "Вчера"
                                else -> date.format(dateFormat)
                            },
                            modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    itemsIndexed(chats, key = { _, chat -> chat.id }) { index, chat ->
                        ChatRow(
                            chat = chat,
                            time = timeFormat.format(Instant.ofEpochMilli(chat.updatedAt)),
                            first = index == 0,
                            last = index == chats.lastIndex,
                            onClick = { onOpenChat(chat.id) },
                            onDuplicate = { chatPendingDuplication = chat },
                            onDelete = { chatPendingDeletion = chat }
                        )
                    }
                }
            }
        }
    }

    chatPendingDeletion?.let { chat ->
        val confirmDelete = rememberHapticClick(UiHapticSignal.Destructive) {
            onDeleteChat(chat.id)
            chatPendingDeletion = null
        }
        val cancelDelete = rememberHapticClick { chatPendingDeletion = null }
        AlertDialog(
            onDismissRequest = { chatPendingDeletion = null },
            title = { Text("Удалить чат?") },
            text = {
                Text("Чат \"${chat.title}\" и вся история сообщений будут удалены без восстановления.")
            },
            confirmButton = {
                TextButton(
                    onClick = confirmDelete
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = cancelDelete) {
                    Text("Отмена")
                }
            }
        )
    }

    chatPendingDuplication?.let { chat ->
        val confirmDuplicate = rememberHapticClick(UiHapticSignal.Confirm) {
            onDuplicateChat(chat.id)
            chatPendingDuplication = null
        }
        val cancelDuplicate = rememberHapticClick { chatPendingDuplication = null }
        AlertDialog(
            onDismissRequest = { chatPendingDuplication = null },
            title = { Text("Скопировать чат?") },
            text = { Text("Будет создана копия чата \"${chat.title}\" со всеми сообщениями и настройками.") },
            confirmButton = {
                TextButton(
                    onClick = confirmDuplicate
                ) {
                    Text("Скопировать")
                }
            },
            dismissButton = {
                TextButton(onClick = cancelDuplicate) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun ChatRow(
    chat: Chat,
    time: String,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val top = if (first) 20.dp else 0.dp
    val bottom = if (last) 20.dp else 0.dp
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(top, top, bottom, bottom),
        color = colors.surfaceContainer
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = rememberHapticClick(onClick))
                    .heightIn(min = 70.dp).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant) {
                    Icon(Icons.AutoMirrored.Filled.Chat, null, Modifier.padding(10.dp).size(19.dp), tint = colors.primary)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(chat.title, style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val model = chat.selectedModelId?.takeIf { it.isNotBlank() }?.let {
                        if (it.redirectsToGrok43()) it else it.replaceFirst("grok-", "Grok ")
                    }
                    Text(
                        text = listOfNotNull(model, time).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Box {
                    IconButton(onClick = rememberHapticClick { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, "Действия с чатом «${chat.title}»", tint = colors.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Скопировать чат") },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                            onClick = rememberHapticClick {
                                menuOpen = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Удалить чат", color = colors.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = colors.error) },
                            onClick = rememberHapticClick {
                                menuOpen = false
                                onDelete()
                            }
                        )
                    }
                }
            }
            if (!last) HorizontalDivider(Modifier.padding(start = 63.dp, end = 14.dp))
        }
    }
}

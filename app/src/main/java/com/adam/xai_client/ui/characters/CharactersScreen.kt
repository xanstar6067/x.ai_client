package com.adam.xai_client.ui.characters

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adam.xai_client.data.repository.CharacterRepository
import com.adam.xai_client.domain.model.CharacterCard
import com.adam.xai_client.ui.components.SafeSnackbarHost
import com.adam.xai_client.ui.components.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CharactersScreen(repository: CharacterRepository, onBack: () -> Unit) {
    val cards by repository.cards.collectAsStateWithLifecycle(initialValue = emptyList())
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editor by remember { mutableStateOf<CharacterCard?>(null) }
    var removal by remember { mutableStateOf<CharacterCard?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && editor != null) {
            saving = true
            editorError = null
            scope.launch {
                try {
                    val avatar = repository.loadAvatar(uri)
                    editor = editor?.copy(avatar = avatar)
                } catch (failure: Exception) {
                    if (failure is CancellationException) throw failure
                    editorError = failure.toUserMessage()
                } finally {
                    saving = false
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Персонажи") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                }
            )
        },
        snackbarHost = { SafeSnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                editorError = null
                editor = CharacterCard(0, "", "")
            }) {
                Icon(Icons.Default.Add, "Создать персонажа")
            }
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 88.dp)) {
            if (cards.isEmpty()) {
                item { Text("Нет персонажей", modifier = Modifier.padding(24.dp)) }
            }
            items(cards, key = { it.id }) { card ->
                ListItem(
                    headlineContent = { Text(card.name) },
                    supportingContent = { Text(card.description, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { CharacterAvatar(card.name, card.avatar) },
                    trailingContent = {
                        Row {
                            IconButton(onClick = {
                                editorError = null
                                editor = card
                            }) {
                                Icon(Icons.Default.Edit, "Редактировать персонажа")
                            }
                            IconButton(onClick = { removal = card }) {
                                Icon(Icons.Default.Delete, "Удалить персонажа")
                            }
                        }
                    }
                )
            }
        }
    }

    editor?.let { draft ->
        AlertDialog(
            onDismissRequest = { if (!saving) editor = null },
            title = { Text(if (draft.id == 0L) "Новый персонаж" else "Карточка персонажа") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CharacterAvatar(draft.name, draft.avatar)
                        TextButton(onClick = { picker.launch("image/*") }, enabled = !saving) {
                            Text("Выбрать аватар")
                        }
                        if (draft.avatar != null) {
                            IconButton(onClick = { editor = draft.copy(avatar = null) }, enabled = !saving) {
                                Icon(Icons.Default.Close, "Убрать аватар")
                            }
                        }
                    }
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = { editor = draft.copy(name = it) },
                        label = { Text("Имя") },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !saving,
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = draft.description,
                        onValueChange = { editor = draft.copy(description = it) },
                        label = { Text("Описание") },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !saving,
                        minLines = 4,
                        maxLines = 10
                    )
                    editorError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !saving && draft.name.isNotBlank() && draft.description.isNotBlank(),
                    onClick = {
                        saving = true
                        editorError = null
                        scope.launch {
                            try {
                                repository.save(draft.id.takeIf { it != 0L }, draft.name, draft.description, draft.avatar)
                                editor = null
                            } catch (failure: Exception) {
                                if (failure is CancellationException) throw failure
                                editorError = failure.toUserMessage()
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editor = null }, enabled = !saving) { Text("Отмена") } }
        )
    }

    removal?.let { card ->
        AlertDialog(
            onDismissRequest = { removal = null },
            title = { Text("Удалить персонажа?") },
            text = { Text("«${card.name}» будет удалён из библиотеки и из списка персонажей всех чатов.") },
            confirmButton = {
                TextButton(onClick = {
                    removal = null
                    scope.launch {
                        try {
                            repository.delete(card.id)
                        } catch (failure: Exception) {
                            if (failure is CancellationException) throw failure
                            snackbar.showSnackbar(failure.toUserMessage())
                        }
                    }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { removal = null }) { Text("Отмена") } }
        )
    }
}

@Composable
internal fun CharacterPickerDialog(
    cards: List<CharacterCard>,
    selections: Map<Long, Boolean>,
    onSelection: (Long, Boolean?) -> Unit,
    onOpenLibrary: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Персонажи") },
        text = {
            if (cards.isEmpty()) {
                Text("Создайте карточку в библиотеке персонажей.")
            } else {
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(cards, key = { it.id }) { card ->
                        val enabled = selections[card.id]
                        ListItem(
                            headlineContent = { Text(card.name) },
                            leadingContent = { CharacterAvatar(card.name, card.avatar) },
                            supportingContent = {
                                Text(card.description, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            },
                            trailingContent = {
                                if (enabled == null) {
                                    IconButton(onClick = { onSelection(card.id, true) }) {
                                        Icon(Icons.Default.Add, "Подключить ${card.name}")
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = enabled,
                                            onCheckedChange = { onSelection(card.id, it) },
                                            modifier = Modifier.semantics { contentDescription = card.name }
                                        )
                                        IconButton(onClick = { onSelection(card.id, null) }) {
                                            Icon(Icons.Default.Close, "Убрать ${card.name} из чата")
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onOpenLibrary) { Text("Библиотека") } }
    )
}

@Composable
private fun CharacterAvatar(name: String, avatar: ByteArray?) {
    val image = remember(avatar) { avatar?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    Surface(
        modifier = Modifier.size(36.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        if (image != null) {
            Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Box(contentAlignment = Alignment.Center) {
                val trimmedName = name.trim()
                val initial = if (trimmedName.isEmpty()) "" else String(Character.toChars(trimmedName.codePointAt(0)))
                Text(initial.uppercase())
            }
        }
    }
}

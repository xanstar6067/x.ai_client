package com.adam.xai_client.ui.compaction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adam.xai_client.data.repository.CompactionPromptRepository
import com.adam.xai_client.domain.model.CompactionPrompt
import com.adam.xai_client.domain.model.CompactionPrompts
import com.adam.xai_client.ui.components.SafeSnackbarHost
import com.adam.xai_client.ui.components.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class PromptDraft(val id: Long? = null, val name: String = "", val text: String = "")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CompactionPromptsScreen(repository: CompactionPromptRepository, onBack: () -> Unit) {
    val prompts by repository.prompts.collectAsStateWithLifecycle(initialValue = CompactionPrompts())
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editor by remember { mutableStateOf<PromptDraft?>(null) }
    var removal by remember { mutableStateOf<CompactionPrompt?>(null) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun launchChange(change: suspend () -> Unit) {
        scope.launch {
            try {
                change()
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                snackbar.showSnackbar(failure.toUserMessage())
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Промпты сжатия") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                }
            )
        },
        snackbarHost = { SafeSnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                editorError = null
                editor = PromptDraft()
            }) {
                Icon(Icons.Default.Add, "Создать промпт")
            }
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 88.dp)) {
            items(prompts.all, key = { it.id }) { prompt ->
                ListItem(
                    headlineContent = { Text(prompt.name) },
                    supportingContent = { Text(prompt.text, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    leadingContent = {
                        RadioButton(
                            selected = prompt.id == prompts.active.id,
                            onClick = { launchChange { repository.setActive(prompt.id) } },
                            modifier = Modifier.semantics { contentDescription = "Использовать «${prompt.name}»" }
                        )
                    },
                    trailingContent = {
                        Row {
                            IconButton(onClick = {
                                editorError = null
                                editor = PromptDraft(prompt.id, prompt.name, prompt.text)
                            }) {
                                if (prompt.isBuiltIn) {
                                    Icon(Icons.Default.Visibility, "Посмотреть встроенный промпт")
                                } else {
                                    Icon(Icons.Default.Edit, "Редактировать промпт")
                                }
                            }
                            if (!prompt.isBuiltIn) {
                                IconButton(onClick = { removal = prompt }) {
                                    Icon(Icons.Default.Delete, "Удалить промпт")
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    editor?.let { draft ->
        val builtIn = draft.id == CompactionPrompt.BUILT_IN.id
        AlertDialog(
            onDismissRequest = { if (!saving) editor = null },
            title = { Text(if (builtIn) draft.name else if (draft.id == null) "Новый промпт" else "Редактировать промпт") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!builtIn) {
                        OutlinedTextField(
                            value = draft.name,
                            onValueChange = { editor = draft.copy(name = it) },
                            label = { Text("Название") },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !saving,
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = draft.text,
                        onValueChange = { editor = draft.copy(text = it) },
                        label = { Text("Промпт") },
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = builtIn,
                        enabled = !saving,
                        minLines = 6,
                        maxLines = 12
                    )
                    if (draft.id != null) {
                        TextButton(onClick = {
                            editorError = null
                            editor = PromptDraft(name = "${draft.name} (копия)", text = draft.text)
                        }, enabled = !saving) { Text("Создать копию") }
                    }
                    editorError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                if (builtIn) {
                    TextButton(onClick = { editor = null }) { Text("Закрыть") }
                } else {
                    TextButton(
                        enabled = !saving && draft.name.isNotBlank() && draft.text.isNotBlank(),
                        onClick = {
                            saving = true
                            editorError = null
                            scope.launch {
                                try {
                                    repository.save(draft.id, draft.name, draft.text)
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
                }
            },
            dismissButton = {
                if (!builtIn) TextButton(onClick = { editor = null }, enabled = !saving) { Text("Отмена") }
            }
        )
    }

    removal?.let { prompt ->
        AlertDialog(
            onDismissRequest = { removal = null },
            title = { Text("Удалить промпт?") },
            text = { Text("«${prompt.name}» будет удалён из библиотеки.") },
            confirmButton = {
                TextButton(onClick = {
                    removal = null
                    launchChange { repository.delete(prompt.id) }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { removal = null }) { Text("Отмена") } }
        )
    }
}

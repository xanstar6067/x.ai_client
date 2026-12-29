package com.adam.xai_client.ui.compaction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.adam.xai_client.domain.model.ChatCompaction
import com.adam.xai_client.domain.model.CompactionPrompts

@Composable
internal fun CompactChatDialog(
    model: String,
    prompts: CompactionPrompts,
    onSelectPrompt: (Long) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Сжать контекст") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Модель «$model» создаст сводку текущей ветки. Запрос оплачивается по тарифу модели. Переписка останется в чате.")
                Text("Промпт сжатия")
                LazyColumn(Modifier.heightIn(max = 200.dp).selectableGroup()) {
                    items(prompts.all, key = { it.id }) { prompt ->
                        val selected = prompt.id == prompts.active.id
                        Row(
                            modifier = Modifier.fillMaxWidth().selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelectPrompt(prompt.id) }
                            ).padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(prompt.name)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Сжать") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
internal fun ChatSummaryDialog(
    summary: ChatCompaction,
    canUndo: Boolean,
    onUndo: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Сводка контекста") },
        text = {
            SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                Text(summary.text)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
        dismissButton = {
            if (canUndo) TextButton(onClick = onUndo) { Text("Отменить сжатие") }
        }
    )
}

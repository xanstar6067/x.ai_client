package com.adam.xai_client.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adam.xai_client.domain.model.Message
import com.adam.xai_client.domain.model.MessageRole
import com.adam.xai_client.domain.model.toUsdCost
import java.math.BigDecimal
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun MessageInfoMenu(message: Message, onDismiss: () -> Unit) {
    val usage = message.usage
    val numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("ru"))
    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Column(
            Modifier.width(292.dp).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (usage == null) {
                Text(
                    if (message.role == MessageRole.USER) "Ваше сообщение" else "Ответ ассистента",
                    style = MaterialTheme.typography.titleSmall
                )
                if (message.tokenCount > 0) {
                    InfoRow("Оценка длины", "≈ ${numbers.format(message.tokenCount)} ток.")
                }
                if (message.role == MessageRole.ASSISTANT) {
                    Text("Нет данных API о расходе", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                InfoRow("Расход токенов", "${(usage.cacheFraction * 100).roundToInt()}% из кэша", bold = true)
                LinearProgressIndicator(
                    progress = { usage.cacheFraction },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                )
                InfoRow("Входные токены", numbers.format(usage.promptTokens))
                InfoRow("Из кэша", numbers.format(usage.cachedTokens), nested = true)
                InfoRow("Без кэша", numbers.format((usage.promptTokens - usage.cachedTokens).coerceAtLeast(0)), nested = true)
                if (usage.imageTokens > 0) {
                    InfoRow("На изображения", numbers.format(usage.imageTokens), nested = true)
                }
                InfoRow("Выходные токены", numbers.format(usage.completionTokens))
                InfoRow("Рассуждения", numbers.format(usage.reasoningTokens), nested = true)
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                InfoRow("Всего токенов", numbers.format(usage.totalTokens), bold = true)
                if (usage.costInUsdTicks != null) {
                    val dollars = BigDecimal.valueOf(usage.costInUsdTicks, 10).stripTrailingZeros().toPlainString()
                    InfoRow("Стоимость", "$" + dollars)
                } else if (usage.estimatedCostMicros != null) {
                    InfoRow("Оценка стоимости", "≈ " + usage.estimatedCostMicros.toUsdCost())
                }
            }
            Text(
                time.format(Date(message.createdAt)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, nested: Boolean = false, bold: Boolean = false) {
    val style = if (nested) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
    val color = if (nested) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val weight = if (bold) FontWeight.SemiBold else FontWeight.Normal
    Row(
        Modifier.fillMaxWidth().padding(start = if (nested) 12.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, Modifier.weight(1f), color = color, style = style, fontWeight = weight)
        Text(value, color = color, style = style, fontWeight = weight)
    }
}

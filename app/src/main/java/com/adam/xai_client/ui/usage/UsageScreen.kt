package com.adam.xai_client.ui.usage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.adam.xai_client.data.local.dao.UsageGroup
import com.adam.xai_client.domain.model.toUsdCost
import com.adam.xai_client.ui.haptics.rememberHapticClick
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

private val russian = Locale.forLanguageTag("ru-RU")
private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", russian)
private val monthFormat = DateTimeFormatter.ofPattern("LLLL yyyy", russian)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UsageScreen(state: UsageUiState, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Использование") },
                navigationIcon = {
                    IconButton(onClick = rememberHapticClick(onBack)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        val modifier = Modifier.padding(padding).fillMaxSize()
        when (state) {
            UsageUiState.Loading -> Box(modifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            UsageUiState.Error -> Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Не удалось загрузить статистику.")
            }
            is UsageUiState.Ready -> UsageContent(state, modifier)
        }
    }
}

@Composable
private fun UsageContent(state: UsageUiState.Ready, modifier: Modifier) {
    val numbers = remember { NumberFormat.getIntegerInstance(russian) }
    val totals = remember(state.groups) { UsageTotals(state.groups) }
    val byMonth = remember(state.groups) { state.groups.groupBy { it.monthIndex }.mapValues { UsageTotals(it.value) } }
    val byModel = remember(state.groups) {
        state.groups.groupBy { it.modelId }.map { (modelId, groups) -> modelId to UsageTotals(groups) }
            .sortedWith(compareByDescending<Pair<String?, UsageTotals>> { it.second.requests }.thenBy { it.first })
    }
    val busiestMonth = byMonth.values.maxOfOrNull { it.requests } ?: 0L

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.extraLarge
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "${dateFormat.format(state.period.months.first().atDay(1))} — ${dateFormat.format(state.period.today)}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(totals.costLabel(), style = MaterialTheme.typography.headlineLarge)
                    Text("Расходы в долларах США", style = MaterialTheme.typography.bodyMedium)
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Metric("Запросы", numbers.format(totals.requests), Modifier.weight(1f))
                        Metric("Токены", totals.tokensLabel(numbers), Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Text("По месяцам", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleLarge)
        }
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large
            ) {
                Column(Modifier.fillMaxWidth()) {
                    state.period.months.indices.reversed().forEach { index ->
                        if (index != state.period.months.lastIndex) HorizontalDivider()
                        val month = state.period.months[index]
                        val usage = byMonth[index] ?: UsageTotals(emptyList())
                        UsageRow(
                            title = monthFormat.format(month).replaceFirstChar { it.titlecase(russian) },
                            usage = usage,
                            numbers = numbers,
                            progress = if (busiestMonth > 0) usage.requests.toFloat() / busiestMonth else null
                        )
                    }
                }
            }
        }
        item {
            Text("По моделям", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleLarge)
        }
        if (byModel.isEmpty()) {
            item {
                Text(
                    "За этот период запросов пока нет.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(byModel) { (modelId, usage) ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large
            ) {
                UsageRow(modelId ?: "Модель неизвестна", usage, numbers)
            }
        }
        if (totals.requests > 0) {
            item {
                Column(
                    Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UsageNote("Учтены завершённые запросы на этом устройстве. Токены показаны по доступным данным API.")
                    if (totals.estimated) UsageNote("Знак ≈ отмечает суммы с оценкой по тарифам.")
                    if (totals.pricedRequests < totals.requests) {
                        UsageNote("Для части запросов стоимость неизвестна. Знак «от» указывает сумму по доступным данным.")
                    }
                    if (totals.historical) {
                        UsageNote("Для запросов из старой истории показана модель, выбранная в чате на момент обновления.")
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageRow(title: String, usage: UsageTotals, numbers: NumberFormat, progress: Float? = null) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric("Запросы", numbers.format(usage.requests), Modifier.weight(1f))
            Metric("Токены", usage.tokensLabel(numbers), Modifier.weight(1f))
            Metric("Расходы", usage.costLabel(), Modifier.weight(1.2f))
        }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun UsageNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private class UsageTotals(groups: List<UsageGroup>) {
    val requests = groups.sumOf { it.requests }
    val pricedRequests = groups.sumOf { it.pricedRequests }
    val estimated = groups.any { it.estimated }
    val historical = groups.any { it.historical }
    private val totalTokens = groups.mapNotNull { it.totalTokens }.takeIf { it.isNotEmpty() }?.sum()
    private val ticks = groups.sumOf { it.costInUsdTicks ?: 0L }

    fun tokensLabel(numbers: NumberFormat): String = when {
        requests == 0L -> "0"
        totalTokens == null -> "—"
        else -> numbers.format(totalTokens)
    }

    fun costLabel(): String {
        if (requests == 0L) return "$0.00"
        if (pricedRequests == 0L) return "—"
        val dollars = if (ticks in 1L until 10_000L) {
            "$" + BigDecimal.valueOf(ticks, 10).stripTrailingZeros().toPlainString()
        } else {
            (ticks / 10_000).toUsdCost()
        }
        val qualifier = when {
            estimated && pricedRequests < requests -> "от ≈"
            pricedRequests < requests -> "от "
            estimated -> "≈"
            else -> ""
        }
        return qualifier + dollars
    }
}

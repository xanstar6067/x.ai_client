package com.adam.xai_client.ui.usage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.adam.xai_client.AppContainer
import com.adam.xai_client.data.local.dao.UsageGroup
import com.adam.xai_client.data.repository.UsageRepository
import com.adam.xai_client.domain.model.UsagePeriod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId

internal sealed interface UsageUiState {
    data object Loading : UsageUiState
    data object Error : UsageUiState
    data class Ready(val period: UsagePeriod, val groups: List<UsageGroup>) : UsageUiState
}

internal class UsageViewModel(repository: UsageRepository) : ViewModel() {
    private val periods = flow {
        while (true) {
            val now = Instant.now()
            val zone = ZoneId.systemDefault()
            val period = UsagePeriod(now.atZone(zone).toLocalDate(), zone)
            emit(period)
            delay((period.end - now.toEpochMilli()).coerceAtLeast(1))
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState = periods.flatMapLatest { period ->
        repository.observe(period).map<List<UsageGroup>, UsageUiState> { UsageUiState.Ready(period, it) }
    }.catch {
        emit(UsageUiState.Error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), UsageUiState.Loading)

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { UsageViewModel(container.usageRepository) }
        }
    }
}

package com.example.recetario.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.quota.QuotaMonitor
import com.example.recetario.core.quota.domain.QuotaResetCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class SettingsUiState(
    val readsToday: Int = 0,
    val geminiLimit: LimitState = LimitState.Available,
    val dynamicColor: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
    quotaMonitor: QuotaMonitor,
    clock: Clock,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(preferences.preferences, quotaMonitor.state) { prefs, limits ->
        SettingsUiState(
            readsToday = prefs.dailyUsage.readsOn(QuotaResetCalculator.geminiQuotaDay(clock.instant())),
            geminiLimit = limits.gemini,
            dynamicColor = prefs.dynamicColor,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun onDynamicColorChange(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColor(enabled) }
    }
}

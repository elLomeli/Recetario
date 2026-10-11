package com.example.recetario.core.quota

import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface LimitState {
    data object Available : LimitState
    data class Reached(val resetsAt: ZonedDateTime?) : LimitState
}

data class QuotaLimits(val gemini: LimitState = LimitState.Available)

@Singleton
class QuotaMonitor @Inject constructor() {

    private val limits = MutableStateFlow(QuotaLimits())
    val state: StateFlow<QuotaLimits> = limits.asStateFlow()

    fun reportGeminiLimit(resetsAt: ZonedDateTime?) {
        limits.update { it.copy(gemini = LimitState.Reached(resetsAt)) }
    }

    fun clearGeminiLimit() {
        limits.update { it.copy(gemini = LimitState.Available) }
    }
}

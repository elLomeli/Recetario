package com.example.recetario.debug

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.ai.AiFailure
import com.example.recetario.core.ai.RecipeTranscriber
import com.example.recetario.core.ai.TranscriptionDto
import com.example.recetario.core.ai.TranscriptionModelConfig
import com.example.recetario.core.data.DefaultDispatcher
import com.example.recetario.core.image.PageCompressor
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.quota.QuotaMonitor
import com.example.recetario.core.quota.domain.QuotaErrorClassifier
import com.example.recetario.core.quota.domain.QuotaLimit
import com.example.recetario.core.quota.domain.QuotaResetCalculator
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.appcheck.appCheck
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

enum class PocStage { Idle, Preparing, Reading }

sealed interface AppCheckStatus {
    data object Unknown : AppCheckStatus
    data class Valid(val expiresAt: LocalTime) : AppCheckStatus
    data class Failed(val reason: String) : AppCheckStatus
}

data class PocUiState(
    val modelName: String = "",
    val appCheckStatus: AppCheckStatus = AppCheckStatus.Unknown,
    val stage: PocStage = PocStage.Idle,
    val elapsedSeconds: Double? = null,
    val rawJson: String? = null,
    val parsed: TranscriptionDto? = null,
    val parseError: String? = null,
    val failure: AiFailure? = null,
    val otherError: String? = null,
    val geminiLimit: LimitState = LimitState.Available,
    val today: LocalDate = LocalDate.MIN,
)

@HiltViewModel
class TranscriptionPocViewModel @Inject constructor(
    private val transcriber: RecipeTranscriber,
    private val pageCompressor: PageCompressor,
    private val quotaMonitor: QuotaMonitor,
    private val clock: Clock,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    modelConfig: TranscriptionModelConfig,
) : ViewModel() {

    private val session = MutableStateFlow(PocUiState(modelName = modelConfig.modelName()))
    private val json = Json { ignoreUnknownKeys = true }

    val uiState: StateFlow<PocUiState> = combine(session, quotaMonitor.state) { current, limits ->
        current.copy(geminiLimit = limits.gemini, today = LocalDate.now(clock))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), session.value)

    fun onPagesScanned(pages: List<Uri>) {
        if (pages.isNotEmpty()) transcribe { pages.map { pageCompressor.compressForUpload(it) } }
    }

    fun onUseSample() {
        transcribe {
            val page = withContext(defaultDispatcher) { SampleRecipePage.render() }
            try {
                listOf(pageCompressor.compressForUpload(page))
            } finally {
                page.recycle()
            }
        }
    }

    fun onScannerUnavailable(reason: String) {
        session.update { it.copy(otherError = reason) }
    }

    fun onSimulateDailyLimit() {
        handleFailure(AiFailure.Quota(QuotaErrorClassifier.classify(SIMULATED_DAILY_MESSAGE)))
    }

    fun onSimulatePerMinuteLimit() {
        handleFailure(AiFailure.Quota(QuotaErrorClassifier.classify(SIMULATED_PER_MINUTE_MESSAGE)))
    }

    fun onClearLimit() {
        quotaMonitor.clearGeminiLimit()
        session.update { it.copy(failure = null) }
    }

    fun onCheckAppCheck() {
        viewModelScope.launch {
            val status = try {
                val token = Firebase.appCheck.getAppCheckToken(false).await()
                AppCheckStatus.Valid(Instant.ofEpochMilli(token.expireTimeMillis).atZone(clock.zone).toLocalTime())
            } catch (e: FirebaseException) {
                AppCheckStatus.Failed(e.message.orEmpty())
            }
            session.update { it.copy(appCheckStatus = status) }
        }
    }

    private fun transcribe(preparePages: suspend () -> List<ByteArray>) {
        if (session.value.stage != PocStage.Idle) return
        session.update {
            it.copy(
                stage = PocStage.Preparing,
                elapsedSeconds = null,
                rawJson = null,
                parsed = null,
                parseError = null,
                failure = null,
                otherError = null,
            )
        }
        viewModelScope.launch {
            val started = TimeSource.Monotonic.markNow()
            try {
                val pages = preparePages()
                session.update { it.copy(stage = PocStage.Reading) }
                val raw = transcriber.transcribe(pages)
                val parsed = runCatching { json.decodeFromString<TranscriptionDto>(raw) }
                quotaMonitor.clearGeminiLimit()
                session.update {
                    it.copy(rawJson = raw, parsed = parsed.getOrNull(), parseError = parsed.exceptionOrNull()?.message)
                }
            } catch (failure: AiFailure) {
                handleFailure(failure)
            } catch (e: IOException) {
                session.update { it.copy(otherError = e.message) }
            } finally {
                val elapsed = started.elapsedNow().inWholeMilliseconds / MILLIS_PER_SECOND
                session.update { it.copy(stage = PocStage.Idle, elapsedSeconds = elapsed) }
            }
        }
    }

    private fun handleFailure(failure: AiFailure) {
        if (failure is AiFailure.Quota && failure.limit !is QuotaLimit.PerMinute) {
            val resetsAt = if (failure.limit == QuotaLimit.NoFreeTier) {
                null
            } else {
                QuotaResetCalculator.nextGeminiReset(clock.instant(), clock.zone)
            }
            quotaMonitor.reportGeminiLimit(resetsAt)
        }
        session.update { it.copy(failure = failure) }
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000.0
        const val SIMULATED_DAILY_MESSAGE = "You exceeded your current quota. Quota exceeded for metric: " +
            "generativelanguage.googleapis.com/generate_content_free_tier_requests, limit: 20, " +
            "quotaId: GenerateRequestsPerDayPerProjectPerModel-FreeTier. Please retry in 41.5s."
        const val SIMULATED_PER_MINUTE_MESSAGE = "You exceeded your current quota. Quota exceeded for metric: " +
            "generativelanguage.googleapis.com/generate_content_free_tier_requests, limit: 10, " +
            "quotaId: GenerateRequestsPerMinutePerProjectPerModel-FreeTier. Please retry in 12.3s."
    }
}

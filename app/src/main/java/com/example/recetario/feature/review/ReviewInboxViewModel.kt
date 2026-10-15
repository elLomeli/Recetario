package com.example.recetario.feature.review

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.ai.domain.TranscriptionParser
import com.example.recetario.core.data.ConnectivityMonitor
import com.example.recetario.core.data.DefaultDispatcher
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.ScanRepository
import com.example.recetario.core.data.model.ScanError
import com.example.recetario.core.data.model.ScanJob
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.quota.QuotaMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.Instant
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class InboxItem(
    val id: Long,
    val state: ScanJobState,
    val error: ScanError?,
    val title: String?,
    val firstPage: File?,
    val pageCount: Int,
    val retryAt: Instant?,
    val createdAt: Instant,
)

@Immutable
data class ReviewInboxUiState(
    val loading: Boolean = true,
    val items: ImmutableList<InboxItem> = persistentListOf(),
    val geminiLimit: LimitState = LimitState.Available,
    val online: Boolean = true,
)

@HiltViewModel
class ReviewInboxViewModel @Inject constructor(
    private val scans: ScanRepository,
    private val fileStore: RecipeFileStore,
    quotaMonitor: QuotaMonitor,
    connectivity: ConnectivityMonitor,
    @DefaultDispatcher defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    val uiState: StateFlow<ReviewInboxUiState> = combine(
        scans.observeJobs().map { jobs -> jobs.map { it.toItem() }.toImmutableList() }.flowOn(defaultDispatcher),
        quotaMonitor.state,
        connectivity.isOnline,
    ) { items, limits, online ->
        ReviewInboxUiState(loading = false, items = items, geminiLimit = limits.gemini, online = online)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewInboxUiState())

    fun onRetry(id: Long) {
        viewModelScope.launch { scans.retry(id) }
    }

    fun onDiscard(id: Long) {
        viewModelScope.launch { scans.discard(id) }
    }

    private fun ScanJob.toItem(): InboxItem = InboxItem(
        id = id,
        state = state,
        error = error,
        title = resultJson?.let { TranscriptionParser.parse(it).name.ifBlank { null } },
        firstPage = pages.firstOrNull()?.let { fileStore.scanFile(it.name) },
        pageCount = pages.size,
        retryAt = retryAt,
        createdAt = createdAt,
    )
}

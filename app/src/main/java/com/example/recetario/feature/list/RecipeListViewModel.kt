package com.example.recetario.feature.list

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.RecipeSummary
import com.example.recetario.core.data.model.SourceType
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class RecipeCard(
    val id: Long,
    val name: String,
    val category: RecipeCategory,
    val totalMinutes: Int?,
    val servings: Int?,
    val image: File?,
    val favorite: Boolean,
)

sealed interface RecipeListContent {
    data object Loading : RecipeListContent
    data object Empty : RecipeListContent
    data object NoResults : RecipeListContent
    data object Error : RecipeListContent

    @Immutable
    data class Recipes(val cards: ImmutableList<RecipeCard>) : RecipeListContent
}

@Immutable
data class RecipeListUiState(
    val favoritesTab: Boolean = false,
    val query: String = "",
    val filter: RecipeFilter = RecipeFilter(favoritesOnly = favoritesTab),
    val sort: RecipeSort = RecipeSort.Recent,
    val content: RecipeListContent = RecipeListContent.Loading,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = RecipeListViewModel.Factory::class)
class RecipeListViewModel @AssistedInject constructor(
    @Assisted private val favoritesTab: Boolean,
    private val repository: RecipeRepository,
    private val preferences: UserPreferencesRepository,
    private val fileStore: RecipeFileStore,
) : ViewModel() {

    private val defaultFilter = RecipeFilter(favoritesOnly = favoritesTab)
    private val query = MutableStateFlow("")
    private val favoritesTabFilter = MutableStateFlow(defaultFilter)
    private val retries = MutableStateFlow(0)

    private val filter: Flow<RecipeFilter> =
        if (favoritesTab) favoritesTabFilter else preferences.preferences.map { it.lastFilter }.distinctUntilChanged()
    private val sort: Flow<RecipeSort> = preferences.preferences.map { it.sort }.distinctUntilChanged()
    private val searchQuery: Flow<String> =
        query.debounce { if (it.isBlank()) 0L else SEARCH_DEBOUNCE_MS }.distinctUntilChanged()

    private val content: Flow<RecipeListContent> =
        combine(searchQuery, filter, sort, retries) { search, filter, sort, _ -> Triple(search, filter, sort) }
            .flatMapLatest { (search, filter, sort) ->
                repository.observeSummaries(filter.copy(query = search), sort)
                    .map { summaries -> toContent(summaries, search, filter) }
                    .catch { emit(RecipeListContent.Error) }
            }

    val uiState: StateFlow<RecipeListUiState> =
        combine(query, filter, sort, content) { query, filter, sort, content ->
            RecipeListUiState(favoritesTab, query, filter, sort, content)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = RecipeListUiState(favoritesTab = favoritesTab),
        )

    fun onQueryChange(value: String) {
        query.value = value.take(MAX_QUERY_LENGTH)
    }

    fun onCategorySelected(category: RecipeCategory) = updateFilter {
        it.copy(category = category.takeIf { selected -> selected != it.category })
    }

    fun onSourceTypeSelected(sourceType: SourceType) = updateFilter {
        it.copy(sourceType = sourceType.takeIf { selected -> selected != it.sourceType })
    }

    fun onFavoritesOnlyToggled() = updateFilter { it.copy(favoritesOnly = !it.favoritesOnly) }

    fun onSortSelected(sort: RecipeSort) {
        viewModelScope.launch { preferences.setSort(sort) }
    }

    fun onClearFilters() {
        query.value = ""
        updateFilter { defaultFilter }
    }

    fun onFavoriteToggled(card: RecipeCard) {
        viewModelScope.launch { repository.setFavorite(card.id, !card.favorite) }
    }

    fun onRetry() {
        retries.update { it + 1 }
    }

    private fun updateFilter(transform: (RecipeFilter) -> RecipeFilter) {
        if (favoritesTab) {
            favoritesTabFilter.update { transform(it).copy(favoritesOnly = true) }
        } else {
            viewModelScope.launch { preferences.updateLastFilter(transform) }
        }
    }

    private fun toContent(summaries: List<RecipeSummary>, search: String, filter: RecipeFilter): RecipeListContent =
        when {
            summaries.isNotEmpty() -> RecipeListContent.Recipes(summaries.map { it.toCard() }.toImmutableList())
            search.isBlank() && filter == defaultFilter -> RecipeListContent.Empty
            else -> RecipeListContent.NoResults
        }

    private fun RecipeSummary.toCard() = RecipeCard(
        id = id,
        name = name,
        category = category,
        totalMinutes = totalMinutes,
        servings = servings,
        image = imageFileName?.let(fileStore::imageFile),
        favorite = favorite,
    )

    @AssistedFactory
    interface Factory {
        fun create(favoritesTab: Boolean): RecipeListViewModel
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        private const val STOP_TIMEOUT_MS = 5_000L
        private const val MAX_QUERY_LENGTH = 100
    }
}

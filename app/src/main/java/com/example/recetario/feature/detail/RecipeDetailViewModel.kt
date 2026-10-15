package com.example.recetario.feature.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.ApplicationScope
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.domain.IngredientQuantity
import com.example.recetario.core.data.domain.RecipeValidator
import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.SourceType
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class IngredientLine(val text: String, val checked: Boolean)

@Immutable
data class RecipeDetail(
    val id: Long,
    val name: String,
    val category: RecipeCategory,
    val sourceType: SourceType,
    val favorite: Boolean,
    val image: File?,
    val prepMinutes: Int?,
    val cookMinutes: Int?,
    val originalServings: Int?,
    val servings: Int?,
    val ingredients: ImmutableList<IngredientLine>,
    val steps: ImmutableList<String>,
    val notes: String,
    val origin: String,
    val scanPages: ImmutableList<File>,
    val cookbookIds: ImmutableSet<Long> = persistentSetOf(),
) {
    val totalMinutes: Int?
        get() = if (prepMinutes == null && cookMinutes == null) null else (prepMinutes ?: 0) + (cookMinutes ?: 0)
}

sealed interface RecipeDetailUiState {
    data object NoSelection : RecipeDetailUiState
    data object Loading : RecipeDetailUiState
    data object NotFound : RecipeDetailUiState
    data class Content(val recipe: RecipeDetail) : RecipeDetailUiState
}

sealed interface RecipeDetailEffect {
    data class Deleted(val recipeId: Long) : RecipeDetailEffect
}

private sealed interface LoadedRecipe {
    data object None : LoadedRecipe
    data object Loading : LoadedRecipe
    data object Missing : LoadedRecipe
    data class Found(val recipe: Recipe) : LoadedRecipe
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RecipeDetailViewModel @Inject constructor(
    private val repository: RecipeRepository,
    private val fileStore: RecipeFileStore,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

    private val recipeId = MutableStateFlow<Long?>(null)
    private val servings = MutableStateFlow<Int?>(null)
    private val checkedIngredients = MutableStateFlow<PersistentSet<Int>>(persistentSetOf())
    private val effectChannel = Channel<RecipeDetailEffect>(Channel.BUFFERED)
    private var pendingDeletion: Recipe? = null

    val effects: Flow<RecipeDetailEffect> = effectChannel.receiveAsFlow()

    private val loaded: Flow<LoadedRecipe> = recipeId.flatMapLatest { id ->
        if (id == null) {
            flowOf(LoadedRecipe.None)
        } else {
            repository.observeRecipe(id)
                .map { recipe -> recipe?.let(LoadedRecipe::Found) ?: LoadedRecipe.Missing }
                .onStart { emit(LoadedRecipe.Loading) }
        }
    }

    val uiState: StateFlow<RecipeDetailUiState> =
        combine(loaded, servings, checkedIngredients) { loaded, servings, checked ->
            when (loaded) {
                LoadedRecipe.None -> RecipeDetailUiState.NoSelection
                LoadedRecipe.Loading -> RecipeDetailUiState.Loading
                LoadedRecipe.Missing -> RecipeDetailUiState.NotFound
                is LoadedRecipe.Found -> RecipeDetailUiState.Content(loaded.recipe.toDetail(servings, checked))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RecipeDetailUiState.NoSelection)

    val cookbooks: StateFlow<ImmutableList<Cookbook>> = repository.observeCookbooks()
        .map { it.toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), persistentListOf())

    fun onCookbooksChanged(cookbookIds: Set<Long>) {
        val id = recipeId.value ?: return
        viewModelScope.launch { repository.setCookbooks(id, cookbookIds) }
    }

    fun select(id: Long?) {
        if (recipeId.value == id) return
        servings.value = null
        checkedIngredients.value = persistentSetOf()
        recipeId.value = id
    }

    fun onIncreaseServings() = changeServings(1)

    fun onDecreaseServings() = changeServings(-1)

    fun onIngredientToggled(index: Int) {
        checkedIngredients.update { if (index in it) it.removing(index) else it.adding(index) }
    }

    fun onFavoriteToggled() {
        val recipe = currentRecipe() ?: return
        viewModelScope.launch { repository.setFavorite(recipe.id, !recipe.favorite) }
    }

    fun onDeleteConfirmed() {
        val id = recipeId.value ?: return
        viewModelScope.launch {
            confirmPendingDeletion()
            val snapshot = repository.delete(id) ?: return@launch
            pendingDeletion = snapshot
            effectChannel.send(RecipeDetailEffect.Deleted(snapshot.id))
        }
    }

    fun onUndoDelete(recipeId: Long) {
        val snapshot = pendingDeletion?.takeIf { it.id == recipeId } ?: return
        pendingDeletion = null
        viewModelScope.launch { repository.restore(snapshot) }
    }

    fun onDeletionMessageDismissed(recipeId: Long) {
        if (pendingDeletion?.id == recipeId) confirmPendingDeletion()
    }

    override fun onCleared() = confirmPendingDeletion()

    private fun confirmPendingDeletion() {
        val snapshot = pendingDeletion ?: return
        pendingDeletion = null
        applicationScope.launch { repository.purgeFiles(snapshot) }
    }

    private fun changeServings(delta: Int) {
        val original = currentRecipe()?.originalServings ?: return
        servings.update { current -> ((current ?: original) + delta).coerceIn(RecipeValidator.servingsRange) }
    }

    private fun currentRecipe(): RecipeDetail? = (uiState.value as? RecipeDetailUiState.Content)?.recipe

    private fun Recipe.toDetail(selectedServings: Int?, checked: Set<Int>): RecipeDetail {
        val shownServings = selectedServings ?: servings
        val factor = scaleFactor(servings, shownServings)
        return RecipeDetail(
            id = id,
            name = name,
            category = category,
            sourceType = sourceType,
            favorite = favorite,
            image = image?.let { fileStore.imageFile(it.name) },
            prepMinutes = prepMinutes,
            cookMinutes = cookMinutes,
            originalServings = servings,
            servings = shownServings,
            ingredients = ingredients.mapIndexed { index, ingredient ->
                IngredientLine(IngredientQuantity.scale(ingredient.originalText, factor), index in checked)
            }.toImmutableList(),
            steps = steps.toImmutableList(),
            notes = notes,
            origin = origin,
            scanPages = scanPages.map { fileStore.scanFile(it.name) }.toImmutableList(),
            cookbookIds = cookbookIds.toImmutableSet(),
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

fun scaleFactor(originalServings: Int?, servings: Int?): Double =
    if (originalServings == null || servings == null || originalServings == 0) 1.0 else servings.toDouble() / originalServings

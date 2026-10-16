package com.example.recetario.feature.book

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.model.CookbookColor
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.feature.book.domain.BookPlan
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.text.Normalizer
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

@Immutable
data class BookRecipe(
    val id: Long,
    val name: String,
    val category: RecipeCategory,
    val image: File?,
    val totalMinutes: Int?,
    val servings: Int?,
    val digitized: Boolean,
    val ingredients: ImmutableList<String>,
    val steps: ImmutableList<String>,
    val notes: String,
    val origin: String,
    val searchText: String,
)

@Immutable
data class BookUiState(
    val title: String? = null,
    val color: CookbookColor = CookbookColor.Burgundy,
    val favorites: Boolean = false,
    val recipes: ImmutableList<BookRecipe>? = null,
    val missing: Boolean = false,
)

@HiltViewModel(assistedFactory = BookViewModel.Factory::class)
class BookViewModel @AssistedInject constructor(
    @Assisted private val cookbookId: Long?,
    repository: RecipeRepository,
    private val fileStore: RecipeFileStore,
) : ViewModel() {

    private val query = MutableStateFlow("")

    var lastPlan: BookPlan? = null

    val uiState: StateFlow<BookUiState> =
        combine(repository.observeCookbooks(), repository.observeBookRecipes(cookbookId, favoritesOnly = cookbookId == null)) { books, recipes ->
            val book = books.firstOrNull { it.id == cookbookId }
            BookUiState(
                title = book?.name,
                color = book?.color ?: CookbookColor.Burgundy,
                favorites = cookbookId == null,
                recipes = recipes.map { it.toBookRecipe() }.toImmutableList(),
                missing = cookbookId != null && book == null,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BookUiState(favorites = cookbookId == null))

    val searchQuery: StateFlow<String> = query

    fun onQueryChange(value: String) {
        query.value = value.take(MAX_QUERY_LENGTH)
    }

    private fun Recipe.toBookRecipe() = BookRecipe(
        id = id,
        name = name,
        category = category,
        image = image?.let { fileStore.imageFile(it.name) },
        totalMinutes = if (prepMinutes == null && cookMinutes == null) null else (prepMinutes ?: 0) + (cookMinutes ?: 0),
        servings = servings,
        digitized = sourceType == SourceType.Digitized,
        ingredients = ingredients.map { it.originalText }.toImmutableList(),
        steps = steps.toImmutableList(),
        notes = notes,
        origin = origin,
        searchText = searchable(name + " " + ingredients.joinToString(" ") { it.originalText }),
    )

    @AssistedFactory
    interface Factory {
        fun create(cookbookId: Long?): BookViewModel
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val MAX_QUERY_LENGTH = 100
    }
}

private val combiningMarks = Regex("\\p{Mn}+")

fun searchable(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).replace(combiningMarks, "").lowercase()

fun List<BookRecipe>.matching(query: String): List<BookRecipe> {
    val words = searchable(query).split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    return filter { recipe -> words.all { it in recipe.searchText } }
}

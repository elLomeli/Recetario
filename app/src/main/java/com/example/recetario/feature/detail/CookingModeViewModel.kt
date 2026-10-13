package com.example.recetario.feature.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.domain.IngredientQuantity
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.feature.detail.domain.StepIngredientMatcher
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Immutable
data class CookingStep(val text: String, val ingredients: ImmutableList<String>)

sealed interface CookingUiState {
    data object Loading : CookingUiState
    data object NotFound : CookingUiState

    @Immutable
    data class Content(val name: String, val steps: ImmutableList<CookingStep>) : CookingUiState
}

@HiltViewModel(assistedFactory = CookingModeViewModel.Factory::class)
class CookingModeViewModel @AssistedInject constructor(
    @Assisted recipeId: Long,
    @Assisted private val selectedServings: Int?,
    repository: RecipeRepository,
) : ViewModel() {

    val uiState: StateFlow<CookingUiState> = repository.observeRecipe(recipeId)
        .map { recipe -> recipe?.toCooking() ?: CookingUiState.NotFound }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CookingUiState.Loading)

    private fun Recipe.toCooking(): CookingUiState.Content {
        val factor = scaleFactor(servings, selectedServings ?: servings)
        val lines = ingredients.map { IngredientQuantity.scale(it.originalText, factor) }
        return CookingUiState.Content(
            name = name,
            steps = steps.map { step ->
                CookingStep(step, StepIngredientMatcher.match(step, ingredients).map(lines::get).toImmutableList())
            }.toImmutableList(),
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(recipeId: Long, selectedServings: Int?): CookingModeViewModel
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

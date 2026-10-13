package com.example.recetario.feature.detail

import com.example.recetario.MainDispatcherRule
import com.example.recetario.core.data.FakeRecipeRepository
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CookingModeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeRecipeRepository()

    @Test
    fun eachStepListsItsIngredientsForTheChosenServings() = runTest {
        val recipe = repository.add(
            Recipe(
                name = "Hot cakes",
                servings = 4,
                ingredients = listOf(Ingredient("2 tazas de harina"), Ingredient("1 huevo"), Ingredient("Miel al gusto")),
                steps = listOf("Mezcla la harina con el huevo.", "Sirve con miel."),
            ),
        )

        val state = CookingModeViewModel(recipe.id, 8, repository).uiState.first { it is CookingUiState.Content }

        val steps = (state as CookingUiState.Content).steps
        assertEquals(listOf("4 tazas de harina", "2 huevos"), steps[0].ingredients)
        assertEquals(listOf("Miel al gusto"), steps[1].ingredients)
    }

    @Test
    fun missingRecipeIsReported() = runTest {
        assertEquals(
            CookingUiState.NotFound,
            CookingModeViewModel(99, null, repository).uiState.first { it != CookingUiState.Loading },
        )
    }
}

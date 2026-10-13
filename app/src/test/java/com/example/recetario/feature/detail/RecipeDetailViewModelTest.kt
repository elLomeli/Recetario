package com.example.recetario.feature.detail

import com.example.recetario.MainDispatcherRule
import com.example.recetario.core.data.FakeRecipeRepository
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import java.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecipeDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeRecipeRepository()

    private val flan = repository.add(
        Recipe(
            name = "Flan",
            servings = 4,
            ingredients = listOf(Ingredient("2 tazas de leche"), Ingredient("Sal al gusto")),
            steps = listOf("Mezcla todo."),
        ),
    )

    private fun TestScope.viewModel(): RecipeDetailViewModel {
        val fileStore = RecipeFileStore(folder.root, Dispatchers.Unconfined, Clock.systemUTC())
        return RecipeDetailViewModel(repository, fileStore, backgroundScope).also { viewModel ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        }
    }

    private suspend fun RecipeDetailViewModel.awaitRecipe(predicate: (RecipeDetail) -> Boolean = { true }): RecipeDetail =
        (uiState.first { it is RecipeDetailUiState.Content && predicate(it.recipe) } as RecipeDetailUiState.Content).recipe

    @Test
    fun nothingSelectedShowsThePlaceholder() = runTest {
        assertEquals(RecipeDetailUiState.NoSelection, viewModel().uiState.value)
    }

    @Test
    fun changingServingsScalesIngredientsWithoutTouchingTheRecipe() = runTest {
        val viewModel = viewModel()
        viewModel.select(flan.id)
        assertEquals(listOf("2 tazas de leche", "Sal al gusto"), viewModel.awaitRecipe().ingredients.map { it.text })

        repeat(4) { viewModel.onIncreaseServings() }

        val scaled = viewModel.awaitRecipe { it.servings == 8 }
        assertEquals(listOf("4 tazas de leche", "Sal al gusto"), scaled.ingredients.map { it.text })
        assertEquals(4, scaled.originalServings)
        assertEquals(4, repository.recipe(flan.id)?.servings)
    }

    @Test
    fun servingsStayWithinTheAllowedRange() = runTest {
        val single = repository.add(Recipe(name = "Licuado", servings = 1))
        val viewModel = viewModel()
        viewModel.select(single.id)
        viewModel.awaitRecipe()

        viewModel.onDecreaseServings()

        assertEquals(1, viewModel.awaitRecipe().servings)
    }

    @Test
    fun ingredientsCanBeCheckedAndSelectionResetsWhenTheRecipeChanges() = runTest {
        val pozole = repository.add(Recipe(name = "Pozole", servings = 6, ingredients = listOf(Ingredient("1 kg de maíz"))))
        val viewModel = viewModel()
        viewModel.select(flan.id)
        viewModel.awaitRecipe()

        viewModel.onIngredientToggled(0)
        viewModel.onIncreaseServings()
        assertTrue(viewModel.awaitRecipe { it.servings == 5 }.ingredients[0].checked)

        viewModel.select(pozole.id)
        val other = viewModel.awaitRecipe { it.id == pozole.id }
        assertEquals(6, other.servings)
        assertTrue(other.ingredients.none { it.checked })
    }

    @Test
    fun deletingCanBeUndoneWithoutLosingFiles() = runTest {
        val viewModel = viewModel()
        viewModel.select(flan.id)
        viewModel.awaitRecipe()

        viewModel.onDeleteConfirmed()
        assertEquals(RecipeDetailEffect.Deleted(flan.id), viewModel.effects.first())
        assertNull(repository.recipe(flan.id))

        viewModel.onUndoDelete(flan.id)
        advanceUntilIdle()
        assertEquals(flan, repository.recipe(flan.id))
        assertTrue(repository.purged.isEmpty())
    }

    @Test
    fun dismissingTheMessagePurgesTheDeletedFiles() = runTest {
        val viewModel = viewModel()
        viewModel.select(flan.id)
        viewModel.awaitRecipe()

        viewModel.onDeleteConfirmed()
        viewModel.effects.first()
        viewModel.onDeletionMessageDismissed(flan.id)
        advanceUntilIdle()

        assertEquals(listOf(flan), repository.purged)
        viewModel.onUndoDelete(flan.id)
        advanceUntilIdle()
        assertNull(repository.recipe(flan.id))
    }
}

package com.example.recetario.feature.list

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.recetario.MainDispatcherRule
import com.example.recetario.core.data.FakeRecipeRepository
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.SourceType
import java.io.File
import java.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecipeListViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeRecipeRepository()

    private lateinit var preferences: UserPreferencesRepository

    private fun TestScope.viewModel(favoritesTab: Boolean = false): RecipeListViewModel {
        preferences = UserPreferencesRepository(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(folder.root, "list.preferences_pb") },
            ),
        )
        val fileStore = RecipeFileStore(folder.newFolder(), Dispatchers.Unconfined, Clock.systemUTC())
        return RecipeListViewModel(favoritesTab, repository, preferences, fileStore).also { viewModel ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        }
    }

    private suspend fun RecipeListViewModel.awaitNames(vararg expected: String) {
        uiState.first { state -> (state.content as? RecipeListContent.Recipes)?.cards?.map { it.name } == expected.toList() }
    }

    private suspend fun RecipeListViewModel.awaitContent(expected: RecipeListContent) {
        uiState.first { it.content == expected }
    }

    @Test
    fun showsTheEmptyStateWhenThereAreNoRecipes() = runTest {
        viewModel().awaitContent(RecipeListContent.Empty)
    }

    @Test
    fun searchWaitsForTheDebounceBeforeFiltering() = runTest {
        repository.add(Recipe(name = "Flan", ingredients = listOf(Ingredient("leche"))))
        repository.add(Recipe(name = "Pozole", ingredients = listOf(Ingredient("maíz"))))
        val viewModel = viewModel()
        viewModel.awaitNames("Pozole", "Flan")

        viewModel.onQueryChange("leche")
        runCurrent()
        assertEquals("leche", viewModel.uiState.value.query)
        assertEquals(2, (viewModel.uiState.value.content as RecipeListContent.Recipes).cards.size)

        advanceTimeBy(RecipeListViewModel.SEARCH_DEBOUNCE_MS + 1)
        viewModel.awaitNames("Flan")
    }

    @Test
    fun filtersArePersistedAndCanBeCleared() = runTest {
        repository.add(Recipe(name = "Flan", category = RecipeCategory.Dessert, sourceType = SourceType.Digitized))
        repository.add(Recipe(name = "Pozole", category = RecipeCategory.Dinner))
        val viewModel = viewModel()
        viewModel.awaitNames("Pozole", "Flan")

        viewModel.onCategorySelected(RecipeCategory.Dessert)
        viewModel.awaitNames("Flan")
        assertEquals(RecipeCategory.Dessert, preferences.preferences.first().lastFilter.category)

        viewModel.onSourceTypeSelected(SourceType.Manual)
        viewModel.awaitContent(RecipeListContent.NoResults)

        viewModel.onClearFilters()
        viewModel.awaitNames("Pozole", "Flan")
        assertNull(preferences.preferences.first().lastFilter.sourceType)
    }

    @Test
    fun selectingTheSameCategoryAgainRemovesIt() = runTest {
        val viewModel = viewModel()

        viewModel.onCategorySelected(RecipeCategory.Drink)
        viewModel.uiState.first { it.filter.category == RecipeCategory.Drink }
        viewModel.onCategorySelected(RecipeCategory.Drink)

        viewModel.uiState.first { it.filter.category == null }
        assertNull(preferences.preferences.first().lastFilter.category)
    }

    @Test
    fun favoritesTabOnlyShowsFavoritesWithoutTouchingTheSavedFilter() = runTest {
        repository.add(Recipe(name = "Flan", favorite = true, category = RecipeCategory.Dessert))
        repository.add(Recipe(name = "Pozole", category = RecipeCategory.Dinner))
        val viewModel = viewModel(favoritesTab = true)
        viewModel.awaitNames("Flan")

        viewModel.onCategorySelected(RecipeCategory.Dinner)
        viewModel.awaitContent(RecipeListContent.NoResults)

        assertTrue(viewModel.uiState.value.filter.favoritesOnly)
        assertNull(preferences.preferences.first().lastFilter.category)
    }

    @Test
    fun sortAndFavoriteChangesReachTheirSources() = runTest {
        val flan = repository.add(Recipe(name = "Flan", prepMinutes = 60))
        repository.add(Recipe(name = "Agua", prepMinutes = 5))
        val viewModel = viewModel()
        viewModel.awaitNames("Agua", "Flan")

        viewModel.onSortSelected(RecipeSort.TotalTime)
        viewModel.uiState.first { it.sort == RecipeSort.TotalTime }
        assertEquals(RecipeSort.TotalTime, preferences.preferences.first().sort)

        val card = (viewModel.uiState.value.content as RecipeListContent.Recipes).cards.first { it.id == flan.id }
        viewModel.onFavoriteToggled(card)
        viewModel.uiState.first { state ->
            (state.content as? RecipeListContent.Recipes)?.cards?.any { it.id == flan.id && it.favorite } == true
        }
        assertTrue(repository.recipe(flan.id)?.favorite == true)
    }
}

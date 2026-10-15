package com.example.recetario.feature.edit

import androidx.lifecycle.SavedStateHandle
import com.example.recetario.MainDispatcherRule
import com.example.recetario.core.data.FakeRecipeRepository
import com.example.recetario.core.data.FakeScanRepository
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.data.model.StoredFile
import java.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class EditRecipeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeRecipeRepository()
    private val scans = FakeScanRepository(repository)

    private fun viewModel(
        recipeId: Long? = null,
        handle: SavedStateHandle = SavedStateHandle(),
        scanJobId: Long? = null,
    ) = EditRecipeViewModel(
        recipeId = recipeId,
        scanJobId = scanJobId,
        cookbookId = null,
        savedStateHandle = handle,
        repository = repository,
        scans = scans,
        fileStore = RecipeFileStore(folder.root, StandardTestDispatcher(), Clock.systemUTC()),
    )

    private fun TestScope.effectsOf(viewModel: EditRecipeViewModel): List<EditRecipeEffect> =
        mutableListOf<EditRecipeEffect>().also { effects ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect(effects::add) }
        }

    private fun EditRecipeViewModel.ingredientTexts() = uiState.value.form.ingredients.map { it.text }

    private fun EditRecipeViewModel.firstIngredientId() = uiState.value.form.ingredients.first().id

    @Test
    fun aNewRecipeStartsEmptyAndUnchanged() = runTest {
        val state = viewModel().uiState.value

        assertTrue(state.isNew)
        assertFalse(state.loading)
        assertEquals(RecipeForm(), state.form)
        assertFalse(state.hasChanges)
    }

    @Test
    fun editingLoadsTheSavedRecipe() = runTest {
        val flan = repository.add(
            Recipe(
                name = "Flan",
                servings = 8,
                prepMinutes = 20,
                ingredients = listOf(Ingredient("1 taza de azúcar")),
                steps = listOf("Caramelizar el azúcar."),
            ),
        )

        val viewModel = viewModel(flan.id)
        advanceUntilIdle()

        val form = viewModel.uiState.value.form
        assertFalse(viewModel.uiState.value.isNew)
        assertEquals("Flan", form.name)
        assertEquals("8", form.servings)
        assertEquals("20", form.prepMinutes)
        assertEquals("", form.cookMinutes)
        assertEquals(listOf("1 taza de azúcar"), viewModel.ingredientTexts())
        assertEquals(listOf("Caramelizar el azúcar."), form.steps.map { it.text })
    }

    @Test
    fun aMissingRecipeIsReported() = runTest {
        val viewModel = viewModel(recipeId = 42)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.notFound)
    }

    @Test
    fun savingAnInvalidFormShowsErrorsAndFocusesTheFirstOne() = runTest {
        val viewModel = viewModel()
        viewModel.onServingsChange("0")

        viewModel.onSave()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(FieldError.Required, state.errors[FormField.Name])
        assertEquals(FieldError.OutOfRange, state.errors[FormField.Servings])
        assertEquals(FormField.Name, state.focus)
        assertNull(repository.recipe(1))
    }

    @Test
    fun errorsFollowTheFormOnlyAfterTheFirstSaveAttempt() = runTest {
        val viewModel = viewModel()
        viewModel.onNameChange("a".repeat(101))
        assertTrue(viewModel.uiState.value.errors.isEmpty())

        viewModel.onSave()
        assertEquals(FieldError.TooLong, viewModel.uiState.value.errors[FormField.Name])

        viewModel.onNameChange("Flan")
        assertTrue(viewModel.uiState.value.errors.isEmpty())
    }

    @Test
    fun quantitiesMustBePositive() = runTest {
        val viewModel = viewModel()
        viewModel.onNameChange("Flan")
        viewModel.onLineChange(LineKind.Ingredient, viewModel.firstIngredientId(), "0 tazas de leche")

        viewModel.onSave()

        assertEquals(
            FieldError.NotPositive,
            viewModel.uiState.value.errors[FormField.Line(viewModel.firstIngredientId())],
        )
    }

    @Test
    fun savingANewRecipeStoresParsedIngredientsWithoutEmptyLines() = runTest {
        val viewModel = viewModel()
        val effects = effectsOf(viewModel)
        viewModel.onNameChange("  Pozole  ")
        viewModel.onCategorySelected(RecipeCategory.Dinner)
        viewModel.onServingsChange("6")
        viewModel.onLineChange(LineKind.Ingredient, viewModel.firstIngredientId(), "1 kg de maíz pozolero")
        viewModel.onAddLine(LineKind.Ingredient)

        viewModel.onSave()
        advanceUntilIdle()

        val saved = effects.filterIsInstance<EditRecipeEffect.Saved>().single()
        val recipe = repository.recipe(saved.recipeId)
        assertEquals("Pozole", recipe?.name)
        assertEquals(RecipeCategory.Dinner, recipe?.category)
        assertEquals(6, recipe?.servings)
        assertEquals(listOf(Ingredient("1 kg de maíz pozolero", 1.0, "kg", "maíz pozolero")), recipe?.ingredients)
        assertEquals(emptyList<String>(), recipe?.steps)
    }

    @Test
    fun savingAnEditedRecipeKeepsWhatTheFormDoesNotShow() = runTest {
        val flan = repository.add(
            Recipe(
                name = "Flan",
                favorite = true,
                sourceType = SourceType.Digitized,
                image = StoredFile("foto.webp", "hash"),
            ),
        )
        val viewModel = viewModel(flan.id)
        val effects = effectsOf(viewModel)
        advanceUntilIdle()

        viewModel.onNameChange("Flan napolitano")
        viewModel.onSave()
        advanceUntilIdle()

        assertEquals(listOf(EditRecipeEffect.Saved(flan.id)), effects)
        val saved = repository.recipe(flan.id)
        assertEquals("Flan napolitano", saved?.name)
        assertEquals(true, saved?.favorite)
        assertEquals(SourceType.Digitized, saved?.sourceType)
        assertEquals("foto.webp", saved?.image?.name)
    }

    @Test
    fun linesCanBeAddedReorderedRemovedAndRestored() = runTest {
        val viewModel = viewModel()
        val effects = effectsOf(viewModel)
        val eggs = viewModel.firstIngredientId()
        viewModel.onLineChange(LineKind.Ingredient, eggs, "2 huevos")

        viewModel.onAddLine(LineKind.Ingredient)
        val milk = viewModel.uiState.value.form.ingredients.last().id
        assertEquals(FormField.Line(milk), viewModel.uiState.value.focus)
        viewModel.onLineChange(LineKind.Ingredient, milk, "1 taza de leche")

        viewModel.onMoveLine(LineKind.Ingredient, from = 1, to = 0)
        assertEquals(listOf("1 taza de leche", "2 huevos"), viewModel.ingredientTexts())

        viewModel.onRemoveLine(LineKind.Ingredient, eggs)
        assertEquals(listOf("1 taza de leche"), viewModel.ingredientTexts())
        assertEquals(listOf(EditRecipeEffect.LineRemoved(LineKind.Ingredient)), effects)

        viewModel.onUndoRemoveLine()
        assertEquals(listOf("1 taza de leche", "2 huevos"), viewModel.ingredientTexts())
    }

    @Test
    fun removingAnEmptyLineNeedsNoUndo() = runTest {
        val viewModel = viewModel()
        val effects = effectsOf(viewModel)
        viewModel.onAddLine(LineKind.Step)

        viewModel.onRemoveLine(LineKind.Step, viewModel.uiState.value.form.steps.last().id)

        assertEquals(1, viewModel.uiState.value.form.steps.size)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun pastingSeveralLinesCreatesOneIngredientPerLine() = runTest {
        val viewModel = viewModel()

        viewModel.onLineChange(LineKind.Ingredient, viewModel.firstIngredientId(), "2 tazas de harina\n3 huevos\n\n1 pizca de sal\n")

        assertEquals(listOf("2 tazas de harina", "3 huevos", "1 pizca de sal"), viewModel.ingredientTexts())
        assertEquals(FormField.Line(viewModel.uiState.value.form.ingredients.last().id), viewModel.uiState.value.focus)
    }

    @Test
    fun nextOnTheLastFilledIngredientAddsAnother() = runTest {
        val viewModel = viewModel()
        val first = viewModel.firstIngredientId()

        viewModel.onLineDone(LineKind.Ingredient, first)
        assertEquals(1, viewModel.uiState.value.form.ingredients.size)

        viewModel.onLineChange(LineKind.Ingredient, first, "3 huevos")
        viewModel.onLineDone(LineKind.Ingredient, first)
        assertEquals(2, viewModel.uiState.value.form.ingredients.size)
    }

    @Test
    fun numberFieldsOnlyKeepDigits() = runTest {
        val viewModel = viewModel()

        viewModel.onServingsChange("1a2")
        viewModel.onPrepMinutesChange("123456")

        assertEquals("12", viewModel.uiState.value.form.servings)
        assertEquals("1234", viewModel.uiState.value.form.prepMinutes)
    }

    @Test
    fun emptyLinesDoNotCountAsChanges() = runTest {
        val viewModel = viewModel()

        viewModel.onAddLine(LineKind.Ingredient)
        assertFalse(viewModel.uiState.value.hasChanges)

        viewModel.onNameChange("Flan")
        assertTrue(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun theFormSurvivesTheProcessBeingKilled() = runTest {
        val handle = SavedStateHandle()
        val original = viewModel(handle = handle)
        original.onNameChange("Pozole")
        original.onServingsChange("0")
        original.onSave()

        val restored = viewModel(handle = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) }))

        assertEquals("Pozole", restored.uiState.value.form.name)
        assertTrue(restored.uiState.value.hasChanges)
        assertEquals(FieldError.OutOfRange, restored.uiState.value.errors[FormField.Servings])
    }

    @Test
    fun reviewingAScanFillsTheFormWithTheTranscription() = runTest {
        val job = scans.add(
            state = ScanJobState.ReadyForReview,
            resultJson = """{"titulo":"Flan de la abuela","porciones":6,"ingredientes":[{"texto_original":"4 huev[?]"}],"pasos":["Batir."]}""",
        )
        val viewModel = viewModel(scanJobId = job.id)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isReview)
        assertEquals("Flan de la abuela", state.form.name)
        assertEquals("6", state.form.servings)
        assertEquals(listOf("4 huev[?]"), viewModel.ingredientTexts())
        assertEquals(1, state.uncertainWords)
        assertEquals(1, state.scanPages.size)
        assertFalse(state.hasChanges)
    }

    @Test
    fun confirmingAReviewSavesADigitizedRecipeAndEmptiesTheTray() = runTest {
        val job = scans.add(state = ScanJobState.ReadyForReview, resultJson = """{"titulo":"Flan"}""")
        val viewModel = viewModel(scanJobId = job.id)
        val effects = effectsOf(viewModel)
        advanceUntilIdle()

        viewModel.onSave()
        advanceUntilIdle()

        val saved = effects.filterIsInstance<EditRecipeEffect.Saved>().single()
        val recipe = repository.recipe(saved.recipeId)
        assertEquals("Flan", recipe?.name)
        assertEquals(SourceType.Digitized, recipe?.sourceType)
        assertEquals(job.pages, recipe?.scanPages)
        assertNull(scans.job(job.id))
    }

    @Test
    fun closingAReviewWithoutSavingKeepsTheScanInTheTray() = runTest {
        val job = scans.add(state = ScanJobState.ReadyForReview, resultJson = """{"titulo":"Flan"}""")
        val viewModel = viewModel(scanJobId = job.id)
        advanceUntilIdle()

        viewModel.onNameChange("Flan napolitano")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasChanges)
        assertEquals(ScanJobState.ReadyForReview, scans.job(job.id)?.state)
        assertNull(repository.recipe(1))
    }

    @Test
    fun aDiscardedScanCannotBeReviewed() = runTest {
        val viewModel = viewModel(scanJobId = 99)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.notFound)
    }
}

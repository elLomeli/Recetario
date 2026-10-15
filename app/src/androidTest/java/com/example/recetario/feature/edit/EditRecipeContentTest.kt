package com.example.recetario.feature.edit

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recetario.R
import com.example.recetario.ui.theme.RecetarioTheme
import java.io.File
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditRecipeContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private class RecordingActions : RecipeFormActions {
        val names = mutableListOf<String>()
        val added = mutableListOf<LineKind>()
        val removed = mutableListOf<Long>()
        val moves = mutableListOf<Triple<LineKind, Int, Int>>()

        override fun onNameChange(value: String) {
            names += value
        }

        override fun onAddLine(kind: LineKind) {
            added += kind
        }

        override fun onRemoveLine(kind: LineKind, id: Long) {
            removed += id
        }

        override fun onMoveLine(kind: LineKind, from: Int, to: Int) {
            moves += Triple(kind, from, to)
        }
    }

    private val actions = RecordingActions()
    private var saves = 0
    private var closes = 0

    private val form = RecipeForm(
        name = "Flan",
        ingredients = persistentListOf(FormLine(1, "2 tazas de leche"), FormLine(2, "1 taza de azúcar")),
        steps = persistentListOf(FormLine(3, "Mezcla todo.")),
    )

    private fun show(state: EditRecipeUiState) {
        compose.setContent {
            RecetarioTheme {
                EditRecipeContent(state = state, actions = actions, onSave = { saves++ }, onClose = { closes++ })
            }
        }
    }

    @Test
    fun typingAndButtonsReachTheForm() {
        show(EditRecipeUiState(isNew = false, loading = false, form = form))

        compose.onNodeWithText("Flan").performTextReplacement("Flan napolitano")
        compose.onNodeWithText(context.getString(R.string.edit_add_ingredient)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.edit_remove_ingredient, 2)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.action_save)).performClick()

        assertEquals(listOf("Flan napolitano"), actions.names)
        assertEquals(listOf(LineKind.Ingredient), actions.added)
        assertEquals(listOf(2L), actions.removed)
        assertEquals(1, saves)
    }

    @Test
    fun ingredientsCanBeReorderedWithAccessibilityActions() {
        show(EditRecipeUiState(isNew = false, loading = false, form = form))

        val node = compose.onNodeWithText("1 taza de azúcar").performScrollTo().fetchSemanticsNode()
        val moveUp = node.config[SemanticsActions.CustomActions].single { it.label == context.getString(R.string.edit_move_up) }
        compose.runOnIdle { moveUp.action() }

        assertEquals(listOf(Triple(LineKind.Ingredient, 1, 0)), actions.moves)
    }

    @Test
    fun errorsAreShownUnderTheirField() {
        show(EditRecipeUiState(isNew = true, loading = false, errors = persistentMapOf(FormField.Name to FieldError.Required)))

        compose.onNodeWithText(context.getString(R.string.edit_error_required)).assertExists()
    }

    @Test
    fun closingWithChangesAsksBeforeDiscarding() {
        show(EditRecipeUiState(isNew = false, loading = false, form = form, hasChanges = true))

        compose.onNodeWithContentDescription(context.getString(R.string.action_close)).performClick()
        assertEquals(0, closes)

        compose.onNodeWithText(context.getString(R.string.edit_discard_confirm)).performClick()
        assertEquals(1, closes)
    }

    @Test
    fun closingWithoutChangesClosesRightAway() {
        show(EditRecipeUiState(isNew = false, loading = false, form = form))

        compose.onNodeWithContentDescription(context.getString(R.string.action_close)).performClick()

        assertEquals(1, closes)
    }

    @Test
    fun aReviewPointsOutTheWordsThatWereNotReadClearly() {
        show(
            EditRecipeUiState(
                isNew = true,
                isReview = true,
                loading = false,
                form = form,
                scanPages = persistentListOf(File(context.cacheDir, "missing.jpg")),
                uncertainWords = 2,
            ),
        )

        compose.onNodeWithText(context.getString(R.string.review_title)).assertIsDisplayed()
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.review_uncertain_words, 2, 2)).assertIsDisplayed()
    }
}

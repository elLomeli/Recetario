package com.example.recetario.feature.photo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recetario.R
import com.example.recetario.core.image.domain.PhotoAdjustments
import com.example.recetario.ui.theme.RecetarioTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val flan = RecipeChoice(1, "Flan napolitano")
    private val mole = RecipeChoice(2, "Mole poblano")
    private val used = mutableListOf<RecipeChoice>()
    private val selected = mutableListOf<RecipeChoice>()
    private var choseOther = 0

    private fun showShare(state: ShareImageUiState) {
        compose.setContent {
            RecetarioTheme {
                ShareImageContent(
                    state = state,
                    image = null,
                    onUse = { used += it },
                    onChooseOther = { choseOther++ },
                    onQueryChange = {},
                    onRecipeSelected = { selected += it },
                    onDismissConfirmation = {},
                    onCancel = {},
                )
            }
        }
    }

    @Test
    fun aSharedImageAsksBeforeGoingToTheSuggestedRecipe() {
        showShare(ShareImageUiState(loading = false, suggested = flan))

        compose.onNodeWithText(context.getString(R.string.share_use_for, flan.name)).assertIsDisplayed()
        assertEquals(emptyList<RecipeChoice>(), used)

        compose.onNodeWithText(context.getString(R.string.share_use)).performClick()
        assertEquals(listOf(flan), used)
    }

    @Test
    fun anotherRecipeCanBeChosenInstead() {
        showShare(ShareImageUiState(loading = false, suggested = flan))

        compose.onNodeWithText(context.getString(R.string.share_choose_other)).performClick()

        assertEquals(1, choseOther)
    }

    @Test
    fun withoutASuggestionTheRecipeIsPickedAndConfirmed() {
        showShare(ShareImageUiState(loading = false, recipes = persistentListOf(flan, mole)))

        compose.onNodeWithText(mole.name).performClick()

        assertEquals(listOf(mole), selected)
        assertEquals(emptyList<RecipeChoice>(), used)
    }

    @Test
    fun theConfirmationAssignsTheImage() {
        showShare(ShareImageUiState(loading = false, recipes = persistentListOf(flan, mole), confirming = mole))

        compose.onNodeWithText(context.getString(R.string.share_use_for, mole.name)).assertIsDisplayed()
        compose.onNode(hasText(context.getString(R.string.share_use)) and hasAnyAncestor(isDialog())).performClick()

        assertEquals(listOf(mole), used)
    }

    private class RecordingEditor : PhotoEditorActions {
        var autos = 0
        var restores = 0
        var saves = 0
        var rotations = 0

        override fun onAutoEnhance() {
            autos++
        }

        override fun onRestoreOriginal() {
            restores++
        }

        override fun onSave() {
            saves++
        }

        override fun onRotate() {
            rotations++
        }
    }

    @Test
    fun theEditorOffersAutomaticEnhancementAndAsksBeforeRestoring() {
        val actions = RecordingEditor()
        var closes = 0
        compose.setContent {
            RecetarioTheme {
                PhotoEditorContent(
                    state = PhotoEditorUiState(loading = false, hasOriginal = true, adjustments = PhotoAdjustments(contrast = 0.2f)),
                    actions = actions,
                    onClose = { closes++ },
                    onEnhanceWithGemini = {},
                )
            }
        }

        compose.onNodeWithText(context.getString(R.string.photo_auto)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.photo_rotate)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.photo_restore)).performScrollTo().performClick()
        assertEquals(0, actions.restores)
        compose.onNode(hasText(context.getString(R.string.photo_restore)) and hasAnyAncestor(isDialog())).performClick()

        assertEquals(1, actions.autos)
        assertEquals(1, actions.rotations)
        assertEquals(1, actions.restores)
        assertEquals(0, closes)
    }

    @Test
    fun closingTheEditorWithChangesAsksFirst() {
        var closes = 0
        compose.setContent {
            RecetarioTheme {
                PhotoEditorContent(
                    state = PhotoEditorUiState(loading = false, adjustments = PhotoAdjustments(brightness = 0.3f)),
                    actions = RecordingEditor(),
                    onClose = { closes++ },
                    onEnhanceWithGemini = {},
                )
            }
        }

        compose.onNodeWithContentDescription(context.getString(R.string.action_close)).performClick()
        assertEquals(0, closes)
        compose.onNodeWithText(context.getString(R.string.photo_discard_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.edit_discard_confirm)).performClick()

        assertEquals(1, closes)
    }
}

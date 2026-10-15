package com.example.recetario.feature.detail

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
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.ui.theme.RecetarioTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecipeDetailPaneTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val toggled = mutableListOf<Int>()
    private var increased = 0
    private var decreased = 0
    private var deleted = 0
    private var edited = 0

    private val recipe = RecipeDetail(
        id = 1,
        name = "Flan",
        category = RecipeCategory.Dessert,
        sourceType = SourceType.Manual,
        favorite = false,
        image = null,
        prepMinutes = 20,
        cookMinutes = 50,
        originalServings = 4,
        servings = 4,
        ingredients = persistentListOf(IngredientLine("2 tazas de leche", false), IngredientLine("1 taza de azúcar", false)),
        steps = persistentListOf("Mezcla todo.", "Hornea."),
        notes = "",
        origin = "",
        scanPages = persistentListOf(),
    )

    @Before
    fun setUp() {
        compose.setContent {
            RecetarioTheme {
                RecipeDetailPane(
                    state = RecipeDetailUiState.Content(recipe),
                    showBack = false,
                    onBack = {},
                    onIncreaseServings = { increased++ },
                    onDecreaseServings = { decreased++ },
                    onIngredientToggled = { toggled += it },
                    onFavoriteToggled = {},
                    onDeleteConfirmed = { deleted++ },
                    onCook = {},
                    onEdit = { edited++ },
                )
            }
        }
    }

    @Test
    fun tappingAnIngredientReportsItsPosition() {
        compose.onNodeWithText("1 taza de azúcar").performScrollTo().performClick()

        assertEquals(listOf(1), toggled)
    }

    @Test
    fun servingsButtonsReportChanges() {
        compose.onNodeWithContentDescription(context.getString(R.string.detail_servings_increase)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.detail_servings_decrease)).performScrollTo().performClick()

        assertEquals(1, increased)
        assertEquals(1, decreased)
    }

    @Test
    fun theEditButtonOpensTheForm() {
        compose.onNodeWithText(context.getString(R.string.action_edit)).performScrollTo().performClick()

        assertEquals(1, edited)
    }

    @Test
    fun deletingAsksForConfirmationFirst() {
        val delete = context.getString(R.string.action_delete)
        compose.onNodeWithText(delete).performScrollTo().performClick()
        assertEquals(0, deleted)

        compose.onNode(hasText(delete) and hasAnyAncestor(isDialog())).performClick()

        assertEquals(1, deleted)
    }
}

package com.example.recetario.feature.detail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recetario.R
import com.example.recetario.ui.theme.RecetarioTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CookingModeContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val state = CookingUiState.Content(
        name = "Flan",
        steps = persistentListOf(
            CookingStep("Mezcla la leche con el azúcar.", persistentListOf("2 tazas de leche")),
            CookingStep("Hornea 50 minutos.", persistentListOf()),
        ),
    )

    @Test
    fun buttonsMoveBetweenStepsAndTheLastOneFinishes() {
        var closed = false
        compose.setContent { RecetarioTheme { CookingModeContent(state = state, onClose = { closed = true }) } }

        compose.onNodeWithText(context.getString(R.string.cooking_step_counter, 1, 2)).assertIsDisplayed()
        compose.onNodeWithText("2 tazas de leche", substring = true).assertIsDisplayed()

        compose.onNodeWithText(context.getString(R.string.cooking_next)).performClick()
        compose.onNodeWithText(context.getString(R.string.cooking_step_counter, 2, 2)).assertIsDisplayed()

        compose.onNodeWithText(context.getString(R.string.cooking_previous)).performClick()
        compose.onNodeWithText(context.getString(R.string.cooking_step_counter, 1, 2)).assertIsDisplayed()

        compose.onNodeWithText(context.getString(R.string.cooking_next)).performClick()
        compose.onNodeWithText(context.getString(R.string.cooking_finish)).performClick()
        assertTrue(closed)
    }
}

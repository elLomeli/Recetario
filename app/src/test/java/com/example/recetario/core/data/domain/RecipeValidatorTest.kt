package com.example.recetario.core.data.domain

import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeValidatorTest {

    private val valid = Recipe(
        name = "Flan",
        servings = 8,
        prepMinutes = 20,
        cookMinutes = 60,
        ingredients = listOf(Ingredient("1 taza de azúcar", 1.0, "taza", "azúcar"), Ingredient("sal al gusto")),
        steps = listOf("Caramelizar el azúcar."),
    )

    private fun errorsOf(recipe: Recipe) = RecipeValidator.validate(RecipeValidator.normalize(recipe))

    @Test
    fun validRecipeHasNoErrors() {
        assertTrue(errorsOf(valid).isEmpty())
    }

    @Test
    fun normalizeTrimsCollapsesSpacesAndRemovesUnsafeCharacters() {
        val result = RecipeValidator.normalize(
            valid.copy(
                name = "  Flan\u0000 de\t\tla‮ abuela \n",
                origin = " Tía⁦ Rosa ",
                notes = "  Primera línea  \n\n  Segunda\u0007 línea  ",
                steps = listOf("  Batir   bien  \n  y hornear ", "   ", ""),
                ingredients = listOf(Ingredient("   "), Ingredient("  2  huevos ", 2.0, "  ", " huevos ")),
            ),
        )

        assertEquals("Flan de la abuela", result.name)
        assertEquals("Tía Rosa", result.origin)
        assertEquals("Primera línea\n\nSegunda línea", result.notes)
        assertEquals(listOf("Batir bien\ny hornear"), result.steps)
        assertEquals(listOf(Ingredient("2 huevos", 2.0, null, "huevos")), result.ingredients)
    }

    @Test
    fun normalizeCanKeepEmptyLinesSoPositionsMatchTheForm() {
        val result = RecipeValidator.normalize(
            valid.copy(ingredients = listOf(Ingredient(" "), Ingredient(" sal ")), steps = listOf("", " Hornear ")),
            keepEmptyLines = true,
        )

        assertEquals(listOf(Ingredient(""), Ingredient("sal")), result.ingredients)
        assertEquals(listOf("", "Hornear"), result.steps)
    }

    @Test
    fun normalizeTruncatesParsedIngredientFields() {
        val long = "a".repeat(RecipeValidator.MAX_INGREDIENT_LENGTH + 50)

        val ingredient = RecipeValidator.normalize(valid.copy(ingredients = listOf(Ingredient("harina", 1.0, long, long))))
            .ingredients.single()

        assertEquals(RecipeValidator.MAX_INGREDIENT_LENGTH, ingredient.unit?.length)
        assertEquals(RecipeValidator.MAX_INGREDIENT_LENGTH, ingredient.name?.length)
    }

    @Test
    fun nameIsRequiredAndLimited() {
        assertEquals(listOf(RecipeError.NameMissing), errorsOf(valid.copy(name = " \n ")))
        assertEquals(listOf(RecipeError.NameTooLong), errorsOf(valid.copy(name = "a".repeat(101))))
        assertTrue(errorsOf(valid.copy(name = "a".repeat(100))).isEmpty())
    }

    @Test
    fun textLimitsReportTheOffendingField() {
        val recipe = valid.copy(
            ingredients = listOf(Ingredient("harina"), Ingredient("a".repeat(151))),
            steps = listOf("a".repeat(1001), "Hornear"),
            notes = "a".repeat(4001),
            origin = "a".repeat(201),
        )

        assertEquals(
            listOf(
                RecipeError.IngredientTooLong(1),
                RecipeError.StepTooLong(0),
                RecipeError.NotesTooLong,
                RecipeError.OriginTooLong,
            ),
            errorsOf(recipe),
        )
    }

    @Test
    fun textAtTheLimitIsAccepted() {
        val recipe = valid.copy(
            ingredients = listOf(Ingredient("a".repeat(150))),
            steps = listOf("a".repeat(1000)),
            notes = "a".repeat(4000),
            origin = "a".repeat(200),
        )

        assertTrue(errorsOf(recipe).isEmpty())
    }

    @Test
    fun quantitiesMustBePositiveAndFiniteWhenPresent() {
        val quantities = listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)
        val recipe = valid.copy(ingredients = quantities.map { Ingredient("harina", it) } + Ingredient("sal al gusto"))

        assertEquals(quantities.indices.map { RecipeError.IngredientQuantityNotPositive(it) }, errorsOf(recipe))
        assertTrue(errorsOf(valid.copy(ingredients = listOf(Ingredient("1/2 taza", 0.5)))).isEmpty())
    }

    @Test
    fun servingsAndMinutesMustBeInRange() {
        assertEquals(listOf(RecipeError.ServingsOutOfRange), errorsOf(valid.copy(servings = 0)))
        assertEquals(listOf(RecipeError.ServingsOutOfRange), errorsOf(valid.copy(servings = 101)))
        assertEquals(listOf(RecipeError.PrepMinutesOutOfRange), errorsOf(valid.copy(prepMinutes = -1)))
        assertEquals(listOf(RecipeError.CookMinutesOutOfRange), errorsOf(valid.copy(cookMinutes = 1441)))
        assertTrue(errorsOf(valid.copy(servings = 1, prepMinutes = 0, cookMinutes = 1440)).isEmpty())
        assertTrue(errorsOf(valid.copy(servings = 100, prepMinutes = null, cookMinutes = null)).isEmpty())
    }
}

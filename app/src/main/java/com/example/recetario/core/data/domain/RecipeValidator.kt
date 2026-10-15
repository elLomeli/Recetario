package com.example.recetario.core.data.domain

import com.example.recetario.core.data.model.Recipe

sealed interface RecipeError {
    data object NameMissing : RecipeError
    data object NameTooLong : RecipeError
    data class IngredientTooLong(val index: Int) : RecipeError
    data class IngredientQuantityNotPositive(val index: Int) : RecipeError
    data class StepTooLong(val index: Int) : RecipeError
    data object NotesTooLong : RecipeError
    data object OriginTooLong : RecipeError
    data object ServingsOutOfRange : RecipeError
    data object PrepMinutesOutOfRange : RecipeError
    data object CookMinutesOutOfRange : RecipeError
}

class InvalidRecipeException(val errors: List<RecipeError>) : IllegalArgumentException()

object RecipeValidator {

    const val MAX_NAME_LENGTH = 100
    const val MAX_INGREDIENT_LENGTH = 150
    const val MAX_STEP_LENGTH = 1000
    const val MAX_NOTES_LENGTH = 4000
    const val MAX_ORIGIN_LENGTH = 200
    val servingsRange = 1..100
    val minutesRange = 0..1440

    private val unsafeCharacters = Regex("[\\p{Cc}&&[^\\s]]|[\\u202A-\\u202E\\u2066-\\u2069]")
    private val whitespace = Regex("\\s+")

    fun normalize(recipe: Recipe, keepEmptyLines: Boolean = false): Recipe = recipe.copy(
        name = recipe.name.singleLine(),
        ingredients = recipe.ingredients
            .map { ingredient ->
                ingredient.copy(
                    originalText = ingredient.originalText.singleLine(),
                    unit = ingredient.unit?.singleLine()?.take(MAX_INGREDIENT_LENGTH)?.ifEmpty { null },
                    name = ingredient.name?.singleLine()?.take(MAX_INGREDIENT_LENGTH)?.ifEmpty { null },
                )
            }
            .filter { keepEmptyLines || it.originalText.isNotEmpty() },
        steps = recipe.steps.map { it.multiLine() }.filter { keepEmptyLines || it.isNotEmpty() },
        notes = recipe.notes.multiLine(),
        origin = recipe.origin.singleLine(),
    )

    fun validate(recipe: Recipe): List<RecipeError> = buildList {
        if (recipe.name.isBlank()) add(RecipeError.NameMissing)
        if (recipe.name.length > MAX_NAME_LENGTH) add(RecipeError.NameTooLong)
        recipe.ingredients.forEachIndexed { index, ingredient ->
            if (ingredient.originalText.length > MAX_INGREDIENT_LENGTH) add(RecipeError.IngredientTooLong(index))
            val quantity = ingredient.quantity
            if (quantity != null && !(quantity.isFinite() && quantity > 0.0)) {
                add(RecipeError.IngredientQuantityNotPositive(index))
            }
        }
        recipe.steps.forEachIndexed { index, step ->
            if (step.length > MAX_STEP_LENGTH) add(RecipeError.StepTooLong(index))
        }
        if (recipe.notes.length > MAX_NOTES_LENGTH) add(RecipeError.NotesTooLong)
        if (recipe.origin.length > MAX_ORIGIN_LENGTH) add(RecipeError.OriginTooLong)
        if (recipe.servings != null && recipe.servings !in servingsRange) add(RecipeError.ServingsOutOfRange)
        if (recipe.prepMinutes != null && recipe.prepMinutes !in minutesRange) add(RecipeError.PrepMinutesOutOfRange)
        if (recipe.cookMinutes != null && recipe.cookMinutes !in minutesRange) add(RecipeError.CookMinutesOutOfRange)
    }

    private fun String.singleLine(): String = replace(unsafeCharacters, "").replace(whitespace, " ").trim()

    private fun String.multiLine(): String =
        replace(unsafeCharacters, "").lines().joinToString("\n") { it.replace(whitespace, " ").trim() }.trim()
}

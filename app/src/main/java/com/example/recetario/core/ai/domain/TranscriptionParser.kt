package com.example.recetario.core.ai.domain

import com.example.recetario.core.ai.IngredientDto
import com.example.recetario.core.ai.TranscriptionDto
import com.example.recetario.core.data.domain.IngredientParser
import com.example.recetario.core.data.domain.RecipeError
import com.example.recetario.core.data.domain.RecipeValidator
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.SourceType
import kotlin.math.roundToInt
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

object TranscriptionParser {

    private val json = Json { ignoreUnknownKeys = true }
    private val uncertainWord = Regex("\\S*\\[\\?]\\S*")

    fun parse(raw: String): Recipe {
        val dto = try {
            json.decodeFromString<TranscriptionDto>(raw)
        } catch (e: SerializationException) {
            return asNotes(raw)
        } catch (e: IllegalArgumentException) {
            return asNotes(raw)
        }
        val recipe = RecipeValidator.normalize(dto.toRecipe())
        val tooLong = RecipeValidator.validate(recipe).any {
            it is RecipeError.NameTooLong || it is RecipeError.IngredientTooLong ||
                it is RecipeError.StepTooLong || it is RecipeError.NotesTooLong
        }
        return if (tooLong) asNotes(dto.toPlainText()) else recipe
    }

    fun uncertainWords(text: String): Sequence<IntRange> = uncertainWord.findAll(text).map { it.range }

    private fun TranscriptionDto.toRecipe(): Recipe = Recipe(
        name = title.orEmpty(),
        category = RecipeCategory.fromKey(category),
        servings = servings.wholeIn(RecipeValidator.servingsRange),
        prepMinutes = prepMinutes.wholeIn(RecipeValidator.minutesRange),
        cookMinutes = cookMinutes.wholeIn(RecipeValidator.minutesRange),
        ingredients = ingredients.map { IngredientParser.parse(it.line()) },
        steps = steps,
        notes = notes.orEmpty(),
        sourceType = SourceType.Digitized,
    )

    private fun IngredientDto.line(): String =
        originalText?.takeIf { it.isNotBlank() } ?: listOfNotNull(quantity?.let(::formatQuantity), unit, name).joinToString(" ")

    private fun formatQuantity(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    private fun Double?.wholeIn(range: IntRange): Int? =
        this?.takeIf { it.isFinite() }?.roundToInt()?.takeIf { it in range }

    private fun TranscriptionDto.toPlainText(): String = buildList {
        title?.let(::add)
        addAll(ingredients.map { it.line() })
        addAll(steps)
        notes?.let(::add)
    }.joinToString("\n")

    private fun asNotes(text: String): Recipe = RecipeValidator.normalize(
        Recipe(name = "", notes = text.take(RecipeValidator.MAX_NOTES_LENGTH), sourceType = SourceType.Digitized),
    )
}

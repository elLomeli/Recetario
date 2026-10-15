package com.example.recetario.feature.edit

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import com.example.recetario.core.ai.domain.TranscriptionParser
import com.example.recetario.core.data.domain.IngredientParser
import com.example.recetario.core.data.domain.RecipeError
import com.example.recetario.core.data.domain.RecipeValidator
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

private const val MAX_NUMBER_DIGITS = 4

enum class LineKind { Ingredient, Step }

enum class FieldError { Required, TooLong, OutOfRange, NotPositive }

sealed interface FormField {
    data object Name : FormField
    data object Servings : FormField
    data object PrepMinutes : FormField
    data object CookMinutes : FormField
    data object Origin : FormField
    data object Notes : FormField
    data class Line(val id: Long) : FormField
}

@Stable
interface RecipeFormActions {
    fun onNameChange(value: String) {}
    fun onCategorySelected(category: RecipeCategory) {}
    fun onServingsChange(value: String) {}
    fun onPrepMinutesChange(value: String) {}
    fun onCookMinutesChange(value: String) {}
    fun onOriginChange(value: String) {}
    fun onNotesChange(value: String) {}
    fun onLineChange(kind: LineKind, id: Long, text: String) {}
    fun onAddLine(kind: LineKind) {}
    fun onLineDone(kind: LineKind, id: Long) {}
    fun onRemoveLine(kind: LineKind, id: Long) {}
    fun onMoveLine(kind: LineKind, from: Int, to: Int) {}
    fun onFocusHandled() {}
}

@Immutable
@Serializable
data class FormLine(val id: Long, val text: String)

@Immutable
@Serializable
data class RecipeForm(
    val name: String = "",
    val category: RecipeCategory = RecipeCategory.Other,
    val servings: String = "",
    val prepMinutes: String = "",
    val cookMinutes: String = "",
    val origin: String = "",
    val notes: String = "",
    @Serializable(with = ImmutableListSerializer::class)
    val ingredients: ImmutableList<FormLine> = persistentListOf(FormLine(1, "")),
    @Serializable(with = ImmutableListSerializer::class)
    val steps: ImmutableList<FormLine> = persistentListOf(FormLine(2, "")),
) {
    fun lines(kind: LineKind): ImmutableList<FormLine> = when (kind) {
        LineKind.Ingredient -> ingredients
        LineKind.Step -> steps
    }

    fun withLines(kind: LineKind, transform: (List<FormLine>) -> List<FormLine>): RecipeForm {
        val updated = transform(lines(kind)).toImmutableList()
        return when (kind) {
            LineKind.Ingredient -> copy(ingredients = updated)
            LineKind.Step -> copy(steps = updated)
        }
    }

    fun nextLineId(): Long = (ingredients + steps).maxOfOrNull { it.id }?.plus(1) ?: 1

    fun fieldsInOrder(): List<FormField> = buildList {
        add(FormField.Name)
        add(FormField.Servings)
        add(FormField.PrepMinutes)
        add(FormField.CookMinutes)
        ingredients.forEach { add(FormField.Line(it.id)) }
        steps.forEach { add(FormField.Line(it.id)) }
        add(FormField.Origin)
        add(FormField.Notes)
    }

    fun toRecipe(base: Recipe, keepEmptyLines: Boolean = false): Recipe {
        val draft = base.copy(
            name = name,
            category = category,
            servings = servings.toIntOrNull(),
            prepMinutes = prepMinutes.toIntOrNull(),
            cookMinutes = cookMinutes.toIntOrNull(),
            ingredients = ingredients.map { Ingredient(it.text) },
            steps = steps.map { it.text },
            notes = notes,
            origin = origin,
        )
        val normalized = RecipeValidator.normalize(draft, keepEmptyLines)
        return normalized.copy(ingredients = normalized.ingredients.map { IngredientParser.parse(it.originalText) })
    }

    fun errors(): ImmutableMap<FormField, FieldError> =
        RecipeValidator.validate(toRecipe(Recipe(name = ""), keepEmptyLines = true)).map { error ->
            when (error) {
                RecipeError.NameMissing -> FormField.Name to FieldError.Required
                RecipeError.NameTooLong -> FormField.Name to FieldError.TooLong
                is RecipeError.IngredientTooLong -> FormField.Line(ingredients[error.index].id) to FieldError.TooLong
                is RecipeError.IngredientQuantityNotPositive ->
                    FormField.Line(ingredients[error.index].id) to FieldError.NotPositive
                is RecipeError.StepTooLong -> FormField.Line(steps[error.index].id) to FieldError.TooLong
                RecipeError.NotesTooLong -> FormField.Notes to FieldError.TooLong
                RecipeError.OriginTooLong -> FormField.Origin to FieldError.TooLong
                RecipeError.ServingsOutOfRange -> FormField.Servings to FieldError.OutOfRange
                RecipeError.PrepMinutesOutOfRange -> FormField.PrepMinutes to FieldError.OutOfRange
                RecipeError.CookMinutesOutOfRange -> FormField.CookMinutes to FieldError.OutOfRange
            }
        }.distinctBy { it.first }.toMap().toImmutableMap()
}

fun RecipeForm.uncertainWords(): Int =
    (listOf(name, origin, notes) + ingredients.map { it.text } + steps.map { it.text })
        .sumOf { TranscriptionParser.uncertainWords(it).count() }

fun Recipe.toForm(): RecipeForm {
    var nextId = 0L
    fun lines(texts: List<String>) = texts.ifEmpty { listOf("") }.map { FormLine(++nextId, it) }.toImmutableList()
    return RecipeForm(
        name = name,
        category = category,
        servings = servings?.toString().orEmpty(),
        prepMinutes = prepMinutes?.toString().orEmpty(),
        cookMinutes = cookMinutes?.toString().orEmpty(),
        origin = origin,
        notes = notes,
        ingredients = lines(ingredients.map { it.originalText }),
        steps = lines(steps),
    )
}

fun String.toNumberInput(): String = filter(Char::isDigit).take(MAX_NUMBER_DIGITS)

fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

class ImmutableListSerializer<T>(element: KSerializer<T>) : KSerializer<ImmutableList<T>> {
    private val delegate = ListSerializer(element)

    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun serialize(encoder: Encoder, value: ImmutableList<T>) = delegate.serialize(encoder, value)

    override fun deserialize(decoder: Decoder): ImmutableList<T> = delegate.deserialize(decoder).toImmutableList()
}

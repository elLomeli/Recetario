package com.example.recetario.feature.edit

import android.database.SQLException
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.domain.InvalidRecipeException
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Immutable
data class EditRecipeUiState(
    val isNew: Boolean,
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val form: RecipeForm = RecipeForm(),
    val errors: ImmutableMap<FormField, FieldError> = persistentMapOf(),
    val saving: Boolean = false,
    val hasChanges: Boolean = false,
    val focus: FormField? = null,
)

sealed interface EditRecipeEffect {
    data class Saved(val recipeId: Long) : EditRecipeEffect
    data class LineRemoved(val kind: LineKind) : EditRecipeEffect
    data object SaveFailed : EditRecipeEffect
}

private class RemovedLine(val kind: LineKind, val index: Int, val line: FormLine)

@HiltViewModel(assistedFactory = EditRecipeViewModel.Factory::class)
class EditRecipeViewModel @AssistedInject constructor(
    @Assisted private val recipeId: Long?,
    private val savedStateHandle: SavedStateHandle,
    private val repository: RecipeRepository,
) : ViewModel(), RecipeFormActions {

    private val state = MutableStateFlow(EditRecipeUiState(isNew = recipeId == null))
    private val effectChannel = Channel<EditRecipeEffect>(Channel.BUFFERED)
    private var initial = RecipeForm()
    private var removedLine: RemovedLine? = null

    val uiState: StateFlow<EditRecipeUiState> = state.asStateFlow()
    val effects: Flow<EditRecipeEffect> = effectChannel.receiveAsFlow()

    private val validating: Boolean
        get() = savedStateHandle[VALIDATING_KEY] ?: false

    init {
        val savedInitial = savedStateHandle.get<String>(INITIAL_KEY)?.let(::decode)
        val savedForm = savedStateHandle.get<String>(FORM_KEY)?.let(::decode)
        when {
            savedInitial != null && savedForm != null -> show(savedInitial, savedForm)
            recipeId == null -> show(RecipeForm(), RecipeForm())
            else -> viewModelScope.launch {
                val form = repository.getRecipe(recipeId)?.toForm()
                if (form == null) state.update { it.copy(loading = false, notFound = true) } else show(form, form)
            }
        }
    }

    override fun onNameChange(value: String) = edit { it.copy(name = value) }

    override fun onCategorySelected(category: RecipeCategory) = edit { it.copy(category = category) }

    override fun onServingsChange(value: String) = edit { it.copy(servings = value.toNumberInput()) }

    override fun onPrepMinutesChange(value: String) = edit { it.copy(prepMinutes = value.toNumberInput()) }

    override fun onCookMinutesChange(value: String) = edit { it.copy(cookMinutes = value.toNumberInput()) }

    override fun onOriginChange(value: String) = edit { it.copy(origin = value) }

    override fun onNotesChange(value: String) = edit { it.copy(notes = value) }

    override fun onLineChange(kind: LineKind, id: Long, text: String) {
        if (kind == LineKind.Ingredient && '\n' in text) {
            pasteIngredients(id, text)
        } else {
            edit { form -> form.withLines(kind) { lines -> lines.map { if (it.id == id) it.copy(text = text) else it } } }
        }
    }

    override fun onAddLine(kind: LineKind) {
        val id = state.value.form.nextLineId()
        edit { form -> form.withLines(kind) { lines -> lines + FormLine(id, "") } }
        focus(FormField.Line(id))
    }

    override fun onLineDone(kind: LineKind, id: Long) {
        val lines = state.value.form.lines(kind)
        val index = lines.indexOfFirst { it.id == id }
        val next = lines.getOrNull(index + 1)
        when {
            next != null -> focus(FormField.Line(next.id))
            lines.getOrNull(index)?.text?.isNotBlank() == true -> onAddLine(kind)
        }
    }

    override fun onRemoveLine(kind: LineKind, id: Long) {
        val lines = state.value.form.lines(kind)
        val index = lines.indexOfFirst { it.id == id }
        val line = lines.getOrNull(index) ?: return
        edit { form -> form.withLines(kind) { current -> current.filterNot { it.id == id } } }
        if (line.text.isNotBlank()) {
            removedLine = RemovedLine(kind, index, line)
            effectChannel.trySend(EditRecipeEffect.LineRemoved(kind))
        }
    }

    fun onUndoRemoveLine() {
        val removed = removedLine ?: return
        removedLine = null
        edit { form ->
            val restored = removed.line.copy(id = form.nextLineId())
            form.withLines(removed.kind) { lines ->
                lines.toMutableList().apply { add(removed.index.coerceAtMost(size), restored) }
            }
        }
    }

    override fun onMoveLine(kind: LineKind, from: Int, to: Int) = edit { form -> form.withLines(kind) { it.moved(from, to) } }

    override fun onFocusHandled() = state.update { it.copy(focus = null) }

    fun onSave() {
        val current = state.value
        if (current.loading || current.notFound || current.saving) return
        savedStateHandle[VALIDATING_KEY] = true
        val errors = current.form.errors()
        if (errors.isNotEmpty()) {
            state.update { it.copy(errors = errors, focus = current.form.fieldsInOrder().firstOrNull(errors::containsKey)) }
            return
        }
        state.update { it.copy(saving = true, errors = persistentMapOf()) }
        viewModelScope.launch {
            try {
                val base = recipeId?.let { repository.getRecipe(it) } ?: Recipe(name = "")
                val id = repository.save(current.form.toRecipe(base))
                initial = current.form
                effectChannel.send(EditRecipeEffect.Saved(id))
            } catch (e: InvalidRecipeException) {
                state.update { it.copy(saving = false, errors = it.form.errors()) }
            } catch (e: SQLException) {
                saveFailed()
            } catch (e: IOException) {
                saveFailed()
            }
        }
    }

    private suspend fun saveFailed() {
        state.update { it.copy(saving = false) }
        effectChannel.send(EditRecipeEffect.SaveFailed)
    }

    private fun pasteIngredients(id: Long, text: String) {
        val parts = text.split('\n').map(String::trim)
        val firstNewId = state.value.form.nextLineId()
        val added = parts.drop(1).filter(String::isNotEmpty).mapIndexed { offset, part -> FormLine(firstNewId + offset, part) }
        edit { form ->
            form.withLines(LineKind.Ingredient) { lines ->
                lines.flatMap { line -> if (line.id == id) listOf(line.copy(text = parts.first())) + added else listOf(line) }
            }
        }
        added.lastOrNull()?.let { focus(FormField.Line(it.id)) }
    }

    private fun edit(transform: (RecipeForm) -> RecipeForm) {
        val current = state.value
        if (current.loading || current.notFound || current.saving) return
        publish(transform(current.form))
    }

    private fun show(initialForm: RecipeForm, form: RecipeForm) {
        initial = initialForm
        savedStateHandle[INITIAL_KEY] = Json.encodeToString(RecipeForm.serializer(), initialForm)
        publish(form)
    }

    private fun publish(form: RecipeForm) {
        savedStateHandle[FORM_KEY] = Json.encodeToString(RecipeForm.serializer(), form)
        state.update {
            it.copy(
                loading = false,
                form = form,
                hasChanges = form.content() != initial.content(),
                errors = if (validating) form.errors() else persistentMapOf(),
            )
        }
    }

    private fun focus(field: FormField) = state.update { it.copy(focus = field) }

    private fun decode(text: String): RecipeForm? = try {
        Json.decodeFromString(RecipeForm.serializer(), text)
    } catch (e: SerializationException) {
        null
    }

    private fun RecipeForm.content(): RecipeForm = copy(
        ingredients = ingredients.filter { it.text.isNotBlank() }.map { it.copy(id = 0) }.toImmutableList(),
        steps = steps.filter { it.text.isNotBlank() }.map { it.copy(id = 0) }.toImmutableList(),
    )

    @AssistedFactory
    interface Factory {
        fun create(recipeId: Long?): EditRecipeViewModel
    }

    private companion object {
        const val FORM_KEY = "recipe_form"
        const val INITIAL_KEY = "recipe_form_initial"
        const val VALIDATING_KEY = "recipe_form_validating"
    }
}

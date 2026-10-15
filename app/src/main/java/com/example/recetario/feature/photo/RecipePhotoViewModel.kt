package com.example.recetario.feature.photo

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.image.ImageImportException
import com.example.recetario.core.image.RecipePhotoStore
import com.example.recetario.core.image.domain.GeminiImagePrompt
import com.example.recetario.core.image.domain.ImageProblem
import com.example.recetario.core.image.domain.PendingImageRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class PhotoSheet(val recipeId: Long, val recipeName: String, val hasImage: Boolean, val hasOriginal: Boolean)

@Immutable
data class GeminiPrompt(val recipeId: Long, val text: String)

@Immutable
data class RecipePhotoUiState(val sheet: PhotoSheet? = null, val prompt: GeminiPrompt? = null, val busy: Boolean = false)

sealed interface PhotoEffect {
    data class LaunchCamera(val target: Uri) : PhotoEffect
    data object LaunchPicker : PhotoEffect
    data class OpenGemini(val prompt: String) : PhotoEffect
    data class EditPhoto(val recipeId: Long) : PhotoEffect
    data object Saved : PhotoEffect
    data object Restored : PhotoEffect
    data class Failed(val problem: ImageProblem?) : PhotoEffect
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RecipePhotoViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    private val repository: RecipeRepository,
    private val photoStore: RecipePhotoStore,
    private val preferences: UserPreferencesRepository,
    private val clock: Clock,
) : ViewModel() {

    private val busy = MutableStateFlow(false)
    private val effectChannel = Channel<PhotoEffect>(Channel.BUFFERED)

    val effects: Flow<PhotoEffect> = effectChannel.receiveAsFlow()

    val uiState: StateFlow<RecipePhotoUiState> = combine(
        handle.getStateFlow<Long?>(SHEET_KEY, null).flatMapLatest { id ->
            if (id == null) flowOf(null) else repository.observeRecipe(id)
        },
        handle.getStateFlow<Long?>(PROMPT_RECIPE_KEY, null),
        handle.getStateFlow(PROMPT_TEXT_KEY, ""),
        busy,
    ) { recipe, promptRecipeId, promptText, isBusy ->
        RecipePhotoUiState(
            sheet = recipe?.let { PhotoSheet(it.id, it.name, it.image != null, it.originalImage != null) },
            prompt = promptRecipeId?.let { GeminiPrompt(it, promptText) },
            busy = isBusy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipePhotoUiState())

    fun open(recipeId: Long) {
        handle[SHEET_KEY] = recipeId
    }

    fun onDismissSheet() {
        handle[SHEET_KEY] = null
    }

    fun onTakePhoto() {
        val recipeId = closeSheet() ?: return
        viewModelScope.launch {
            val target = photoStore.newCaptureUri()
            handle[TARGET_RECIPE_KEY] = recipeId
            handle[CAPTURE_KEY] = target
            effectChannel.send(PhotoEffect.LaunchCamera(target))
        }
    }

    fun onPhotoTaken(success: Boolean) {
        val recipeId = handle.get<Long>(TARGET_RECIPE_KEY)
        val capture = handle.get<Uri>(CAPTURE_KEY) ?: return
        handle[CAPTURE_KEY] = null
        if (success && recipeId != null) {
            importInto(recipeId, capture) { photoStore.deleteCapture(capture) }
        } else {
            viewModelScope.launch { photoStore.deleteCapture(capture) }
        }
    }

    fun onPickFromGallery() {
        handle[TARGET_RECIPE_KEY] = closeSheet() ?: return
        effectChannel.trySend(PhotoEffect.LaunchPicker)
    }

    fun onPhotoPicked(uri: Uri?) {
        val recipeId = handle.get<Long>(TARGET_RECIPE_KEY)
        if (uri != null && recipeId != null) importInto(recipeId, uri)
    }

    fun onCreateWithGemini() {
        val recipeId = closeSheet() ?: return
        viewModelScope.launch {
            val recipe = repository.getRecipe(recipeId) ?: return@launch
            handle[PROMPT_TEXT_KEY] = GeminiImagePrompt.create(recipe)
            handle[PROMPT_RECIPE_KEY] = recipeId
        }
    }

    fun onPromptChange(text: String) {
        handle[PROMPT_TEXT_KEY] = text
    }

    fun onDismissPrompt() {
        handle[PROMPT_RECIPE_KEY] = null
    }

    fun onCopyAndOpenGemini() {
        val prompt = uiState.value.prompt ?: return
        handle[PROMPT_RECIPE_KEY] = null
        viewModelScope.launch {
            preferences.setPendingImageRequest(PendingImageRequest(prompt.recipeId, clock.instant()))
            effectChannel.send(PhotoEffect.OpenGemini(prompt.text.trim()))
        }
    }

    fun onEditPhoto() {
        val recipeId = closeSheet() ?: return
        effectChannel.trySend(PhotoEffect.EditPhoto(recipeId))
    }

    fun onRestoreOriginal() {
        val recipeId = closeSheet() ?: return
        run(PhotoEffect.Restored) { photoStore.restoreOriginal(recipeId) }
    }

    private fun closeSheet(): Long? = handle.get<Long>(SHEET_KEY).also { handle[SHEET_KEY] = null }

    private fun importInto(recipeId: Long, uri: Uri, cleanUp: suspend () -> Unit = {}) =
        run(PhotoEffect.Saved, cleanUp) { photoStore.setImage(recipeId, uri, keepOriginal = false) }

    private fun run(success: PhotoEffect, cleanUp: suspend () -> Unit = {}, action: suspend () -> Unit) {
        busy.value = true
        viewModelScope.launch {
            try {
                action()
                effectChannel.send(success)
            } catch (e: ImageImportException) {
                effectChannel.send(PhotoEffect.Failed(e.problem))
            } catch (e: IOException) {
                effectChannel.send(PhotoEffect.Failed(null))
            } finally {
                cleanUp()
                busy.value = false
            }
        }
    }

    private companion object {
        const val SHEET_KEY = "photo_sheet_recipe"
        const val PROMPT_RECIPE_KEY = "photo_prompt_recipe"
        const val PROMPT_TEXT_KEY = "photo_prompt_text"
        const val TARGET_RECIPE_KEY = "photo_target_recipe"
        const val CAPTURE_KEY = "photo_capture_uri"
    }
}

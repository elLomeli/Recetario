package com.example.recetario.feature.photo

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.image.ImageEnhancer
import com.example.recetario.core.image.ImageImportException
import com.example.recetario.core.image.RecipePhotoStore
import com.example.recetario.core.image.domain.ImageProblem
import com.example.recetario.core.image.domain.PendingImageRequest
import com.example.recetario.core.image.domain.PhotoAdjustments
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Immutable
data class PhotoEditorUiState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val original: ImageBitmap? = null,
    val preview: ImageBitmap? = null,
    val adjustments: PhotoAdjustments = PhotoAdjustments(),
    val hasOriginal: Boolean = false,
    val saving: Boolean = false,
) {
    val hasChanges: Boolean
        get() = adjustments != PhotoAdjustments()
}

@Stable
interface PhotoEditorActions {
    fun onAutoEnhance() {}
    fun onBrightnessChange(value: Float) {}
    fun onContrastChange(value: Float) {}
    fun onWarmthChange(value: Float) {}
    fun onSaturationChange(value: Float) {}
    fun onSharpnessChange(value: Float) {}
    fun onRotate() {}
    fun onCropChange(enabled: Boolean) {}
    fun onCropPositionChange(value: Float) {}
    fun onReset() {}
    fun onSave() {}
    fun onRestoreOriginal() {}
    fun onEnhanceWithGemini() {}
}

sealed interface PhotoEditorEffect {
    data object Saved : PhotoEditorEffect
    data object Restored : PhotoEditorEffect
    data class ShareToGemini(val image: Uri) : PhotoEditorEffect
    data class Failed(val problem: ImageProblem?) : PhotoEditorEffect
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = PhotoEditorViewModel.Factory::class)
class PhotoEditorViewModel @AssistedInject constructor(
    @Assisted private val recipeId: Long,
    private val handle: SavedStateHandle,
    private val repository: RecipeRepository,
    private val photoStore: RecipePhotoStore,
    private val enhancer: ImageEnhancer,
    private val preferences: UserPreferencesRepository,
    private val clock: Clock,
) : ViewModel(), PhotoEditorActions {

    private val state = MutableStateFlow(PhotoEditorUiState(adjustments = savedAdjustments()))
    private val effectChannel = Channel<PhotoEditorEffect>(Channel.BUFFERED)
    private var source: Bitmap? = null

    val uiState: StateFlow<PhotoEditorUiState> = state.asStateFlow()
    val effects: Flow<PhotoEditorEffect> = effectChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            val preview = try {
                photoStore.loadPreview(recipeId)
            } catch (e: IOException) {
                null
            }
            if (preview == null) {
                state.update { it.copy(loading = false, notFound = true) }
                return@launch
            }
            source = preview
            val hasOriginal = repository.getRecipe(recipeId)?.originalImage != null
            state.update { it.copy(loading = false, original = preview.asImageBitmap(), hasOriginal = hasOriginal) }
            state.map { it.adjustments }.distinctUntilChanged().collectLatest { adjustments ->
                val rendered = enhancer.render(preview, adjustments).asImageBitmap()
                state.update { it.copy(preview = rendered) }
            }
        }
    }

    override fun onAutoEnhance() {
        val bitmap = source ?: return
        viewModelScope.launch {
            val auto = enhancer.autoAdjust(bitmap)
            adjust { it.withAuto(auto) }
        }
    }

    override fun onBrightnessChange(value: Float) = adjust { it.copy(brightness = value) }

    override fun onContrastChange(value: Float) = adjust { it.copy(contrast = value) }

    override fun onWarmthChange(value: Float) = adjust { it.copy(warmth = value) }

    override fun onSaturationChange(value: Float) = adjust { it.copy(saturation = value) }

    override fun onSharpnessChange(value: Float) = adjust { it.copy(sharpness = value) }

    override fun onRotate() = adjust { it.rotated() }

    override fun onCropChange(enabled: Boolean) = adjust { it.copy(cropToFourThree = enabled) }

    override fun onCropPositionChange(value: Float) = adjust { it.copy(cropPosition = value) }

    override fun onReset() = adjust { PhotoAdjustments() }

    override fun onSave() {
        if (state.value.saving || source == null) return
        state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                photoStore.saveEdit(recipeId, state.value.adjustments)
                effectChannel.send(PhotoEditorEffect.Saved)
            } catch (e: ImageImportException) {
                effectChannel.send(PhotoEditorEffect.Failed(e.problem))
            } catch (e: IOException) {
                effectChannel.send(PhotoEditorEffect.Failed(null))
            } finally {
                state.update { it.copy(saving = false) }
            }
        }
    }

    override fun onRestoreOriginal() {
        if (state.value.saving) return
        state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                photoStore.restoreOriginal(recipeId)
                effectChannel.send(PhotoEditorEffect.Restored)
            } catch (e: IOException) {
                effectChannel.send(PhotoEditorEffect.Failed(null))
            } finally {
                state.update { it.copy(saving = false) }
            }
        }
    }

    override fun onEnhanceWithGemini() {
        viewModelScope.launch {
            val copy = try {
                photoStore.shareableCopy(recipeId)
            } catch (e: IOException) {
                null
            }
            if (copy == null) {
                effectChannel.send(PhotoEditorEffect.Failed(null))
                return@launch
            }
            preferences.setPendingImageRequest(PendingImageRequest(recipeId, clock.instant()))
            effectChannel.send(PhotoEditorEffect.ShareToGemini(copy))
        }
    }

    private fun adjust(transform: (PhotoAdjustments) -> PhotoAdjustments) {
        if (state.value.saving) return
        val adjustments = transform(state.value.adjustments)
        handle[ADJUSTMENTS_KEY] = Json.encodeToString(PhotoAdjustments.serializer(), adjustments)
        state.update { it.copy(adjustments = adjustments) }
    }

    private fun savedAdjustments(): PhotoAdjustments = handle.get<String>(ADJUSTMENTS_KEY)?.let {
        try {
            Json.decodeFromString(PhotoAdjustments.serializer(), it)
        } catch (e: SerializationException) {
            null
        }
    } ?: PhotoAdjustments()

    @AssistedFactory
    interface Factory {
        fun create(recipeId: Long): PhotoEditorViewModel
    }

    private companion object {
        const val ADJUSTMENTS_KEY = "photo_adjustments"
    }
}

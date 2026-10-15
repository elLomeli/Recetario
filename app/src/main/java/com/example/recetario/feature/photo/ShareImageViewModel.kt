package com.example.recetario.feature.photo

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.image.ImageImportException
import com.example.recetario.core.image.RecipePhotoStore
import com.example.recetario.core.image.domain.ImageProblem
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class RecipeChoice(val id: Long, val name: String)

@Immutable
data class ShareImageUiState(
    val loading: Boolean = true,
    val suggested: RecipeChoice? = null,
    val choosingOther: Boolean = false,
    val query: String = "",
    val recipes: ImmutableList<RecipeChoice> = persistentListOf(),
    val confirming: RecipeChoice? = null,
    val saving: Boolean = false,
)

sealed interface ShareImageEffect {
    data class Done(val recipeName: String) : ShareImageEffect
    data class Failed(val problem: ImageProblem?) : ShareImageEffect
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ShareImageViewModel @Inject constructor(
    private val repository: RecipeRepository,
    private val preferences: UserPreferencesRepository,
    private val photoStore: RecipePhotoStore,
    private val clock: Clock,
) : ViewModel() {

    private val choosingOther = MutableStateFlow(false)
    private val query = MutableStateFlow("")
    private val confirming = MutableStateFlow<RecipeChoice?>(null)
    private val saving = MutableStateFlow(false)
    private val effectChannel = Channel<ShareImageEffect>(Channel.BUFFERED)

    val effects: Flow<ShareImageEffect> = effectChannel.receiveAsFlow()

    private val suggested: Flow<RecipeChoice?> = preferences.preferences
        .map { prefs -> prefs.pendingImageRequest?.takeIf { it.isValidAt(clock.instant()) }?.recipeId }
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeRecipe(id) }
        .map { recipe -> recipe?.let { RecipeChoice(it.id, it.name) } }

    private val recipes: Flow<ImmutableList<RecipeChoice>> = query.flatMapLatest { text ->
        repository.observeSummaries(RecipeFilter(query = text), RecipeSort.Name)
    }.map { list -> list.map { RecipeChoice(it.id, it.name) }.toImmutableList() }

    private val selection = combine(choosingOther, query, confirming, saving) { other, text, confirm, busy ->
        ShareImageUiState(choosingOther = other, query = text, confirming = confirm, saving = busy)
    }

    val uiState: StateFlow<ShareImageUiState> = combine(suggested, recipes, selection) { suggestion, list, current ->
        current.copy(loading = false, suggested = suggestion, recipes = list)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShareImageUiState())

    fun onChooseOther() {
        choosingOther.value = true
    }

    fun onQueryChange(text: String) {
        query.value = text
    }

    fun onRecipeSelected(choice: RecipeChoice) {
        confirming.value = choice
    }

    fun onDismissConfirmation() {
        confirming.value = null
    }

    fun onConfirm(choice: RecipeChoice, image: Uri) {
        if (saving.value) return
        confirming.value = null
        saving.value = true
        viewModelScope.launch {
            try {
                val pending = preferences.preferences.first().pendingImageRequest
                val fromGemini = pending?.recipeId == choice.id && pending.isValidAt(clock.instant())
                val saved = photoStore.setImage(choice.id, image, keepOriginal = fromGemini)
                if (saved == null) {
                    effectChannel.send(ShareImageEffect.Failed(null))
                } else {
                    if (fromGemini) preferences.setPendingImageRequest(null)
                    effectChannel.send(ShareImageEffect.Done(saved.name))
                }
            } catch (e: ImageImportException) {
                effectChannel.send(ShareImageEffect.Failed(e.problem))
            } catch (e: IOException) {
                effectChannel.send(ShareImageEffect.Failed(null))
            } finally {
                saving.value = false
            }
        }
    }
}

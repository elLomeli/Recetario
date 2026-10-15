package com.example.recetario.feature.book

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.model.Cookbook
import com.example.recetario.core.data.model.CookbookColor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ShelfViewModel @Inject constructor(private val repository: RecipeRepository) : ViewModel() {

    val cookbooks: StateFlow<ImmutableList<Cookbook>?> = repository.observeCookbooks()
        .map { it.toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun onSave(id: Long, name: String, color: CookbookColor) {
        val trimmed = name.trim()
        if (!isValidName(trimmed)) return
        val existing = cookbooks.value?.firstOrNull { it.id == id }
        viewModelScope.launch {
            repository.saveCookbook(existing?.copy(name = trimmed, color = color) ?: Cookbook(name = trimmed, color = color))
        }
    }

    fun onDelete(id: Long) {
        if ((cookbooks.value?.size ?: 0) <= 1) return
        viewModelScope.launch { repository.deleteCookbook(id) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

fun isValidName(name: String): Boolean = name.trim().let { it.isNotEmpty() && it.length <= Cookbook.MAX_NAME_LENGTH }
